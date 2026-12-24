package com.nightstand.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import java.util.Calendar

/** A pool of color. x, y and radius are fractions of the screen's width and height. */
private class Pool(val color: Long, val x: Float, val y: Float, val radius: Float)

/** The home view's backdrop follows the day, and is all but black at night. */
enum class Backdrop(internal val base: Long) {
    MORNING(0xFF26365F), DAY(0xFF173863), EVENING(0xFF241A45), NIGHT(0xFF050405);

    private val pools
        get() = when (this) {
            MORNING -> listOf(Pool(0xFFC9806A, 0.95f, 0.02f, 0.62f), Pool(0xFF9A5474, 0.45f, 1.10f, 0.60f), Pool(0xFF3F6DB0, 0.02f, 0.10f, 0.60f))
            DAY -> listOf(Pool(0xFF3E8DC4, 0.05f, 0.00f, 0.66f), Pool(0xFF5560BE, 1.00f, 0.25f, 0.60f), Pool(0xFF1F7787, 0.40f, 1.15f, 0.62f))
            EVENING -> listOf(Pool(0xFFB0596A, 0.02f, 1.05f, 0.66f), Pool(0xFF5B3A92, 0.95f, 0.00f, 0.66f), Pool(0xFF28467F, 0.25f, -0.05f, 0.50f))
            NIGHT -> listOf(Pool(0xFF1E0D09, 0.05f, 1.05f, 0.60f), Pool(0xFF0D0B14, 1.00f, 0.00f, 0.60f))
        }

    internal fun brushes(width: Float, height: Float) = pools.map {
        val color = Color(it.color)
        Brush.radialGradient(
            0f to color, 0.5f to color.copy(alpha = 0.45f), 1f to color.copy(alpha = 0f),
            center = Offset(it.x * width, it.y * height), radius = it.radius * maxOf(width, height),
        )
    }

    companion object {
        fun at(moment: Moment): Backdrop {
            val hour = Calendar.getInstance().apply { timeInMillis = moment.nowMs }.get(Calendar.HOUR_OF_DAY)
            return when {
                moment.night -> NIGHT
                hour in 4..10 -> MORNING
                hour in 11..16 -> DAY
                else -> EVENING
            }
        }
    }
}

/** Fills the screen, bars included. Pages with small print on them ask for a [veil]. */
@Composable
fun OnBackdrop(backdrop: Backdrop, veil: Float = 0f, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(backdrop.base)).drawWithCache {
            val pools = backdrop.brushes(size.width, size.height)
            onDrawBehind {
                pools.forEach { drawRect(it) }
                if (veil > 0f) drawRect(Color.Black.copy(alpha = veil))
            }
        },
    ) { content() }
}

/**
 * A pane of glass. The backdrop is already smooth, so blurring it would change nothing: a light
 * fill and a rim that catches the light are enough, and cost this older chip nothing.
 */
@Composable
fun Modifier.glass(shape: Shape): Modifier {
    val fill = remember { Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.19f), Color.White.copy(alpha = 0.10f))) }
    val rim = remember {
        Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.42f), 0.35f to Color.White.copy(alpha = 0.10f),
            0.7f to Color.White.copy(alpha = 0.06f), 1f to Color.White.copy(alpha = 0.24f),
        )
    }
    return clip(shape).background(fill).border(1.dp, rim, shape)
}
