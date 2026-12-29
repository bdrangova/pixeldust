package io.github.bdrangova.pixeldust.ui

import io.github.bdrangova.pixeldust.personalization.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bdrangova.pixeldust.R

data class Palette(
    val canvas: Color, val surface: Color, val raised: Color, val text: Color,
    val quiet: Color, val accent: Color, val onAccent: Color, val ring: Color, val edge: Color,
)

val Night = Palette(
    Color(0xFF090A25), Color(0xFF11133D), Color(0xFF1B1E50), Color(0xFFF0EFFF),
    Color(0xFFBEC2EB), Color(0xFF73EBFF), Color(0xFF09263B), Color(0xFFB6A4FF), Color(0xFF7275AD),
)
val Frost = Palette(
    Color(0xFFEFEDFF), Color(0xFFFCFBFF), Color(0xFFE6E3FF), Color(0xFF191843),
    Color(0xFF494879), Color(0xFFA1EAFD), Color(0xFF102445), Color(0xFF5943BF), Color(0xFF696B9E),
)
val LocalPalette = staticCompositionLocalOf { Night }

internal val LocalStyling = staticCompositionLocalOf { Styling() }
internal val LocalPersonal = staticCompositionLocalOf<Personalization?> { null }

@Composable
internal fun Modifier.consoleFrame(): Modifier {
    val c = LocalPalette.current
    return when (LocalStyling.current.frame) {
        Frame.None -> this
        Frame.Console -> border(2.dp, c.edge, RoundedCornerShape(22.dp)).padding(4.dp)
            .border(1.dp, c.ring, RoundedCornerShape(18.dp)).padding(5.dp)
        Frame.Pixel -> border(4.dp, c.ring).padding(4.dp).border(2.dp, c.accent).padding(4.dp)
    }
}

@Composable
internal fun Modifier.headerPanel(): Modifier =
    if (LocalStyling.current.header == HeaderStyle.Panel) background(LocalPalette.current.surface, RoundedCornerShape(14.dp))
    else this

@Composable
fun Modifier.ring(focused: Boolean, compact: Boolean = false): Modifier {
    val c = LocalPalette.current
    val focus = LocalStyling.current.focus
    val shape = RoundedCornerShape(if (focus == FocusStyle.Square) 0.dp else 15.dp)
    val weight = if (focus == FocusStyle.Standard) 2.dp else 4.dp
    return this.then(if (focused) Modifier.background(c.surface, shape).border(weight, c.ring, shape)
        else Modifier).padding(if (compact) 0.dp else 4.dp)
}

@Composable
fun Chip(label: String, onClick: () -> Unit, selected: Boolean = false, primary: Boolean = false, compact: Boolean = false) {
    val c = LocalPalette.current
    val art = LocalStyling.current.buttons
    val fill = when {
        primary -> c.accent
        selected -> c.raised
        art != ButtonArt.Standard -> c.surface
        else -> Color.Transparent
    }
    val edge = if (art == ButtonArt.Keycap) 2.dp else 1.dp
    val shape = RoundedCornerShape(when (art) {
        ButtonArt.Standard -> 12.dp
        ButtonArt.Keycap -> 5.dp
        ButtonArt.Pill -> 24.dp
    })
    Box(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(shape).clickable(onClick = onClick)
            .background(fill)
            .then(if (primary || art != ButtonArt.Standard) Modifier.border(edge, c.edge, shape) else Modifier)
            .padding(horizontal = if (compact) 4.dp else 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (primary) c.onAccent else if (selected) c.ring else c.text,
            fontWeight = FontWeight.Bold, fontSize = if (compact) 13.sp else 14.sp)
    }
}

// Seven rows per letter. Align the little wordmark to the physical pixel grid.
private val glyphs = listOf(
    listOf(30,17,17,30,16,16,16), listOf(4,0,12,4,4,4,14),
    listOf(0,0,17,10,4,10,17), listOf(0,0,14,17,31,16,15),
    listOf(12,4,4,4,4,4,14), listOf(1,1,15,17,17,17,15),
    listOf(0,0,17,17,17,17,15), listOf(0,0,15,16,14,1,30),
    listOf(8,8,30,8,8,9,6),
)

@Composable
fun Brand(compact: Boolean) {
    val c = LocalPalette.current
    Image(painterResource(R.drawable.spark), "Pixeldust", Modifier.size(36.dp))
    if (!compact) {
        Canvas(Modifier.padding(start = 4.dp, end = 16.dp).size(124.dp, 20.dp)) {
            val unit = (size.width / 53f).toInt().coerceAtLeast(1).toFloat()
            glyphs.forEachIndexed { index, glyph ->
                glyph.forEachIndexed { y, bits ->
                    for (x in 0..4) if (bits and (16 shr x) != 0) {
                        drawRect(c.text, Offset((index * 6 + x) * unit, y * unit), Size(unit, unit))
                    }
                }
            }
        }
    }
}
