package ru.yasno.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import ru.yasno.app.R
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventCategory
import ru.yasno.app.domain.events.toEventCategory
import ru.yasno.app.ui.theme.YasnoCategoryDefaultEnd
import ru.yasno.app.ui.theme.YasnoCategoryDefaultStart
import ru.yasno.app.ui.theme.YasnoConferenceEnd
import ru.yasno.app.ui.theme.YasnoConferenceStart
import ru.yasno.app.ui.theme.YasnoDanger
import ru.yasno.app.ui.theme.YasnoGreen
import ru.yasno.app.ui.theme.YasnoMasterclassEnd
import ru.yasno.app.ui.theme.YasnoMasterclassStart
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoRoundTableEnd
import ru.yasno.app.ui.theme.YasnoRoundTableStart
import ru.yasno.app.ui.theme.YasnoSpacing
import ru.yasno.app.ui.theme.YasnoWarning
import ru.yasno.app.ui.theme.YasnoWebinarEnd
import ru.yasno.app.ui.theme.YasnoWebinarStart

/**
 * Карточка мероприятия с фото-/градиент-хедером и текстовым телом.
 *
 * Используется в каталоге мероприятий и в ленте на главном экране (через [footer]
 * передаются CTA-кнопки).
 *
 * Структура:
 *  - **Header** фиксированной высоты ([HEADER_HEIGHT]):
 *      фото [Event.bannerUrl] (Coil) либо категорийный градиент-fallback;
 *      поверх — pill категории и [EventCapacityBadge]; снизу — [EventStatusBadge]
 *      (Идёт сейчас / Завершено / Отменено).
 *  - **Body** на `MaterialTheme.colorScheme.surface`:
 *      title, СНО, светлая капсула с адресом и датой/временем, ряд тегов.
 *
 * Карточка отрисована **не через `Material3.Card`**, а через явные
 * `clip(shape) + background(surface) + border(outlineVariant)` — это даёт чёткую
 * границу в обеих темах и гарантированный фон body вне зависимости от того,
 * есть ли у события банер.
 *
 * Устойчивость к отсутствующим данным: пустые поля просто не рендерятся.
 *
 * TODO(model): в [Event] сейчас отсутствуют отдельные поля для ВУЗа
 * (`universityName`) и для структурированного адреса (`venue` + `address`) —
 * используются только [Event.snoName] и единое поле [Event.location].
 *
 * @param footer опциональный слот под карточкой (CTA-кнопки и т.п.). Рендерится
 *   ВНЕ кликабельной области, поэтому собственные кнопки в footer работают
 *   независимо от `onClick`.
 */
@Composable
fun EventHeroCard(
    event: Event,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = YasnoRadius.radius20,
    contentPadding: PaddingValues =
        PaddingValues(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space8),
    footer: (@Composable () -> Unit)? = null,
) {
    val pastAlpha = if (event.isPast) 0.65f else 1f
    val gradient = eventCardGradient(event.category)
    val cornerShape = RoundedCornerShape(cornerRadius)

    val addressLine: String? =
        when {
            event.isOnline -> stringResource(R.string.event_format_online)
            event.location.isNotBlank() -> event.location
            else -> null
        }
    val dateTimeLine: String? =
        listOf(event.date, event.time)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(contentPadding)
                .alpha(pastAlpha),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(cornerShape)
                    .background(MaterialTheme.colorScheme.surface, cornerShape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cornerShape)
                    .clickable(role = Role.Button, onClick = onClick),
        ) {
            EventHeroCardHeader(event = event, gradient = gradient)
            EventHeroCardBody(
                event = event,
                addressLine = addressLine,
                dateTimeLine = dateTimeLine,
            )
        }
        if (footer != null) {
            footer()
        }
    }
}

/** Верхняя часть карточки: фото или градиент + пиллы поверх. */
@Composable
private fun EventHeroCardHeader(
    event: Event,
    gradient: List<Color>,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(HEADER_HEIGHT),
    ) {
        // 1. Подложка — фото или категорийный градиент-fallback
        if (event.bannerUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = event.bannerUrl,
                contentDescription = event.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = { GradientFill(gradient) },
                error = { GradientFill(gradient) },
                success = { SubcomposeAsyncImageContent() },
            )
        } else {
            GradientFill(gradient)
        }

        // 2. Лёгкая виньетка снизу — улучшает читаемость возможного status-бейджа
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.25f),
                                ),
                        ),
                    ),
        )

        // 3. Top row: категория + capacity
        Row(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(YasnoSpacing.space12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EventOverlayPill(
                text = eventCategoryLabel(event.category),
                background = Color.White.copy(alpha = 0.22f),
                textColor = Color.White,
                bold = true,
            )
            if (event.maxParticipants > 0) {
                EventCapacityBadge(
                    current = event.participantsCount,
                    max = event.maxParticipants,
                )
            }
        }

        // 4. Status badge (Идёт сейчас / Завершено / Отменено) — на оверлее
        EventStatusBadge(
            status = event.status,
            isPast = event.isPast,
            overlay = true,
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(YasnoSpacing.space12),
        )
    }
}

