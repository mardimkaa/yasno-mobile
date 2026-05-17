package ru.yasno.app.ui.screen.search

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.profile.PublicProfileRepository
import ru.yasno.app.domain.profile.PublicUserSearchResult
import ru.yasno.app.domain.search.LoadSearchContentUseCase
import ru.yasno.app.domain.search.SearchContentUseCase
import ru.yasno.app.domain.session.UserRelationsRepository
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun usersTab_searchesUsersOnServerWithCurrentQuery() =
        runTest {
            val publicProfileRepository =
                mockk<PublicProfileRepository> {
                    coEvery { searchUsers(query = "", limit = 50) } returns Result.success(listOf(publicUser("user-initial", "Иван")))
                    coEvery { searchUsers(query = "Мария", limit = 50) } returns Result.success(listOf(publicUser("user-maria", "Мария")))
                }
            val viewModel = createViewModel(publicProfileRepository)
            advanceUntilIdle()

            viewModel.onTabChange(SearchTab.USERS)
            advanceUntilIdle()
            viewModel.onQueryChange("Мария")
            advanceTimeBy(300)
            runCurrent()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.filteredUsers.map { it.id }).containsExactly("user-maria")
            assertThat(viewModel.uiState.value.isUserSearchLoading).isFalse()
            assertThat(viewModel.uiState.value.userSearchError).isNull()
            coVerify { publicProfileRepository.searchUsers(query = "Мария", limit = 50) }
        }

    @Test
    fun usersTab_exposesUserSearchErrorWithoutBlockingOtherTabs() =
        runTest {
            val publicProfileRepository =
                mockk<PublicProfileRepository> {
                    coEvery { searchUsers(query = "", limit = 50) } returns Result.success(emptyList())
                    coEvery { searchUsers(query = "Ошибка", limit = 50) } returns Result.failure(IllegalStateException("Поиск недоступен"))
                }
            val viewModel = createViewModel(publicProfileRepository)
            advanceUntilIdle()

            viewModel.onTabChange(SearchTab.USERS)
            advanceUntilIdle()
            viewModel.onQueryChange("Ошибка")
            advanceTimeBy(300)
            runCurrent()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.userSearchError).isEqualTo("Поиск недоступен")

            viewModel.onTabChange(SearchTab.EVENTS)

            assertThat(viewModel.uiState.value.error).isNull()
            assertThat(viewModel.uiState.value.selectedTab).isEqualTo(SearchTab.EVENTS)
        }

    private fun createViewModel(publicProfileRepository: PublicProfileRepository): SearchViewModel {
        val eventsRepository =
            mockk<EventsRepository> {
                coEvery { getEvents(forceRefresh = any()) } returns Result.success(emptyList())
            }
        val snoRepository =
            mockk<SnoRepository> {
                coEvery { getSnoList(forceRefresh = any()) } returns Result.success(emptyList())
            }
        val userRelationsRepository =
            mockk<UserRelationsRepository> {
                coJustRun { syncUserRelations() }
            }

        return SearchViewModel(
            loadSearchContentUseCase =
                LoadSearchContentUseCase(
                    eventsRepository = eventsRepository,
                    snoRepository = snoRepository,
                    publicProfileRepository = publicProfileRepository,
                    userRelationsRepository = userRelationsRepository,
                ),
            searchContentUseCase = SearchContentUseCase(),
            publicProfileRepository = publicProfileRepository,
            savedStateHandle = SavedStateHandle(),
        )
    }
}

private fun publicUser(
    id: String,
    firstName: String,
): PublicUserSearchResult =
    PublicUserSearchResult(
        id = id,
        firstName = firstName,
        lastName = "Петрова",
        university = "Московский Политех",
    )
