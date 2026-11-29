package party.maigo.music.core.designsystem.component

import android.annotation.SuppressLint
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot

/**
 * `LazyListState` of a horizontal carousel that stays at its start when the data changes there. A `LazyRow` keeps
 * the item it showed first by key, so an item inserted at the front by a refresh would sit scrolled off to the
 * left. When [firstKey] (key of the first item, null when empty) changes while the row was at its very start
 * (index 0, offset 0), the row is put back at the start; a row the user had scrolled keeps its position.
 * The last key is remembered, not saved: a row that leaves the composition and returns compares against the
 * [firstKey] it is given then.
 */
@Composable
fun rememberStartAnchoredLazyListState(firstKey: Any?): LazyListState {
    val state = rememberLazyListState()
    val lastKey = remember { arrayOf(firstKey) }

    // Read before this frame's layout, so it still describes the previous data; no subscription to scrolling
    // (lint cannot see that withoutReadObservation keeps the scroll position out of the composition's reads).
    @SuppressLint("FrequentlyChangingValue")
    val wasAtStart = Snapshot.withoutReadObservation {
        state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0
    }
    SideEffect {
        if (lastKey[0] != firstKey) {
            lastKey[0] = firstKey
            if (wasAtStart) state.requestScrollToItem(0)
        }
    }
    return state
}
