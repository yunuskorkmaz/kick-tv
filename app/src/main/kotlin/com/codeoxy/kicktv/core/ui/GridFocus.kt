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
import androidx.compose.runtime.withFrameNanos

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

    /** True once focus has been on a card, so there is somewhere to return to. */
    val hasRemembered: Boolean get() = focusedIndex.intValue >= 0

    /**
     * Puts focus back where the user left it. Falls back to the first card:
     * the remembered one can be gone entirely after a refresh reorders a
     * live feed. Returns false when no card took focus, so a screen with
     * something else focusable can fall back to it.
     *
     * Waits one frame first. On a fresh composition the lazy grid composes
     * its cards during layout, which is after the effect that calls this
     * starts, so an immediate request finds no card to focus. A request that
     * is attached but declined returns false instead of throwing, so the
     * result is checked rather than only the absence of an exception.
     */
    suspend fun restore(): Boolean {
        withFrameNanos { }
        return request(remembered) || request(first)
    }

    private fun request(requester: FocusRequester): Boolean =
        runCatching { requester.requestFocus() }.getOrDefault(false)

    /**
     * Sends focus to the first card, for an explicit refresh where landing
     * back at the top is what the user asked for (unlike a background refresh,
     * which must leave focus where it is). Index 0 always carries exactly one
     * of the two requesters — `first` when focus is remembered elsewhere,
     * `remembered` when it is already the top — so try one, then the other.
     * The landing card's own onFocusChanged then resets the remembered index.
     */
    fun focusFirst() {
        if (request(first)) return
        request(remembered)
    }

    private fun targetIndex(itemCount: Int): Int =
        if (focusedIndex.intValue < 0) -1 else focusedIndex.intValue.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
}

/**
 * [startsUnset] is for screens with a focusable header above the grid: until
 * a card has been focused there is nothing to restore, and the screen puts
 * focus on its header instead of jumping to card 0.
 */
@Composable
fun rememberGridFocus(startsUnset: Boolean = false): GridFocusState {
    val focusedIndex = rememberSaveable { mutableIntStateOf(if (startsUnset) -1 else 0) }
    val remembered = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    return remember { GridFocusState(focusedIndex, remembered, first) }
}