/** Нижняя часть карточки: текст на surface, адаптивная под темы. */
@Composable
private fun EventHeroCardBody(
    event: Event,
    addressLine: String?,
    dateTimeLine: String?,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(YasnoSpacing.space16),
    ) {
        Text(
            text = event.title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (event.snoName.isNotBlank()) {
            Spacer(Modifier.height(YasnoSpacing.space4))
            Text(
                text = event.snoName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // TODO(model): когда появится Event.universityName — добавить вторую
        // строку университета здесь приглушённым цветом onSurfaceVariant.

        if (addressLine != null || dateTimeLine != null) {
            Spacer(Modifier.height(YasnoSpacing.space12))
            EventInfoCapsule(address = addressLine, dateTime = dateTimeLine)
        }

        if (event.tags.isNotEmpty()) {
            Spacer(Modifier.height(YasnoSpacing.space10))
            EventTagsRow(tags = event.tags)
        }
    }
}

/**
 * Компактная карточка мероприятия для горизонтальных каруселей
 * («Избранные», «Рекомендуемые», «События рядом» в каталоге).
 *
 * Тот же визуальный язык, что и у [EventHeroCard]:
 * `clip + background(surface) + border(outlineVariant) + clickable`.
 * Header высотой [COMPACT_HEADER_HEIGHT] (фото или категорийный градиент)
 * с pill категории сверху-слева и [EventCapacityBadge] сверху-справа,
 * статусом мероприятия снизу-слева. Body — title (до 2 строк) + строка
 * мета-информации (дата · время · формат/локация).
 *
 * Адрес-капсула и теги опущены сознательно — для компактности в карусели.
 *
 * Ширина задаётся снаружи через `modifier` (`Modifier.fillParentMaxWidth(0.65f)`
 * и т.п.), внутри карточка не задаёт ширину.
 */
@Composable
fun EventCompactCard(
    event: Event,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pastAlpha = if (event.isPast) 0.65f else 1f
    val gradient = eventCardGradient(event.category)
    val cornerShape = RoundedCornerShape(YasnoRadius.radius16)

    val dateTimeLine: String? =
        listOf(event.date, event.time)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }
    val locationLabel: String? =
        when {
            event.isOnline -> stringResource(R.string.event_format_online)
            event.location.isNotBlank() -> event.location
            else -> null
        }
    val metaLine =
        listOfNotNull(dateTimeLine, locationLabel)
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }

    Column(
        modifier =
            modifier
                .alpha(pastAlpha)
                .clip(cornerShape)
                .background(MaterialTheme.colorScheme.surface, cornerShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cornerShape)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(COMPACT_HEADER_HEIGHT),
        ) {
            if (event.bannerUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = event.bannerUrl,
                    contentDescription = event.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { GradientFill(gradient) },
                    error = { GradientFill(gradient) },
                    success = { SubcomposeAsyncImageContent() },
                )
            } else {
                GradientFill(gradient)
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors =
                                    listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.25f),
                                    ),
                            ),
                        ),
            )
            Row(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(YasnoSpacing.space8),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EventOverlayPill(
                    text = eventCategoryLabel(event.category),
                    background = Color.White.copy(alpha = 0.22f),
                    textColor = Color.White,
                    bold = true,
                )
                if (event.maxParticipants > 0) {
                    EventCapacityBadge(
                        current = event.participantsCount,
                        max = event.maxParticipants,
                    )
                }
            }
            EventStatusBadge(
                status = event.status,
                isPast = event.isPast,
                overlay = true,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(YasnoSpacing.space8),
            )
        }
        Column(modifier = Modifier.padding(YasnoSpacing.space12)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (metaLine != null) {
                Spacer(Modifier.height(YasnoSpacing.space6))
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Квадратная миниатюра мероприятия — переиспользуется в местах, где карточка
 * рендерится в горизонтальном строчном виде (например, [AttachedEventBlock]
 * внутри поста).
 *
 * Подложка: фото [Event.bannerUrl] (Coil) либо категорийный градиент-fallback с
 * иконкой `Icons.Default.Event` в центре. Тот же визуальный язык, что и у
 * [EventHeroCard] / [EventCompactCard].
 */
@Composable
fun EventThumbnail(
    event: Event,
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = YasnoRadius.radius8,
) {
    val gradient = eventCardGradient(event.category)
    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        if (event.bannerUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = event.bannerUrl,
                contentDescription = event.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = { GradientFill(gradient) },
                error = {
                    GradientFill(gradient)
                    EventThumbFallbackIcon(size = size)
                },
                success = { SubcomposeAsyncImageContent() },
            )
        } else {
            GradientFill(gradient)
            EventThumbFallbackIcon(size = size)
        }
    }
}

