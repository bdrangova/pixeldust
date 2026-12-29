package io.github.bdrangova.pixeldust.ui

import io.github.bdrangova.pixeldust.personalization.Align as CaptionAlign
import io.github.bdrangova.pixeldust.personalization.Caption
import io.github.bdrangova.pixeldust.personalization.Density as GridDensity
import io.github.bdrangova.pixeldust.personalization.Grid
import io.github.bdrangova.pixeldust.personalization.Paging
import io.github.bdrangova.pixeldust.personalization.Shortcut
import io.github.bdrangova.pixeldust.navigation.HeaderAction
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import io.github.bdrangova.pixeldust.HomeObserver
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.Role
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.ViewSpec
import io.github.bdrangova.pixeldust.library.selection
import io.github.bdrangova.pixeldust.navigation.Session
import io.github.bdrangova.pixeldust.navigation.Sheet
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

@Composable
internal fun ColumnScope.AppGrid(session: Session, pane: Int, enabled: Boolean) {
    val c = LocalPalette.current
    val cursor = session.displayNav.cursors[pane]
    val list = session.items(pane)
    val entry = list.selection(cursor.position.id)
    if (cursor.section == Section.Library || cursor.view != ViewSpec()) {
        val nested = cursor.section == Section.Library
        val text = when {
            !nested -> cursor.view.label
            cursor.view == cursor.base -> cursor.scope
            else -> cursor.scope + "  ·  " + cursor.view.label
        }
        Text(if (nested) "‹  " + session.layout.label(cursor.tab) + "   /   " + text else text,
            Modifier.fillMaxWidth().clickable {
                if (enabled) {
                    session.focus(pane)
                    if (nested) session.back() else session.menus.search()
                }
            }.padding(6.dp), color = c.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (entry == null) {
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val (title, hint) = when {
                    !session.loaded -> "Finding apps…" to ""
                    cursor.inGameHub && cursor.view == cursor.base ->
                        "GameHub" to "Link a Steam game. Open GameHub opens the client only."
                    cursor.inGameNative && cursor.view == cursor.base ->
                        "GameNative" to "Link a game using its Steam app ID or store URL."
                    cursor.section == Section.Library && cursor.view.folder != null && cursor.view == cursor.base ->
                        "Empty collection" to "Select a title, then choose Details → Collections to add it here."
                    cursor.view != ViewSpec() -> "No matches" to "Use Search to adjust the filters."
                    cursor.section == Section.Favorites -> "No favorites yet" to "Choose a title and use the star to keep it here."
                    cursor.section == Section.Collections -> "No collections yet" to "Group titles by hand or save a search."
                    cursor.section == Section.Games || cursor.section == Section.Systems ->
                        "No games yet" to "Add a game folder or give an Android app the Game role in Details."
                    else -> "No titles found" to ""
                }
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (session.loaded) {
                    Text(hint, color = c.quiet, textAlign = TextAlign.Center)
                    val option = session.emptyOption(pane)
                    Box(Modifier.ring(pane == session.nav.owner && session.nav.header == null)) {
                        Chip(option.label, { if (enabled) { session.focus(pane); option.run() } }, primary = true)
                    }
                }
            }
        }
        return
    }
    val target = list.indexOf(entry)
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp)) {
        val directory = cursor.section == Section.Systems || cursor.section == Section.Collections
        val style = session.layout
        val grid = style.measure(maxWidth.value, maxHeight.value, LocalDensity.current.fontScale,
            session.personal?.visible?.density ?: GridDensity.Standard, directory, list.size)
        val columns = grid.columns
        val start = grid.start(target)
        val paged = grid.pageSize > 0
        val visible = if (paged) list.subList(start, minOf(list.size, start + grid.pageSize)) else list
        SideEffect { session.columns[pane] = columns }
        Column {
            if (paged) {
                val page = start / grid.pageSize
                val last = list.lastIndex / grid.pageSize
                Row(Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically) {
                    if (page > 0) Chip("‹", { if (enabled) session.select(pane, list[start - grid.pageSize]) })
                    Text("Page ${page + 1} of ${last + 1}", Modifier.padding(horizontal = 10.dp), color = c.quiet)
                    if (page < last) Chip("›", { if (enabled) session.select(pane, list[start + grid.pageSize]) })
                }
            }
            key(cursor.section, cursor.view, grid, start) {
                val state = if (paged) rememberLazyGridState() else rememberLazyGridState(
                    cursor.position.first.coerceAtMost(list.lastIndex), cursor.position.offset)
                if (!paged) {
                    LaunchedEffect(state) {
                        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
                            .collect { (first, offset) -> if (session.personal?.previewing != true) session.scroll(pane, cursor.section, first, offset) }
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
                                if (session.personal?.previewing != true) session.settleViewport(pane, cursor.section, tiles.map { it.key as String })
                            }
                        }
                    }
                    LaunchedEffect(entry.id, target, columns, list.size, enabled) {
                        if (!enabled && session.personal?.previewing != true) return@LaunchedEffect
                        val layout = snapshotFlow { state.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
                        val tile = layout.visibleItemsInfo.firstOrNull { it.index == target && it.key == entry.id }
                        if (tile == null || tile.offset.y < 0 || tile.offset.y + tile.size.height > layout.viewportEndOffset) {
                            state.scrollToItem(target)
                        }
                    }
                }
                LazyVerticalGrid(GridCells.Fixed(columns), state = state, userScrollEnabled = enabled && !paged,
                    horizontalArrangement = Arrangement.spacedBy(style.gap.dp), verticalArrangement = Arrangement.spacedBy(style.gap.dp)) {
                    items(visible, key = { it.id }) { item ->
                        Tile(session, item, grid, directory, entry == item, session.nav.owner == pane && session.nav.header == null) {
                            if (enabled) {
                                if (item.directory != null) {
                                    session.select(pane, item)
                                    session.play(item)
                                } else if (session.current(pane) == item) session.show(Sheet.Details)
                                else session.select(pane, item)
                            }
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = c.raised)
    // Keep the measured footer so preview and save paginate the same number of rows.
    val styling = LocalStyling.current
    val preview = session.personal?.previewing == true && session.nav.owner == pane
    Box {
        val footer = if (preview) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier
        // Wrapping text must never change the page size as the selection moves.
        val sized = if (session.layout.paging == Paging.Continuous) footer else footer.height(76.dp)
        Row(sized.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!styling.details) Spacer(Modifier.weight(1f))
            else Column(Modifier.weight(1f).heightIn(max = 84.dp).verticalScroll(rememberScrollState()).padding(start = 6.dp)) {
                Text(entry.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                val status = if (entry.available) "${entry.role}  ·  ${target + 1} of ${list.size}" else "Unavailable"
                val caption = entry.directory?.description ?: entry.lastSource?.let { "Last opened · $it  ·  $status" }
                    ?: listOfNotNull(entry.source, entry.file?.main?.path, status).joinToString("  ·  ")
                Text(caption,
                    color = c.quiet, fontSize = 14.sp)
            }
            Row(Modifier.horizontalScroll(rememberScrollState(), enabled = enabled),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val star = if (entry.id in session.favorites) "★" else "☆"
                if (entry.directory == null) Chip(if (styling.hints) "$star  ${session.mapping.star}" else star, { if (enabled) session.toggle(entry) }, selected = true)
                styling.shortcuts(entry.directory != null).forEach { shortcut ->
                    val label = if (shortcut == Shortcut.Details) styling.label(session.mapping.info.name, shortcut.name)
                        else shortcut.name
                    Chip(label, {
                        if (enabled) when (shortcut) {
                            Shortcut.Details -> session.show(Sheet.Details)
                            Shortcut.Search -> session.headerAction(pane, HeaderAction.Search)
                            Shortcut.Settings -> session.headerAction(pane, HeaderAction.Settings)
                        }
                    }, selected = true)
                }
                if (entry.available) {
                    val verb = session.primaryAction(entry, compact = true)
                    Chip(styling.label(session.mapping.confirm.name, verb), { if (enabled) session.play(entry) }, primary = true)
                }
            }
        }
        if (preview) PreviewActions(session, Modifier.matchParentSize(), styling.footerSummary)
    }
}

@Composable
private fun Tile(session: Session, entry: Entry, grid: Grid, directory: Boolean, chosen: Boolean, owner: Boolean, click: () -> Unit) {
    val c = LocalPalette.current
    val favorite = entry.id in session.favorites
    val focused = chosen && owner
    if (focused) {
        val view = LocalView.current
        val observer = view.context.applicationContext as? HomeObserver
        if (observer != null) SideEffect { observer.focused(view, entry.id, session.items(session.nav.owner).size) }
    }
    val style = session.layout
    Box(Modifier.height(grid.tile.dp).ring(focused).clip(RoundedCornerShape(11.dp))
        .background(if (chosen) c.raised else c.surface)
        .semantics {
            if (style.caption == Caption.Off) contentDescription = entry.title
            selected = chosen
            stateDescription = if (focused) "Controller focus" else if (chosen) "Selected" else ""
        }
        .clickable(onClick = click).padding(8.dp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            if (style.caption == Caption.Top) TileCaption(session, entry, directory)
            Box(Modifier.height(grid.image.dp).fillMaxWidth(), Alignment.Center) {
                Icon(entry, grid.image.dp, (grid.image * style.shape.ratio).dp, style.crop)
                if (session.library.sources.size > 1) entry.source?.let { source ->
                    Text(source, Modifier.align(if (style.caption == Caption.Top) Alignment.BottomCenter else Alignment.TopCenter).background(c.surface).padding(horizontal = 3.dp),
                        color = c.quiet, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                }
                if (!entry.available) Text("!", color = c.ring, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomEnd))
                if (favorite) Text("★", color = c.ring, modifier = Modifier.align(Alignment.TopEnd))
                if (chosen) Text("✓", Modifier.align(Alignment.TopStart), color = c.ring)
            }
            if (style.caption == Caption.Bottom) TileCaption(session, entry, directory)
        }
    }
}

@Composable
private fun TileCaption(session: Session, entry: Entry, directory: Boolean) {
    val align = when (session.layout.align) {
        CaptionAlign.Center -> TextAlign.Center
        CaptionAlign.Start -> TextAlign.Start
        CaptionAlign.End -> TextAlign.End
    }
    Text(entry.title, Modifier.fillMaxWidth().padding(vertical = 2.dp), textAlign = align,
        fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 17.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (directory) {
        val card = entry.directory
        val caption = when {
            card == null -> session.library.shelves.catalog(entry)?.let { "Browse $it" } ?: "Open app"
            card.view.system != null -> card.quantity
            else -> card.description
        }
        Text(caption, Modifier.fillMaxWidth(), textAlign = align, fontSize = 12.sp, lineHeight = 15.sp,
            color = LocalPalette.current.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
