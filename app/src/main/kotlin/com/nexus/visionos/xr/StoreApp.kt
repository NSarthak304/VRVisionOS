package com.nexus.visionos.xr

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.widget.LinearLayout
import android.widget.TextView
import com.nexus.visionos.R
import com.nexus.visionos.nativeapps.ACTION_REVIEW_APK
import com.nexus.visionos.nativeapps.EXTRA_APK_IMPORT
import com.nexus.visionos.nativeapps.NativeAppsActivity
import com.nexus.xr.AppType
import com.nexus.xr.StoreApp
import com.nexus.xr.StoreCatalog
import com.nexus.xr.StoreRelease
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

private const val MAX_STORE_APK = 400L * 1024 * 1024

/**
 * The App Store window: free apps from F-Droid, downloaded here and installed through Android's
 * own confirmation on the phone screen, plus links that open Google Play on the phone. Install
 * buttons are for hands only: no spoken or AI-chosen click can start an install.
 */
internal fun storeApp(context: Context, shell: Shell): SpatialApp {
    val executor = Executors.newSingleThreadExecutor()
    val main = Handler(Looper.getMainLooper())
    var alive = true
    var category: String? = null
    val input = editor(context).apply { isSingleLine = true; hint = context.getString(R.string.store_search_hint) }
    lateinit var list: LinearLayout
    lateinit var status: TextView

    fun installed(pkg: String) = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    fun openOnPhone(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { shell.activity.startActivity(intent) }.onFailure { status.text = context.getString(R.string.store_no_play) }
    }

    fun install(app: StoreApp) {
        if (!StoreCatalog.validPackage(app.packageName)) return
        status.text = context.getString(R.string.store_checking, app.name)
        executor.execute {
            val outcome = runCatching {
                val release = StoreCatalog.release(get(StoreCatalog.apiUrl(app.packageName)))
                    ?: error(context.getString(R.string.store_no_release))
                val file = download(context, release, app) { percent ->
                    main.post { if (alive) status.text = context.getString(R.string.store_downloading, app.name, percent) }
                }
                release to file
            }
            main.post {
                if (!alive) return@post
                outcome.onSuccess { (release, file) ->
                    status.text = context.getString(R.string.store_ready, app.name, release.versionName)
                    // The phone screen describes the file, and Android asks before installing it.
                    val intent = Intent(context.applicationContext, NativeAppsActivity::class.java)
                        .setAction(ACTION_REVIEW_APK).putExtra(EXTRA_APK_IMPORT, file.name)
                    runCatching { shell.activity.startActivity(intent) }
                }.onFailure { status.text = context.getString(R.string.store_failed, it.message ?: it.javaClass.simpleName) }
            }
        }
    }

    fun show() {
        list.removeAllViews()
        val found = StoreCatalog.search(input.text.toString(), category)
        for (app in found) {
            list.text(app.name, 16f)
            list.text(app.summary + "  ·  " + app.category, 12f).alpha = 0.75f
            list.row(height = context.px(48)) {
                if (installed(app.packageName)) {
                    key(context.getString(R.string.store_installed), 1f, 0x8BE28B) { shell.open(AppType.NATIVE_APPS) }
                    key(context.getString(R.string.store_update), 1f, 0x5AB0FF) { install(app) }.tag = HAND_ONLY
                } else {
                    key(context.getString(R.string.store_install), 1.4f, 0x5AB0FF) { install(app) }.tag = HAND_ONLY
                }
                key(context.getString(R.string.store_details), 1f) { shell.openUrl(StoreCatalog.pageUrl(app.packageName)) }
            }
        }
        if (found.isEmpty()) list.text(context.getString(R.string.store_nothing), 14f)
        val query = input.text.toString().trim()
        if (query.isNotEmpty()) list.row(height = context.px(48)) {
            key(context.getString(R.string.store_search_play, query), 1f, 0xFFC857) { openOnPhone(StoreCatalog.playSearch(query)) }.tag = HAND_ONLY
        }
    }

    input.setOnKeyListener { _, code, event ->
        if (code == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) show()
        code == KeyEvent.KEYCODE_ENTER
    }
    input.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: android.text.Editable?) { show() }
    })

    val view = context.vertical {
        row(height = context.px(52)) {
            addView(input, LinearLayout.LayoutParams(0, -1, 5f))
            iconKey(R.drawable.ic_ui_keyboard) { input.requestFocus(); shell.open(AppType.KEYBOARD) }
        }
        row(height = context.px(44)) {
            key(context.getString(R.string.store_all), 1f, 0x9CD2FF) { category = null; show() }
            for (c in StoreCatalog.CATEGORIES) key(c, 1f) { category = c; show() }
        }
        status = text(context.getString(R.string.store_note), 11f).apply { alpha = 0.8f; gravity = Gravity.START }
        scrollingArea { list = this }
    }
    show()
    return SpatialApp(view) { alive = false; executor.shutdownNow() }
}

/** A small JSON reply over HTTPS. */
private fun get(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

/**
 * Downloads the APK into "My files", where the phone screen's installer accepts it by name.
 * HTTPS only: Java does not follow a redirect from HTTPS to plain HTTP.
 */
private fun download(context: Context, release: StoreRelease, app: StoreApp, progress: (Int) -> Unit): File {
    val folder = Imports.folder(context)
    val target = File(folder, "${app.packageName}_${release.versionCode}.apk")
    val part = File(folder, target.name + ".part")
    val connection = URL(release.apkUrl(app.packageName)).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
        check(connection.url.protocol == "https") { "insecure download" }
        val total = connection.contentLengthLong
        check(total <= MAX_STORE_APK) { "file too large" }
        var done = 0L
        var shown = -1
        connection.inputStream.use { input ->
            part.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException()
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    done += n
                    check(done <= MAX_STORE_APK) { "file too large" }
                    val percent = if (total > 0) (done * 100 / total).toInt() else -1
                    if (percent != shown) { shown = percent; progress(percent.coerceAtLeast(0)) }
                }
            }
        }
        check(part.renameTo(target)) { "could not save the file" }
        return target
    } finally {
        connection.disconnect()
        part.delete()
    }
}
