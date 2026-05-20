package ru.yasno.app.ui.screen.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.R
import ru.yasno.app.domain.social.LoadPostUseCase
import ru.yasno.app.domain.social.PostMedia
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing
import javax.inject.Inject

@Composable
fun PostMediaViewerScreen(
    onBackClick: () -> Unit,
    viewModel: PostMediaViewerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        when {
            uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            uiState.error != null ->
                Text(
                    text = uiState.error!!,
                    color = Color.White,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(YasnoSpacing.space24),
                )
            uiState.media.isEmpty() ->
                Text(
                    text = stringResource(R.string.post_media_error),
                    color = Color.White,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(YasnoSpacing.space24),
                )
            else ->
                MediaImage(
                    media = uiState.media[uiState.currentIndex],
                    modifier = Modifier.fillMaxSize(),
                )
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = YasnoSpacing.space8, vertical = YasnoSpacing.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = Color.White,
                )
            }
            Text(
                text =
                    if (uiState.media.isNotEmpty()) {
                        stringResource(R.string.post_media_counter, uiState.currentIndex + 1, uiState.media.size)
                    } else {
                        ""
                    },
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
        }

        if (uiState.media.size > 1) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                        .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = viewModel::previous, enabled = uiState.currentIndex > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = Color.White)
                }
                IconButton(onClick = viewModel::next, enabled = uiState.currentIndex < uiState.media.lastIndex) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White)
                }
            }
        }

        if (uiState.media.size > 1) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = YasnoSpacing.space16, vertical = YasnoSpacing.space24),
                horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space4),
            ) {
                uiState.media.forEachIndexed { index, _ ->
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(YasnoRadius.radius4))
                                .background(
                                    if (index <= uiState.currentIndex) {
                                        Color.White
                                    } else {
                                        Color.White.copy(alpha = 0.32f)
                                    },
                                ),
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaImage(
    media: PostMedia,
    modifier: Modifier,
) {
    SubcomposeAsyncImage(
        model = media.url,
        contentDescription = stringResource(R.string.post_media_preview),
        modifier = modifier,
        contentScale = ContentScale.Fit,
        loading = {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        },
        error = {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(R.string.post_media_error), color = Color.White)
            }
        },
        success = { SubcomposeAsyncImageContent() },
    )
}

@HiltViewModel
class PostMediaViewerViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadPostUseCase: LoadPostUseCase,
    ) : ViewModel() {
        private val postId: String = savedStateHandle["postId"] ?: ""
        private val initialIndex: Int = savedStateHandle["index"] ?: 0
        private val _uiState = MutableStateFlow(PostMediaViewerUiState(currentIndex = initialIndex.coerceAtLeast(0)))
        val uiState: StateFlow<PostMediaViewerUiState> = _uiState.asStateFlow()

        init {
            load()
        }

        fun next() {
            _uiState.update { it.copy(currentIndex = (it.currentIndex + 1).coerceAtMost(it.media.lastIndex)) }
        }

        fun previous() {
            _uiState.update { it.copy(currentIndex = (it.currentIndex - 1).coerceAtLeast(0)) }
        }

        private fun load() {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }
                loadPostUseCase(postId)
                    .onSuccess { post ->
                        val media = post.media.sortedBy { it.sortOrder }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                media = media,
                                currentIndex = it.currentIndex.coerceIn(0, media.lastIndex.coerceAtLeast(0)),
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(isLoading = false, error = error.message ?: "Ошибка загрузки") }
                    }
            }
        }
    }

data class PostMediaViewerUiState(
    val isLoading: Boolean = false,
    val media: List<PostMedia> = emptyList(),
    val currentIndex: Int = 0,
    val error: String? = null,
)
