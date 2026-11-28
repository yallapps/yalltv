package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yallapps.yalltv.core.designsystem.theme.LexendFamily
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/**
 * Brand colours of the logo. They are fixed (not theme tokens): the mark must look the same
 * everywhere, including the launcher icon and the TV banner (see app/src/main/res/drawable).
 */
object YallBrand {
    val Lilac = Color(0xFFC4A8FF)
    val Violet = Color(0xFF8B6CFF)
    val Indigo = Color(0xFF4F2FE0)
    val Orchid = Color(0xFFE879F9)

    /** Squircle fill, light top-left to deep bottom-right. */
    fun markBrush(size: Float): Brush =
        Brush.linearGradient(listOf(Lilac, Violet, Indigo), start = Offset.Zero, end = Offset(size, size))

    /** "TV" in the wordmark. */
    val wordBrush: Brush = Brush.horizontalGradient(listOf(Violet, Orchid))
}

/**
 * The YallTV mark: a glossy violet squircle holding a play triangle notched on its left side, so
 * the glyph also reads as a "Y" lying on its side — "Y" for YallTV, play for what it does.
 */
@Composable
fun YallMark(modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val corner = CornerRadius(w * 0.28f)
        drawRoundRect(brush = YallBrand.markBrush(w), cornerRadius = corner)
        // Gloss on the upper half and a hairline rim: the "premium" depth without heavy effects.
        drawRoundRect(
            brush = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.22f), 0.55f to Color.Transparent, endY = w),
            cornerRadius = corner,
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.16f),
            topLeft = Offset(w * 0.01f, w * 0.01f),
            size = Size(w * 0.98f, w * 0.98f),
            cornerRadius = CornerRadius(w * 0.27f),
            style = Stroke(width = (w * 0.02f).coerceAtLeast(1f)),
        )
        val glyph = Path().apply {
            moveTo(w * 0.36f, w * 0.27f)
            lineTo(w * 0.76f, w * 0.50f)
            lineTo(w * 0.36f, w * 0.73f)
            lineTo(w * 0.49f, w * 0.50f)
            close()
        }
        // Soft drop shadow, then the glyph with rounded corners (fill + round-joined stroke).
        drawPath(glyph.copyTranslated(0f, w * 0.03f), color = YallBrand.Indigo.copy(alpha = 0.45f))
        drawPath(glyph, color = Color.White)
        drawPath(glyph, color = Color.White, style = Stroke(width = w * 0.06f, join = StrokeJoin.Round))
    }
}

private fun Path.copyTranslated(dx: Float, dy: Float): Path = Path().also {
    it.addPath(this)
    it.translate(Offset(dx, dy))
}

/** Mark + wordmark: "Yall" in the text colour, "TV" in the brand gradient. */
@Composable
fun YallLogo(modifier: Modifier = Modifier, markSize: Dp = 32.dp) {
    val colors = YallTheme.colors
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "YallTV" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(markSize * 0.32f),
    ) {
        YallMark(size = markSize)
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = colors.textPrimary)) { append("Yall") }
                withStyle(SpanStyle(brush = YallBrand.wordBrush, fontWeight = FontWeight.Bold)) { append("TV") }
            },
            fontSize = (markSize.value * 0.74f).sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = LexendFamily,
            letterSpacing = (-0.3).sp,
        )
    }
}
