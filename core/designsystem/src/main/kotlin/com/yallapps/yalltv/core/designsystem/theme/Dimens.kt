package com.yallapps.yalltv.core.designsystem.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** 4dp-based spacing scale. */
object YallSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

object YallShapes {
    val small = RoundedCornerShape(8.dp)
    val medium = RoundedCornerShape(12.dp)
    val large = RoundedCornerShape(20.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/** Android TV overscan-safe margins (≈5% of a 960x540dp screen), per TV design guidelines. */
object TvLayout {
    val safeHorizontal = 48.dp
    val safeVertical = 27.dp
    val contentPadding = PaddingValues(horizontal = safeHorizontal, vertical = safeVertical)
    val focusBorderWidth = 3.dp
    const val FOCUSED_SCALE = 1.07f
}
