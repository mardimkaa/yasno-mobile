package ru.yasno.app.ui.screen.sno

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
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
import ru.yasno.app.domain.sno.PublicSnoMember
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.sno.SnoSubscriber
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.YasnoAvatar
import javax.inject.Inject

enum class SnoPeopleTab(val route: String, val title: String) {
    Members("members", "Участники"),
    Subscribers("subscribers", "Подписчики"),
}

data class SnoPeopleUiState(
    val selectedTab: SnoPeopleTab = SnoPeopleTab.Members,
    val isLoading: Boolean = true,
    val error: String? = null,
    val members: List<PublicSnoMember> = emptyList(),
    val subscribers: List<SnoSubscriber> = emptyList(),
)

@HiltViewModel
class SnoPeopleViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val snoRepository: SnoRepository,
    ) : ViewModel() {
        private val snoId: String = savedStateHandle["snoId"] ?: ""

        private val _uiState =
            MutableStateFlow(
                SnoPeopleUiState(selectedTab = tabFromRoute(savedStateHandle["tab"])),
            )
        val uiState: StateFlow<SnoPeopleUiState> = _uiState.asStateFlow()

        init {
            load()
        }

        fun selectTab(tab: SnoPeopleTab) {
            _uiState.update { it.copy(selectedTab = tab) }
        }

        fun load() {
            if (snoId.isBlank()) {
                _uiState.update { it.copy(isLoading = false, error = "Некорректная ссылка на СНО") }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }
                val membersDeferred = async { snoRepository.getPublicSnoMembers(snoId) }
                val subscribersDeferred = async { snoRepository.getSnoSubscribers(snoId) }
                val members = membersDeferred.await()
                val subscribers = subscribersDeferred.await()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = members.exceptionOrNull()?.message ?: subscribers.exceptionOrNull()?.message,
                        members = members.getOrDefault(emptyList()),
                        subscribers = subscribers.getOrDefault(emptyList()),
                    )
                }
            }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnoPeopleScreen(
    onBackClick: () -> Unit,
    onUserClick: (String) -> Unit,
    viewModel: SnoPeopleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Люди СНО") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
        ) {
            TabRow(selectedTabIndex = state.selectedTab.ordinal) {
                SnoPeopleTab.entries.forEach { tab ->
                    Tab(
                        selected = state.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(tab.title) },
                    )
                }
            }
            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                state.error != null && state.members.isEmpty() && state.subscribers.isEmpty() -> {
                    EmptyState(message = state.error.orEmpty(), onRetry = viewModel::load)
                }
                state.selectedTab == SnoPeopleTab.Members -> {
                    if (state.members.isEmpty()) {
                        EmptyState(message = "Участников пока нет")
                    } else {
                        LazyColumn(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.members, key = { it.userId }) { member ->
                                PublicMemberRow(member = member, onClick = { onUserClick(member.userId) })
                            }
                        }
                    }
                }
                state.selectedTab == SnoPeopleTab.Subscribers -> {
                    if (state.subscribers.isEmpty()) {
                        EmptyState(message = "Подписчиков пока нет")
                    } else {
                        LazyColumn(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.subscribers, key = { it.userId }) { subscriber ->
                                SubscriberRow(subscriber = subscriber, onClick = { onUserClick(subscriber.userId) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicMemberRow(
    member: PublicSnoMember,
    onClick: () -> Unit,
) {
    PeopleCard(onClick = onClick) {
        YasnoAvatar(seed = member.displayName, avatarUrl = member.avatarUrl, size = 42.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(member.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val roleLabel = member.publicRoleLabel()
            if (roleLabel.isNotBlank()) {
                Text(roleLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun SubscriberRow(
    subscriber: SnoSubscriber,
    onClick: () -> Unit,
) {
    PeopleCard(onClick = onClick) {
        YasnoAvatar(seed = subscriber.displayName, avatarUrl = subscriber.avatarUrl, size = 42.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            subscriber.displayName,
            modifier = Modifier.weight(1f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PeopleCard(
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}

private fun PublicSnoMember.publicRoleLabel(): String =
    when {
        isOwner || role == SnoRole.LEADER -> "Владелец"
        role == SnoRole.ADMIN -> "Администратор"
        else -> ""
    }

private fun tabFromRoute(raw: String?): SnoPeopleTab = SnoPeopleTab.entries.firstOrNull { it.route == raw } ?: SnoPeopleTab.Members
