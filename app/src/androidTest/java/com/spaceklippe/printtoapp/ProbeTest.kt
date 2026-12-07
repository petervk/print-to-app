package com.spaceklippe.printtoapp

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.provider.Settings as SystemSettings
import android.util.Log
import androidx.test.uiautomator.By
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.regex.Pattern

/**
 * TEMPORARY probes for #64 and #83. They assert nothing: they log what a user would see, tagged
 * "Probe", so the fixes can be designed from facts. Deleted before the PRs are marked ready.
 * Emulator only (PrintDriver.setUp refuses a phone); the pinned list and print service list are restored.
 */
class ProbeTest {
    private val driver = PrintDriver()
    private val context = driver.context
    private val device = driver.device
    private val prefs = context.getSharedPreferences("printers", Context.MODE_PRIVATE)
    private val savedPinned: String? = prefs.getString("pinned", null)

    @get:Rule
    val diagnostics = driver.diagnostics

    @Before
    fun setUp() = driver.setUp()

    @After
    fun tearDown() {
        driver.tearDown()
        prefs.edit().putString("pinned", savedPinned).commit()
    }

    /** #83: can the app itself read the disabled print services setting, and what does it hold? */
    @Test
    fun serviceStateProbe() {
        val own = ComponentName(context, ShareSpoolerService::class.java)
        fun appRead(label: String) {
            val shell = device.executeShellCommand("settings get secure $KEY").trim()
            val app = runCatching { SystemSettings.Secure.getString(context.contentResolver, KEY) }
            Log.i(TAG, "83 [$label] shell=<$shell> app=<${app.getOrNull()}> error=<${app.exceptionOrNull()}>")
        }
        Log.i(TAG, "83 sdk=${android.os.Build.VERSION.SDK_INT} own=${own.flattenToString()} short=${own.flattenToShortString()}")
        appRead("after setUp cleared the list")
        device.executeShellCommand("settings put secure $KEY ${own.flattenToString()}")
        appRead("own service disabled")
        device.executeShellCommand("settings delete secure $KEY")
        appRead("list deleted again")
    }

    /** #64: what the open print dialog shows when quick printers are added, renamed and deleted. */
    @Test
    fun staleDialogProbe() {
        val target = Targets.query(context).firstOrNull()
            ?: Target(ComponentName("com.example.none", "com.example.none.Share"), "Nothing", "Share", "Nothing", ColorDrawable())
        Log.i(TAG, "64 sdk=${android.os.Build.VERSION.SDK_INT} target=${target.component} status=${Targets.status(context, target.component)}")
        prefs.edit().remove("pinned").commit()
        PrinterStore.add(context, "Probe Keep", target)
        val delete = PrinterStore.add(context, "Probe Delete", target)
        val rename = PrinterStore.add(context, "Probe Rename", target)

        driver.openPrintDialog("probe-64")
        driver.waitFor(By.res(PrintDriver.SPOOLER, "destination_spinner"), 90_000, "the print dialog")
        driver.click(By.res(PrintDriver.SPOOLER, "destination_spinner"), 30_000, "the printer list")
        Thread.sleep(2_000)
        observe("dropdown, before changes")
        driver.click(By.text(Pattern.compile("All printers.*")), 10_000, "All printers")
        Thread.sleep(3_000)
        observe("All printers, before changes")

        PrinterStore.add(context, "Probe Added", target)
        PrinterStore.rename(context, rename.id, "Probe Renamed")
        PrinterStore.delete(context, delete.id)
        Thread.sleep(5_000)
        observe("All printers, 5 s after add, rename and delete")

        device.pressBack()
        Thread.sleep(2_000)
        driver.click(By.res(PrintDriver.SPOOLER, "destination_spinner"), 30_000, "the printer list")
        Thread.sleep(2_000)
        observe("dropdown, after going back")
        device.pressBack()

        device.pressHome()
        Thread.sleep(3_000)
        device.pressRecentApps()
        Thread.sleep(2_000)
        device.pressRecentApps() // Switches back to the last app: the print dialog's task.
        Thread.sleep(3_000)
        driver.captureDiagnostics("probe-64-after-recents")
        if (device.hasObject(By.res(PrintDriver.SPOOLER, "destination_spinner"))) {
            driver.click(By.res(PrintDriver.SPOOLER, "destination_spinner"), 30_000, "the printer list")
            Thread.sleep(2_000)
            observe("dropdown, after Home and back")
            if (device.hasObject(By.text("Probe Delete"))) {
                driver.click(By.text("Probe Delete"), 5_000, "the deleted printer")
                Thread.sleep(5_000)
                observe("after choosing the deleted printer")
            }
        } else {
            Log.i(TAG, "64 the print dialog was not on screen after Home and Recents")
        }
    }

    private fun observe(label: String) {
        val names = listOf("Print to App", "Probe Keep", "Probe Delete", "Probe Rename", "Probe Renamed", "Probe Added")
        val seen = names.filter { device.hasObject(By.text(it)) }
        Log.i(TAG, "64 [$label] visible=$seen")
        driver.captureDiagnostics("probe-64-${label.lowercase().replace(Regex("[^a-z]+"), "-")}")
    }

    private companion object {
        const val TAG = "Probe"
        const val KEY = "disabled_print_services"
    }
}
