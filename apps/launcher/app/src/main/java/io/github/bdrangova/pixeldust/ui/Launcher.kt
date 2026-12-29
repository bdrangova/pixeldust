package io.github.bdrangova.pixeldust.ui

import android.view.Window
import io.github.bdrangova.pixeldust.personalization.Edge
import io.github.bdrangova.pixeldust.personalization.HeaderStyle
import io.github.bdrangova.pixeldust.personalization.Styling
import io.github.bdrangova.pixeldust.personalization.Lettering
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import io.github.bdrangova.pixeldust.personalization.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    val personal = session.personal
    val preview = personal?.previewing == true
    val dark = when (personal?.visible?.palette ?: session.appearance) {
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
    val base = if (dark) Night else Frost
    val pane = session.nav.pane(secondary, session.dual)
    val owner = session.nav.owner == pane
    val sheet = session.nav.sheet
    val wall = personal?.visible?.wall(personal.targets(pane), if (secondary) Screen.Companion else Screen.Main)
    val decorated = wall != null && wall != "Plain" && (sheet == null || preview)
    // Recovery, settings and modal actions always use the built-in controls.
    val style = if (sheet == null || preview) personal?.visible?.styling ?: Styling() else Styling()
    val font = when (style.font) {
        Lettering.System -> LocalTextStyle.current.fontFamily
        Lettering.Serif -> FontFamily.Serif
        Lettering.Mono -> FontFamily.Monospace
    }
    val c = if (decorated) base.copy(surface = base.surface.copy(alpha = style.panels.alpha)) else base
    CompositionLocalProvider(
        LocalPersonal provides personal, LocalStyling provides style,
        LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = font),
        LocalArt provides session.artwork, LocalCatalog provides catalog, LocalPalette provides c, LocalContentColor provides c.text) {
        key(pane) {
            val enabled = !preview && (owner || sheet == null)
            Box(Modifier.fillMaxSize().background(c.canvas)) {
                if (decorated) key(wall) {
                    Wallpaper(wall, personal, c, dark)
                }
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().consoleFrame()
                        .alpha(if (enabled || preview) 1f else 0.48f).padding(horizontal = style.spacing.horizontal.dp, vertical = 4.dp),
                ) {
                    val detail = session.nav.details(pane)
                    val overlay = !preview && owner && sheet != null
                    val edge = if (overlay || detail) Edge.Top else session.layout.edge
                    if (edge == Edge.Top) Header(session, pane, overlay, enabled)
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        if (edge == Edge.Left) Rail(session, pane, enabled)
                        Column(Modifier.weight(1f).fillMaxHeight().pointerInput(pane) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.changes.any { it.pressed && !it.previousPressed }) session.focus(pane)
                                }
                            }
                        }) {
                            if (overlay || detail) ActionPanel(session, pane, if (overlay) sheet else null, enabled)
                            else AppGrid(session, pane, enabled)
                        }
                        if (edge == Edge.Right) Rail(session, pane, enabled)
                    }
                    if (edge == Edge.Bottom) Header(session, pane, overlay, enabled)
                    if (preview && owner && (detail || session.current(pane) == null)) PreviewActions(session)
                }
            }
        }
    }
}

@Composable
private fun Rail(session: Session, pane: Int, enabled: Boolean) {
    val cursor = session.displayNav.cursors[pane]
    Column(Modifier.width(108.dp).fillMaxHeight().headerPanel().verticalScroll(rememberScrollState(), enabled = enabled),
        horizontalAlignment = Alignment.CenterHorizontally) {
        session.displayNav.headerActions(pane, session.dual, session.layout.tabs).forEach { action ->
            val label = when (action) {
                HeaderAction.New -> if (cursor.inGameNative || cursor.inGameHub) "+ Link" else "+ New"
                HeaderAction.Switch -> if (enabled) "Switch" else "In use"
                else -> action.tab?.let(session.layout::label) ?: action.name
            }
            HeaderButton(session, pane, action, label, compact = true, primary = cursor.tab == action.tab,
                selected = action == HeaderAction.Switch && pane == session.nav.owner)
        }
    }
}

@Composable
private fun Header(session: Session, pane: Int, overlay: Boolean, enabled: Boolean) {
    val c = LocalPalette.current
    val cursor = session.displayNav.cursors[pane]
    val detail = session.nav.details(pane)
    val style = LocalStyling.current
    BoxWithConstraints(Modifier.fillMaxWidth().headerPanel()) {
        val compact = maxWidth < 790.dp * LocalDensity.current.fontScale
        val shortLabels = maxWidth < 900.dp * LocalDensity.current.fontScale
        val iconOnly = compact || session.dual || shortLabels
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), enabled = enabled),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 4.dp)) {
            if (style.header != HeaderStyle.Minimal && (overlay || detail || !compact)) Brand(iconOnly)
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
                val actions = session.displayNav.headerActions(pane, session.dual, session.layout.tabs)
                actions.forEach { action ->
                    if (action == HeaderAction.Search || (detail && action == HeaderAction.Switch)) {
                        Spacer(Modifier.weight(1f))
                    }
                    val label = when (action) {
                        HeaderAction.New -> if (cursor.inGameNative || cursor.inGameHub) "+ Link" else "+ New"
                        HeaderAction.Switch -> when {
                            !enabled -> "In use"
                            compact -> "⇄"
                            shortLabels || !style.hints -> "Switch"
                            else -> "Select  ⇄  Switch"
                        }
                        HeaderAction.Settings -> when {
                            compact -> "⚙"
                            shortLabels || !style.hints -> "Settings"
                            else -> "Start  ·  Settings"
                        }
                        else -> action.tab?.let(session.layout::label) ?: action.name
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
            Box(Modifier.semantics { contentDescription = if (action.tab != null) label else action.name }) {
                Chip(label, click, selected, primary, compact)
            }
        }
    }
}

@Composable
private fun Wallpaper(
    wall: String,
    personal: io.github.bdrangova.pixeldust.personalization.Personalization,
    palette: Palette,
    dark: Boolean,
) {
    val gradient = when (wall) {
        "Aurora" -> listOf(0xFF126675, 0xFF4F46C9, 0xFFDE89F8)
        "Sunset" -> listOf(0xFFFFC45B, 0xFFF56578, 0xFF5929A3)
        else -> null
    }
    if (gradient != null) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(gradient.map { Color(it) })))
    } else {
        val bitmap by produceState<android.graphics.Bitmap?>(null) {
            value = withContext(Dispatchers.IO) { personal.load(wall) }
        }
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
    Box(Modifier.fillMaxSize().background(palette.canvas.copy(alpha = if (dark) 0.61f else 0.72f)))
}

@Composable
internal fun PreviewActions(session: Session, modifier: Modifier = Modifier, summary: String? = null) {
    val personal = session.personal ?: return
    CompositionLocalProvider(LocalStyling provides Styling(), LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = FontFamily.Default)) {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text("Preview", fontWeight = FontWeight.Bold)
                if (summary != null) Text(summary, fontSize = 13.sp, lineHeight = 16.sp)
            }
            Chip("${session.mapping.back}  Edit", session::back, selected = true)
            Chip("${session.mapping.confirm}  Save", personal::savePreview, primary = true)
        }
    }
}
