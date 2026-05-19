package ru.yasno.app.ui.screen.sno.cabinet

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.events.MediaDraftStore
import ru.yasno.app.data.upload.SmartImageUploader
import ru.yasno.app.data.upload.UploadScope
import ru.yasno.app.domain.common.SocialLink
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoCabinetSummary
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.sno.SnoUpdateInput
import ru.yasno.app.domain.social.AuditEntry
import ru.yasno.app.domain.social.LoadSnoWallUseCase
import ru.yasno.app.domain.social.WallItem
import timber.log.Timber
import javax.inject.Inject

enum class SnoCabinetTab(val route: String, val title: String) {
    Overview("overview", "Обзор"),
    Wall("wall", "Стена"),
    Events("events", "Мероприятия"),
    Members("members", "Участники"),
    Settings("settings", "Настройки"),
}

data class SnoCabinetUiState(
    val snoId: String = "",
    val selectedTab: SnoCabinetTab = SnoCabinetTab.Overview,
    val isLoading: Boolean = true,
    val isSavingSettings: Boolean = false,
    val isUploadingSettingsAvatar: Boolean = false,
    val errorMessage: String? = null,
    val actionMessage: String? = null,
    val sno: Sno? = null,
    val summary: SnoCabinetSummary? = null,
    val wallItems: List<WallItem> = emptyList(),
    val upcomingEvents: List<Event> = emptyList(),
    val members: List<SnoMembershipRosterEntry> = emptyList(),
    val audit: List<AuditEntry> = emptyList(),
    val settingsDescription: String = "",
    val settingsAvatarUrl: String = "",
    val settingsAvatarLocalUri: String = "",
    val settingsSocialLinks: List<SocialLink> = emptyList(),
    val currentUserId: String? = null,
    /**
     * Whether the viewer is the SNO owner. Drives visibility of the "Передать владение"
     * action — backend also enforces this server-side, this flag just hides the button
     * for non-owners so they don't get a 403 round-trip.
     */
    val viewerIsOwner: Boolean = false,
)

