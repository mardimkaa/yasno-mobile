package app.yasno.feature.sno.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.Sno
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.EventRepository
import app.yasno.core.domain.repository.SnoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SnoProfileViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val snoRepository: SnoRepository,
    private val eventRepository: EventRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val snoId: String = checkNotNull(savedStateHandle["snoId"])

    private val _uiState = MutableStateFlow(SnoProfileUiState())
    val uiState: StateFlow<SnoProfileUiState> = _uiState.asStateFlow()

    init {
        loadSnoProfile()
        observeEvents()
    }

    fun onEvent(event: SnoProfileEvent) {
        when (event) {
            is SnoProfileEvent.RequestMembership -> requestMembership()
        }
    }

    fun retry() {
        loadSnoProfile()
        observeEvents()
    }

    private fun loadSnoProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            try {
                val sno = snoRepository.getById(snoId)
                val currentUser = authRepository.getCurrentUser()
                val isAdmin = authRepository.isAdmin()
                val isHead = currentUser != null && sno != null && sno.headId == currentUser.id

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        sno = sno,
                        currentUser = currentUser,
                        isAdmin = isAdmin,
                        isHead = isHead,
                        canManage = isAdmin || isHead,
                        errorMessage = if (sno == null) {
                            UiText.literal("НОЦ не найден")
                        } else null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = UiText.literal(
                            e.message ?: "Ошибка загрузки НОЦ",
                        ),
                    )
                }
            }
        }
    }

    private fun observeEvents() {
        viewModelScope.launch {
            eventRepository.observeEventsBySno(snoId)
                .catch { /* silently fail — events are secondary */ }
                .collect { events ->
                    _uiState.update { it.copy(events = events) }
                }
        }
    }

    private fun requestMembership() {
        viewModelScope.launch {
            _uiState.update { it.copy(isMembershipLoading = true) }

            snoRepository.requestMembership(snoId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isMembershipLoading = false,
                            membershipStatus = ApplicationStatus.PENDING,
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isMembershipLoading = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка подачи заявки",
                            ),
                        )
                    }
                }
        }
    }
}

// ── State ────────────────────────────────────────────────────

data class SnoProfileUiState(
    val isLoading: Boolean = false,
    val sno: Sno? = null,
    val events: List<Event> = emptyList(),
    val currentUser: User? = null,
    val isAdmin: Boolean = false,
    val isHead: Boolean = false,
    val canManage: Boolean = false,
    val membershipStatus: ApplicationStatus? = null,
    val isMembershipLoading: Boolean = false,
    val errorMessage: UiText? = null,
)

// ── Events ───────────────────────────────────────────────────

sealed interface SnoProfileEvent {
    data object RequestMembership : SnoProfileEvent
}
