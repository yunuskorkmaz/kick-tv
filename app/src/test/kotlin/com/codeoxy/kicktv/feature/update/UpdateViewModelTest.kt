package com.codeoxy.kicktv.feature.update

import com.codeoxy.kicktv.data.update.ApkInstaller
import com.codeoxy.kicktv.data.update.UpdateCheck
import com.codeoxy.kicktv.data.update.UpdateRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelTest {

    private val repository = mockk<UpdateRepository>()
    private val installer = mockk<ApkInstaller>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { repository.installedVersionName } returns "1.0.0"
        // A release build, which is what every test here is about. The debug
        // case has its own test in UpdateRepositoryTest.
        every { repository.updatesSupported } returns true
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a manual check that fails says so instead of claiming to be up to date`() = runTest {
        coEvery { repository.checkForUpdate() } returns UpdateCheck.Failed

        val viewModel = UpdateViewModel(repository, installer)
        viewModel.checkNow()

        assertEquals(UpdateUiState.CheckFailed, viewModel.state.value)
    }

    @Test
    fun `a manual check with nothing newer reports up to date`() = runTest {
        coEvery { repository.checkForUpdate() } returns UpdateCheck.UpToDate

        val viewModel = UpdateViewModel(repository, installer)
        viewModel.checkNow()

        assertEquals(UpdateUiState.UpToDate, viewModel.state.value)
    }

    @Test
    fun `the launch check stays silent whether it fails or finds nothing`() = runTest {
        coEvery { repository.checkForUpdate() } returns UpdateCheck.Failed

        val failed = UpdateViewModel(repository, installer)
        failed.checkOnLaunch()
        // Fail-soft: nothing in front of someone who opened the app to watch.
        assertEquals(UpdateUiState.Idle, failed.state.value)

        coEvery { repository.checkForUpdate() } returns UpdateCheck.UpToDate

        val upToDate = UpdateViewModel(repository, installer)
        upToDate.checkOnLaunch()
        assertEquals(UpdateUiState.Idle, upToDate.state.value)
    }
}
