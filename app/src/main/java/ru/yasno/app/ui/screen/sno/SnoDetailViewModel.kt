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
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.data.shared.AvatarUpdate
import ru.yasno.app.data.shared.AvatarUpdateBus
import ru.yasno.app.domain.chat.CHAT_TYPE_SNO
import ru.yasno.app.domain.chat.LoadChatsUseCase
import ru.yasno.app.domain.chat.StartSnoChatUseCase
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventRegistrationAction
import ru.yasno.app.domain.events.EventRegistrationResult
import ru.yasno.app.domain.events.EventStatus
import ru.yasno.app.domain.events.RegisterForEventUseCase
import ru.yasno.app.domain.sno.JoinSnoUseCase
import ru.yasno.app.domain.sno.LeaveSnoUseCase
import ru.yasno.app.domain.sno.LoadSnoDetailUseCase
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipResult
import ru.yasno.app.domain.sno.SnoRelationSnapshot
import ru.yasno.app.domain.sno.SnoRelationState
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.sno.SnoSubscriptionResult
import ru.yasno.app.domain.sno.SubscribeToSnoUseCase
import ru.yasno.app.domain.sno.UnsubscribeFromSnoUseCase
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.LoadSnoWallUseCase
import ru.yasno.app.domain.social.PostReactionSummary
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.domain.social.withSnoAvatarSnapshot
import ru.yasno.app.domain.social.withUserAvatarSnapshot
import javax.inject.Inject

sealed interface SnoDetailUiEffect {
    data class ShowMessage(val message: String) : SnoDetailUiEffect
    data class OpenChat(val chatId: String) : SnoDetailUiEffect
}

