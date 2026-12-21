package com.nexus.visionos

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks for a newer release on this project's GitHub Releases page. Nothing is sent but the
 * request itself, and nothing is installed without the person opening the downloaded file.
 */
object UpdateChecker {
    private val LATEST = "https://api.github.com/repos/" + BuildConfig.UPDATE_REPO + "/releases/latest"
    private val BUILD = Regex("""(\d+)\.(\d+)\.(\d+)""")

    class Release(val tag: String, val build: Int, val apkUrl: String?, val pageUrl: String)

    /** The newest published release, or null when it cannot be read. Blocking: call off the main thread. */
    fun fetchLatest(): Release? = runCatching {
        val connection = (URL(LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "NexusVisionOS-updater")
        }
        try {
            if (connection.responseCode != 200) return null
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            val build = BUILD.find(tag)?.groupValues?.get(3)?.toIntOrNull() ?: return null
            val assets = json.optJSONArray("assets")
            var apk: String? = null
            if (assets != null) for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.getString("name").endsWith(".apk")) apk = asset.getString("browser_download_url")
            }
            Release(tag, build, apk, json.optString("html_url"))
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    /** The build number this install was made from (the GitHub run number; 1 for a local build). */
    @Suppress("DEPRECATION")
    private fun installedBuild(activity: Activity): Int =
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionCode

    /**
     * Checks in the background. A newer release opens a dialog; with [manual] set, the person is also
     * told when they are up to date or the check failed.
     */
    suspend fun check(activity: Activity, manual: Boolean = false) {
        // Debug builds (the screenshot and smoke tests) are never offered a release.
        if (!manual && activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) return
        val latest = withContext(Dispatchers.IO) { withTimeoutOrNull(15_000) { fetchLatest() } }
        if (activity.isFinishing || activity.isDestroyed) return
        when {
            latest == null -> if (manual) Toast.makeText(activity, R.string.update_failed, Toast.LENGTH_LONG).show()
            latest.build > installedBuild(activity) -> {
                val target = latest.apkUrl ?: latest.pageUrl
                AlertDialog.Builder(activity)
                    .setTitle(R.string.update_title)
                    .setMessage(activity.getString(R.string.update_body, latest.tag))
                    .setPositiveButton(R.string.update_download) { _, _ ->
                        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                    }
                    .setNegativeButton(R.string.update_later, null)
                    .show()
            }
            manual -> Toast.makeText(activity, R.string.update_current, Toast.LENGTH_SHORT).show()
        }
    }
}
