package com.codeoxy.kicktv.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Keeps a grid's D-pad entry point across leaving and coming back.
 *
 * Two problems it solves, both of them from requesting focus on the first
 * card every time the screen composes. Coming back from a stream threw the
 * user to the top of the list. Worse, the grid restores its scroll position
 * on the way back, so the first card is usually not composed at all: the
 * request then fails silently and *nothing* is focused, which leaves the
 * remote with nowhere to move from — the one thing every screen has to
 * avoid.
 *
 * The remembered index is saveable, so it survives the screen being torn
 * down while its back stack entry lives on.
 */
@Stable
class GridFocusState internal constructor(
    private val focusedIndex: MutableIntState,
    private val remembered: FocusRequester,
    private val first: FocusRequester,
) {
    /**
     * Attach to every item. It both records where focus is and marks the one
     * card the screen will return to.
     */
    fun itemModifier(index: Int, itemCount: Int): Modifier {
        val target = targetIndex(itemCount)
        return Modifier
            .onFocusChanged { if (it.isFocused) focusedIndex.intValue = index }
            .then(if (index == target) Modifier.focusRequester(remembered) else Modifier)
            .then(if (index == 0 && target != 0) Modifier.focusRequester(first) else Modifier)
    }

    /**
     * Puts focus back where the user left it. Falls back to the first card:
     * the remembered one can be gone entirely after a refresh reorders a
     * live feed.
     */
    fun restore() {
        if (runCatching { remembered.requestFocus() }.isSuccess) return
        runCatching { first.requestFocus() }
    }

    /**
     * Sends focus to the first card, for an explicit refresh where landing
     * back at the top is what the user asked for (unlike a background refresh,
     * which must leave focus where it is). Index 0 always carries exactly one
     * of the two requesters — `first` when focus is remembered elsewhere,
     * `remembered` when it is already the top — so try one, then the other.
     * The landing card's own onFocusChanged then resets the remembered index.
     */
    fun focusFirst() {
        if (runCatching { first.requestFocus() }.isSuccess) return
        runCatching { remembered.requestFocus() }
    }

    private fun targetIndex(itemCount: Int): Int =
        focusedIndex.intValue.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
}

@Composable
fun rememberGridFocus(): GridFocusState {
    val focusedIndex = rememberSaveable { mutableIntStateOf(0) }
    val remembered = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    return remember { GridFocusState(focusedIndex, remembered, first) }
}