@HiltViewModel
class SnoDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val loadSnoDetailUseCase: LoadSnoDetailUseCase,
        private val joinSnoUseCase: JoinSnoUseCase,
        private val leaveSnoUseCase: LeaveSnoUseCase,
        private val subscribeToSnoUseCase: SubscribeToSnoUseCase,
        private val unsubscribeFromSnoUseCase: UnsubscribeFromSnoUseCase,
        private val loadSnoWallUseCase: LoadSnoWallUseCase,
        private val togglePostReactionUseCase: TogglePostReactionUseCase,
        private val deletePostUseCase: DeletePostUseCase,
        private val registerForEventUseCase: RegisterForEventUseCase,
        private val loadChatsUseCase: LoadChatsUseCase,
        private val startSnoChatUseCase: StartSnoChatUseCase,
        private val avatarUpdateBus: AvatarUpdateBus = AvatarUpdateBus(),
    ) : ViewModel() {
        private val snoId: String = savedStateHandle["snoId"] ?: ""

        private val _uiState = MutableStateFlow(SnoDetailUiState())
        val uiState: StateFlow<SnoDetailUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<SnoDetailUiEffect>()
        val effects: SharedFlow<SnoDetailUiEffect> = _effects.asSharedFlow()

        init {
            observeAuthUser()
            observeAvatarUpdates()
            load()
        }

        private fun observeAuthUser() {
            viewModelScope.launch {
                authRepository.authState.collect { authState ->
                    _uiState.update { it.copy(currentUserId = authState.user?.id) }
                }
            }
        }

        private fun observeAvatarUpdates() {
            viewModelScope.launch {
                avatarUpdateBus.events.collect { update ->
                    _uiState.update { state ->
                        when (update) {
                            is AvatarUpdate.User ->
                                state.copy(
                                    wallItems =
                                        state.wallItems.map {
                                            it.withUserAvatarSnapshot(update.userId, update.avatarUrl)
                                        },
                                )
                            is AvatarUpdate.Sno ->
                                state.copy(
                                    sno =
                                        state.sno?.let {
                                            if (it.id == update.snoId) it.copy(avatarUrl = update.avatarUrl.orEmpty()) else it
                                        },
                                    wallItems =
                                        state.wallItems.map {
                                            it.withSnoAvatarSnapshot(update.snoId, update.avatarUrl)
                                        },
                                )
                        }
                    }
                }
            }
        }

        fun load() {
            if (snoId.isBlank()) {
                _uiState.update { it.copy(error = "Некорректная ссылка на СНО") }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }

                loadSnoDetailUseCase(snoId)
                    .onSuccess { detail ->
                        val approvedRole = detail.relationState.toApprovedUserRole()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                sno = detail.sno,
                                relationSnapshot = detail.relationSnapshot,
                                relationState = detail.relationState,
                                userRole = approvedRole,
                                upcomingEvents = detail.upcomingEvents,
                            )
                        }
                        loadWall()
                        loadChatForSnoIfAvailable(detail.sno.id, approvedRole)
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(isLoading = false, error = error.message ?: "Ошибка загрузки")
                        }
                    }
            }
        }

        fun onPrimaryAction() {
            when (_uiState.value.relationState) {
                SnoRelationState.NONE,
                SnoRelationState.SUBSCRIBER,
                -> performJoin()

                SnoRelationState.PENDING,
                SnoRelationState.PENDING_AND_SUBSCRIBER,
                -> performLeaveOrWithdraw()

                SnoRelationState.MEMBER,
                SnoRelationState.ADMIN,
                -> _uiState.update { it.copy(showLeaveDialog = true) }

                SnoRelationState.OWNER,
                SnoRelationState.BLOCKED_BY_OTHER_APPLICATION,
                SnoRelationState.BLOCKED_BY_OTHER_MEMBERSHIP,
                -> Unit
            }
        }

        fun onSubscriptionToggle() {
            val state = _uiState.value
            val snoId = state.sno?.id ?: return
            if (state.isSubscriptionLoading) return

            viewModelScope.launch {
                _uiState.update { it.copy(isSubscriptionLoading = true, actionMessage = null) }
                when (
                    val result =
                        if (state.relationSnapshot.isSubscribed) {
                            unsubscribeFromSnoUseCase(snoId)
                        } else {
                            subscribeToSnoUseCase(snoId)
                        }
                ) {
                    is SnoSubscriptionResult.Success -> {
                        _uiState.update {
                            it.copy(
                                relationSnapshot = result.relationSnapshot,
                                relationState = result.relationState,
                                isSubscriptionLoading = false,
                                actionMessage =
                                    if (result.relationSnapshot.isSubscribed) {
                                        "Подписка оформлена"
                                    } else {
                                        "Подписка отменена"
                                    },
                            )
                        }
                        refreshSnoDetailAfterAction(snoId)
                    }
                    is SnoSubscriptionResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isSubscriptionLoading = false,
                                actionMessage = result.message,
                            )
                        }
                    }
                }
            }
        }

        fun onLeaveDialogDismiss() {
            _uiState.update { it.copy(showLeaveDialog = false) }
        }

        fun onLeaveConfirmed() {
            _uiState.update { it.copy(showLeaveDialog = false) }
            performLeaveOrWithdraw()
        }

        fun onActionMessageShown() {
            _uiState.update { it.copy(actionMessage = null) }
        }

        fun loadWall() {
            val snoId = _uiState.value.sno?.id ?: return
            viewModelScope.launch {
                _uiState.update { it.copy(isWallLoading = true, wallError = null) }
                loadSnoWallUseCase(snoId)
                    .onSuccess { page ->
                        _uiState.update {
                            it.copy(
                                wallItems = page.items,
                                isWallLoading = false,
                                wallError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isWallLoading = false,
                                wallError = error.message ?: "Не удалось загрузить стену",
                            )
                        }
                    }
            }
        }

        fun onToggleReaction(postId: String) {
            val originalPost = _uiState.value.wallItems.firstNotNullOfOrNull { it.post?.takeIf { post -> post.id == postId } } ?: return
            replaceWallPost(originalPost.withToggledLike())
            viewModelScope.launch {
                togglePostReactionUseCase(originalPost)
                    .onSuccess(::replaceWallPost)
                    .onFailure { error ->
                        replaceWallPost(originalPost)
                        _effects.emit(SnoDetailUiEffect.ShowMessage(error.message ?: "Не удалось обновить реакцию"))
                    }
            }
        }

        fun onDeletePost(post: SocialPost) {
            viewModelScope.launch {
                deletePostUseCase(post)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(
                                wallItems = state.wallItems.filterNot { it.post?.id == post.id },
                                actionMessage = "Публикация удалена",
                            )
                        }
                    }
                    .onFailure { error ->
                        _effects.emit(SnoDetailUiEffect.ShowMessage(error.message ?: "Не удалось удалить публикацию"))
                    }
            }
        }

        fun onToggleEventRegistration(event: Event) {
            if (event.isPast) return
            if (event.status == EventStatus.CANCELLED || event.status == EventStatus.COMPLETED) return
            if (event.applicationStatus == ApplicationStatus.REJECTED) return
            if (
                event.applicationStatus != ApplicationStatus.PENDING &&
                !event.isRegistered &&
                event.maxParticipants > 0 &&
                event.participantsCount + event.pendingApplicationsCount >= event.maxParticipants
            ) {
                emitMessage("Все места заняты")
                return
            }
            replaceWallEvent(event.withPendingApplication())
            viewModelScope.launch {
                when (val result = registerForEventUseCase(event, event.applicationStatus)) {
                    is EventRegistrationResult.Success -> {
                        replaceWallEvent(result.event)
                        emitMessage(
                            when (result.action) {
                                EventRegistrationAction.APPLICATION_SUBMITTED -> "Заявка отправлена на рассмотрение"
                                EventRegistrationAction.APPLICATION_WITHDRAWN -> "Заявка отозвана"
                                EventRegistrationAction.UNREGISTERED -> "Регистрация отменена"
                            },
                        )
                    }
                    EventRegistrationResult.EventFull -> {
                        replaceWallEvent(event)
                        emitMessage("Все места заняты")
                    }
                    is EventRegistrationResult.Failure -> {
                        replaceWallEvent(event)
                        emitMessage(result.message)
                    }
                }
            }
        }

        private fun performJoin() {
            val sno = _uiState.value.sno ?: return
            viewModelScope.launch {
                _uiState.update { it.copy(isMembershipLoading = true, actionMessage = null) }
                when (val result = joinSnoUseCase(sno)) {
                    is SnoMembershipResult.Success -> {
                        val approvedRole = result.relationState.toApprovedUserRole()
                        _uiState.update {
                            it.copy(
                                relationSnapshot = result.relationSnapshot,
                                relationState = result.relationState,
                                userRole = approvedRole,
                                isMembershipLoading = false,
                                sno = result.sno,
                                actionMessage =
                                    when (result.relationState) {
                                        SnoRelationState.PENDING,
                                        SnoRelationState.PENDING_AND_SUBSCRIBER,
                                        -> "Заявка отправлена на рассмотрение"

                                        SnoRelationState.MEMBER,
                                        SnoRelationState.ADMIN,
                                        SnoRelationState.OWNER,
                                        -> "Вы вступили в сообщество"

                                        else -> "Статус участия обновлён"
                                    },
                            )
                        }
                        loadChatForSnoIfAvailable(result.sno.id, approvedRole)
                    }
                    is SnoMembershipResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isMembershipLoading = false,
                                actionMessage = result.message,
                            )
                        }
                    }
                }
            }
        }

        private fun performLeaveOrWithdraw() {
            val sno = _uiState.value.sno ?: return
            val previousState = _uiState.value.relationState
            viewModelScope.launch {
                _uiState.update { it.copy(isMembershipLoading = true, actionMessage = null) }
                when (val result = leaveSnoUseCase(sno)) {
                    is SnoMembershipResult.Success -> {
                        val approvedRole = result.relationState.toApprovedUserRole()
                        _uiState.update {
                            it.copy(
                                relationSnapshot = result.relationSnapshot,
                                relationState = result.relationState,
                                userRole = approvedRole,
                                isMembershipLoading = false,
                                sno = result.sno,
                                actionMessage =
                                    when (previousState) {
                                        SnoRelationState.PENDING,
                                        SnoRelationState.PENDING_AND_SUBSCRIBER,
                                        -> "Заявка отозвана"

                                        else -> "Вы вышли из сообщества"
                                    },
                            )
                        }
                        loadChatForSnoIfAvailable(result.sno.id, approvedRole)
                    }
                    is SnoMembershipResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isMembershipLoading = false,
                                actionMessage = result.message,
                            )
                        }
                    }
                }
            }
        }

        private suspend fun refreshSnoDetailAfterAction(snoId: String) {
            loadSnoDetailUseCase(snoId)
                .onSuccess { detail ->
                    val approvedRole = detail.relationState.toApprovedUserRole()
                    _uiState.update {
                        it.copy(
                            sno = detail.sno,
                            relationSnapshot = detail.relationSnapshot,
                            relationState = detail.relationState,
                            userRole = approvedRole,
                            upcomingEvents = detail.upcomingEvents,
                        )
                    }
                    loadChatForSnoIfAvailable(detail.sno.id, approvedRole)
                }
        }

        private fun replaceWallPost(post: SocialPost) {
            _uiState.update { state ->
                state.copy(
                    wallItems =
                        state.wallItems.map { item ->
                            if (item.post?.id == post.id) item.copy(post = post) else item
                        },
                )
            }
        }

        private fun replaceWallEvent(event: Event) {
            _uiState.update { state ->
                state.copy(
                    wallItems =
                        state.wallItems.map { item ->
                            if (item.event?.id == event.id) item.copy(event = event) else item
                        },
                )
            }
        }

        private fun emitMessage(message: String) {
            viewModelScope.launch {
                _effects.emit(SnoDetailUiEffect.ShowMessage(message))
            }
        }

        private fun loadChatForSnoIfAvailable(
            snoId: String,
            approvedRole: SnoRole?,
        ) {
            if (approvedRole == null) {
                _uiState.update { it.copy(chatId = null, isChatLoading = false) }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isChatLoading = true) }
                loadChatsUseCase()
                    .onSuccess { chats ->
                        val chatId =
                            chats.firstOrNull { chat ->
                                chat.chatType == CHAT_TYPE_SNO && chat.snoId == snoId && chat.canRead
                            }?.id
                        _uiState.update { it.copy(chatId = chatId, isChatLoading = false) }
                    }
                    .onFailure {
                        _uiState.update { it.copy(chatId = null, isChatLoading = false) }
                    }
            }
        }

        fun openSnoContact() {
            if (snoId.isBlank()) return
            viewModelScope.launch {
                _uiState.update { it.copy(isContactChatLoading = true) }
                startSnoChatUseCase(snoId)
                    .onSuccess { chat ->
                        _uiState.update { it.copy(isContactChatLoading = false) }
                        _effects.emit(SnoDetailUiEffect.OpenChat(chat.id))
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(isContactChatLoading = false) }
                        _effects.emit(SnoDetailUiEffect.ShowMessage(error.message ?: "Не удалось открыть диалог"))
                    }
            }
        }
    }

