package io.github.bdrangova.pixeldust.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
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
