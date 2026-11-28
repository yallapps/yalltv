package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/** Corner radius of hero artwork panels. */
val HeroArtworkShape = RoundedCornerShape(28.dp)

/**
 * Discreet backdrop behind a details header: the title's artwork, heavily dimmed, fading into the
 * background on the left and at the bottom. Nothing is drawn when there is no artwork (flat style).
 */
@Composable
fun HeroBackdrop(imageUrl: String?, modifier: Modifier = Modifier) {
    val colors = YallTheme.colors
    Box(modifier.fillMaxSize().background(colors.background)) {
        if (imageUrl == null) return@Box
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.35f,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to colors.background, 0.45f to colors.background.copy(alpha = 0.85f), 1f to Color.Transparent),
            ),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to colors.background)))
    }
}

/**
 * 16:9 artwork panel with large rounded corners, shown beside a hero's text. Without artwork (or
 * while it loads) it shows a flat panel with the YallTV mark, never a fake image.
 */
@Composable
fun HeroArtwork(imageUrl: String?, modifier: Modifier = Modifier) {
    val colors = YallTheme.colors
    var loaded by remember(imageUrl) { mutableStateOf(false) }
    Box(
        modifier
            .aspectRatio(16f / 9f)
            .clip(HeroArtworkShape)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.outline.copy(alpha = 0.6f), HeroArtworkShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(colors.accent.copy(alpha = 0.16f), Color.Transparent))),
            )
            YallMark(size = 88.dp)
        }
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                onError = { loaded = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
