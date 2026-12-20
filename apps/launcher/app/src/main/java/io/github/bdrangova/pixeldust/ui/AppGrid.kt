package io.github.bdrangova.pixeldust.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.Role
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.selection
import io.github.bdrangova.pixeldust.navigation.Session
import io.github.bdrangova.pixeldust.navigation.Sheet
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

@Composable
internal fun ColumnScope.AppGrid(session: Session, pane: Int, enabled: Boolean) {
    val c = LocalPalette.current
    val cursor = session.nav.cursors[pane]
    val list = session.items(pane)
    val entry = list.selection(cursor.position.id)
    if (cursor.section == Section.Library) {
        Text(cursor.view.label, Modifier.padding(6.dp), color = c.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (entry == null) {
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val favorites = cursor.section == Section.Favorites
                Text(if (!session.loaded) "Finding apps…" else if (favorites) "No favorites yet" else if (cursor.section == Section.Library) "No matching titles" else "No apps found",
                    fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (session.loaded && favorites) {
                    Text("Choose an app and use the star to keep it here.", color = c.quiet, textAlign = TextAlign.Center)
                    Box(Modifier.ring(pane == session.nav.owner && session.nav.header == null)) {
                        Chip("Browse Apps", { if (enabled) session.section(pane, Section.Apps) }, primary = true)
                    }
                } else if (session.loaded) {
                    Box(Modifier.ring(pane == session.nav.owner && session.nav.header == null)) {
                        if (cursor.section == Section.Library)
                            Chip("Library", { if (enabled) session.menus.browse() }, primary = true)
                        else Chip("Settings", { if (enabled) session.show(Sheet.Settings) }, primary = true)
                    }
                }
            }
        }
        return
    }
    val target = list.indexOf(entry)
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp)) {
        val columns = (maxWidth / (124.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))).toInt().coerceAtLeast(1)
        SideEffect { session.columns[pane] = columns }
        key(cursor.section, cursor.view) {
            val state = rememberLazyGridState(cursor.position.first.coerceAtMost(list.lastIndex), cursor.position.offset)
            LaunchedEffect(state) {
                snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
                    .collect { (first, offset) -> session.scroll(pane, cursor.section, first, offset) }
            }
            // On touch scroll, move the cursor to a visible tile when the fling settles.
            // Programmatic scrolls already have a selected destination.
            LaunchedEffect(state, list) {
                snapshotFlow { state.isScrollInProgress }.drop(1).collect { moving ->
                    if (!moving) {
                        val layout = state.layoutInfo
                        val visible = layout.visibleItemsInfo.filter {
                            it.offset.y >= 0 && it.offset.y + it.size.height <= layout.viewportEndOffset
                        }
                        val tiles = visible.ifEmpty { layout.visibleItemsInfo }
                        session.settleViewport(pane, cursor.section, tiles.map { it.key as String })
                    }
                }
            }
            LaunchedEffect(entry.id, target, columns, list.size, enabled) {
                if (!enabled) return@LaunchedEffect
                val layout = snapshotFlow { state.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
                val tile = layout.visibleItemsInfo.firstOrNull { it.index == target && it.key == entry.id }
                if (tile == null || tile.offset.y < 0 || tile.offset.y + tile.size.height > layout.viewportEndOffset) {
                    state.scrollToItem(target)
                }
            }
            LazyVerticalGrid(GridCells.Fixed(columns), state = state, userScrollEnabled = enabled,
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(list, key = { it.id }) { item ->
                    Tile(session, item, entry == item, session.nav.owner == pane && session.nav.header == null) {
                        if (enabled) {
                            if (session.current(pane) == item) session.show(Sheet.Details) else session.select(pane, item)
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = c.raised)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).heightIn(max = 84.dp).verticalScroll(rememberScrollState()).padding(start = 6.dp)) {
            Text(entry.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            val status = if (entry.available) "${entry.role}  ·  ${target + 1} of ${list.size}" else "Unavailable"
            val caption = entry.lastSource?.let { "Last opened · $it  ·  $status" }
                ?: listOfNotNull(entry.source, entry.file?.main?.path, status).joinToString("  ·  ")
            Text(caption,
                color = c.quiet, fontSize = 14.sp)
        }
        val star = if (entry.id in session.favorites) "★" else "☆"
        Chip("$star  ${session.mapping.star}", { if (enabled) session.toggle(entry) }, selected = true)
        Chip("${session.mapping.info}  Details", { if (enabled) session.show(Sheet.Details) }, selected = true)
        if (entry.available) {
            val verb = when {
                session.library.shelves.catalog(entry) != null -> "Browse"
                entry.role == Role.Game -> "Play"
                else -> "Open"
            }
            Chip("${session.mapping.confirm}  $verb", { if (enabled) session.play(entry) }, primary = true)
        }
    }
}

@Composable
private fun Tile(session: Session, entry: Entry, chosen: Boolean, owner: Boolean, click: () -> Unit) {
    val c = LocalPalette.current
    val favorite = entry.id in session.favorites
    val focused = chosen && owner
    Box(Modifier.ring(focused).clip(RoundedCornerShape(11.dp))
        .background(if (chosen) c.raised else c.surface)
        .semantics { selected = chosen; stateDescription = if (focused) "Controller focus" else if (chosen) "Selected" else "" }
        .clickable(onClick = click).padding(8.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(entry, 64.dp)
            Text(entry.title, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 17.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
        }
        entry.source?.let { source ->
            Text(source, Modifier.align(Alignment.TopCenter).background(c.surface).padding(horizontal = 3.dp),
                color = c.quiet, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        if (favorite) Text("★", color = c.ring, modifier = Modifier.align(Alignment.TopEnd))
        if (chosen) Text("✓", color = c.ring)
    }
}
