package app.yasno.feature.sno.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.ApplicationStatus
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
class SnoManagementViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val snoRepository: SnoRepository,
) : ViewModel() {

    private val snoId: String = checkNotNull(savedStateHandle["snoId"])

    private val _uiState = MutableStateFlow(SnoManagementUiState())
    val uiState: StateFlow<SnoManagementUiState> = _uiState.asStateFlow()

    init {
        observeMembers()
        observePendingRequests()
    }

    fun onEvent(event: SnoManagementEvent) {
        when (event) {
            is SnoManagementEvent.ApproveMember -> {
                updateMemberStatus(event.membershipId, ApplicationStatus.APPROVED)
            }
            is SnoManagementEvent.RejectMember -> {
                updateMemberStatus(event.membershipId, ApplicationStatus.REJECTED)
            }
        }
    }

    private fun observeMembers() {
        viewModelScope.launch {
            // SnoDao.observeMembers returns approved members
            // Using repository pattern — accessing through SnoRepository would be ideal,
            // but it currently doesn't expose member observation.
            // For now we load the SNO and its member count.
            try {
                val sno = snoRepository.getById(snoId)
                _uiState.update {
                    it.copy(
                        snoName = sno?.fullName ?: "",
                        memberCount = sno?.memberCount ?: 0,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        errorMessage = UiText.literal(
                            e.message ?: "Ошибка загрузки",
                        ),
                    )
                }
            }
        }
    }

    private fun observePendingRequests() {
        // TODO: expose observePendingRequests(snoId) from SnoRepository
        // For now, pending members list is empty until repository is extended
        _uiState.update { it.copy(isLoading = false) }
    }

    private fun updateMemberStatus(membershipId: String, status: ApplicationStatus) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(processingMembershipId = membershipId)
            }

            snoRepository.updateMemberStatus(membershipId, status)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            processingMembershipId = null,
                            // Remove from pending list
                            pendingMembers = it.pendingMembers.filter { m ->
                                m.membershipId != membershipId
                            },
                        )
                    }
                    // Refresh member count
                    observeMembers()
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            processingMembershipId = null,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка обновления статуса",
                            ),
                        )
                    }
                }
        }
    }
}

// ── State ────────────────────────────────────────────────────

data class SnoManagementUiState(
    val isLoading: Boolean = true,
    val snoName: String = "",
    val memberCount: Int = 0,
    val pendingMembers: List<PendingMember> = emptyList(),
    val processingMembershipId: String? = null,
    val errorMessage: UiText? = null,
)

data class PendingMember(
    val membershipId: String,
    val userId: String,
    val userName: String,
    val userEmail: String,
)

// ── Events ───────────────────────────────────────────────────

sealed interface SnoManagementEvent {
    data class ApproveMember(val membershipId: String) : SnoManagementEvent
    data class RejectMember(val membershipId: String) : SnoManagementEvent
}
