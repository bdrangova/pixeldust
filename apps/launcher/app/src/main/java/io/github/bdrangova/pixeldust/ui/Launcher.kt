package io.github.bdrangova.pixeldust.ui

import android.view.Window
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import io.github.bdrangova.pixeldust.library.Catalog
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.bdrangova.pixeldust.navigation.Appearance
import io.github.bdrangova.pixeldust.navigation.HeaderAction
import io.github.bdrangova.pixeldust.navigation.Session
import io.github.bdrangova.pixeldust.navigation.Sheet

@Composable
fun Launcher(session: Session, window: Window, secondary: Boolean, catalog: Catalog) {
    val dark = when (session.appearance) {
        Appearance.System -> isSystemInDarkTheme()
        Appearance.Night -> true
        Appearance.Frost -> false
    }
    SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    val c = if (dark) Night else Frost
    val pane = session.nav.pane(secondary, session.dual)
    val owner = session.nav.owner == pane
    val sheet = session.nav.sheet
    CompositionLocalProvider(LocalArt provides session.artwork, LocalCatalog provides catalog, LocalPalette provides c, LocalContentColor provides c.text) {
        key(pane) {
            val enabled = owner || sheet == null
            Column(
                Modifier.fillMaxSize().background(c.canvas).safeDrawingPadding()
                    .alpha(if (enabled) 1f else 0.48f).padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                val detail = session.nav.details(pane)
                val overlay = owner && sheet != null
                Header(session, pane, overlay, enabled)
                Column(Modifier.fillMaxSize().pointerInput(pane) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.any { it.pressed && !it.previousPressed }) session.focus(pane)
                        }
                    }
                }) {
                    if (overlay || detail) {
                        ActionPanel(session, pane, if (owner) sheet else null, enabled)
                    } else {
                        AppGrid(session, pane, enabled)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(session: Session, pane: Int, overlay: Boolean, enabled: Boolean) {
    val c = LocalPalette.current
    val cursor = session.nav.cursors[pane]
    val detail = session.nav.details(pane)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 790.dp * LocalDensity.current.fontScale
        val shortLabels = maxWidth < 900.dp * LocalDensity.current.fontScale
        val iconOnly = compact || session.dual || shortLabels
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), enabled = enabled),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 4.dp)) {
            if (overlay || detail || !compact) Brand(iconOnly)
            if (overlay || detail) {
                val title = when (if (overlay) session.nav.sheet else null) {
                    Sheet.Menu -> session.menus.page?.title.orEmpty()
                    Sheet.Settings -> "Settings"
                    Sheet.Error -> "Unable to open"
                    Sheet.Details -> "Details"
                    null -> "Linked details"
                }
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            if (overlay) {
                Spacer(Modifier.weight(1f))
                Chip("${session.mapping.back}  Back", session::back, selected = true)
            } else {
                val actions = session.nav.headerActions(pane, session.dual)
                actions.forEach { action ->
                    if (action == HeaderAction.Search || (detail && action == HeaderAction.Switch)) {
                        Spacer(Modifier.weight(1f))
                    }
                    val label = when (action) {
                        HeaderAction.New -> if (cursor.inGameNative || cursor.inGameHub) "+ Link" else "+ New"
                        HeaderAction.Switch -> when {
                            !enabled -> "In use"
                            compact -> "⇄"
                            shortLabels -> "Switch"
                            else -> "Select  ⇄  Switch"
                        }
                        HeaderAction.Settings -> when {
                            compact -> "⚙"
                            shortLabels -> "Settings"
                            else -> "Start  ·  Settings"
                        }
                        else -> action.name
                    }
                    HeaderButton(session, pane, action, label, compact, primary = cursor.tab == action.tab,
                        selected = action == HeaderAction.Switch && pane == session.nav.owner)
                }
            }
        }
    }
    HorizontalDivider(color = c.raised)
}

@Composable
private fun HeaderButton(
    session: Session, pane: Int, action: HeaderAction, label: String, compact: Boolean,
    primary: Boolean = false, selected: Boolean = false,
) {
    val focused = session.nav.owner == pane && session.nav.header == action
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(focused, primary, session.nav.header) {
        if (focused || (primary && session.nav.header == null)) bringIntoView.bringIntoView()
    }
    Box(Modifier.bringIntoViewRequester(bringIntoView).ring(focused, compact)) {
        val click = { session.headerAction(pane, action) }
        if (action == HeaderAction.Search) {
            val ink = LocalPalette.current.text
            Canvas(Modifier.size(48.dp).semantics { contentDescription = "Search & filter" }.clickable(onClick = click)) {
                drawCircle(ink, 7.dp.toPx(), center - Offset(2.dp.toPx(), 2.dp.toPx()),
                    style = Stroke(2.dp.toPx()))
                drawLine(ink, center * 1.12f, center * 1.4f, 2.dp.toPx())
            }
        } else {
            Box(Modifier.semantics { contentDescription = action.name }) {
                Chip(label, click, selected, primary, compact)
            }
        }
    }
}
