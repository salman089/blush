package com.blushstudio.draw.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import com.blushstudio.draw.data.AppPrefs

/** Which way up the app is held. Tablets open upright until she chooses otherwise; phones follow the phone. */
object Rotation {
    const val PORTRAIT = "portrait"
    const val LANDSCAPE = "landscape"
    const val AUTO = "auto"

    fun current(ctx: Context): String =
        AppPrefs(ctx).rotation ?: if (ctx.resources.configuration.smallestScreenWidthDp >= 600) PORTRAIT else AUTO

    fun apply(activity: Activity, mode: String = current(activity)) {
        activity.requestedOrientation = when (mode) {
            PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun set(ctx: Context, mode: String) {
        AppPrefs(ctx).rotation = mode
        (ctx as? Activity)?.let { apply(it, mode) }
    }
}
