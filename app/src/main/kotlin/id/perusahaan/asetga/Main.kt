package id.perusahaan.asetga

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.data.file.CrashLog
import id.perusahaan.asetga.ui.AppRoot
import id.perusahaan.asetga.ui.AppIcon

fun main() {
    val paths = AppPaths.default()
    paths.ensureDirs()
    CrashLog.install(paths)
    application {
        val state = rememberWindowState(
            size = DpSize(1360.dp, 860.dp),
            position = WindowPosition.Aligned(androidx.compose.ui.Alignment.Center),
            placement = WindowPlacement.Floating,
        )
        Window(
            onCloseRequest = ::exitApplication,
            state = state,
            title = "Aset GA",
            icon = AppIcon.painter(),
        ) {
            window.minimumSize = java.awt.Dimension(1024, 680)
            AppRoot(paths, minimized = state.isMinimized)
        }
    }
}
