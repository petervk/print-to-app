package com.spaceklippe.printtoapp

import android.content.Intent
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The About screen: version, build id, licences, privacy statement and the repo links (issue #18). */
@RunWith(RobolectricTestRunner::class)
class AboutActivityTest {

    private fun open(): AboutActivity = Robolectric.buildActivity(AboutActivity::class.java).setup().get()

    private fun AboutActivity.text(id: Int): String = findViewById<TextView>(id).text.toString()

    @Test
    fun showsVersionNameCodeAndBuildId() {
        val activity = open()
        assertEquals("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", activity.text(R.id.text_version))
        assertEquals("Build ${BuildConfig.BUILD_ID}", activity.text(R.id.text_build))
        assertTrue("build id is not empty", BuildConfig.BUILD_ID.isNotBlank())
    }

    @Test
    fun repoLinksFollowThePublicFlag() {
        val expected = if (BuildConfig.REPO_PUBLIC) View.VISIBLE else View.GONE
        assertEquals(expected, open().findViewById<View>(R.id.group_source).visibility)
    }

    @Test
    fun donateSectionFollowsTheBuildFlag() {
        val expected = if (BuildConfig.DONATIONS_ENABLED) View.VISIBLE else View.GONE
        assertEquals(expected, open().findViewById<View>(R.id.group_donate).visibility)
    }

    @Test
    fun donateButtonOpensTheBrowser() {
        val activity = open()
        activity.findViewById<Button>(R.id.button_donate).performClick()
        assertEquals("https://github.com/sponsors/petervk", shadowOf(activity).nextStartedActivity.data.toString())
    }

    @Test
    fun licenceButtonsOpenTheBrowser() {
        val activity = open()
        activity.findViewById<Button>(R.id.button_gpl).performClick()
        assertEquals("https://www.gnu.org/licenses/gpl-3.0.html", shadowOf(activity).nextStartedActivity.data.toString())
        activity.findViewById<Button>(R.id.button_apache).performClick()
        assertEquals("https://www.apache.org/licenses/LICENSE-2.0", shadowOf(activity).nextStartedActivity.data.toString())
    }

    @Test
    fun setupScreenOpensAbout() {
        val main = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        main.findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar).menu.performIdentifierAction(R.id.action_about, 0)
        val started: Intent = shadowOf(main).nextStartedActivity
        assertEquals(AboutActivity::class.java.name, started.component!!.className)
    }

    @Test
    fun aboutNamesTheLicenceAndPrivacyFacts() {
        assertTrue(context.getString(R.string.about_licence_body).contains("GPL") || context.getString(R.string.about_licence_body).contains("General Public License"))
        assertTrue(context.getString(R.string.about_privacy_body).contains("cannot use the internet"))
        assertTrue(context.getString(R.string.about_notices_body).contains("AndroidX"))
    }
}
