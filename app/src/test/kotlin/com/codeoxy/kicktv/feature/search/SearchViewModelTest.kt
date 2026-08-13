package com.codeoxy.kicktv.feature.search

import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.search.SearchRepository
import com.codeoxy.kicktv.data.search.SearchResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    private val repository = mockk<SearchRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `keyboard input builds the query string`() {
        val viewModel = SearchViewModel(repository)

        viewModel.appendChar('X')
        viewModel.appendChar('Q')
        viewModel.appendChar('C')
        viewModel.appendSpace()
        viewModel.appendChar('F')
        viewModel.backspace()

        assertEquals("XQC ", viewModel.query.value)
    }

    @Test
    fun `backspace on an empty query is a no-op`() {
        val viewModel = SearchViewModel(repository)

        viewModel.backspace()

        assertEquals("", viewModel.query.value)
    }

    @Test
    fun `state stays null until the first submit`() {
        val viewModel = SearchViewModel(repository)

        assertNull(viewModel.state.value)
    }

    @Test
    fun `submit with an empty query does not call the repository`() = runTest {
        val viewModel = SearchViewModel(repository)

        viewModel.submit()

        assertNull(viewModel.state.value)
    }

    @Test
    fun `submit resolves to Success with the repository's results`() = runTest {
        val result = SearchResult(slug = "xqc", username = "xQc", avatarUrl = null, isLive = true, followersCount = 100)
        coEvery { repository.search("xqc") } returns listOf(result)

        val viewModel = SearchViewModel(repository)
        viewModel.appendChar('x')
        viewModel.appendChar('q')
        viewModel.appendChar('c')
        viewModel.submit()

        val success = viewModel.state.value
        assertTrue(success is UiState.Success)
        assertEquals(listOf(result), (success as UiState.Success).data)
    }

    @Test
    fun `submit resolves to Error when the repository throws`() = runTest {
        coEvery { repository.search("xqc") } throws IOException("boom")

        val viewModel = SearchViewModel(repository)
        viewModel.appendChar('x')
        viewModel.appendChar('q')
        viewModel.appendChar('c')
        viewModel.submit()

        assertTrue(viewModel.state.value is UiState.Error)
    }

    @Test
    fun `a superseded search does not overwrite the newer search's result with a stale error`() = runTest {
        val staleResult = SearchResult(slug = "stale", username = "stale", avatarUrl = null, isLive = false, followersCount = 0)
        val freshResult = SearchResult(slug = "fresh", username = "fresh", avatarUrl = null, isLive = true, followersCount = 0)
        coEvery { repository.search("stale") } coAnswers {
            delay(1000) // still in flight when the next submit() cancels it
            listOf(staleResult)
        }
        coEvery { repository.search("fresh") } returns listOf(freshResult)

        val viewModel = SearchViewModel(repository)
        viewModel.appendChar('s'); viewModel.appendChar('t'); viewModel.appendChar('a'); viewModel.appendChar('l'); viewModel.appendChar('e')
        viewModel.submit()

        // Supersede before the stale search's delay resolves.
        repeat(5) { viewModel.backspace() }
        viewModel.appendChar('f'); viewModel.appendChar('r'); viewModel.appendChar('e'); viewModel.appendChar('s'); viewModel.appendChar('h')
        viewModel.submit()
        advanceUntilIdle()

        val finalState = viewModel.state.value
        assertTrue(finalState is UiState.Success)
        assertEquals(listOf(freshResult), (finalState as UiState.Success).data)
    }
}