data class SnoDetailUiState(
    val isLoading: Boolean = false,
    val sno: Sno? = null,
    val error: String? = null,
    val relationSnapshot: SnoRelationSnapshot = SnoRelationSnapshot(snoId = ""),
    val relationState: SnoRelationState = SnoRelationState.NONE,
    val isMembershipLoading: Boolean = false,
    val isSubscriptionLoading: Boolean = false,
    val currentUserId: String? = null,
    val userRole: SnoRole? = null,
    val upcomingEvents: List<Event> = emptyList(),
    val wallItems: List<WallItem> = emptyList(),
    val isWallLoading: Boolean = false,
    val wallError: String? = null,
    val chatId: String? = null,
    val isChatLoading: Boolean = false,
    val isContactChatLoading: Boolean = false,
    val actionMessage: String? = null,
    val showLeaveDialog: Boolean = false,
)

private fun SnoRelationState.toApprovedUserRole(): SnoRole? =
    when (this) {
        SnoRelationState.MEMBER -> SnoRole.MEMBER
        SnoRelationState.ADMIN -> SnoRole.ADMIN
        SnoRelationState.OWNER -> SnoRole.LEADER
        else -> null
    }

private fun SocialPost.withToggledLike(): SocialPost {
    val isLiked = viewerReaction == "LIKE"
    return copy(
        viewerReaction = if (isLiked) null else "LIKE",
        reactionSummary =
            PostReactionSummary(
                likesCount =
                    if (isLiked) {
                        (reactionSummary.likesCount - 1).coerceAtLeast(0)
                    } else {
                        reactionSummary.likesCount + 1
                    },
            ),
    )
}

private fun Event.withPendingApplication(): Event =
    when {
        isRegistered || applicationStatus == ApplicationStatus.APPROVED ->
            copy(
                isRegistered = false,
                applicationId = null,
                applicationStatus = null,
                participantsCount = (participantsCount - 1).coerceAtLeast(0),
            )
        applicationStatus == ApplicationStatus.PENDING ->
            copy(
                isRegistered = false,
                applicationId = null,
                applicationStatus = null,
                pendingApplicationsCount = (pendingApplicationsCount - 1).coerceAtLeast(0),
            )
        else ->
            copy(
                applicationStatus = ApplicationStatus.PENDING,
                isRegistered = false,
                pendingApplicationsCount = pendingApplicationsCount + 1,
            )
    }