@HiltViewModel
class SnoCabinetViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val snoRepository: SnoRepository,
        private val loadSnoWallUseCase: LoadSnoWallUseCase,
        private val authRepository: AuthRepository,
        private val imageUploader: SmartImageUploader,
        private val localMediaDraftStore: MediaDraftStore,
    ) : ViewModel() {
        private val snoId: String = savedStateHandle["snoId"] ?: ""
        private val initialTab: SnoCabinetTab = tabFromRoute(savedStateHandle["tab"])

        private val _uiState =
            MutableStateFlow(
                SnoCabinetUiState(snoId = snoId, selectedTab = initialTab),
            )
        val uiState: StateFlow<SnoCabinetUiState> = _uiState.asStateFlow()

        init {
            observeAuthUser()
            refresh()
        }

        private fun observeAuthUser() {
            viewModelScope.launch {
                authRepository.authState.collect { authState ->
                    _uiState.update { state ->
                        val uid = authState.user?.id
                        state.copy(
                            currentUserId = uid,
                            viewerIsOwner =
                                uid != null &&
                                    state.members.any { it.userId == uid && it.isOwner },
                        )
                    }
                }
            }
        }

        fun selectTab(tab: SnoCabinetTab) {
            _uiState.update { it.copy(selectedTab = tab) }
        }

        fun refresh() {
            if (snoId.isBlank()) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Некорректная ссылка на СНО") }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, errorMessage = null, actionMessage = null) }
                val snoDeferred = async { snoRepository.getSno(snoId) }
                val summaryDeferred = async { snoRepository.getSnoCabinetSummary(snoId) }
                val wallDeferred = async { loadSnoWallUseCase(snoId) }
                val eventsDeferred = async { snoRepository.getSnoUpcomingEvents(snoId) }
                val membersDeferred = async { snoRepository.getSnoMemberships(snoId) }
                val auditDeferred = async { snoRepository.getSnoAudit(snoId, limit = 30) }

                val sno = snoDeferred.await().getOrNull()
                val summary = summaryDeferred.await().getOrNull()
                val wall = wallDeferred.await().getOrNull()?.items.orEmpty()
                val events = eventsDeferred.await().getOrNull().orEmpty()
                val members = membersDeferred.await().getOrNull().orEmpty()
                val audit = auditDeferred.await().getOrNull()?.items.orEmpty()
                val firstError =
                    listOf(
                        snoDeferred.await().exceptionOrNull(),
                        summaryDeferred.await().exceptionOrNull(),
                    ).firstOrNull()

                _uiState.update { state ->
                    val uid = state.currentUserId
                    state.copy(
                        isLoading = false,
                        errorMessage = firstError?.localizedMessage,
                        sno = sno,
                        summary = summary,
                        wallItems = wall,
                        upcomingEvents = events,
                        members = members,
                        audit = audit,
                        settingsDescription = sno?.description.orEmpty(),
                        settingsAvatarUrl = sno?.avatarUrl.orEmpty(),
                        settingsAvatarLocalUri = "",
                        settingsSocialLinks = sno?.socialLinks.orEmpty(),
                        viewerIsOwner = uid != null && members.any { it.userId == uid && it.isOwner },
                    )
                }
            }
        }

        fun onSettingsDescriptionChange(value: String) {
            _uiState.update { it.copy(settingsDescription = value, actionMessage = null) }
        }

        fun onSettingsAvatarSelected(localUri: String) {
            if (localUri.isBlank()) return
            viewModelScope.launch {
                localMediaDraftStore.deleteIfManaged(_uiState.value.settingsAvatarLocalUri)
                localMediaDraftStore.stageForLocalUse(
                    localUri = localUri,
                    tempDirName = "sno_settings_drafts",
                ).fold(
                    onSuccess = { stagedUri ->
                        _uiState.update {
                            it.copy(
                                settingsAvatarLocalUri = stagedUri,
                                actionMessage = null,
                                errorMessage = null,
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(errorMessage = error.localizedMessage ?: "Не удалось подготовить аватар СНО")
                        }
                    },
                )
            }
        }

        fun saveSettings() {
            val state = _uiState.value
            if (state.isSavingSettings) return
            viewModelScope.launch {
                _uiState.update { it.copy(isSavingSettings = true, actionMessage = null, errorMessage = null) }
                val avatarUrl =
                    if (state.settingsAvatarLocalUri.isNotBlank()) {
                        _uiState.update { it.copy(isUploadingSettingsAvatar = true) }
                        runCatching {
                            imageUploader.upload(state.settingsAvatarLocalUri, UploadScope.SnoAvatar).url
                        }.getOrElse { error ->
                            val readableError = error.toReadableRepositoryError()
                            _uiState.update {
                                it.copy(
                                    isSavingSettings = false,
                                    isUploadingSettingsAvatar = false,
                                    errorMessage = readableError.message ?: "Не удалось загрузить аватар СНО",
                                )
                            }
                            return@launch
                        }
                    } else {
                        state.settingsAvatarUrl.takeIf { it.isNotBlank() }
                    }
                snoRepository.updateSno(
                    snoId = snoId,
                    input =
                        SnoUpdateInput(
                            description = state.settingsDescription,
                            avatarUrl = avatarUrl,
                            socialLinks = state.settingsSocialLinks,
                        ),
                ).fold(
                    onSuccess = { updated ->
                        localMediaDraftStore.deleteIfManaged(state.settingsAvatarLocalUri)
                        _uiState.update {
                            it.copy(
                                isSavingSettings = false,
                                isUploadingSettingsAvatar = false,
                                sno = updated,
                                actionMessage = "Настройки сохранены",
                                settingsAvatarLocalUri = "",
                                settingsAvatarUrl = updated.avatarUrl,
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isSavingSettings = false,
                                isUploadingSettingsAvatar = false,
                                errorMessage = error.localizedMessage ?: "Не удалось сохранить настройки",
                            )
                        }
                    },
                )
            }
        }

        override fun onCleared() {
            localMediaDraftStore.deleteIfManaged(_uiState.value.settingsAvatarLocalUri)
            super.onCleared()
        }

        fun approve(entry: SnoMembershipRosterEntry) = updateStatus(entry, SnoMembershipStatus.APPROVED)

        fun reject(entry: SnoMembershipRosterEntry) = updateStatus(entry, SnoMembershipStatus.REJECTED)

        fun promote(entry: SnoMembershipRosterEntry) = updateRole(entry, SnoRole.ADMIN)

        fun demote(entry: SnoMembershipRosterEntry) = updateRole(entry, SnoRole.MEMBER)

        fun remove(entry: SnoMembershipRosterEntry) {
            viewModelScope.launch {
                snoRepository.removeSnoMemberByUser(snoId, entry.userId)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(
                                members = state.members.filterNot { it.userId == entry.userId },
                                actionMessage = "Участник удален",
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(errorMessage = error.localizedMessage ?: "Не удалось удалить участника") }
                    }
            }
        }

        /**
         * Hand over ownership of the SNO to [entry]. After this call the previous owner
         * (the viewer) becomes a regular admin and [entry] becomes the new owner.
         * Server enforces that only the current owner can perform this action; the UI
         * additionally hides the button when [SnoCabinetUiState.viewerIsOwner] is false
         * to prevent obvious 403s.
         */
        fun transferOwnership(entry: SnoMembershipRosterEntry) {
            viewModelScope.launch {
                snoRepository.transferSnoOwnership(snoId, entry.userId)
                    .onSuccess {
                        Timber.d("Cabinet: transferred ownership snoId=%s to userId=%s", snoId, entry.userId)
                        _uiState.update { it.copy(actionMessage = "Владение передано") }
                        // Reload roster + state so role chips, owner flag and viewerIsOwner flip atomically.
                        refresh()
                    }
                    .onFailure { error ->
                        Timber.w(error, "Cabinet: transfer ownership failed snoId=%s", snoId)
                        _uiState.update {
                            it.copy(errorMessage = error.localizedMessage ?: "Не удалось передать владение")
                        }
                    }
            }
        }

        private fun updateStatus(
            entry: SnoMembershipRosterEntry,
            status: SnoMembershipStatus,
        ) {
            viewModelScope.launch {
                snoRepository.updateSnoMembershipStatusByUser(snoId, entry.userId, status)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(
                                members =
                                    state.members.map { member ->
                                        if (member.userId == entry.userId) member.copy(status = status) else member
                                    },
                                actionMessage = "Статус обновлен",
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(errorMessage = error.localizedMessage ?: "Не удалось обновить статус") }
                    }
            }
        }

        private fun updateRole(
            entry: SnoMembershipRosterEntry,
            role: SnoRole,
        ) {
            viewModelScope.launch {
                snoRepository.updateSnoMemberRoleByUser(snoId, entry.userId, role)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(
                                members =
                                    state.members.map { member ->
                                        if (member.userId == entry.userId) member.copy(role = role) else member
                                    },
                                actionMessage = "Роль обновлена",
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(errorMessage = error.localizedMessage ?: "Не удалось обновить роль") }
                    }
            }
        }
    }

private fun tabFromRoute(raw: String?): SnoCabinetTab = SnoCabinetTab.entries.firstOrNull { it.route == raw } ?: SnoCabinetTab.Overview
