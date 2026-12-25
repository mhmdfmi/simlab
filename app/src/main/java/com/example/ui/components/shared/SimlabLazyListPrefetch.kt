package com.example.ui.components.shared

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutPrefetchState
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

const val SIMLAB_DEFAULT_PREFETCH_AHEAD_COUNT = 5
const val SIMLAB_DEFAULT_PREFETCH_BEHIND_COUNT = 2

/**
 * Menghitung daftar indeks item di luar layar yang perlu di-pra-render (bounded window)
 * tanpa merender seluruh koleksi.
 *
 * Saat berada di awal daftar (mis. kartu 1 terlihat) atau saat menggulung ke bawah,
 * hingga [aheadCount] (default 5) item di bawah item terakhir yang terlihat diprioritaskan.
 */
internal fun computePrefetchIndices(
    firstVisibleIndex: Int,
    lastVisibleIndex: Int,
    totalItemsCount: Int,
    aheadCount: Int = SIMLAB_DEFAULT_PREFETCH_AHEAD_COUNT,
    behindCount: Int = SIMLAB_DEFAULT_PREFETCH_BEHIND_COUNT,
    scrollingForward: Boolean = true
): List<Int> {
    if (totalItemsCount <= 0 || firstVisibleIndex < 0 || lastVisibleIndex < firstVisibleIndex) {
        return emptyList()
    }
    val safeAhead = aheadCount.coerceAtLeast(0)
    val safeBehind = behindCount.coerceAtLeast(0)
    val clampedLast = lastVisibleIndex.coerceAtMost(totalItemsCount - 1)
    val clampedFirst = firstVisibleIndex.coerceIn(0, clampedLast)

    val aheadStart = clampedLast + 1
    val aheadEnd = (clampedLast + safeAhead).coerceAtMost(totalItemsCount - 1)
    val ahead = if (safeAhead > 0 && aheadStart <= aheadEnd) {
        (aheadStart..aheadEnd).toList()
    } else {
        emptyList()
    }

    val behindStart = clampedFirst - 1
    val behindEnd = (clampedFirst - safeBehind).coerceAtLeast(0)
    val behind = if (safeBehind > 0 && behindStart >= behindEnd) {
        (behindStart downTo behindEnd).toList()
    } else {
        emptyList()
    }

    return if (scrollingForward) ahead + behind else behind + ahead
}

@OptIn(ExperimentalFoundationApi::class)
private class SimlabLookaheadPrefetchStrategy(
    private val aheadCount: Int,
    private val behindCount: Int
) : LazyListPrefetchStrategy {

    private val activeHandles = LinkedHashMap<Int, LazyLayoutPrefetchState.PrefetchHandle>()
    private var lastScrollingForward: Boolean = true

    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) {
        if (delta != 0f) {
            lastScrollingForward = delta < 0f
        }
        updatePrefetchWindow(layoutInfo, scrollingForward = lastScrollingForward)
    }

    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) {
        updatePrefetchWindow(layoutInfo, scrollingForward = lastScrollingForward)
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
        val count = aheadCount.coerceAtLeast(1)
        repeat(count) { offset ->
            schedulePrefetch(firstVisibleItemIndex + offset)
        }
    }

    private fun LazyListPrefetchScope.updatePrefetchWindow(
        layoutInfo: LazyListLayoutInfo,
        scrollingForward: Boolean
    ) {
        val visibleItems = layoutInfo.visibleItemsInfo
        if (visibleItems.isEmpty() || layoutInfo.totalItemsCount <= 0) {
            cancelAllHandles()
            return
        }

        val desiredIndices = computePrefetchIndices(
            firstVisibleIndex = visibleItems.first().index,
            lastVisibleIndex = visibleItems.last().index,
            totalItemsCount = layoutInfo.totalItemsCount,
            aheadCount = aheadCount,
            behindCount = behindCount,
            scrollingForward = scrollingForward
        )
        val desiredSet = desiredIndices.toHashSet()

        val iterator = activeHandles.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in desiredSet) {
                entry.value.cancel()
                iterator.remove()
            }
        }

        for (index in desiredIndices) {
            if (index !in activeHandles) {
                activeHandles[index] = schedulePrefetch(index)
            }
        }
    }

    private fun cancelAllHandles() {
        activeHandles.values.forEach { it.cancel() }
        activeHandles.clear()
    }
}

/**
 * Membuat [LazyListState] dengan buffer pra-render terkendali (default 5 item ke depan,
 * 2 item ke belakang) agar scroll kartu/tabel tetap mulus tanpa merender seluruh daftar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberSimlabLookaheadLazyListState(
    prefetchAheadCount: Int = SIMLAB_DEFAULT_PREFETCH_AHEAD_COUNT,
    prefetchBehindCount: Int = SIMLAB_DEFAULT_PREFETCH_BEHIND_COUNT
): LazyListState {
    val strategy = remember(prefetchAheadCount, prefetchBehindCount) {
        SimlabLookaheadPrefetchStrategy(
            aheadCount = prefetchAheadCount,
            behindCount = prefetchBehindCount
        )
    }
    return rememberLazyListState(prefetchStrategy = strategy)
}
