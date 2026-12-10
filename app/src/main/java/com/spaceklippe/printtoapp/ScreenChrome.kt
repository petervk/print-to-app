package com.spaceklippe.printtoapp

import android.app.Activity
import android.view.View
import com.google.android.material.appbar.MaterialToolbar

/** Shared top app bar and content width for every screen (#166). */
internal object ScreenChrome {

    /** Readable line length on tablets and in landscape; content wider than this gets side margins. */
    private const val MAX_CONTENT_DP = 600
    private const val BASE_PADDING_DP = 24

    /**
     * Side padding that keeps content at most [maxContentPx] wide and never less than [basePx]. Pure
     * so it can be unit-tested.
     */
    fun sidePaddingPx(screenWidthPx: Int, maxContentPx: Int, basePx: Int): Int =
        maxOf(basePx, (screenWidthPx - maxContentPx) / 2)

    /** Sets the bar's title and, when [up] is true, an up arrow that closes the screen. */
    fun setUp(activity: Activity, title: Int, up: Boolean): MaterialToolbar {
        val toolbar = activity.findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setTitle(title)
        if (up) {
            toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
            toolbar.setNavigationContentDescription(R.string.nav_up)
            toolbar.setNavigationOnClickListener { activity.finish() }
        }
        return toolbar
    }

    /** Applies [sidePaddingPx] to a scroll screen's content column. */
    fun limitWidth(activity: Activity, content: View) {
        val density = activity.resources.displayMetrics.density
        val side = sidePaddingPx(
            activity.resources.displayMetrics.widthPixels,
            (MAX_CONTENT_DP * density).toInt(),
            (BASE_PADDING_DP * density).toInt(),
        )
        content.setPadding(side, content.paddingTop, side, content.paddingBottom)
    }
}
