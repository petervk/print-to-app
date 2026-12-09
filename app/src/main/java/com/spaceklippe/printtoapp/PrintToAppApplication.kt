package com.spaceklippe.printtoapp

import android.app.Application
import com.google.android.material.color.DynamicColors

/** Applies the wallpaper colour scheme on Android 12+; older versions keep the brand teal scheme (#165). */
class PrintToAppApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}
