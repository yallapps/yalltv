package com.yallapps.yalltv.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.yallapps.yalltv.core.designsystem.R

/** Display face: Lexend, designed for reading ease, very legible from the couch. SIL Open Font License. */
val LexendFamily = FontFamily(
    Font(R.font.lexend_medium, FontWeight.Medium),
    Font(R.font.lexend_semibold, FontWeight.SemiBold),
    Font(R.font.lexend_bold, FontWeight.Bold),
)

/** Text face: humanist sans with open shapes, very legible at distance. SIL Open Font License. */
val JakartaFamily = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
)

@Immutable
data class YallTypography(
    val display: TextStyle,
    val headline: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
    /** Small all-caps eyebrow above titles ("CONTINUE · SERIES", "LIVE"). */
    val overline: TextStyle,
)

private fun style(family: FontFamily, size: TextUnit, line: TextUnit, weight: FontWeight, tracking: TextUnit = 0.em) = TextStyle(
    fontFamily = family,
    fontSize = size,
    lineHeight = line,
    fontWeight = weight,
    letterSpacing = tracking,
)

/** Phones and tablets. */
val MobileTypography = YallTypography(
    display = style(LexendFamily, 30.sp, 36.sp, FontWeight.SemiBold, (-0.01).em),
    headline = style(LexendFamily, 22.sp, 28.sp, FontWeight.SemiBold, (-0.005).em),
    title = style(JakartaFamily, 18.sp, 24.sp, FontWeight.SemiBold),
    body = style(JakartaFamily, 15.sp, 22.sp, FontWeight.Normal),
    label = style(JakartaFamily, 14.sp, 18.sp, FontWeight.SemiBold, 0.01.em),
    caption = style(JakartaFamily, 12.sp, 16.sp, FontWeight.Medium, 0.01.em),
    overline = style(JakartaFamily, 11.sp, 14.sp, FontWeight.Bold, 0.14.em),
)

/** 10-foot UI: larger sizes, never below 14sp for readability from the couch. */
val TvTypography = YallTypography(
    display = style(LexendFamily, 34.sp, 42.sp, FontWeight.SemiBold, (-0.01).em),
    headline = style(LexendFamily, 28.sp, 34.sp, FontWeight.SemiBold, (-0.005).em),
    title = style(JakartaFamily, 21.sp, 27.sp, FontWeight.SemiBold),
    body = style(JakartaFamily, 18.sp, 26.sp, FontWeight.Normal),
    label = style(JakartaFamily, 16.sp, 20.sp, FontWeight.SemiBold, 0.01.em),
    caption = style(JakartaFamily, 14.sp, 18.sp, FontWeight.Medium, 0.01.em),
    overline = style(JakartaFamily, 14.sp, 18.sp, FontWeight.Bold, 0.14.em),
)
