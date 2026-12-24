package com.nightstand.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Gives a little under the finger, in place of a ripple. */
fun Modifier.press(label: String? = null, onClick: () -> Unit) = composed {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) 0.94f else 1f, label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(touch, null, onClickLabel = label, role = Role.Button, onClick = onClick)
}

@Composable
fun Glyph(
    icon: Int, label: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, glyph: Dp = 26.dp, fill: Color = Color.Transparent, tint: Color = Look.Ink,
) {
    Box(
        modifier.size(56.dp).press(onClick = onClick).clip(CircleShape).background(fill),
        Alignment.Center,
    ) {
        Image(painterResource(icon), label, Modifier.size(glyph), colorFilter = ColorFilter.tint(tint))
    }
}

/** Lines a bare glyph's ink up with the margin, instead of its larger touch target. */
fun Modifier.atRightEdge(glyph: Dp = 26.dp) = offset(x = (56.dp - glyph) / 2)
fun Modifier.atLeftEdge(glyph: Dp = 26.dp) = offset(x = (glyph - 56.dp) / 2)

@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false) {
    Box(
        modifier.press(onClick = onClick).clip(CircleShape)
            .background(if (strong) Look.Ink else Look.Ink.copy(alpha = 0.10f))
            .padding(horizontal = 20.dp, vertical = 13.dp),
        Alignment.Center,
    ) {
        BasicText(text, style = Look.text(16, 500, if (strong) Color.Black else Look.Ink))
    }
}

@Composable
fun Field(
    value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    keyboard: KeyboardOptions = KeyboardOptions.Default, onDone: () -> Unit = {},
) {
    BasicTextField(
        value, onChange, modifier,
        singleLine = true,
        textStyle = Look.text(18),
        cursorBrush = SolidColor(Look.Sun),
        keyboardOptions = keyboard,
        keyboardActions = KeyboardActions(onAny = { onDone() }),
        decorationBox = { inner ->
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(Look.Ink.copy(alpha = 0.08f))
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                Alignment.CenterStart,
            ) {
                if (value.isEmpty()) BasicText(hint, style = Look.text(18, color = Look.Quiet))
                inner()
            }
        },
    )
}
