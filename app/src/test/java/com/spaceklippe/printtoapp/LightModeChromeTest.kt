package com.spaceklippe.printtoapp

import android.app.Activity
import android.util.TypedValue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The status bar icons must contrast with the app bar: dark in light mode, light in dark mode (#166). */
@RunWith(RobolectricTestRunner::class)
class LightModeChromeTest {

    private fun darkStatusBarIcons(screen: Class<out Activity>): Boolean {
        val activity = Robolectric.buildActivity(screen).setup().get()
        val value = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.windowLightStatusBar, value, true)
        return value.data != 0
    }

    private val screens = listOf(
        MainActivity::class.java,
        SettingsActivity::class.java,
        AboutActivity::class.java,
        AddPrinterActivity::class.java,
    )

    @Test
    @Config(qualifiers = "notnight")
    fun lightModeUsesDarkStatusBarIcons() {
        assertEquals(screens.map { true }, screens.map { darkStatusBarIcons(it) })
    }

    @Test
    @Config(qualifiers = "night")
    fun darkModeUsesLightStatusBarIcons() {
        assertEquals(screens.map { false }, screens.map { darkStatusBarIcons(it) })
    }
}
