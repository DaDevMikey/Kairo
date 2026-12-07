package com.kairo.agent.widget

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.widget.RemoteViews
import com.kairo.agent.R

/**
 * Request wallpaper blur from One UI Home using Twidget's rounded-shape tint contract:
 * tint the existing rounded `<shape>` (`setBackgroundTintList`) instead of replacing
 * `@android:id/background` with a rectangular `ColorDrawable`, preserving 26dp corners
 * and One UI Home glass blur.
 */
internal fun RemoteViews.applyWidgetBackground(context: Context) {
    val isSamsung = context.packageManager.hasSystemFeature("com.samsung.feature.samsung_experience_mobile")
    if (isSamsung && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setInt(android.R.id.background, "setBackgroundResource", R.drawable.widget_bg_glass)
        val glassTint = ColorStateList.valueOf(0x9912141A.toInt())
        setColorStateList(android.R.id.background, "setBackgroundTintList", glassTint, glassTint)
    } else {
        setInt(android.R.id.background, "setBackgroundResource", R.drawable.widget_bg_dark)
    }
}
