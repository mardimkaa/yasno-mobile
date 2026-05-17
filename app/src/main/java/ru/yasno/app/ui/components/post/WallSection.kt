package ru.yasno.app.ui.components.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.ui.theme.YasnoSpacing

/**
 * UI state for any wall — pinned post, paginated regular posts, plus loading/error flags.
 *
 * The owning screen's ViewModel is responsible for ordering: pinned post is provided
 * separately so it always renders at the top regardless of cursor pagination.
 */
data class WallState(
    val pinned: SocialPost? = null,
    val posts: List<SocialPost> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
    val emptyMessage: String = "Пока нет публикаций",
)

/**
 * Reusable wall renderer. The composable doesn't own state — it asks for [WallState] and
 * delegates every action to the caller via [postActions] and [onLoadMore].
 *
 * Use either inline within a parent column ([WallSection]) or full-screen
 * with the convenience [WallScreen] wrapper.
 */
@Composable
fun WallSection(
    state: WallState,
    postActions: (SocialPost) -> PostActions,
    onLoadMore: () -> Unit = {},
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8)) {
        if (state.isLoading && state.posts.isEmpty() && state.pinned == null) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(contentPadding)
                        .padding(vertical = YasnoSpacing.space24),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Column
        }
        if (state.errorMessage != null && state.posts.isEmpty() && state.pinned == null) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(contentPadding)
                        .padding(vertical = YasnoSpacing.space24),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            return@Column
        }
        state.pinned?.let { pinnedPost ->
            SocialPostCard(
                post = pinnedPost,
                actions = postActions(pinnedPost),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = contentPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)),
            )
        }
        state.posts.forEach { post ->
            SocialPostCard(
                post = post,
                actions = postActions(post),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = contentPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)),
            )
        }
        if (state.posts.isEmpty() && state.pinned == null && !state.isLoading) {
            Text(
                text = state.emptyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(contentPadding)
                        .padding(vertical = YasnoSpacing.space16),
            )
        }
        if (state.isLoadingMore) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = YasnoSpacing.space12),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

/**
 * Standalone wall screen — LazyColumn-backed with edge-triggered pagination.
 * Use this when the wall is the only thing on screen (e.g. post-detail comment lists).
 */
@Composable
fun WallScreen(
    state: WallState,
    postActions: (SocialPost) -> PostActions,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    headerContent: @Composable (() -> Unit)? = null,
) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = listState.layoutInfo.totalItemsCount
            state.hasMore && !state.isLoadingMore && total > 0 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore) { if (shouldLoadMore) onLoadMore() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(vertical = YasnoSpacing.space8, horizontal = YasnoSpacing.space12),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
    ) {
        if (headerContent != null) {
            item { headerContent() }
        }
        state.pinned?.let { pinnedPost ->
            item("pinned-${pinnedPost.id}") {
                SocialPostCard(post = pinnedPost, actions = postActions(pinnedPost))
            }
        }
        items(state.posts, key = { it.id }) { post ->
            SocialPostCard(post = post, actions = postActions(post))
        }
        if (state.isLoadingMore) {
            item("loading-more") {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = YasnoSpacing.space12),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            }
        }
        if (state.posts.isEmpty() && state.pinned == null && !state.isLoading) {
            item("empty") {
                Spacer(Modifier.height(40.dp))
                Text(
                    text = state.emptyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(YasnoSpacing.space16),
                )
            }
        }
    }
}
