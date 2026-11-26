package id.perusahaan.asetga.ui.feature.audit

import androidx.compose.foundation.VerticalScrollbar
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.perusahaan.asetga.domain.model.AuditEntityType
import id.perusahaan.asetga.ui.components.ChangeList
import id.perusahaan.asetga.ui.components.collectAsPagedItems
import id.perusahaan.asetga.ui.feature.asset.FilterMenu
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.util.Fmt

@Composable
fun AuditLogScreen() {
    val c = LocalContainer.current
    var type by remember { mutableStateOf<AuditEntityType?>(null) }
    var query by remember { mutableStateOf("") }
    val flow = remember(c, type, query) { c.audit.paging(type, query.trim()) }
    val items = flow.collectAsPagedItems()

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Audit log", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            FilterMenu("Jenis", AuditEntityType.entries, type, { it.label }) { type = it }
            OutlinedTextField(
                query, { query = it }, placeholder = { Text("Cari ringkasan / pengguna") },
                leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, modifier = Modifier.width(320.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxSize()) {
            val state = rememberLazyListState()
            Box {
                LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = state) {
                    items(items.itemCount, key = { i -> items.peek(i)?.id ?: "p$i" }) { i ->
                        val e = items[i]
                        if (e != null) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(
                                    "${Fmt.dateTime(e.timestamp)} · ${e.userName} · ${e.entityType.label} · ${e.action.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(e.summary)
                                if (e.changes.isNotEmpty()) ChangeList(e.changes)
                            }
                        } else {
                            Spacer(Modifier.height(56.dp))
                        }
                        HorizontalDivider()
                    }
                }
                VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
        }
    }
}
