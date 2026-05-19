package ru.yasno.app.ui.screen.profile

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.auth.AuthLinks
import ru.yasno.app.auth.VkSignInCancelledException
import ru.yasno.app.testutil.FakeAuthMessageResolver
import ru.yasno.app.testutil.FakeAuthRepository
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class LinkedAccountsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsAuthLinkStatusForBothProviders() =
        runTest {
            val viewModel =
                LinkedAccountsViewModel(
                    authRepository =
                        FakeAuthRepository(
                            authLinksResult =
                                Result.success(AuthLinks(vkLinked = true, googleLinked = false)),
                        ),
                    authMessageResolver = FakeAuthMessageResolver(),
                )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertThat(state.vkLinked).isTrue()
            assertThat(state.googleLinked).isFalse()
            assertThat(state.isLoading).isFalse()
            assertThat(state.errorMessage).isNull()
        }

    @Test
    fun onLinkVk_success_updatesStateAndEmitsMessage() =
        runTest {
            val viewModel =
                LinkedAccountsViewModel(
                    authRepository =
                        FakeAuthRepository(
                            authLinksResult = Result.success(AuthLinks()),
                            linkVkResult = Result.success(AuthLinks(vkLinked = true)),
                        ),
                    authMessageResolver = FakeAuthMessageResolver(),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onLinkVk()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(LinkedAccountsUiEffect.ShowMessage("VK ID привязан"))
                val state = viewModel.uiState.value
                assertThat(state.vkLinked).isTrue()
                assertThat(state.actionInProgress).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onLinkVk_cancelled_clearsActionWithoutMessage() =
        runTest {
            val viewModel =
                LinkedAccountsViewModel(
                    authRepository =
                        FakeAuthRepository(
                            authLinksResult = Result.success(AuthLinks()),
                            linkVkResult = Result.failure(VkSignInCancelledException()),
                        ),
                    authMessageResolver = FakeAuthMessageResolver(),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onLinkVk()
                advanceUntilIdle()

                expectNoEvents()
                assertThat(viewModel.uiState.value.actionInProgress).isNull()
                assertThat(viewModel.uiState.value.vkLinked).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onLinkGoogleIdTokenReceived_success_updatesStateAndEmitsMessage() =
        runTest {
            val viewModel =
                LinkedAccountsViewModel(
                    authRepository =
                        FakeAuthRepository(
                            authLinksResult = Result.success(AuthLinks()),
                            linkGoogleResult = Result.success(AuthLinks(googleLinked = true)),
                        ),
                    authMessageResolver = FakeAuthMessageResolver(),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onLinkGoogleIdTokenReceived("token-123")
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(LinkedAccountsUiEffect.ShowMessage("Google привязан"))
                assertThat(viewModel.uiState.value.googleLinked).isTrue()
                assertThat(viewModel.uiState.value.actionInProgress).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onConfirmUnlink_vk_callsRepositoryAndUpdatesState() =
        runTest {
            val viewModel =
                LinkedAccountsViewModel(
                    authRepository =
                        FakeAuthRepository(
                            authLinksResult = Result.success(AuthLinks(vkLinked = true)),
                            unlinkVkResult = Result.success(AuthLinks(vkLinked = false)),
                        ),
                    authMessageResolver = FakeAuthMessageResolver(),
                )
            advanceUntilIdle()
            viewModel.onRequestUnlink(LinkedAccountProvider.VK)
            assertThat(viewModel.uiState.value.unlinkConfirmationFor).isEqualTo(LinkedAccountProvider.VK)

            viewModel.effects.test {
                viewModel.onConfirmUnlink(LinkedAccountProvider.VK)
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(LinkedAccountsUiEffect.ShowMessage("VK ID отвязан"))
                assertThat(viewModel.uiState.value.vkLinked).isFalse()
                assertThat(viewModel.uiState.value.unlinkConfirmationFor).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onConfirmUnlink_failure_emitsErrorAndKeepsState() =
        runTest {
            val viewModel =
                LinkedAccountsViewModel(
                    authRepository =
                        FakeAuthRepository(
                            authLinksResult = Result.success(AuthLinks(googleLinked = true)),
                            unlinkGoogleResult =
                                Result.failure(
                                    IllegalStateException(
                                        "Нельзя отвязать единственный способ входа",
                                    ),
                                ),
                        ),
                    authMessageResolver = FakeAuthMessageResolver(),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onConfirmUnlink(LinkedAccountProvider.GOOGLE)
                advanceUntilIdle()

                assertThat(awaitItem())
                    .isEqualTo(
                        LinkedAccountsUiEffect.ShowMessage("Нельзя отвязать единственный способ входа"),
                    )
                assertThat(viewModel.uiState.value.googleLinked).isTrue()
                assertThat(viewModel.uiState.value.actionInProgress).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }
}
