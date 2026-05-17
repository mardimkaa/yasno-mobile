package app.yasno.feature.sno.viewmodel

import androidx.lifecycle.SavedStateHandle
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.Sno
import app.yasno.core.domain.repository.SnoRepository
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SnoManagementViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val snoRepository = mockk<SnoRepository>()

    private val testSno = Sno(
        id = "sno-1",
        fullName = "НОЦ Информатика",
        universityId = "uni-1",
        headId = "user-head",
        memberCount = 42,
    )

    private fun savedState() = SavedStateHandle(mapOf("snoId" to "sno-1"))

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        coEvery { snoRepository.getById("sno-1") } returns testSno
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `init loads sno name and member count`() = runTest {
        val viewModel = SnoManagementViewModel(savedState(), snoRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.snoName).isEqualTo("НОЦ Информатика")
        assertThat(state.memberCount).isEqualTo(42)
        assertThat(state.isLoading).isFalse()
    }

    @Test
    fun `ApproveMember calls updateMemberStatus with APPROVED`() = runTest {
        coEvery {
            snoRepository.updateMemberStatus("m-1", ApplicationStatus.APPROVED)
        } returns Result.success(Unit)

        val viewModel = SnoManagementViewModel(savedState(), snoRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(SnoManagementEvent.ApproveMember("m-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { snoRepository.updateMemberStatus("m-1", ApplicationStatus.APPROVED) }
    }

    @Test
    fun `RejectMember calls updateMemberStatus with REJECTED`() = runTest {
        coEvery {
            snoRepository.updateMemberStatus("m-1", ApplicationStatus.REJECTED)
        } returns Result.success(Unit)

        val viewModel = SnoManagementViewModel(savedState(), snoRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(SnoManagementEvent.RejectMember("m-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { snoRepository.updateMemberStatus("m-1", ApplicationStatus.REJECTED) }
    }

    @Test
    fun `approve removes member from pending list`() = runTest {
        coEvery {
            snoRepository.updateMemberStatus("m-1", ApplicationStatus.APPROVED)
        } returns Result.success(Unit)

        val viewModel = SnoManagementViewModel(savedState(), snoRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        // Manually set pending members (since observePendingRequests is TODO)
        val stateField = viewModel.javaClass.getDeclaredField("_uiState")
        stateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val flow = stateField.get(viewModel) as kotlinx.coroutines.flow.MutableStateFlow<SnoManagementUiState>
        flow.value = flow.value.copy(
            pendingMembers = listOf(
                PendingMember("m-1", "u-1", "Иванов Пётр", "ivanov@yasno.ru"),
                PendingMember("m-2", "u-2", "Сидорова Анна", "sidorova@yasno.ru"),
            ),
        )

        viewModel.onEvent(SnoManagementEvent.ApproveMember("m-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.pendingMembers).hasSize(1)
        assertThat(viewModel.uiState.value.pendingMembers[0].membershipId).isEqualTo("m-2")
    }

    @Test
    fun `updateMemberStatus failure shows error`() = runTest {
        coEvery {
            snoRepository.updateMemberStatus("m-1", ApplicationStatus.APPROVED)
        } returns Result.failure(RuntimeException("Not found"))

        val viewModel = SnoManagementViewModel(savedState(), snoRepository)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(SnoManagementEvent.ApproveMember("m-1"))
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.processingMembershipId).isNull()
    }
}
