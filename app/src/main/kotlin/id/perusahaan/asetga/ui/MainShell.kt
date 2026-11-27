package id.perusahaan.asetga.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Inventory
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import id.perusahaan.asetga.data.file.ShareHelper
import id.perusahaan.asetga.ui.navigation.FeatureScreen
import id.perusahaan.asetga.ui.navigation.LocalCanGoBack
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.perusahaan.asetga.domain.model.User
import id.perusahaan.asetga.ui.feature.asset.AssetDetailScreen
import id.perusahaan.asetga.ui.feature.asset.AssetFormScreen
import id.perusahaan.asetga.ui.feature.asset.AssetListScreen
import id.perusahaan.asetga.ui.feature.audit.AuditLogScreen
import id.perusahaan.asetga.ui.feature.backup.BackupScreen
import id.perusahaan.asetga.ui.feature.dashboard.DashboardScreen
import id.perusahaan.asetga.ui.feature.master.MasterScreen
import id.perusahaan.asetga.ui.feature.settings.SettingsScreen
import id.perusahaan.asetga.ui.feature.users.UsersScreen
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.LocalNavigator
import id.perusahaan.asetga.ui.navigation.LocalSnackbar
import id.perusahaan.asetga.ui.navigation.Navigator
import id.perusahaan.asetga.ui.navigation.Screen
import kotlinx.coroutines.launch

private data class NavEntry(val screen: Screen, val label: String, val icon: ImageVector, val matches: (Screen) -> Boolean)

@Composable
fun MainShell(user: User, start: Screen = Screen.Dashboard) {
    val navigator = remember(user.id) { Navigator(start) }
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val entries = buildList {
        add(NavEntry(Screen.Dashboard, "Dashboard", Icons.Outlined.Dashboard) { it == Screen.Dashboard })
        add(NavEntry(Screen.Assets, "Aset", Icons.Outlined.Inventory2) { it is Screen.Assets || it is Screen.AssetDetail || it is Screen.AssetForm })
        add(NavEntry(Screen.Services, "Servis & perawatan", Icons.Outlined.Build) { it == Screen.Services || it is Screen.ServiceForm || it is Screen.Mutation })
        add(NavEntry(Screen.Stock, "Stok barang", Icons.Outlined.Inventory) { it == Screen.Stock || it is Screen.ItemDetail || it is Screen.ItemForm })
        add(NavEntry(Screen.Opname, "Stock opname", Icons.Outlined.TaskAlt) { it == Screen.Opname || it is Screen.OpnameSession || it is Screen.OpnameAssetPicker })
        add(NavEntry(Screen.Insurance, "Asuransi", Icons.Outlined.Shield) {
            it == Screen.Insurance || it is Screen.PolicyDetail || it is Screen.PolicyForm || it is Screen.InsuranceAssetPicker
        })
        add(NavEntry(Screen.Master(), "Master data", Icons.Outlined.Category) { it is Screen.Master })
        if (user.role.canManageUsers) add(NavEntry(Screen.Users, "Pengguna & peran", Icons.Outlined.Group) { it == Screen.Users })
        add(NavEntry(Screen.AuditLog, "Audit log", Icons.Outlined.History) { it == Screen.AuditLog })
        add(NavEntry(Screen.ImportExport, "Import & export", Icons.Outlined.ImportExport) { it == Screen.ImportExport })
        add(NavEntry(Screen.Sync, "Sinkron Wi-Fi", Icons.Outlined.Wifi) { it == Screen.Sync })
        add(NavEntry(Screen.Backup, "Backup & restore", Icons.Outlined.Backup) { it == Screen.Backup })
        add(NavEntry(Screen.Settings, "Pengaturan", Icons.Outlined.Settings) { it == Screen.Settings })
    }

    val show = rememberShowMessage()
    // Server sinkron Wi-Fi menyala otomatis bila terakhir dibiarkan menyala.
    LaunchedEffect(c) { c.sync.autoStart() }
    DisposableEffect(show) {
        ShareHelper.onMessage = show
        onDispose { ShareHelper.onMessage = {} }
    }
    // Pesan titipan (mis. "Mutasi dicatat") ditampilkan di layar tujuan bila layar itu tidak menampilkannya sendiri.
    LaunchedEffect(navigator.current, navigator.pendingMessage) {
        val msg = navigator.pendingMessage
        val s = navigator.current
        if (msg != null && s !is Screen.OpnameSession && s !is Screen.PolicyDetail) {
            navigator.pendingMessage = null
            show(msg)
        }
    }

    CompositionLocalProvider(LocalNavigator provides navigator, LocalCanGoBack provides navigator.canGoBack) {
        Row(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.width(248.dp).fillMaxHeight()) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(36.dp)) { AppIcon.drawIcon(this) }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Aset GA", style = MaterialTheme.typography.titleMedium)
                            Text("Desktop", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    entries.forEach { e ->
                        NavigationDrawerItem(
                            label = { Text(e.label) },
                            icon = { Icon(e.icon, null) },
                            selected = e.matches(navigator.current),
                            onClick = { navigator.root(e.screen) },
                            colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.padding(vertical = 1.dp).height(48.dp),
                        )
                    }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(user.fullName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(user.role.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconTip("Kunci aplikasi", Icons.Outlined.Lock) { c.session.lockNow() }
                        IconTip("Keluar", Icons.AutoMirrored.Outlined.Logout) {
                            scope.launch {
                                c.settings.setLastUserId(null)
                                c.session.logout()
                            }
                        }
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(LocalSnackbar.current) },
                containerColor = MaterialTheme.colorScheme.background,
            ) { padding ->
                Box(Modifier.padding(padding).fillMaxSize()) {
                    when (val s = navigator.current) {
                        Screen.Dashboard -> DashboardScreen()
                        Screen.Assets -> AssetListScreen()
                        is Screen.AssetDetail -> AssetDetailScreen(s.id)
                        is Screen.AssetForm -> AssetFormScreen(s.id)
                        is Screen.Master -> MasterScreen(s.type)
                        Screen.Users -> UsersScreen()
                        Screen.AuditLog -> AuditLogScreen()
                        Screen.Backup -> BackupScreen()
                        Screen.Settings -> SettingsScreen()
                        // Layar hasil port Android dibatasi lebarnya agar nyaman dibaca di layar lebar.
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 1100.dp).fillMaxSize()) { FeatureScreen(s) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IconTip(text: String, icon: ImageVector, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = text) }
    }
}

/** Snackbar singkat dari mana saja. */
@Composable
fun rememberShowMessage(): (String) -> Unit {
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    return remember(snackbar) { { msg: String -> scope.launch { snackbar.showSnackbar(msg) }; Unit } }
}
