package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/**
 * Channel logo from the user's source, with a monogram fallback while loading or when the
 * logo is missing/broken. Logos are decorative: the channel name is always shown next to it.
 */
@Composable
fun ChannelLogo(name: String, logoUrl: String?, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    var loaded by remember(logoUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(size)
            .clip(YallShapes.medium)
            .background(YallTheme.colors.surfaceHighlight),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                text = monogram(name),
                color = YallTheme.colors.textSecondary,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.32f).sp,
            )
        }
        if (logoUrl != null) {
            AsyncImage(
                model = logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                onError = { loaded = false },
                modifier = Modifier
                    .size(size)
                    .padding(size * 0.1f),
            )
        }
    }
}

internal fun monogram(name: String): String =
    name.split(' ', '-', '_', '.').filter { it.isNotBlank() && it.first().isLetterOrDigit() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "TV" }
