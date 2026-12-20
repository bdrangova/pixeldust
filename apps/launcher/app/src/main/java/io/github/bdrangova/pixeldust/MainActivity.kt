package io.github.bdrangova.pixeldust

import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val manager = getSystemService(DisplayManager::class.java)
        setContent {
            val screens by observeScreens(manager)
            DisplayCheck(screens)
        }
    }
}

@Composable
private fun observeScreens(manager: DisplayManager) = produceState(emptyList<DisplayInfo>(), manager) {
    fun refresh() {
        value = manager.displays.map {
            DisplayInfo(it.displayId, it.mode.physicalWidth, it.mode.physicalHeight)
        }.primaryFirst(Display.DEFAULT_DISPLAY)
    }
    val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = refresh()
        override fun onDisplayChanged(id: Int) = refresh()
        override fun onDisplayRemoved(id: Int) = refresh()
    }
    manager.registerDisplayListener(listener, null)
    refresh()
    awaitDispose { manager.unregisterDisplayListener(listener) }
}

@Composable
private fun DisplayCheck(screens: List<DisplayInfo>) {
    val dark = isSystemInDarkTheme()
    val canvas = if (dark) Color(0xFF090A25) else Color(0xFFEFEDFF)
    val panel = if (dark) Color(0xFF1B1E50) else Color(0xFFFCFBFF)
    val ink = if (dark) Color(0xFFF0EFFF) else Color(0xFF191843)
    val accent = if (dark) Color(0xFF73EBFF) else Color(0xFF5943BF)
    Box(Modifier.fillMaxSize().background(canvas).safeDrawingPadding(), Alignment.Center) {
        Column(
            Modifier.widthIn(max = 540.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.spark), null, Modifier.size(56.dp))
                Column(Modifier.padding(start = 16.dp)) {
                    Text(stringResource(R.string.build_type), color = accent, style = MaterialTheme.typography.labelMedium)
                    Text(stringResource(R.string.app_name), color = ink, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                }
            }
            Text(stringResource(R.string.diagnostics), color = ink, style = MaterialTheme.typography.titleLarge)
            screens.forEachIndexed { index, screen ->
                Row(
                    Modifier.fillMaxWidth().background(panel, MaterialTheme.shapes.medium).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val label = if (screen.id == Display.DEFAULT_DISPLAY) stringResource(R.string.primary)
                                else stringResource(R.string.secondary, index)
                    Text(label, color = ink, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.resolution, screen.width, screen.height), color = accent)
                }
            }
            Text(stringResource(R.string.hint), color = ink, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
