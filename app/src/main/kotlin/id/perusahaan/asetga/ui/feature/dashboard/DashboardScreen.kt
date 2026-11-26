package id.perusahaan.asetga.ui.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.domain.model.ActionKind
import id.perusahaan.asetga.domain.model.ActionTarget
import id.perusahaan.asetga.domain.model.ChartBar
import id.perusahaan.asetga.domain.model.DashboardSummary
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.LocalNavigator
import id.perusahaan.asetga.ui.navigation.Screen
import id.perusahaan.asetga.ui.theme.AppTheme
import id.perusahaan.asetga.util.Fmt

@Composable
fun DashboardScreen() {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val flow = remember(c) { c.dashboard.observeSummary() }
    val summary by flow.collectAsStateWithLifecycle(DashboardSummary())
    val status = AppTheme.status

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Dashboard", style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Tile("Total aset aktif", Fmt.number(summary.totalAssets.toLong()), Modifier.weight(1f))
            Tile("Nilai perolehan", Fmt.rupiah(summary.totalCost), Modifier.weight(1f))
            Tile("Nilai buku saat ini", Fmt.rupiah(summary.totalBookValue), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Tile("Aset rusak", summary.damaged.toString(), Modifier.weight(1f), accent = status.danger.takeIf { summary.damaged > 0 })
            Tile("Garansi segera habis", summary.warrantyExpiring.toString(), Modifier.weight(1f), accent = status.warning.takeIf { summary.warrantyExpiring > 0 })
            Tile("Servis terlambat", summary.serviceOverdue.toString(), Modifier.weight(1f), accent = status.danger.takeIf { summary.serviceOverdue > 0 })
            Tile("Servis jatuh tempo", summary.serviceDueSoon.toString(), Modifier.weight(1f), accent = status.warning.takeIf { summary.serviceDueSoon > 0 })
            Tile("Stok perlu reorder", summary.reorderItems.toString(), Modifier.weight(1f), accent = status.warning.takeIf { summary.reorderItems > 0 })
            Tile("Polis segera berakhir", summary.policiesExpiring.toString(), Modifier.weight(1f), accent = status.warning.takeIf { summary.policiesExpiring > 0 })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Panel("Aset per kategori", Modifier.weight(1f)) { Bars(summary.byCategory) }
            Panel("Aset per kondisi", Modifier.weight(1f)) { Bars(summary.byCondition) }
        }
        Panel("Perlu tindakan", Modifier.fillMaxWidth()) {
            if (summary.actions.isEmpty()) {
                Text("Tidak ada yang perlu ditindaklanjuti. 👍", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            summary.actions.forEachIndexed { i, a ->
                if (i > 0) HorizontalDivider()
                val color = when (a.kind) {
                    ActionKind.SERVICE_OVERDUE, ActionKind.DAMAGED -> status.danger
                    else -> status.warning
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = a.target is ActionTarget.AssetTarget) {
                            (a.target as? ActionTarget.AssetTarget)?.let { nav.push(Screen.AssetDetail(it.assetId)) }
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(4.dp).height(36.dp).background(color, RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a.kind.label} · ${a.subtitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    a.date?.let { Text(Fmt.date(it), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier, accent: Color? = null) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = accent ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Panel(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** Diagram batang horizontal sederhana dengan nilai di ujung batang. */
@Composable
private fun Bars(bars: List<ChartBar>) {
    if (bars.isEmpty()) {
        Text("Belum ada data", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val max = bars.maxOf { it.value }.coerceAtLeast(1)
    bars.forEach { b ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(b.label, Modifier.width(160.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).height(18.dp)) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(b.value.toFloat() / max)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
                )
            }
            Text(Fmt.number(b.value.toLong()), Modifier.width(56.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
