package app.yasno.feature.events.viewmodel

import app.cash.turbine.test
import app.yasno.core.domain.repository.EventRepository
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
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class CreateEventViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val eventRepository = mockk<EventRepository>()

    private lateinit var viewModel: CreateEventViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        viewModel = CreateEventViewModel(eventRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ── Validation tests ─────────────────────────────────────

    @Test
    fun `submit with empty title shows titleError`() = runTest {
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.titleError).isNotNull()
        coVerify(exactly = 0) { eventRepository.create(any()) }
    }

    @Test
    fun `submit with short title shows titleError`() = runTest {
        viewModel.onEvent(CreateEventFormEvent.TitleChanged("AB"))
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.titleError).contains("минимум 3")
    }

    @Test
    fun `submit with empty description shows descriptionError`() = runTest {
        viewModel.onEvent(CreateEventFormEvent.TitleChanged("Хакатон"))
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.descriptionError).isNotNull()
    }

    @Test
    fun `submit without start date shows startDateError`() = runTest {
        fillValidForm()
        viewModel.onEvent(CreateEventFormEvent.StartDateChanged(Instant.now().minusSeconds(3600)))
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.startDateError).isNotNull()
    }

    @Test
    fun `submit with end before start shows endDateError`() = runTest {
        val start = Instant.now().plusSeconds(86400)
        val end = Instant.now().plusSeconds(3600)

        fillValidForm()
        viewModel.onEvent(CreateEventFormEvent.StartDateChanged(start))
        viewModel.onEvent(CreateEventFormEvent.EndDateChanged(end))
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.endDateError).contains("позже")
    }

    @Test
    fun `submit offline without location shows locationError`() = runTest {
        fillValidForm()
        viewModel.onEvent(CreateEventFormEvent.IsOnlineChanged(false))
        viewModel.onEvent(CreateEventFormEvent.LocationChanged(""))
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.locationError).isNotNull()
    }

    @Test
    fun `submit online without link shows onlineLinkError`() = runTest {
        fillValidForm()
        viewModel.onEvent(CreateEventFormEvent.IsOnlineChanged(true))
        viewModel.onEvent(CreateEventFormEvent.OnlineLinkChanged(""))
        viewModel.onEvent(CreateEventFormEvent.LocationChanged(""))
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.onlineLinkError).isNotNull()
    }

    // ── Field change clears errors ───────────────────────────

    @Test
    fun `TitleChanged clears titleError`() = runTest {
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.titleError).isNotNull()

        viewModel.onEvent(CreateEventFormEvent.TitleChanged("New title"))
        assertThat(viewModel.uiState.value.titleError).isNull()
        assertThat(viewModel.uiState.value.title).isEqualTo("New title")
    }

    // ── Create event flow ────────────────────────────────────

    @Test
    fun `submit valid form calls repository and emits Created`() = runTest {
        coEvery { eventRepository.create(any()) } returns Result.success("event-123")

        fillValidForm()

        viewModel.events.test {
            viewModel.onEvent(CreateEventFormEvent.Submit)
            testDispatcher.scheduler.advanceUntilIdle()

            val event = awaitItem()
            assertThat(event).isEqualTo(CreateEventUiEvent.Created)
        }

        coVerify(exactly = 1) { eventRepository.create(any()) }
        assertThat(viewModel.uiState.value.isSubmitting).isFalse()
    }

    @Test
    fun `submit valid form sets isSubmitting during call`() = runTest {
        coEvery { eventRepository.create(any()) } coAnswers {
            kotlinx.coroutines.delay(1000)
            Result.success("event-123")
        }

        fillValidForm()
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceTimeBy(100)
        assertThat(viewModel.uiState.value.isSubmitting).isTrue()

        testDispatcher.scheduler.advanceUntilIdle()
        assertThat(viewModel.uiState.value.isSubmitting).isFalse()
    }

    @Test
    fun `submit failure shows errorMessage`() = runTest {
        coEvery { eventRepository.create(any()) } returns
            Result.failure(RuntimeException("Server error"))

        fillValidForm()
        viewModel.onEvent(CreateEventFormEvent.Submit)
        testDispatcher.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isNotNull()
        assertThat(viewModel.uiState.value.isSubmitting).isFalse()
    }

    // ── Helpers ──────────────────────────────────────────────

    private fun fillValidForm() {
        val start = Instant.now().plusSeconds(86400)
        val end = Instant.now().plusSeconds(172800)

        viewModel.onEvent(CreateEventFormEvent.TitleChanged("Хакатон 2026"))
        viewModel.onEvent(CreateEventFormEvent.DescriptionChanged("Весенний хакатон для студентов"))
        viewModel.onEvent(CreateEventFormEvent.StartDateChanged(start))
        viewModel.onEvent(CreateEventFormEvent.EndDateChanged(end))
        viewModel.onEvent(CreateEventFormEvent.LocationChanged("Корпус Б"))
        viewModel.onEvent(CreateEventFormEvent.SnoIdChanged("sno-1"))
    }
}
