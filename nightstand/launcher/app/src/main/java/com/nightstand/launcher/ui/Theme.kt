package com.nightstand.launcher.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.nightstand.launcher.R

/** One typeface, one ink, one warm light. The rest is black, so the OLED panel rests. */
object Look {
    val Ink = Color(0xFFF5F5F7)
    val Quiet = Ink.copy(alpha = 0.62f)
    val Faint = Ink.copy(alpha = 0.40f)
    val Hairline = Ink.copy(alpha = 0.14f)
    val Surface = Color(0xFF161618)
    val Sun = Color(0xFFFFB27A)
    val Daybreak = Color(0xFFFFF6E8)
    val Moon = Color(0xFFCBD5E8)
    val Ember = Color(0xFFB23A1C)
    val Warning = Color(0xFFFF9F7A)

    @OptIn(ExperimentalTextApi::class)
    private fun figtree(weight: Int) = Font(
        R.font.figtree, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )

    val Type = FontFamily(figtree(300), figtree(400), figtree(500), figtree(600))

    fun text(size: Int, weight: Int = 400, color: Color = Ink, spacing: TextUnit = 0.sp) = TextStyle(
        fontFamily = Type,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        color = color,
        letterSpacing = spacing,
    )

    /** Set in proportional figures: Figtree's equal-width 1 has a foot, which looks fussy this large. */
    fun clock(size: TextUnit, color: Color = Ink, weight: Int = 300) = TextStyle(
        fontFamily = Type,
        fontWeight = FontWeight(weight),
        fontSize = size,
        lineHeight = size,
        color = color,
        letterSpacing = size * -0.035f,
    )
}
