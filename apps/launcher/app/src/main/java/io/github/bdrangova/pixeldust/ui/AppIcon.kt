package io.github.bdrangova.pixeldust.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import io.github.bdrangova.pixeldust.library.Catalog
import io.github.bdrangova.pixeldust.library.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalCatalog = staticCompositionLocalOf<Catalog> { error("Missing launcher catalog") }

@Composable
internal fun Icon(entry: Entry, size: Dp) {
    if (entry.file != null) {
        val c = LocalPalette.current
        Box(Modifier.size(size).padding(5.dp).background(c.raised, RoundedCornerShape(12.dp))
            .border(1.dp, c.edge, RoundedCornerShape(12.dp)), Alignment.Center) {
            Text(entry.file.main.ext.uppercase(), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                color = if (entry.available) c.accent else c.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    val catalog = LocalCatalog.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, entry.iconKey, entry.available) {
        value = if (entry.available) withContext(Dispatchers.IO) { catalog.icon(entry) } else null
    }
    val icon = bitmap
    if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(size))
    else Box(Modifier.size(size), Alignment.Center) {
        Text(entry.title.take(1).uppercase(), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = LocalPalette.current.ring)
    }
}
