package com.spaceklippe.printtoapp

import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The target picker's source: apps that accept a PDF through ACTION_SEND. */
@RunWith(RobolectricTestRunner::class)
class TargetsTest {

    @Test
    fun listsAppsThatAcceptPdfsSortedByName() {
        TestPrints.installShareTarget("com.example.zeta", "Zeta Mail")
        TestPrints.installShareTarget("com.example.alpha", "alpha Drive")

        assertEquals(listOf("alpha Drive", "Zeta Mail"), Targets.query(context).map { it.appLabel })
    }

    @Test
    fun appsWithoutAShareFilterAreNotListed() {
        TestPrints.installShareTarget("com.example.mail", "Mail")
        // A package with no ACTION_SEND filter for PDFs, like most apps.
        val other = android.content.pm.PackageInfo().apply {
            packageName = "com.example.calc"
            applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.example.calc" }
        }
        org.robolectric.Shadows.shadowOf(context.packageManager).installPackage(other)

        assertEquals(listOf("com.example.mail"), Targets.query(context).map { it.component.packageName })
    }

    @Test
    fun singleActivityAppIsNamedAfterTheApp() {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        val target = Targets.query(context).single()

        assertEquals("Claude", target.appLabel)
        assertEquals("Claude", target.defaultName)
        assertEquals("com.example.claude", target.component.packageName)
    }

    @Test
    fun everyShareActivityOfAnAppIsListedWithItsOwnName() {
        TestPrints.installShareTarget(
            "com.example.mail",
            "Mail",
            mapOf("com.example.mail.Compose" to "Compose", "com.example.mail.Save" to "Save draft"),
        )
        val targets = Targets.query(context)

        assertEquals(listOf("Compose", "Save draft"), targets.map { it.defaultName })
        assertTrue(targets.all { it.appLabel == "Mail" })
    }

    @Test
    fun isInstalledFollowsThePackage() {
        val component = TestPrints.installShareTarget("com.example.claude", "Claude").single()
        assertTrue(Targets.isInstalled(context, component))

        TestPrints.uninstall("com.example.claude")
        assertFalse(Targets.isInstalled(context, component))
    }
}
