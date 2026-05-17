package app.yasno.feature.admin.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.EventApplication
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.ApplicationRepository
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.EventRepository
import app.yasno.core.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ModerationViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val applicationRepository: ApplicationRepository,
    private val eventRepository: EventRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ModerationUiState())
    val uiState: StateFlow<ModerationUiState> = _uiState.asStateFlow()

    init {
        checkAccessAndLoad()
    }

    fun onEvent(event: ModerationEvent) {
        when (event) {
            is ModerationEvent.Approve -> updateApplicationStatus(
                event.applicationId,
                ApplicationStatus.APPROVED,
            )
            is ModerationEvent.Reject -> updateApplicationStatus(
                event.applicationId,
                ApplicationStatus.REJECTED,
            )
            is ModerationEvent.FilterChanged -> applyFilter(event.filter)
            ModerationEvent.Refresh -> refresh()
            ModerationEvent.ClearError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun checkAccessAndLoad() {
        viewModelScope.launch {
            try {
                val isAdmin = authRepository.isAdmin()
                if (!isAdmin) {
                    _uiState.update {
                        it.copy(isLoading = false, isAccessDenied = true)
                    }
                    return@launch
                }
                observeApplications()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = UiText.literal(
                            e.message ?: "Ошибка проверки доступа",
                        ),
                    )
                }
            }
        }
    }

    private fun observeApplications() {
        viewModelScope.launch {
            applicationRepository.observeAll()
                .onStart { _uiState.update { it.copy(isLoading = true) } }
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка загрузки заявок",
                            ),
                        )
                    }
                }
                .collect { applications ->
                    val enriched = applications.map { app -> enrichApplication(app) }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            allApplications = enriched,
                            filteredApplications = applyFilterToList(
                                enriched,
                                it.currentFilter,
                            ),
                        )
                    }
                }
        }
    }

    private suspend fun enrichApplication(
        application: EventApplication,
    ): EnrichedApplication {
        val user = userRepository.getById(application.userId)
        val event = eventRepository.getById(application.eventId)
        return EnrichedApplication(
            id = application.id,
            userId = application.userId,
            userName = user?.let { "${it.lastName} ${it.firstName}" } ?: "Неизвестный",
            userEmail = user?.email ?: "",
            eventId = application.eventId,
            eventTitle = event?.title ?: "Неизвестное мероприятие",
            status = application.status,
            createdAt = application.createdAt,
        )
    }

    private fun applyFilter(filter: ApplicationFilter) {
        _uiState.update {
            it.copy(
                currentFilter = filter,
                filteredApplications = applyFilterToList(it.allApplications, filter),
            )
        }
    }

    private fun applyFilterToList(
        applications: List<EnrichedApplication>,
        filter: ApplicationFilter,
    ): List<EnrichedApplication> = when (filter) {
        ApplicationFilter.ALL -> applications
        ApplicationFilter.PENDING -> applications.filter {
            it.status == ApplicationStatus.PENDING
        }
        ApplicationFilter.APPROVED -> applications.filter {
            it.status == ApplicationStatus.APPROVED
        }
        ApplicationFilter.REJECTED -> applications.filter {
            it.status == ApplicationStatus.REJECTED
        }
    }

    private fun updateApplicationStatus(
        applicationId: String,
        status: ApplicationStatus,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(processingApplicationId = applicationId) }

            applicationRepository.updateStatus(applicationId, status)
                .onSuccess {
                    _uiState.update { state ->
                        val updated = state.allApplications.map { app ->
                            if (app.id == applicationId) app.copy(status = status) else app
                        }
                        state.copy(
                            processingApplicationId = null,
                            allApplications = updated,
                            filteredApplications = applyFilterToList(
                                updated,
                                state.currentFilter,
                            ),
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            processingApplicationId = null,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка обновления статуса",
                            ),
                        )
                    }
                }
        }
    }

    private fun refresh() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        observeApplications()
    }
}

// ── State ────────────────────────────────────────────────────

data class ModerationUiState(
    val isLoading: Boolean = true,
    val isAccessDenied: Boolean = false,
    val allApplications: List<EnrichedApplication> = emptyList(),
    val filteredApplications: List<EnrichedApplication> = emptyList(),
    val currentFilter: ApplicationFilter = ApplicationFilter.PENDING,
    val processingApplicationId: String? = null,
    val errorMessage: UiText? = null,
) {
    val isEmpty: Boolean
        get() = !isLoading && filteredApplications.isEmpty()
}

data class EnrichedApplication(
    val id: String,
    val userId: String,
    val userName: String,
    val userEmail: String,
    val eventId: String,
    val eventTitle: String,
    val status: ApplicationStatus,
    val createdAt: java.time.Instant,
)

enum class ApplicationFilter(val label: String) {
    ALL("Все"),
    PENDING("Ожидают"),
    APPROVED("Одобрены"),
    REJECTED("Отклонены"),
}

// ── Events ───────────────────────────────────────────────────

sealed interface ModerationEvent {
    data class Approve(val applicationId: String) : ModerationEvent
    data class Reject(val applicationId: String) : ModerationEvent
    data class FilterChanged(val filter: ApplicationFilter) : ModerationEvent
    data object Refresh : ModerationEvent
    data object ClearError : ModerationEvent
}
