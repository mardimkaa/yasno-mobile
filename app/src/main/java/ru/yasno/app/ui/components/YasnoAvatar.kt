package ru.yasno.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.ui.theme.YasnoAvatarEnd
import ru.yasno.app.ui.theme.YasnoAvatarStart
import ru.yasno.app.ui.theme.YasnoRadius

@Composable
fun YasnoAvatar(
    seed: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    shape: Shape = CircleShape,
    contentDescription: String? = null,
    cacheKey: String? = null,
) {
    val context = LocalContext.current
    val resolver = remember { ServerAssetUrlResolver() }
    val displayUrl = remember(avatarUrl) { resolver.toDisplayUrl(avatarUrl).takeIf { it.isNotBlank() } }
    val imageRequest =
        remember(context, displayUrl, cacheKey) {
            displayUrl?.let { url ->
                val key = "avatar:${cacheKey.orEmpty()}:$url"
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCacheKey(key)
                    .diskCacheKey(key)
                    .crossfade(true)
                    .build()
            }
        }

    Box(
        modifier =
            modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(YasnoAvatarStart, YasnoAvatarEnd),
                    ),
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (imageRequest != null) {
            SubcomposeAsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { AvatarFallback(seed = seed) },
                error = { AvatarFallback(seed = seed) },
                success = { SubcomposeAsyncImageContent() },
            )
        } else {
            AvatarFallback(seed = seed)
        }
    }
}

@Composable
fun YasnoSnoAvatar(
    seed: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    contentDescription: String? = null,
    cacheKey: String? = null,
) {
    YasnoAvatar(
        seed = seed,
        avatarUrl = avatarUrl,
        modifier = modifier,
        size = size,
        shape = RoundedCornerShape(YasnoRadius.radius12),
        contentDescription = contentDescription,
        cacheKey = cacheKey,
    )
}

@Composable
private fun AvatarFallback(seed: String) {
    val initials =
        seed
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "Я" }

    Text(
        text = initials,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
    )
}