@Composable
private fun EventThumbFallbackIcon(size: Dp) {
    Icon(
        imageVector = Icons.Default.Event,
        contentDescription = null,
        modifier = Modifier.size(size * 0.45f),
        tint = Color.White.copy(alpha = 0.9f),
    )
}

@Composable
private fun GradientFill(gradient: List<Color>) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors = gradient)),
    )
}

/** Полупрозрачный pill для оверлея на фото/градиенте. */
@Composable
private fun EventOverlayPill(
    text: String,
    background: Color,
    textColor: Color,
    bold: Boolean = false,
) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(YasnoRadius.radius8))
                .background(background)
                .padding(horizontal = YasnoSpacing.space8, vertical = YasnoSpacing.space4),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

/**
 * Капсула со строками адреса и даты/времени, на surfaceVariant —
 * корректно адаптируется под светлую и тёмную темы.
 */
@Composable
private fun EventInfoCapsule(
    address: String?,
    dateTime: String?,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(YasnoRadius.radius12))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = YasnoSpacing.space16, vertical = YasnoSpacing.space10),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space4),
    ) {
        if (address != null) {
            EventCapsuleRow(icon = Icons.Default.LocationOn, text = address, emphasis = true)
        }
        if (dateTime != null) {
            EventCapsuleRow(icon = Icons.Default.Schedule, text = dateTime, emphasis = false)
        }
    }
}

@Composable
private fun EventCapsuleRow(
    icon: ImageVector,
    text: String,
    emphasis: Boolean,
) {
    val baseColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = baseColor,
        )
        Spacer(Modifier.width(YasnoSpacing.space6))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color =
                if (emphasis) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    baseColor
                },
            fontWeight = if (emphasis) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventTagsRow(tags: List<String>) {
    val visibleTags = tags.take(MAX_VISIBLE_CARD_TAGS)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space6),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space6),
    ) {
        visibleTags.forEach { tag ->
            Box(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(YasnoRadius.radius12))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = YasnoSpacing.space12, vertical = YasnoSpacing.space6),
            ) {
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EventCapacityBadge(
    current: Int,
    max: Int,
    modifier: Modifier = Modifier,
) {
    val ratio = (current.toFloat() / max).coerceIn(0f, 1f)
    val color =
        when {
            ratio >= 0.9f -> YasnoDanger
            ratio >= 0.7f -> YasnoWarning
            else -> YasnoGreen
        }

    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(YasnoRadius.radius8))
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = YasnoSpacing.space8, vertical = YasnoSpacing.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.People,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = color,
        )
        Spacer(Modifier.width(YasnoSpacing.space4))
        Text(
            text = "$current/$max",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun eventCardGradient(category: String): List<Color> =
    when (category.toEventCategory()) {
        EventCategory.CONFERENCE -> listOf(YasnoConferenceStart, YasnoConferenceEnd)
        EventCategory.WEBINAR -> listOf(YasnoWebinarStart, YasnoWebinarEnd)
        EventCategory.ROUND_TABLE -> listOf(YasnoRoundTableStart, YasnoRoundTableEnd)
        EventCategory.WORKSHOP -> listOf(YasnoMasterclassStart, YasnoMasterclassEnd)
        EventCategory.OTHER -> listOf(YasnoCategoryDefaultStart, YasnoCategoryDefaultEnd)
    }

private val HEADER_HEIGHT: Dp = 180.dp
private val COMPACT_HEADER_HEIGHT: Dp = 110.dp
private const val MAX_VISIBLE_CARD_TAGS = 4
