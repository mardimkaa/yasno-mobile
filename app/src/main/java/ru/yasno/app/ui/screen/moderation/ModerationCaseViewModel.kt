package ru.yasno.app.ui.screen.moderation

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
import ru.yasno.app.domain.social.CloseModerationCaseNoActionUseCase
import ru.yasno.app.domain.social.HideModerationCaseUseCase
import ru.yasno.app.domain.social.LoadModerationCaseUseCase
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.RestoreModerationCaseUseCase
import ru.yasno.app.domain.social.VersionConflict
import javax.inject.Inject

sealed interface ModerationCaseEffect {
    data class ShowMessage(val message: String) : ModerationCaseEffect
}

@HiltViewModel
class ModerationCaseViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadModerationCaseUseCase: LoadModerationCaseUseCase,
        private val hideModerationCaseUseCase: HideModerationCaseUseCase,
        private val restoreModerationCaseUseCase: RestoreModerationCaseUseCase,
        private val closeModerationCaseNoActionUseCase: CloseModerationCaseNoActionUseCase,
    ) : ViewModel() {
        private val caseId: String = savedStateHandle["caseId"] ?: ""

        private val _uiState = MutableStateFlow(ModerationCaseUiState())
        val uiState: StateFlow<ModerationCaseUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<ModerationCaseEffect>()
        val effects: SharedFlow<ModerationCaseEffect> = _effects.asSharedFlow()

        init {
            load()
        }

        fun load() {
            if (caseId.isBlank()) {
                _uiState.update { it.copy(error = "Некорректная ссылка на кейс модерации") }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null, conflictMessage = null) }
                loadModerationCaseUseCase(caseId)
                    .onSuccess { moderationCase ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                moderationCase = moderationCase,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(isLoading = false, error = error.message ?: "Не удалось загрузить кейс модерации")
                        }
                    }
            }
        }

        fun hide() = performAction("Контент скрыт") { hideModerationCaseUseCase(it) }

        fun restore() = performAction("Контент восстановлен") { restoreModerationCaseUseCase(it) }

        fun closeNoAction() = performAction("Кейс закрыт без действия") { closeModerationCaseNoActionUseCase(it) }

        private fun performAction(
            successMessage: String,
            action: suspend (ModerationCase) -> Result<ModerationCase>,
        ) {
            val current = _uiState.value.moderationCase ?: return
            if (_uiState.value.isActionInProgress) return

            viewModelScope.launch {
                _uiState.update { it.copy(isActionInProgress = true, conflictMessage = null) }
                action(current)
                    .onSuccess { updated ->
                        _uiState.update {
                            it.copy(
                                isActionInProgress = false,
                                moderationCase = updated,
                            )
                        }
                        _effects.emit(ModerationCaseEffect.ShowMessage(successMessage))
                    }
                    .onFailure { error ->
                        if (error is VersionConflict) {
                            _uiState.update {
                                it.copy(
                                    isActionInProgress = false,
                                    conflictMessage = error.toModerationConflictMessage(),
                                )
                            }
                        } else {
                            _uiState.update { it.copy(isActionInProgress = false) }
                            _effects.emit(ModerationCaseEffect.ShowMessage(error.message ?: "Действие модерации не выполнено"))
                        }
                    }
            }
        }
    }

data class ModerationCaseUiState(
    val isLoading: Boolean = false,
    val isActionInProgress: Boolean = false,
    val moderationCase: ModerationCase? = null,
    val error: String? = null,
    val conflictMessage: String? = null,
)

private fun VersionConflict.toModerationConflictMessage(): String =
    buildString {
        append(message.ifBlank { "Кейс модерации изменился другим пользователем" })
        if (actualVersion > 0) {
            append(". Актуальная версия: ")
            append(actualVersion)
            expectedVersion?.let {
                append(", ваша версия: ")
                append(it)
            }
        }
        append(". Обновите экран и повторите действие.")
    }
