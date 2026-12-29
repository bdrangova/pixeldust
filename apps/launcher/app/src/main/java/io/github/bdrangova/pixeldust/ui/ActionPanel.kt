package io.github.bdrangova.pixeldust.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import io.github.bdrangova.pixeldust.navigation.Session
import io.github.bdrangova.pixeldust.navigation.Sheet

@Composable
internal fun ColumnScope.ActionPanel(session: Session, pane: Int, sheet: Sheet?, enabled: Boolean) {
    val c = LocalPalette.current
    val entry = session.current(session.nav.browser(pane))
    val showSummary = sheet != null || LocalStyling.current.details
    val showEntry = sheet == Sheet.Details || sheet == null
    val options = if (showEntry) session.entryOptions(entry) else session.options()
    if (sheet == Sheet.Menu) session.menus.page?.gallery?.let { gallery ->
        key(gallery) { ArtworkGrid(session, gallery, options, enabled) }
        return
    }
    val state = rememberLazyListState()
    val owner = session.nav.owner == pane
    LaunchedEffect(session.nav.row, owner, sheet, session.menus.page) {
        if (owner && session.nav.row == 0) state.scrollToItem(0)
        else if (owner) state.scrollToItem(session.nav.row + 1)
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), state = state,
        userScrollEnabled = enabled, horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            if (showEntry && entry != null) {
                Row(Modifier.widthIn(max = 610.dp).fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(entry, 86.dp)
                    Column {
                        Text(entry.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        if (showSummary) Text(session.detailSubtitle(entry),
                            color = c.quiet, fontSize = 14.sp)
                    }
                }
            } else {
                if (sheet == Sheet.Menu && session.menus.page?.title == "Preview artwork") {
                    session.artwork?.preview?.let {
                        Image(it.asImageBitmap(), "Cover preview", Modifier.size(124.dp).artBackdrop(it))
                    }
                }
                Text(when (sheet) {
                    Sheet.Menu -> session.menus.page?.hint.orEmpty()
                    Sheet.Error -> session.error
                    Sheet.Settings -> "D-pad moves  ·  ${session.mapping.confirm} changes a setting  ·  ${session.mapping.back} returns to the library"
                    else -> "Choose a title in the library"
                }, Modifier.padding(12.dp), color = c.quiet)
            }
        }
        itemsIndexed(options) { index, option ->
            Row(Modifier.widthIn(max = 610.dp).fillMaxWidth().ring(owner && session.nav.header == null && index == session.nav.row)
                .clip(RoundedCornerShape(11.dp)).background(c.surface)
                .clickable { if (enabled) session.choose(index) }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(option.label, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(option.value.ifEmpty { "›" }, Modifier.widthIn(max = 210.dp), color = c.ring, fontWeight = FontWeight.Bold)
            }
        }
    }
}
