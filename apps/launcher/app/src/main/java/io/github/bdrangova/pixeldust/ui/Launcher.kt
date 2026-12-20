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
import io.github.bdrangova.pixeldust.library.Section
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
    CompositionLocalProvider(LocalCatalog provides catalog, LocalPalette provides c, LocalContentColor provides c.text) {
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
        val compact = maxWidth < 635.dp || LocalDensity.current.fontScale > 1.15f
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), enabled = enabled),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Brand(compact || session.dual)
            if (overlay || detail) {
                val title = when (if (overlay) session.nav.sheet else null) {
                    Sheet.Menu -> session.menus.page?.title.orEmpty()
                    Sheet.Settings -> "Settings"
                    Sheet.Error -> "Unable to open"
                    Sheet.Details -> if (session.active()?.file == null) "App details" else "Game details"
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
                    if (action == HeaderAction.Switch || (action == HeaderAction.Settings && !session.dual)) {
                        Spacer(Modifier.weight(1f))
                    }
                    when (action) {
                        HeaderAction.Library -> HeaderButton(session, pane, action, "Library", primary = cursor.section == Section.Library)
                        HeaderAction.Apps -> HeaderButton(session, pane, action, "Apps", primary = cursor.section == Section.Apps)
                        HeaderAction.Favorites -> HeaderButton(session, pane, action, "Favorites", primary = cursor.section == Section.Favorites)
                        HeaderAction.Switch -> HeaderButton(session, pane, action, if (!enabled) "In use" else if (compact) "Switch" else "Select  ⇄  Switch",
                            selected = pane == session.nav.owner)
                        HeaderAction.Settings -> HeaderButton(session, pane, action, if (compact) "Settings" else "Start  ·  Settings")
                    }
                }
            }
        }
    }
    HorizontalDivider(color = c.raised)
}

@Composable
private fun HeaderButton(
    session: Session, pane: Int, action: HeaderAction, label: String,
    primary: Boolean = false, selected: Boolean = false,
) {
    val focused = session.nav.owner == pane && session.nav.header == action
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) { if (focused) bringIntoView.bringIntoView() }
    Box(Modifier.bringIntoViewRequester(bringIntoView).ring(focused)) {
        Chip(label, { session.headerAction(pane, action) }, selected, primary)
    }
}
