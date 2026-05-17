package ru.yasno.app.domain.sno

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class JoinSnoUseCaseTest {
    @Test
    fun invoke_callsJoinSnoAndRefreshesDetail() =
        runTest {
            val repository = mockk<SnoRepository>()
            val sno = testSno(id = "sno-1", eventsCount = 5)

            coEvery { repository.joinSno("sno-1") } returns Result.success(Unit)
            coEvery { repository.getSno("sno-1") } returns Result.success(sno.copy(eventsCount = 6))
            coEvery { repository.getSnoRelationSnapshot("sno-1") } returns
                SnoRelationSnapshot(
                    snoId = "sno-1",
                    role = SnoRole.MEMBER,
                    membershipStatus = SnoMembershipStatus.PENDING,
                )
            coEvery { repository.hasApprovedSnoMembership(excludingSnoId = "sno-1") } returns false
            coEvery { repository.hasPendingSnoApplication(excludingSnoId = "sno-1") } returns false

            val useCase = JoinSnoUseCase(repository)
            val result = useCase(sno)

            assertThat(result).isInstanceOf(SnoMembershipResult.Success::class.java)
            val success = result as SnoMembershipResult.Success
            assertThat(success.relationState).isEqualTo(SnoRelationState.PENDING)
            coVerify { repository.joinSno("sno-1") }
            coVerify { repository.getSno("sno-1") }
        }

    @Test
    fun invoke_returnsSuccessWithUpdatedSnoAfterJoin() =
        runTest {
            val repository = mockk<SnoRepository>()
            val originalSno = testSno(id = "sno-1", eventsCount = 5)
            val updatedSno = originalSno.copy(eventsCount = 7)

            coEvery { repository.joinSno("sno-1") } returns Result.success(Unit)
            coEvery { repository.getSno("sno-1") } returns Result.success(updatedSno)
            coEvery { repository.getSnoRelationSnapshot("sno-1") } returns
                SnoRelationSnapshot(
                    snoId = "sno-1",
                    role = SnoRole.MEMBER,
                    membershipStatus = SnoMembershipStatus.PENDING,
                )
            coEvery { repository.hasApprovedSnoMembership(excludingSnoId = "sno-1") } returns false
            coEvery { repository.hasPendingSnoApplication(excludingSnoId = "sno-1") } returns false

            val useCase = JoinSnoUseCase(repository)
            val result = useCase(originalSno)

            assertThat(result).isInstanceOf(SnoMembershipResult.Success::class.java)
            val success = result as SnoMembershipResult.Success
            assertThat(success.sno.eventsCount).isEqualTo(7)
        }

    @Test
    fun invoke_fallsbackToOriginalSnoWhenRefreshFails() =
        runTest {
            val repository = mockk<SnoRepository>()
            val sno = testSno(id = "sno-1", eventsCount = 5)

            coEvery { repository.joinSno("sno-1") } returns Result.success(Unit)
            coEvery { repository.getSno("sno-1") } returns Result.failure(RuntimeException("Network error"))
            coEvery { repository.getSnoRelationSnapshot("sno-1") } returns
                SnoRelationSnapshot(
                    snoId = "sno-1",
                    role = SnoRole.MEMBER,
                    membershipStatus = SnoMembershipStatus.PENDING,
                )
            coEvery { repository.hasApprovedSnoMembership(excludingSnoId = "sno-1") } returns false
            coEvery { repository.hasPendingSnoApplication(excludingSnoId = "sno-1") } returns false

            val useCase = JoinSnoUseCase(repository)
            val result = useCase(sno)

            assertThat(result).isInstanceOf(SnoMembershipResult.Success::class.java)
            val success = result as SnoMembershipResult.Success
            assertThat(success.sno).isEqualTo(sno)
        }

    @Test
    fun invoke_returnsFailureWithErrorMessageOnJoinFailure() =
        runTest {
            val repository = mockk<SnoRepository>()
            val sno = testSno(id = "sno-1")

            coEvery { repository.joinSno("sno-1") } returns
                Result.failure(IllegalStateException("Заявка уже создана или вы уже состоите в СНО"))

            val useCase = JoinSnoUseCase(repository)
            val result = useCase(sno)

            assertThat(result).isInstanceOf(SnoMembershipResult.Failure::class.java)
            val failure = result as SnoMembershipResult.Failure
            assertThat(failure.message).isEqualTo("Заявка уже создана или вы уже состоите в СНО")
        }

    @Test
    fun invoke_returnsDefaultErrorMessageWhenExceptionHasNoMessage() =
        runTest {
            val repository = mockk<SnoRepository>()
            val sno = testSno(id = "sno-1")

            coEvery { repository.joinSno("sno-1") } returns Result.failure(RuntimeException())

            val useCase = JoinSnoUseCase(repository)
            val result = useCase(sno)

            assertThat(result).isInstanceOf(SnoMembershipResult.Failure::class.java)
            val failure = result as SnoMembershipResult.Failure
            assertThat(failure.message).isEqualTo("Ошибка при вступлении")
        }

    private fun testSno(
        id: String = "sno-1",
        name: String = "Test SNO",
        eventsCount: Int = 0,
    ) = Sno(
        id = id,
        name = name,
        description = "Test",
        university = "Test U",
        headName = "Head",
        membersCount = 10,
        eventsCount = eventsCount,
    )
}
