package com.codeoxy.kicktv.feature.search

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.search.SearchRepository
import com.codeoxy.kicktv.data.search.SearchResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: SearchRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    // Idle before the first search — the screen shows the keyboard alone,
    // not an empty-results message the user hasn't earned yet.
    private val _state = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val state: StateFlow<UiState<List<SearchResult>>?> = _state

    private var searchJob: Job? = null

    fun appendChar(char: Char) {
        _query.value += char
    }

    fun appendSpace() {
        _query.value += " "
    }

    fun backspace() {
        if (_query.value.isNotEmpty()) {
            _query.value = _query.value.dropLast(1)
        }
    }

    /**
     * Clears the query and results. The rail navigates with saveState /
     * restoreState so this ViewModel outlives leaving the screen — without an
     * explicit reset, coming back to Search shows the previous search.
     */
    fun reset() {
        searchJob?.cancel()
        _query.value = ""
        _state.value = null
    }

    fun submit() {
        val query = _query.value.trim()
        if (query.isEmpty()) return

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.value = UiState.Loading
            _state.value = try {
                UiState.Success(repository.search(query))
            } catch (e: CancellationException) {
                // A newer submit() cancelled this job — let cancellation
                // propagate instead of overwriting the newer search's state
                // with a stale error.
                throw e
            } catch (e: Exception) {
                Log.w("SearchViewModel", "Search failed for \"$query\"", e)
                UiState.Error("Arama yapılamadı")
            }
        }
    }
}
