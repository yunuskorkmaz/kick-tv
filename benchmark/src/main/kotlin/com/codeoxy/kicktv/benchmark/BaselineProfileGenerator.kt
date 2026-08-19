package com.codeoxy.kicktv.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Produces `app/src/main/baseline-prof.txt`.
 *
 * The journey has to touch what the first minute of use touches, because
 * every class and method it walks is what ART gets to compile ahead of time
 * instead of interpreting: launch, the home grid, and a few rows of D-pad
 * scrolling through it.
 *
 * Run with a device or emulator connected:
 * `./gradlew :app:generateBaselineProfile`
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = TARGET_PACKAGE,
        includeInStartupProfile = true,
    ) {
        // The journey is replayed several times to settle the rules, and a
        // replay that finds the app already running is not a launch: the
        // start returns nothing to wait on and collection fails outright.
        pressHome()
        killProcess()
        startActivityAndWait()
        device.waitForIdle(UI_SETTLE_MS)

        // Walk the home grid the way a remote does. Each press moves focus a
        // row down and pulls the next batch of cards into composition.
        repeat(GRID_ROWS_WALKED) {
            device.pressDPadDown()
            device.waitForIdle(UI_SETTLE_MS)
        }
        repeat(GRID_ROWS_WALKED) {
            device.pressDPadUp()
            device.waitForIdle(UI_SETTLE_MS)
        }

        // Into the rail and across a tab, so navigation and the second screen
        // are in the profile too.
        device.pressDPadLeft()
        device.waitForIdle(UI_SETTLE_MS)
        device.pressDPadDown()
        device.pressDPadCenter()
        device.waitForIdle(UI_SETTLE_MS)
    }
}

internal const val TARGET_PACKAGE = "com.codeoxy.kicktv"

// Long enough for a Kick page to arrive on a slow emulator; the journey is
// about which code runs, not how fast it runs.
private const val UI_SETTLE_MS = 3_000L
private const val GRID_ROWS_WALKED = 4
