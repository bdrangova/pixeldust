package io.github.bdrangova.pixeldust.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.*
import io.github.bdrangova.pixeldust.navigation.ArtGallery
import io.github.bdrangova.pixeldust.navigation.Option
import io.github.bdrangova.pixeldust.navigation.Session

@Composable
internal fun ColumnScope.ArtworkGrid(session: Session, gallery: ArtGallery, options: List<Option>, enabled: Boolean) {
    val c = LocalPalette.current
    val row = session.nav.row
    val tabs = rememberLazyListState()
    val grid = rememberLazyGridState()
    val tab = if (row < gallery.tabs) row else gallery.selected
    LaunchedEffect(tab) {
        val info = tabs.layoutInfo
        val item = info.visibleItemsInfo.find { it.index == tab }
        if (item == null || item.offset < 0 || item.offset + item.size > info.viewportEndOffset) {
            tabs.scrollToItem(tab)
        }
    }
    LazyRow(Modifier.fillMaxWidth().padding(vertical = 5.dp), state = tabs,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(gallery.tabs) { i ->
            Box(Modifier.ring(row == i).padding(2.dp)) {
                Chip(options[i].label, { if (enabled) session.choose(i) }, primary = gallery.selected == i, compact = true)
            }
        }
    }
    if (gallery.images == 0) {
        Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
            Text(session.menus.page?.hint.orEmpty(), color = c.quiet)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val columns = (maxWidth / 134.dp).toInt().coerceIn(2, 6)
        SideEffect { gallery.columns = columns }
        LaunchedEffect(row, columns) {
            val index = row - gallery.tabs
            if (index >= 0) {
                val info = grid.layoutInfo
                val item = info.visibleItemsInfo.find { it.index == index }
                if (item == null || item.offset.y < 0 || item.offset.y + item.size.height > info.viewportEndOffset) {
                    grid.scrollToItem(index)
                }
            }
        }
        LazyVerticalGrid(GridCells.Fixed(columns), state = grid, modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(gallery.images) { index ->
                val i = gallery.tabs + index
                val option = options[i]
                Column(Modifier.ring(enabled && row == i).clip(RoundedCornerShape(11.dp)).background(c.surface)
                    .clickable { if (enabled) session.choose(i) }.padding(7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(116.dp)) {
                        option.thumbnail?.let { CoverThumbnail(option.label, it) }
                    }
                    Text(option.value, color = c.quiet, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun CoverThumbnail(label: String, load: suspend () -> android.graphics.Bitmap) {
    val c = LocalPalette.current
    val result by produceState<Result<android.graphics.Bitmap>?>(null) {
        value = try {
            Result.success(load())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(c.canvas),
        contentAlignment = Alignment.Center) {
        val bitmap = result?.getOrNull()
        if (bitmap != null) Image(bitmap.asImageBitmap(), "$label thumbnail", Modifier.fillMaxSize().artBackdrop(bitmap))
        else Text(if (result == null) "Loading…" else "No preview", color = c.quiet, fontSize = 13.sp)
    }
}

// Neutral midtone keeps white and black transparent artwork visible in either theme.
internal fun Modifier.artBackdrop(bitmap: android.graphics.Bitmap): Modifier =
    if (bitmap.hasAlpha()) clip(RoundedCornerShape(6.dp)).background(androidx.compose.ui.graphics.Color(0xFF70758A))
    else this
