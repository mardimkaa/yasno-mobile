package ru.yasno.app.ui.screen.sno

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.sno.LoadSnoMembershipsUseCase
import ru.yasno.app.domain.sno.RemoveSnoMemberUseCase
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.sno.TransferSnoOwnershipUseCase
import ru.yasno.app.domain.sno.UpdateSnoMemberRoleUseCase
import ru.yasno.app.domain.sno.UpdateSnoMembershipStatusUseCase
import javax.inject.Inject

sealed interface SnoMembersManagementEffect {
    data class ShowMessage(val message: String) : SnoMembersManagementEffect

    data class OwnershipTransferred(val message: String) : SnoMembersManagementEffect
}

@HiltViewModel
class SnoMembersManagementViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadSnoMembershipsUseCase: LoadSnoMembershipsUseCase,
        private val updateSnoMembershipStatusUseCase: UpdateSnoMembershipStatusUseCase,
        private val updateSnoMemberRoleUseCase: UpdateSnoMemberRoleUseCase,
        private val removeSnoMemberUseCase: RemoveSnoMemberUseCase,
        private val transferSnoOwnershipUseCase: TransferSnoOwnershipUseCase,
    ) : ViewModel() {
        private val snoId: String = savedStateHandle["snoId"] ?: ""

        private val _uiState = MutableStateFlow(SnoMembersManagementUiState())
        val uiState: StateFlow<SnoMembersManagementUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<SnoMembersManagementEffect>()
        val effects: SharedFlow<SnoMembersManagementEffect> = _effects.asSharedFlow()

        init {
            load()
        }

        fun load() {
            if (snoId.isBlank()) {
                _uiState.update { it.copy(error = "Некорректная ссылка на СНО") }
                return
            }
            viewModelScope.launch {
                loadInternal(showLoading = true)
            }
        }

        fun approve(entry: SnoMembershipRosterEntry) {
            updateMembership(entry, SnoMembershipStatus.APPROVED, "Заявка одобрена")
        }

        fun reject(entry: SnoMembershipRosterEntry) {
            updateMembership(entry, SnoMembershipStatus.REJECTED, "Заявка отклонена")
        }

        fun promoteToAdmin(entry: SnoMembershipRosterEntry) {
            updateRole(entry, SnoRole.ADMIN, "Участник назначен администратором")
        }

        fun demoteToMember(entry: SnoMembershipRosterEntry) {
            updateRole(entry, SnoRole.MEMBER, "Администратор переведен в участники")
        }

        fun removeMember(entry: SnoMembershipRosterEntry) {
            val membershipId = entry.membershipId ?: return
            if (membershipId in _uiState.value.updatingMembershipIds) return

            viewModelScope.launch {
                _uiState.update { it.copy(updatingMembershipIds = it.updatingMembershipIds + membershipId) }
                removeSnoMemberUseCase(membershipId)
                    .onSuccess {
                        loadInternal(showLoading = false)
                        _effects.emit(SnoMembersManagementEffect.ShowMessage("Участник исключен из СНО"))
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(updatingMembershipIds = it.updatingMembershipIds - membershipId)
                        }
                        _effects.emit(
                            SnoMembersManagementEffect.ShowMessage(
                                error.message ?: "Не удалось исключить участника",
                            ),
                        )
                    }
            }
        }

        fun transferOwnership(entry: SnoMembershipRosterEntry) {
            val membershipId = entry.membershipId ?: return
            if (membershipId in _uiState.value.updatingMembershipIds) return

            viewModelScope.launch {
                _uiState.update { it.copy(updatingMembershipIds = it.updatingMembershipIds + membershipId) }
                transferSnoOwnershipUseCase(snoId, entry.userId)
                    .onSuccess {
                        _uiState.update {
                            it.copy(updatingMembershipIds = it.updatingMembershipIds - membershipId)
                        }
                        _effects.emit(
                            SnoMembersManagementEffect.OwnershipTransferred(
                                "Права владельца переданы. Вы остались администратором СНО.",
                            ),
                        )
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(updatingMembershipIds = it.updatingMembershipIds - membershipId)
                        }
                        _effects.emit(
                            SnoMembersManagementEffect.ShowMessage(
                                error.message ?: "Не удалось передать владение",
                            ),
                        )
                    }
            }
        }

        private fun updateMembership(
            entry: SnoMembershipRosterEntry,
            status: SnoMembershipStatus,
            successMessage: String,
        ) {
            val membershipId = entry.membershipId ?: return
            if (membershipId in _uiState.value.updatingMembershipIds) return

            viewModelScope.launch {
                _uiState.update {
                    it.copy(updatingMembershipIds = it.updatingMembershipIds + membershipId)
                }
                updateSnoMembershipStatusUseCase(membershipId, status)
                    .onSuccess {
                        loadInternal(showLoading = false)
                        _effects.emit(SnoMembersManagementEffect.ShowMessage(successMessage))
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(updatingMembershipIds = it.updatingMembershipIds - membershipId)
                        }
                        _effects.emit(
                            SnoMembersManagementEffect.ShowMessage(
                                error.message ?: "Не удалось обновить статус заявки",
                            ),
                        )
                    }
            }
        }

        private fun updateRole(
            entry: SnoMembershipRosterEntry,
            targetRole: SnoRole,
            successMessage: String,
        ) {
            val membershipId = entry.membershipId ?: return
            if (membershipId in _uiState.value.updatingMembershipIds) return

            viewModelScope.launch {
                _uiState.update {
                    it.copy(updatingMembershipIds = it.updatingMembershipIds + membershipId)
                }
                updateSnoMemberRoleUseCase(membershipId, targetRole)
                    .onSuccess {
                        loadInternal(showLoading = false)
                        _effects.emit(SnoMembersManagementEffect.ShowMessage(successMessage))
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(updatingMembershipIds = it.updatingMembershipIds - membershipId)
                        }
                        _effects.emit(
                            SnoMembersManagementEffect.ShowMessage(
                                error.message ?: "Не удалось обновить роль участника",
                            ),
                        )
                    }
            }
        }

        private suspend fun loadInternal(showLoading: Boolean) {
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, error = null) }
            }
            loadSnoMembershipsUseCase(snoId)
                .onSuccess { entries ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            entries = entries,
                            updatingMembershipIds = emptySet(),
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = error.message ?: "Ошибка загрузки состава",
                            updatingMembershipIds = emptySet(),
                        )
                    }
                }
        }
    }

data class SnoMembersManagementUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val entries: List<SnoMembershipRosterEntry> = emptyList(),
    val updatingMembershipIds: Set<String> = emptySet(),
) {
    val pendingApplications: List<SnoMembershipRosterEntry>
        get() = entries.filter { it.status == SnoMembershipStatus.PENDING }

    val approvedMembers: List<SnoMembershipRosterEntry>
        get() = entries.filter { it.status == SnoMembershipStatus.APPROVED }
}
