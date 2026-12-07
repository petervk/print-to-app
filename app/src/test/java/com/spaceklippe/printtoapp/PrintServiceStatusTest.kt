package com.spaceklippe.printtoapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintServiceStatusTest {
    private val pkg = "com.spaceklippe.printtoapp"
    private val cls = "com.spaceklippe.printtoapp.ShareSpoolerService"

    private fun on(list: String?, readable: Boolean = true, connected: Boolean = true) =
        PrintServiceStatus.isOn(list, readable, connected, pkg, cls)

    @Test fun emptyListAfterAConnectionIsOn() = assertTrue(on(null))

    @Test fun otherServicesDisabledStillOn() = assertTrue(on("com.other/com.other.Svc"))

    @Test fun fullNameInListIsOff() = assertFalse(on("$pkg/$cls"))

    @Test fun shortNameInListIsOff() = assertFalse(on("$pkg/.ShareSpoolerService"))

    @Test fun ourEntryAmongOthersIsOff() = assertFalse(on("com.other/com.other.Svc:$pkg/$cls"))

    @Test fun neverConnectedIsNotOn() = assertFalse(on(null, connected = false))

    @Test fun unreadableSettingIsNotOn() = assertFalse(on(null, readable = false))
}
