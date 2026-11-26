package id.perusahaan.asetga.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.paging.CombinedLoadStates
import androidx.paging.ItemSnapshotList
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Versi ringkas `LazyPagingItems` (paging-compose) untuk desktop: data dimuat per halaman
 * dari Room ketika baris mendekati layar, sehingga daftar puluhan ribu aset tetap ringan.
 */
class PagedItems<T : Any> internal constructor() {
    private val presenter = object : PagingDataPresenter<T>(mainContext = Dispatchers.Main) {
        override suspend fun presentPagingDataEvent(event: PagingDataEvent<T>) {
            snapshot = snapshot()
        }
    }

    var snapshot: ItemSnapshotList<T> by mutableStateOf(presenter.snapshot())
        private set

    var loadState: CombinedLoadStates by mutableStateOf(
        CombinedLoadStates(
            refresh = LoadState.Loading,
            prepend = LoadState.NotLoading(false),
            append = LoadState.NotLoading(false),
            source = LoadStates(LoadState.Loading, LoadState.NotLoading(false), LoadState.NotLoading(false)),
        ),
    )
        private set

    val itemCount: Int get() = snapshot.size

    /** Ambil item ke-[index] dan beri tahu pager (memicu pemuatan halaman berikutnya bila perlu). */
    operator fun get(index: Int): T? {
        presenter[index]
        return snapshot[index]
    }

    fun peek(index: Int): T? = snapshot[index]

    fun refresh() = presenter.refresh()

    internal suspend fun collect(flow: Flow<PagingData<T>>) {
        kotlinx.coroutines.coroutineScope {
            launch { presenter.loadStateFlow.filterNotNull().collect { loadState = it } }
            flow.collectLatest { presenter.collectFrom(it) }
        }
    }
}

@Composable
fun <T : Any> Flow<PagingData<T>>.collectAsPagedItems(): PagedItems<T> {
    val items = remember(this) { PagedItems<T>() }
    LaunchedEffect(items) { items.collect(this@collectAsPagedItems) }
    return items
}
