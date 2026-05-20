package ru.yasno.app.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.yasno.app.ui.theme.YasnoRadius

/**
 * Reusable button wrappers that codify the project's button rules:
 *  - maxLines = 1, overflow = Ellipsis (no slabs of wrapped text)
 *  - Spacer 8.dp between Icon and Text
 *  - heightIn(min = 48.dp) for full-width primary actions
 *  - Bold typography for primary CTA
 *
 * Use these instead of raw Button / OutlinedButton when the button is a
 * proper textual CTA. Specialised cases (chip-style, action chip, full-image
 * button) keep using the Material 3 primitives directly.
 */

/**
 * Full-width primary action button. Use for the dominant CTA on a screen
 * (publish event, log in, save profile etc.).
 */
@Composable
fun YasnoPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    fullWidth: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier =
            modifier
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = 48.dp),
        shape = RoundedCornerShape(YasnoRadius.pill),
        enabled = enabled && !isLoading,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Secondary outlined button. Use for non-primary actions on the same screen
 * (subscribe, link account, retry).
 */
@Composable
fun YasnoSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    fullWidth: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier =
            modifier
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = 44.dp),
        shape = RoundedCornerShape(YasnoRadius.pill),
        enabled = enabled && !isLoading,
        contentPadding = ButtonDefaults.ContentPadding,
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun YasnoTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    fullWidth: Boolean = true,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier =
            modifier
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = 44.dp),
        shape = RoundedCornerShape(YasnoRadius.pill),
        enabled = enabled && !isLoading,
    ) {
        YasnoButtonContent(
            text = text,
            isLoading = isLoading,
            leadingIcon = leadingIcon,
            progressColor = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
fun YasnoGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    fullWidth: Boolean = false,
) {
    TextButton(
        onClick = onClick,
        modifier =
            modifier
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = 40.dp),
        shape = RoundedCornerShape(YasnoRadius.pill),
        enabled = enabled,
    ) {
        YasnoButtonContent(
            text = text,
            isLoading = false,
            leadingIcon = leadingIcon,
            progressColor = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
fun YasnoDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    fullWidth: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier =
            modifier
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = 48.dp),
        shape = RoundedCornerShape(YasnoRadius.pill),
        enabled = enabled && !isLoading,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
    ) {
        YasnoButtonContent(
            text = text,
            isLoading = isLoading,
            leadingIcon = null,
            progressColor = MaterialTheme.colorScheme.onError,
        )
    }
}

@Composable
private fun YasnoButtonContent(
    text: String,
    isLoading: Boolean,
    leadingIcon: ImageVector?,
    progressColor: androidx.compose.ui.graphics.Color,
) {
    if (isLoading) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = progressColor,
        )
    } else {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
