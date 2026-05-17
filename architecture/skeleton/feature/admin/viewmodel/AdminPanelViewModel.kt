package app.yasno.feature.admin.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventApplication
import app.yasno.core.domain.repository.ApplicationRepository
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AdminPanelViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val eventRepository: EventRepository,
    private val applicationRepository: ApplicationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminPanelUiState())
    val uiState: StateFlow<AdminPanelUiState> = _uiState.asStateFlow()

    init {
        checkAdminAccess()
    }

    fun onEvent(event: AdminPanelEvent) {
        when (event) {
            AdminPanelEvent.Refresh -> refresh()
            AdminPanelEvent.Retry -> refresh()
            AdminPanelEvent.ClearError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun checkAdminAccess() {
        viewModelScope.launch {
            try {
                val isAdmin = authRepository.isAdmin()
                if (!isAdmin) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isAccessDenied = true,
                        )
                    }
                    return@launch
                }
                observeData()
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

    private fun observeData() {
        viewModelScope.launch {
            combine(
                eventRepository.observeAllEvents(),
                applicationRepository.observeAll(),
            ) { events, applications ->
                val pendingEvents = events.filter {
                    it.approvalStatus == ApprovalStatus.PENDING
                }
                val pendingApplications = applications.filter {
                    it.status == ApplicationStatus.PENDING
                }
                AdminPanelUiState(
                    isLoading = false,
                    pendingEventsCount = pendingEvents.size,
                    pendingApplicationsCount = pendingApplications.size,
                    totalEventsCount = events.size,
                    totalApplicationsCount = applications.size,
                    recentPendingEvents = pendingEvents.take(RECENT_LIMIT),
                )
            }
                .onStart {
                    _uiState.update { it.copy(isLoading = true) }
                }
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка загрузки данных",
                            ),
                        )
                    }
                }
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    private fun refresh() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        observeData()
    }

    companion object {
        private const val RECENT_LIMIT = 5
    }
}

// ── State ────────────────────────────────────────────────────

data class AdminPanelUiState(
    val isLoading: Boolean = true,
    val isAccessDenied: Boolean = false,
    val pendingEventsCount: Int = 0,
    val pendingApplicationsCount: Int = 0,
    val totalEventsCount: Int = 0,
    val totalApplicationsCount: Int = 0,
    val recentPendingEvents: List<Event> = emptyList(),
    val errorMessage: UiText? = null,
)

// ── Events ───────────────────────────────────────────────────

sealed interface AdminPanelEvent {
    data object Refresh : AdminPanelEvent
    data object Retry : AdminPanelEvent
    data object ClearError : AdminPanelEvent
}
