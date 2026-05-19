package ru.yasno.app.ui.screen.events

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.DeleteEventUseCase
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventApplication
import ru.yasno.app.domain.events.EventApplicationInput
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.ExportEventApplicationsUseCase
import ru.yasno.app.domain.events.HideEventFromWallUseCase
import ru.yasno.app.domain.events.InviteEventResponsibleUseCase
import ru.yasno.app.domain.events.LoadEventApplicationsUseCase
import ru.yasno.app.domain.events.LoadEventDetailUseCase
import ru.yasno.app.domain.events.LoadEventResponsibleCandidatesUseCase
import ru.yasno.app.domain.events.RegisterForEventUseCase
import ru.yasno.app.domain.events.ReorderEventResponsiblesUseCase
import ru.yasno.app.domain.events.RestoreEventToWallUseCase
import ru.yasno.app.domain.events.ToggleEventReminderUseCase
import ru.yasno.app.domain.events.UpdateEventApplicationStatusUseCase
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRelationSnapshot
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.LoadActivityUseCase
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.ReportContentUseCase
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.domain.university.LoadUniversitiesUseCase
import ru.yasno.app.domain.university.University
import ru.yasno.app.domain.university.UniversityRepository
import ru.yasno.app.testutil.FakeAuthRepository
import ru.yasno.app.testutil.FakeUserRelationsRepository
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class EventDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsEventDetailIntoState() =
        runTest {
            val eventsRepository = FakeEventDetailEventsRepository()
            val socialRepository = FakeEventDetailSocialRepository()
            val snoRepository = FakeEventDetailSnoRepository()
            val userRelationsRepository = FakeUserRelationsRepository()

            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            snoRepository,
                            userRelationsRepository,
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(socialRepository),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(socialRepository),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )

            advanceUntilIdle()

            assertThat(viewModel.uiState.value.event?.id).isEqualTo("event-1")
            assertThat(viewModel.uiState.value.sno?.id).isEqualTo("sno-1")
            assertThat(viewModel.uiState.value.isRegistered).isFalse()
        }

    @Test
    fun onToggleRegistration_whenEventIsFull_emitsUiEffect() =
        runTest {
            val eventsRepository =
                FakeEventDetailEventsRepository(
                    event = baseEvent.copy(participantsCount = 20, maxParticipants = 20),
                )
            val socialRepository = FakeEventDetailSocialRepository()
            val snoRepository = FakeEventDetailSnoRepository()
            val userRelationsRepository = FakeUserRelationsRepository()

            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            snoRepository,
                            userRelationsRepository,
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(socialRepository),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(socialRepository),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onToggleRegistration()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ShowMessage("Все места заняты"))
                assertThat(viewModel.uiState.value.isRegistered).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onToggleReminder_updatesStateAndEmitsEffect() =
        runTest {
            val eventsRepository = FakeEventDetailEventsRepository()
            val socialRepository = FakeEventDetailSocialRepository()
            val snoRepository = FakeEventDetailSnoRepository()
            val userRelationsRepository = FakeUserRelationsRepository()

            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            snoRepository,
                            userRelationsRepository,
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(socialRepository),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(socialRepository),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onToggleReminder()
                advanceUntilIdle()

                assertThat(viewModel.uiState.value.hasReminder).isTrue()
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ShowMessage("Напоминание установлено"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onDeleteEvent_emitsCloseEffectForSnoAdmin() =
        runTest {
            val eventsRepository = FakeEventDetailEventsRepository()
            val socialRepository = FakeEventDetailSocialRepository()
            val snoRepository = FakeEventDetailSnoRepository(role = SnoRole.ADMIN)
            val userRelationsRepository = FakeUserRelationsRepository()

            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            snoRepository,
                            userRelationsRepository,
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(socialRepository),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(socialRepository),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onDeleteEvent()
                advanceUntilIdle()

                assertThat(eventsRepository.deletedEventIds).containsExactly("event-1")
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.CloseWithMessage("Мероприятие удалено"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onToggleRegistration_submitsPendingApplicationInsteadOfRegisteredState() =
        runTest {
            val eventsRepository = FakeEventDetailEventsRepository()
            val socialRepository = FakeEventDetailSocialRepository()
            val snoRepository = FakeEventDetailSnoRepository()
            val userRelationsRepository = FakeUserRelationsRepository()

            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            snoRepository,
                            userRelationsRepository,
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(socialRepository),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(socialRepository),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onToggleRegistration()
                advanceUntilIdle()

                assertThat(viewModel.uiState.value.applicationStatus).isEqualTo(ApplicationStatus.PENDING)
                assertThat(viewModel.uiState.value.isRegistered).isFalse()
                assertThat(viewModel.uiState.value.event?.pendingApplicationsCount).isEqualTo(1)
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ShowMessage("Заявка отправлена на рассмотрение"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onToggleRegistration_withPendingApplication_withdrawsApplication() =
        runTest {
            val eventsRepository =
                FakeEventDetailEventsRepository(
                    event =
                        baseEvent.copy(
                            applicationId = "application-1",
                            applicationStatus = ApplicationStatus.PENDING,
                            pendingApplicationsCount = 1,
                        ),
                )
            val socialRepository = FakeEventDetailSocialRepository()
            val snoRepository = FakeEventDetailSnoRepository()
            val userRelationsRepository = FakeUserRelationsRepository()

            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            snoRepository,
                            userRelationsRepository,
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(socialRepository),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(socialRepository),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onToggleRegistration()
                advanceUntilIdle()

                assertThat(viewModel.uiState.value.applicationStatus).isNull()
                assertThat(viewModel.uiState.value.isRegistered).isFalse()
                assertThat(viewModel.uiState.value.event?.pendingApplicationsCount).isEqualTo(0)
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ShowMessage("Заявка отозвана"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onApproveApplication_updatesOnlyApplicationRowAndCounters() =
        runTest {
            val eventsRepository =
                FakeEventDetailEventsRepository(
                    applications =
                        listOf(
                            EventApplication(
                                id = "application-1",
                                eventId = "event-1",
                                userId = "user-2",
                                userName = "Student",
                                status = ApplicationStatus.PENDING,
                                createdAt = "2026-05-01T10:00:00Z",
                            ),
                        ),
                    event = baseEvent.copy(pendingApplicationsCount = 1),
                )
            val socialRepository = FakeEventDetailSocialRepository()
            val snoRepository = FakeEventDetailSnoRepository(role = SnoRole.ADMIN)
            val userRelationsRepository = FakeUserRelationsRepository()

            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            snoRepository,
                            userRelationsRepository,
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(socialRepository),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(socialRepository),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onApproveApplication(viewModel.uiState.value.applications.single())
                advanceUntilIdle()

                assertThat(viewModel.uiState.value.applications.single().status).isEqualTo(ApplicationStatus.APPROVED)
                assertThat(viewModel.uiState.value.event?.participantsCount).isEqualTo(11)
                assertThat(viewModel.uiState.value.event?.pendingApplicationsCount).isEqualTo(0)
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ShowMessage("Заявка одобрена"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onRejectApplication_allowsApprovedApplicationAndDecrementsApprovedCount() =
        runTest {
            val eventsRepository =
                FakeEventDetailEventsRepository(
                    applications =
                        listOf(
                            EventApplication(
                                id = "application-1",
                                eventId = "event-1",
                                userId = "user-2",
                                userName = "Student",
                                status = ApplicationStatus.APPROVED,
                                createdAt = "2026-05-01T10:00:00Z",
                            ),
                        ),
                    event = baseEvent.copy(participantsCount = 10, pendingApplicationsCount = 0),
                )
            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            FakeEventDetailSnoRepository(role = SnoRole.ADMIN),
                            FakeUserRelationsRepository(),
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(FakeEventDetailSocialRepository()),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(FakeEventDetailSocialRepository()),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onRejectApplication(viewModel.uiState.value.applications.single())
                advanceUntilIdle()

                assertThat(viewModel.uiState.value.applications.single().status).isEqualTo(ApplicationStatus.REJECTED)
                assertThat(viewModel.uiState.value.event?.participantsCount).isEqualTo(9)
                assertThat(viewModel.uiState.value.event?.pendingApplicationsCount).isEqualTo(0)
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ShowMessage("Заявка отклонена"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onApproveApplication_allowsRejectedApplicationAndIncrementsApprovedCount() =
        runTest {
            val eventsRepository =
                FakeEventDetailEventsRepository(
                    applications =
                        listOf(
                            EventApplication(
                                id = "application-1",
                                eventId = "event-1",
                                userId = "user-2",
                                userName = "Student",
                                status = ApplicationStatus.REJECTED,
                                createdAt = "2026-05-01T10:00:00Z",
                            ),
                        ),
                    event = baseEvent.copy(participantsCount = 10, pendingApplicationsCount = 0),
                )
            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            FakeEventDetailSnoRepository(role = SnoRole.ADMIN),
                            FakeUserRelationsRepository(),
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(FakeEventDetailSocialRepository()),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(FakeEventDetailSocialRepository()),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onApproveApplication(viewModel.uiState.value.applications.single())
                advanceUntilIdle()

                assertThat(viewModel.uiState.value.applications.single().status).isEqualTo(ApplicationStatus.APPROVED)
                assertThat(viewModel.uiState.value.event?.participantsCount).isEqualTo(11)
                assertThat(viewModel.uiState.value.event?.pendingApplicationsCount).isEqualTo(0)
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ShowMessage("Заявка одобрена"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onExportApplications_setsLoadingProgressAndSuccessEffect() =
        runTest {
            val eventsRepository = FakeEventDetailEventsRepository()
            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            FakeEventDetailSnoRepository(role = SnoRole.ADMIN),
                            FakeUserRelationsRepository(),
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(FakeEventDetailSocialRepository()),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(FakeEventDetailSocialRepository()),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onExportApplications(mockk<Uri>(relaxed = true))
                advanceUntilIdle()

                assertThat(eventsRepository.exportedUris).hasSize(1)
                assertThat(viewModel.uiState.value.isExportingApplications).isFalse()
                assertThat(viewModel.uiState.value.exportedApplicationsCount).isEqualTo(3)
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ExportApplicationsSuccess)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onExportApplications_setsFailureEffectAndReadableError() =
        runTest {
            val eventsRepository =
                FakeEventDetailEventsRepository(
                    exportResult = Result.failure(IllegalStateException("Нет доступа к выгрузке заявок")),
                )
            val viewModel =
                EventDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-1")),
                    loadEventDetailUseCase =
                        LoadEventDetailUseCase(
                            eventsRepository,
                            FakeEventDetailSnoRepository(role = SnoRole.ADMIN),
                            FakeUserRelationsRepository(),
                            FakeAuthRepository(),
                        ),
                    registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
                    loadEventApplicationsUseCase = LoadEventApplicationsUseCase(eventsRepository),
                    exportEventApplicationsUseCase = ExportEventApplicationsUseCase(eventsRepository),
                    updateEventApplicationStatusUseCase = UpdateEventApplicationStatusUseCase(eventsRepository),
                    toggleEventReminderUseCase = ToggleEventReminderUseCase(eventsRepository),
                    loadEventResponsibleCandidatesUseCase = LoadEventResponsibleCandidatesUseCase(eventsRepository),
                    inviteEventResponsibleUseCase = InviteEventResponsibleUseCase(eventsRepository),
                    reorderEventResponsiblesUseCase = ReorderEventResponsiblesUseCase(eventsRepository),
                    loadActivityUseCase = LoadActivityUseCase(FakeEventDetailSocialRepository()),
                    hideEventFromWallUseCase = HideEventFromWallUseCase(eventsRepository),
                    restoreEventToWallUseCase = RestoreEventToWallUseCase(eventsRepository),
                    deleteEventUseCase = DeleteEventUseCase(eventsRepository),
                    reportContentUseCase = ReportContentUseCase(FakeEventDetailSocialRepository()),
                    loadUniversitiesUseCase = LoadUniversitiesUseCase(FakeUniversityRepository()),
                )
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.onExportApplications(mockk<Uri>(relaxed = true))
                advanceUntilIdle()

                assertThat(viewModel.uiState.value.isExportingApplications).isFalse()
                assertThat(viewModel.uiState.value.exportApplicationsError).isEqualTo("Нет доступа к выгрузке заявок")
                assertThat(awaitItem()).isEqualTo(EventDetailUiEffect.ExportApplicationsFailure("Нет доступа к выгрузке заявок"))
                cancelAndIgnoreRemainingEvents()
            }
        }
}

private class FakeEventDetailSocialRepository : SocialRepository {
    override suspend fun getFeed(
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<FeedItem>> = Result.success(CursorPage(emptyList()))

    override suspend fun getUserWall(
        userId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<WallItem>> = Result.success(CursorPage(emptyList()))

    override suspend fun getSnoWall(
        snoId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<WallItem>> = Result.success(CursorPage(emptyList()))

    override suspend fun getSnoPosts(snoId: String): Result<List<SocialPost>> = Result.success(emptyList())

    override suspend fun getUserPosts(userId: String): Result<List<SocialPost>> = Result.success(emptyList())

    override suspend fun getPost(postId: String): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun createSnoPost(
        snoId: String,
        input: CreatePostInput,
    ): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun createPersonalPost(input: CreatePostInput): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun uploadPostMedia(localUri: String): Result<String> = Result.failure(NotImplementedError())

    override suspend fun setPostReaction(
        postId: String,
        type: String,
    ): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun clearPostReaction(postId: String): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun getPostComments(
        postId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<PostComment>> = Result.success(CursorPage(emptyList()))

    override suspend fun createPostComment(
        postId: String,
        body: String,
    ): Result<PostComment> = Result.failure(NotImplementedError())

    override suspend fun deletePostComment(
        postId: String,
        commentId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.failure(NotImplementedError())

    override suspend fun updatePostComment(
        postId: String,
        commentId: String,
        body: String,
        expectedVersion: Int,
    ): Result<PostComment> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun pinSnoPost(
        snoId: String,
        postId: String,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun unpinSnoPost(
        snoId: String,
        postId: String,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun repostPost(
        postId: String,
        body: String,
    ): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun updatePost(
        postId: String,
        body: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun deletePost(
        postId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.failure(NotImplementedError())

    override suspend fun hidePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun restorePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(NotImplementedError())

    override suspend fun report(
        targetType: String,
        targetId: String,
        reason: String,
        comment: String,
    ): Result<ModerationCase> = Result.failure(NotImplementedError())

    override suspend fun getModerationCase(caseId: String): Result<ModerationCase> = Result.failure(NotImplementedError())

    override suspend fun getModerationCases(
        scopeType: String?,
        scopeId: String?,
    ): Result<List<ModerationCase>> = Result.failure(NotImplementedError())

    override suspend fun hideModerationCase(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(NotImplementedError())

    override suspend fun restoreModerationCase(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(NotImplementedError())

    override suspend fun closeModerationCaseNoAction(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(NotImplementedError())

    override suspend fun getActivity(
        scopeType: String,
        scopeId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<ActivityEntry>> =
        Result.success(
            CursorPage(
                listOf(
                    ActivityEntry(
                        id = "activity-1",
                        scopeType = scopeType,
                        scopeId = scopeId,
                        type = "EVENT_UPDATED",
                        targetType = "EVENT",
                        targetId = scopeId,
                        summary = "Мероприятие обновлено",
                        visibility = "VISIBLE",
                        createdAt = "2026-04-18T10:00:00Z",
                    ),
                ),
            ),
        )
}

private val baseEvent =
    Event(
        id = "event-1",
        title = "Conference",
        description = "Desc",
        date = "12.06.2026",
        time = "10:00",
        location = "Hall",
        isOnline = false,
        organizerName = "",
        snoId = "sno-1",
        snoName = "AI Club",
        category = "Conf",
        maxParticipants = 20,
        participantsCount = 10,
    )

private class FakeUniversityRepository(
    private val universities: List<University> =
        listOf(
            University(
                id = "mpu",
                name = "Московский Политех",
                fullName = "Московский Политехнический университет",
                shortName = "Московский Политех",
                city = "Москва",
            ),
        ),
) : UniversityRepository {
    override suspend fun getUniversities(query: String?): Result<List<University>> = Result.success(universities)

    override suspend fun createUniversity(name: String): Result<University> =
        Result.success(
            University(
                id = "new",
                name = name,
                fullName = name,
                shortName = name,
            ),
        )
}

private class FakeEventDetailEventsRepository(
    private val event: Event = baseEvent,
    private val applications: List<EventApplication> = emptyList(),
    private val exportResult: Result<Unit> = Result.success(Unit),
) : EventsRepository {
    val deletedEventIds = mutableListOf<String>()
    val exportedUris = mutableListOf<Uri>()
    private var registered = false
    private var reminder = false

    override suspend fun getEvents(forceRefresh: Boolean): Result<List<Event>> = Result.success(listOf(event))

    override suspend fun getEvent(eventId: String): Result<Event> = Result.success(event)

    override suspend fun applyForEvent(
        eventId: String,
        input: EventApplicationInput,
    ): Result<EventApplication> =
        Result.success(
            EventApplication(
                id = "application-1",
                eventId = eventId,
                userId = "user-1",
                userName = "Current User",
                status = ApplicationStatus.PENDING,
                createdAt = "2026-05-01T10:00:00Z",
            ),
        )

    override suspend fun getEventApplications(eventId: String): Result<List<EventApplication>> = Result.success(applications)

    override suspend fun exportEventApplicationsToExcel(
        eventId: String,
        destinationUri: Uri,
        status: ApplicationStatus?,
        includeSensitive: Boolean,
        onProgress: (Int) -> Unit,
    ): Result<Unit> {
        exportedUris += destinationUri
        onProgress(3)
        return exportResult
    }

    override suspend fun approveEventApplication(applicationId: String): Result<EventApplication> =
        Result.success(applications.first { it.id == applicationId }.copy(status = ApplicationStatus.APPROVED))

    override suspend fun rejectEventApplication(applicationId: String): Result<EventApplication> =
        Result.success(applications.first { it.id == applicationId }.copy(status = ApplicationStatus.REJECTED))

    override suspend fun registerForEvent(eventId: String): Result<Unit> {
        registered = true
        return Result.success(Unit)
    }

    override suspend fun unregisterFromEvent(eventId: String): Result<Unit> {
        registered = false
        return Result.success(Unit)
    }

    override suspend fun isRegistered(eventId: String): Boolean = registered

    override suspend fun setReminder(eventId: String): Boolean {
        reminder = true
        return true
    }

    override suspend fun removeReminder(eventId: String) {
        reminder = false
    }

    override suspend fun hasReminder(eventId: String): Boolean = reminder

    override suspend fun uploadEventBanner(localUri: String): Result<String> =
        Result.success(
            "https://cdn.yasno.ru/uploads/images/test.jpg",
        )

    override suspend fun createEvent(event: Event): Result<Event> = Result.success(event)

    override suspend fun deleteEvent(eventId: String): Result<Unit> = Result.success(Unit).also { deletedEventIds += eventId }
}

private class FakeEventDetailSnoRepository(
    private val role: SnoRole? = null,
) : SnoRepository {
    private val sno =
        Sno(
            id = "sno-1",
            name = "AI Club",
            description = "Desc",
            university = "ITMO",
            headName = "Lead",
            membersCount = 10,
            eventsCount = 2,
        )

    override suspend fun getSnoList(forceRefresh: Boolean): Result<List<Sno>> = Result.success(listOf(sno))

    override suspend fun getSno(snoId: String): Result<Sno> = Result.success(sno)

    override suspend fun getSnoForEvent(event: Event): Sno? = sno

    override suspend fun getSnoEvents(snoId: String): Result<List<Event>> = Result.success(emptyList())

    override suspend fun joinSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun leaveSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun subscribeToSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unsubscribeFromSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isSnoMember(snoId: String): Boolean = false

    override suspend fun getUserSnoRole(snoId: String): SnoRole? = role

    override suspend fun getSnoRelationSnapshot(snoId: String): SnoRelationSnapshot = SnoRelationSnapshot(snoId = snoId)

    override suspend fun hasApprovedSnoMembership(excludingSnoId: String?): Boolean = false

    override suspend fun hasPendingSnoApplication(excludingSnoId: String?): Boolean = false

    override suspend fun createSno(sno: Sno): Result<Sno> = Result.success(sno)

    override suspend fun checkSnoExists(name: String): Boolean = false

    override suspend fun getSnoMemberships(
        snoId: String,
        status: SnoMembershipStatus?,
    ): Result<List<SnoMembershipRosterEntry>> = Result.success(emptyList())

    override suspend fun updateSnoMembershipStatus(
        membershipId: String,
        status: SnoMembershipStatus,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun updateSnoMemberRole(
        membershipId: String,
        role: SnoRole,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun removeSnoMember(membershipId: String): Result<Unit> = Result.success(Unit)

    override suspend fun transferSnoOwnership(
        snoId: String,
        targetUserId: String,
    ): Result<Sno> = Result.success(sno)
}
