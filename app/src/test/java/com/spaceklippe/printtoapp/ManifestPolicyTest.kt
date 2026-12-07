package com.spaceklippe.printtoapp

import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

/**
 * #55: locks down what other apps can reach, in the merged manifest (libraries included). If one of
 * these fails, a component was exported or the FileProvider was widened: check that it is on purpose
 * and update the spec's Manifest section with this test.
 */
@RunWith(RobolectricTestRunner::class)
class ManifestPolicyTest {
    private val pkg = "com.spaceklippe.printtoapp"

    @Suppress("DEPRECATION")
    private fun packageInfo() = context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or PackageManager.MATCH_DISABLED_COMPONENTS,
    )

    /** Every component in the merged manifest, as "name permission" for the exported ones. */
    private fun exported(): Set<String> {
        val info = packageInfo()
        val components: List<ComponentInfo> = listOfNotNull(info.activities, info.services, info.receivers, info.providers)
            .flatMap { it.toList() }
        return components.filter { it.exported }.map { component ->
            val permission = when (component) {
                is android.content.pm.ServiceInfo -> component.permission
                is android.content.pm.ActivityInfo -> component.permission // receivers are ActivityInfo too
                is android.content.pm.ProviderInfo -> component.readPermission
                else -> null
            }
            "${component.name} ${permission ?: "-"}"
        }.toSet()
    }

    @Test
    fun onlyTheExpectedComponentsAreExported() {
        assertEquals(
            setOf(
                // The launcher entry.
                "$pkg.MainActivity -",
                // Android's print settings open it as the service's "add printers" screen.
                "$pkg.AddPrinterActivity -",
                // Only the system print spooler can bind it.
                "$pkg.ShareSpoolerService android.permission.BIND_PRINT_SERVICE",
                // From androidx.profileinstaller (via androidx.core); only adb or the system can send to it.
                "androidx.profileinstaller.ProfileInstallReceiver android.permission.DUMP",
            ),
            exported(),
        )
    }

    @Test
    fun fileProviderIsPrivateAndGrantsPerUri() {
        val provider = packageInfo().providers!!.single { it.name == "androidx.core.content.FileProvider" }
        assertEquals("$pkg.files", provider.authority)
        assertFalse("other apps reach files only through a per-URI grant", provider.exported)
        assertTrue(provider.grantUriPermissions)
    }

    @Test
    fun fileProviderSharesOnlyThePrintsCacheFolder() {
        val paths = mutableListOf<String>()
        context.resources.getXml(R.xml.file_paths).use { parser ->
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name != "paths") {
                    paths += "${parser.name} ${parser.getAttributeValue(null, "path")}"
                }
            }
        }
        assertEquals(listOf("cache-path prints/"), paths)
    }
}
