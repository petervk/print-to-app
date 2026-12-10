package com.spaceklippe.printtoapp

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

/**
 * Version and build id, copyright and licence, open-source notices and the privacy statement.
 * The app has no INTERNET permission: links open in the user's browser, not in this app. The
 * repository and issue links stay hidden until the repo is public ([BuildConfig.REPO_PUBLIC]).
 */
class AboutActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        ScreenChrome.setUp(this, R.string.title_about, up = true)
        ScreenChrome.limitWidth(this, findViewById<View>(R.id.content_about))

        findViewById<TextView>(R.id.text_version).text =
            getString(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        findViewById<TextView>(R.id.text_build).text = getString(R.string.about_build, BuildConfig.BUILD_ID)

        val repoVisibility = if (BuildConfig.REPO_PUBLIC) View.VISIBLE else View.GONE
        findViewById<View>(R.id.group_source).visibility = repoVisibility
        link(R.id.button_repo, REPO_URL)
        link(R.id.button_issues, "$REPO_URL/issues")
        // Hidden in the Play build, where Play's payments policy bars donation links.
        findViewById<View>(R.id.group_donate).visibility = if (BuildConfig.DONATIONS_ENABLED) View.VISIBLE else View.GONE
        link(R.id.button_donate, DONATE_URL)
        link(R.id.button_gpl, GPL_URL)
        link(R.id.button_apache, APACHE_URL)
    }

    private fun link(buttonId: Int, url: String) {
        findViewById<Button>(buttonId).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.error_no_browser, Toast.LENGTH_LONG).show()
            }
        }
    }

    private companion object {
        const val REPO_URL = "https://github.com/spaceklippe/print-to-app"
        const val DONATE_URL = "https://github.com/sponsors/petervk"
        const val GPL_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
        const val APACHE_URL = "https://www.apache.org/licenses/LICENSE-2.0"
    }
}
