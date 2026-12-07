package com.kairo.agent.update

import com.kairo.agent.BuildConfig

/**
 * Edition capability gates. GitHub builds allow in-app APK updates (`true`);
 * `branches/google-play` sets `ALLOW_IN_APP_APK_DOWNLOAD = false` in `app/build.gradle.kts`
 * so plugin updates open external GitHub release pages or the plugin's own Activity instead.
 */
object AppEdition {
    val allowInAppApkDownload: Boolean
        get() = BuildConfig.ALLOW_IN_APP_APK_DOWNLOAD
}
