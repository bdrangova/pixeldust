package io.github.bdrangova.pixeldust.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import io.github.bdrangova.pixeldust.library.Catalog
import io.github.bdrangova.pixeldust.library.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalArt = staticCompositionLocalOf<io.github.bdrangova.pixeldust.art.Artwork?> { null }
internal val LocalCatalog = staticCompositionLocalOf<Catalog> { error("Missing launcher catalog") }

@Composable
internal fun Icon(entry: Entry, size: Dp, width: Dp = size, crop: Boolean = false) {
    val personal = LocalPersonal.current
    val file = personal?.visible?.imageFor(entry)
    val art = LocalArt.current
    if (art != null) {
        val cover = key(entry.id, art.revision, file) {
            produceState<android.graphics.Bitmap?>(null) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        art.load(entry.id) { file?.let { personal.load(it, 512) } }
                    }.getOrNull()
                }
            }
        }
        cover.value?.let {
            Image(it.asImageBitmap(), "Cover for ${entry.title}", Modifier.size(width, size).artBackdrop(it),
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
            return
        }
    }
    val side = minOf(width, size)
    entry.directory?.let { card ->
        val c = LocalPalette.current
        Canvas(Modifier.size(side)) {
            val unit = this.size.minDimension / 16f
            fun rect(x: Int, y: Int, w: Int, h: Int, color: Color) {
                drawRect(color, Offset(unit * x, unit * y), Size(unit * w, unit * h))
            }
            if (card.view.system != null) {
                rect(2, 4, 12, 7, c.accent)
                rect(1, 5, 14, 5, c.accent)
                rect(1, 10, 4, 2, c.accent)
                rect(11, 10, 4, 2, c.accent)
                rect(4, 6, 1, 3, c.onAccent)
                rect(3, 7, 3, 1, c.onAccent)
                rect(10, 8, 1, 1, c.onAccent)
                rect(12, 6, 1, 1, c.onAccent)
            } else {
                rect(1, 3, 6, 9, c.ring)
                rect(1, 5, 14, 8, c.ring)
                rect(1, 7, 14, 6, c.accent)
                if (card.view.folder == null) {
                    rect(8, 8, 1, 4, c.onAccent)
                    rect(7, 9, 3, 1, c.onAccent)
                }
            }
        }
        return
    }
    if (entry.file != null || entry.steam != null) {
        val c = LocalPalette.current
        val shape = RoundedCornerShape(5.dp, 12.dp, 5.dp, 5.dp)
        val ink = when {
            !entry.available -> c.quiet
            entry.steam != null -> c.ring
            else -> c.accent
        }
        Box(Modifier.size(side).padding(6.dp).background(c.surface, shape)
            .border(1.dp, c.edge, shape), Alignment.Center) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 5.dp)
                .background(c.raised, RoundedCornerShape(4.dp)).padding(vertical = 5.dp), Alignment.Center) {
                Text(entry.file?.main?.ext?.uppercase() ?: "PC", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                .size(20.dp, 2.dp).background(ink))
        }
        return
    }
    val catalog = LocalCatalog.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, entry.iconKey, entry.available) {
        value = if (entry.available) withContext(Dispatchers.IO) { catalog.icon(entry) } else null
    }
    val icon = bitmap
    if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(side))
    else Box(Modifier.size(side), Alignment.Center) {
        Text(entry.title.take(1).uppercase(), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = LocalPalette.current.ring)
    }
}
