package ru.yasno.app.ui.screen.create

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.data.events.MediaDraftStore
import ru.yasno.app.domain.events.CreateEventUseCase
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventCategory
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.LoadEventForEditUseCase
import ru.yasno.app.domain.events.UpdateEventUseCase
import ru.yasno.app.domain.events.UploadEventImageUseCase
import ru.yasno.app.domain.university.LoadUniversitiesUseCase
import ru.yasno.app.domain.university.University
import ru.yasno.app.domain.university.UniversityRepository
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class CreateEventViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun onCategoryChange_updatesSelectedCategory() {
        val viewModel = createViewModel()

        viewModel.onCategoryChange(EventCategory.WORKSHOP)

        assertThat(viewModel.uiState.value.category).isEqualTo(EventCategory.WORKSHOP)
    }

    @Test
    fun onDatePicked_formatsDateForRepositoryContract() {
        val viewModel = createViewModel()

        viewModel.onDatePicked(year = 2026, monthIndex = 5, dayOfMonth = 12)

        assertThat(viewModel.uiState.value.date).isEqualTo("12.06.2026")
    }

    @Test
    fun onTimePicked_formatsTimeForRepositoryContract() {
        val viewModel = createViewModel()

        viewModel.onTimePicked(hour = 9, minute = 5)

        assertThat(viewModel.uiState.value.time).isEqualTo("09:05")
    }

    @Test
    fun onDateManualChange_masksDigitsAsDate() {
        val viewModel = createViewModel()

        viewModel.onDateManualChange("12062026")

        assertThat(viewModel.uiState.value.date).isEqualTo("12.06.2026")
    }

    @Test
    fun onPublish_sendsCanonicalCategoryCode() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel = createViewModel(eventsRepository)

            viewModel.onTitleChange("Test event")
            viewModel.onShortDescriptionChange("Краткое описание научного мероприятия для студентов")
            viewModel.onDatePicked(year = 2026, monthIndex = 5, dayOfMonth = 12)
            viewModel.onTimePicked(hour = 10, minute = 0)
            viewModel.onEndTimePicked(hour = 12, minute = 0)
            viewModel.onRegistrationDeadlineChange("120620260900")
            viewModel.onLocationChange("г. Москва, ул. Большая Семеновская, д. 38")
            viewModel.onContactNameChange("Иван Иванов")
            viewModel.onContactChange("@yasno_sno")
            viewModel.onTagToggle("conference")
            viewModel.onUniversitySelected(
                University(
                    id = "mpu",
                    name = "Московский Политех",
                    fullName = "Московский Политех",
                    shortName = "Московский Политех",
                    city = "Москва",
                ),
            )
            viewModel.onCategoryChange(EventCategory.ROUND_TABLE)

            viewModel.events.test {
                viewModel.onPublish()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(CreateEventNavEvent.Saved(isEditMode = false))
                assertThat(eventsRepository.createdEvent?.category).isEqualTo("round_table")
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onPublish_rejectsInvalidCalendarDate() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel = createViewModel(eventsRepository)

            viewModel.fillRequiredFields()
            viewModel.onDateManualChange("31022026")
            viewModel.onPublish()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.date).isEqualTo("31.02.2026")
            assertThat(viewModel.uiState.value.dateError).isNotNull()
            assertThat(eventsRepository.createdEvent).isNull()
        }

    @Test
    fun onPublish_rejectsBlankTime() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel = createViewModel(eventsRepository)

            viewModel.onTitleChange("Test event")
            viewModel.onShortDescriptionChange("Краткое описание научного мероприятия для студентов")
            viewModel.onDatePicked(year = 2026, monthIndex = 5, dayOfMonth = 12)
            viewModel.onEndTimePicked(hour = 12, minute = 0)
            viewModel.onRegistrationDeadlineChange("120620260900")
            viewModel.onLocationChange("г. Москва, ул. Большая Семеновская, д. 38")
            viewModel.onContactNameChange("Иван Иванов")
            viewModel.onContactChange("@yasno_sno")
            viewModel.onTagToggle("conference")
            viewModel.onPublish()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.timeError).isNotNull()
            assertThat(eventsRepository.createdEvent).isNull()
        }

    @Test
    fun onPublish_rejectsInvalidTimeRange() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel = createViewModel(eventsRepository)

            viewModel.fillRequiredFields()
            viewModel.onTimeManualChange("2500")
            viewModel.onPublish()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.time).isEqualTo("25:00")
            assertThat(viewModel.uiState.value.timeError).isNotNull()
            assertThat(eventsRepository.createdEvent).isNull()
        }

    @Test
    fun onPublish_rejectsOfflineEventWithoutLocation() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel = createViewModel(eventsRepository)

            viewModel.onTitleChange("Test event")
            viewModel.onDatePicked(year = 2026, monthIndex = 5, dayOfMonth = 12)
            viewModel.onTimePicked(hour = 10, minute = 0)
            viewModel.onPublish()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.locationError).isNotNull()
            assertThat(eventsRepository.createdEvent).isNull()
        }

    @Test
    fun onPublish_rejectsOnlineEventWithInvalidLink() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel = createViewModel(eventsRepository)

            viewModel.fillRequiredFields()
            viewModel.onIsOnlineToggle(true)
            viewModel.onOnlineLinkChange("yasno.ru/live")
            viewModel.onPublish()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.onlineLinkError).isNotNull()
            assertThat(eventsRepository.createdEvent).isNull()
        }

    @Test
    fun onRemoveImage_cancelsUploadStateAndClearsImageDraft() =
        runTest {
            val eventsRepository = FakeCreateEventRepository(uploadBanner = { awaitCancellation() })
            val mediaDraftStore = FakeEventMediaDraftStore()
            val viewModel = createViewModel(eventsRepository, mediaDraftStore = mediaDraftStore)

            viewModel.onImageSelected("content://event-cover")
            runCurrent()

            assertThat(viewModel.uiState.value.selectedImageUri).isEqualTo("file:///cache/event_drafts/event-cover.jpg")
            assertThat(viewModel.uiState.value.isUploadingImage).isFalse()
            assertThat(eventsRepository.uploadRequests).isEmpty()

            viewModel.onRemoveImage()

            assertThat(viewModel.uiState.value.selectedImageUri).isEmpty()
            assertThat(viewModel.uiState.value.uploadedImageUrl).isEmpty()
            assertThat(viewModel.uiState.value.isUploadingImage).isFalse()
            assertThat(viewModel.uiState.value.imageError).isNull()
            assertThat(mediaDraftStore.deleted).contains("file:///cache/event_drafts/event-cover.jpg")
        }

    @Test
    fun onPublish_blocksWhenSelectedImageUploadFailed() =
        runTest {
            val eventsRepository =
                FakeCreateEventRepository(
                    uploadBanner = { Result.failure(IllegalStateException("Upload failed")) },
                )
            val viewModel = createViewModel(eventsRepository)

            viewModel.fillRequiredFields()
            viewModel.onImageSelected("content://failed-cover")
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.imageError).isNull()
            viewModel.onPublish()
            advanceUntilIdle()

            assertThat(eventsRepository.createdEvent).isNull()
            assertThat(viewModel.uiState.value.imageError).isEqualTo("Upload failed")
            assertThat(viewModel.uiState.value.isPublishing).isFalse()
        }

    @Test
    fun onImageSelected_stagesPreviewWithoutUploading() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel = createViewModel(eventsRepository)

            viewModel.onImageSelected("content://event-cover")
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.selectedImageUri).isEqualTo("file:///cache/event_drafts/event-cover.jpg")
            assertThat(viewModel.uiState.value.uploadedImageUrl).isEmpty()
            assertThat(viewModel.uiState.value.imageError).isNull()
            assertThat(viewModel.uiState.value.isUploadingImage).isFalse()
            assertThat(eventsRepository.uploadRequests).isEmpty()
        }

    @Test
    fun onPublish_includesBannerImageUrlAfterUploadSuccess() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel = createViewModel(eventsRepository)

            viewModel.fillRequiredFields()
            viewModel.onImageSelected("content://event-cover")
            advanceUntilIdle()

            viewModel.events.test {
                viewModel.onPublish()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(CreateEventNavEvent.Saved(isEditMode = false))
                assertThat(eventsRepository.createdEvent?.bannerUrl).isEqualTo("https://cdn.yasno.ru/test.jpg")
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun editMode_loadsEventAndSavesWithExpectedVersion() =
        runTest {
            val eventsRepository = FakeCreateEventRepository()
            val viewModel =
                createViewModel(
                    eventsRepository = eventsRepository,
                    savedStateHandle = SavedStateHandle(mapOf("eventId" to "event-42")),
                )
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.isEditMode).isTrue()
            assertThat(viewModel.uiState.value.title).isEqualTo("Existing event")
            assertThat(viewModel.uiState.value.expectedVersion).isEqualTo(7)

            viewModel.onTitleChange("Updated event")

            viewModel.events.test {
                viewModel.onPublish()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(CreateEventNavEvent.Saved(isEditMode = true))
                assertThat(eventsRepository.updatedEvent?.title).isEqualTo("Updated event")
                assertThat(eventsRepository.updatedExpectedVersion).isEqualTo(7)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun createViewModel(
        eventsRepository: FakeCreateEventRepository = FakeCreateEventRepository(),
        savedStateHandle: SavedStateHandle = SavedStateHandle(mapOf("snoId" to "sno-1")),
        mediaDraftStore: FakeEventMediaDraftStore = FakeEventMediaDraftStore(),
        universityRepository: FakeUniversityRepository = FakeUniversityRepository(),
    ): CreateEventViewModel =
        CreateEventViewModel(
            savedStateHandle = savedStateHandle,
            createEventUseCase = CreateEventUseCase(eventsRepository),
            loadEventForEditUseCase = LoadEventForEditUseCase(eventsRepository),
            updateEventUseCase = UpdateEventUseCase(eventsRepository),
            uploadEventImageUseCase = UploadEventImageUseCase(eventsRepository),
            loadUniversitiesUseCase = LoadUniversitiesUseCase(universityRepository),
            localMediaDraftStore = mediaDraftStore,
        )
}

private class FakeUniversityRepository(
    private val universities: List<University> =
        listOf(
            University(
                id = "mpu",
                name = "Московский Политех",
                fullName = "Московский Политех",
                shortName = "Московский Политех",
                city = "Москва",
            ),
        ),
) : UniversityRepository {
    override suspend fun getUniversities(query: String?): Result<List<University>> = Result.success(universities)

    override suspend fun createUniversity(name: String): Result<University> =
        Result.success(University(id = "new", name = name, fullName = name, shortName = name))
}

private class FakeEventMediaDraftStore : MediaDraftStore {
    val deleted = mutableListOf<String>()

    override suspend fun stageForLocalUse(
        localUri: String,
        tempDirName: String,
    ): Result<String> {
        val name = localUri.substringAfterLast('/').substringAfterLast(':')
        return Result.success("file:///cache/$tempDirName/$name.jpg")
    }

    override fun deleteIfManaged(localUri: String) {
        deleted += localUri
    }
}

private fun CreateEventViewModel.fillRequiredFields() {
    onTitleChange("Test event")
    onShortDescriptionChange("Краткое описание научного мероприятия для студентов")
    onDatePicked(year = 2026, monthIndex = 5, dayOfMonth = 12)
    onTimePicked(hour = 10, minute = 0)
    onEndTimePicked(hour = 12, minute = 0)
    onRegistrationDeadlineChange("120620260900")
    onLocationChange("г. Москва, ул. Большая Семеновская, д. 38")
    onContactNameChange("Иван Иванов")
    onContactChange("@yasno_sno")
    onTagToggle("conference")
    onUniversitySelected(
        University(
            id = "mpu",
            name = "Московский Политех",
            fullName = "Московский Политех",
            shortName = "Московский Политех",
            city = "Москва",
        ),
    )
}

private class FakeCreateEventRepository(
    private val uploadBanner: suspend (String) -> Result<String> = {
        Result.success("https://cdn.yasno.ru/test.jpg")
    },
) : EventsRepository {
    var createdEvent: Event? = null
    var updatedEvent: Event? = null
    var updatedExpectedVersion: Int? = null
    val uploadRequests = mutableListOf<String>()

    override suspend fun getEvents(forceRefresh: Boolean): Result<List<Event>> = Result.success(emptyList())

    override suspend fun getEvent(eventId: String): Result<Event> =
        Result.success(
            Event(
                id = eventId,
                title = "Existing event",
                shortDescription = "Краткое описание существующего научного мероприятия",
                description = "Existing description",
                date = "12.06.2026",
                time = "10:00",
                endDate = "12.06.2026",
                endTime = "12:00",
                registrationDeadline = "12.06.2026 09:00",
                location = "г. Москва, ул. Большая Семеновская, д. 38",
                isOnline = false,
                universityId = "mpu",
                universityName = "Московский Политех",
                organizerName = "",
                contactName = "Иван Иванов",
                contactTelegram = "@yasno_sno",
                snoName = "SNO",
                snoId = "sno-1",
                category = "conference",
                tags = listOf("conference"),
                version = 7,
            ),
        )

    override suspend fun registerForEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unregisterFromEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isRegistered(eventId: String): Boolean = false

    override suspend fun setReminder(eventId: String): Boolean = true

    override suspend fun removeReminder(eventId: String) = Unit

    override suspend fun hasReminder(eventId: String): Boolean = false

    override suspend fun uploadEventBanner(localUri: String): Result<String> {
        uploadRequests += localUri
        return uploadBanner(localUri)
    }

    override suspend fun createEvent(event: Event): Result<Event> {
        createdEvent = event
        return Result.success(event.copy(id = "event-1"))
    }

    override suspend fun updateEvent(
        event: Event,
        expectedVersion: Int,
    ): Result<Event> {
        updatedEvent = event
        updatedExpectedVersion = expectedVersion
        return Result.success(event.copy(version = expectedVersion + 1))
    }
}
