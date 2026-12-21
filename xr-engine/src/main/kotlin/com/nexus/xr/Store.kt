package com.nexus.xr

/** One app in the in-headset App Store. Every one is free and open source, from F-Droid. */
data class StoreApp(val packageName: String, val name: String, val summary: String, val category: String)

/** The newest version F-Droid recommends for an app. */
data class StoreRelease(val versionName: String, val versionCode: Long) {
    fun apkUrl(packageName: String) = "${StoreCatalog.FDROID}/repo/${packageName}_$versionCode.apk"
}

/**
 * A hand-picked shelf of F-Droid apps that work well in a window, plus the bits of F-Droid's
 * public API the store needs. Google Play apps cannot be installed from inside another app, so
 * the store only links to them; Play itself then installs them on the phone.
 */
object StoreCatalog {
    const val FDROID = "https://f-droid.org"

    val CATEGORIES = listOf("Internet", "Media", "Productivity", "Tools", "Reading", "Security")

    val APPS = listOf(
        StoreApp("org.mozilla.fennec_fdroid", "Fennec", "Firefox-based web browser", "Internet"),
        StoreApp("com.duckduckgo.mobile.android", "DuckDuckGo", "Private browser and search", "Internet"),
        StoreApp("org.wikipedia", "Wikipedia", "The free encyclopedia", "Reading"),
        StoreApp("com.keylesspalace.tusky", "Tusky", "Mastodon client", "Internet"),
        StoreApp("eu.faircode.email", "FairEmail", "Private email client", "Internet"),
        StoreApp("com.fsck.k9", "K-9 Mail", "Email client", "Internet"),
        StoreApp("org.telegram.messenger", "Telegram FOSS", "Messaging", "Internet"),
        StoreApp("org.localsend.localsend_app", "LocalSend", "Send files to nearby devices", "Tools"),
        StoreApp("org.kde.kdeconnect_tp", "KDE Connect", "Link your phone and computer", "Tools"),
        StoreApp("org.videolan.vlc", "VLC", "Plays almost any video or music file", "Media"),
        StoreApp("org.schabi.newpipe", "NewPipe", "Lightweight YouTube front end", "Media"),
        StoreApp("com.github.libretube", "LibreTube", "YouTube front end with no ads", "Media"),
        StoreApp("de.danoeh.antennapod", "AntennaPod", "Podcast player", "Media"),
        StoreApp("com.junkfood.seal", "Seal", "Video and audio downloader", "Media"),
        StoreApp("org.fossify.gallery", "Fossify Gallery", "Photo and video gallery", "Media"),
        StoreApp("org.fossify.notes", "Fossify Notes", "Simple notes", "Productivity"),
        StoreApp("org.fossify.calendar", "Fossify Calendar", "Calendar with events and reminders", "Productivity"),
        StoreApp("org.fossify.filemanager", "Fossify File Manager", "Browse and manage files", "Tools"),
        StoreApp("org.tasks", "Tasks.org", "To-do lists and reminders", "Productivity"),
        StoreApp("net.gsantner.markor", "Markor", "Markdown notes and to-do.txt", "Productivity"),
        StoreApp("com.ichi2.anki", "AnkiDroid", "Flashcards for learning", "Productivity"),
        StoreApp("com.artifex.mupdf.viewer.app", "MuPDF viewer", "Fast PDF and e-book reader", "Reading"),
        StoreApp("org.koreader.launcher.fdroid", "KOReader", "E-book reader", "Reading"),
        StoreApp("app.organicmaps", "Organic Maps", "Offline maps and navigation", "Tools"),
        StoreApp("net.osmand.plus", "OsmAnd~", "Offline maps and navigation", "Tools"),
        StoreApp("com.termux", "Termux", "Linux command line", "Tools"),
        StoreApp("io.github.muntashirakon.AppManager", "App Manager", "Look inside installed apps", "Tools"),
        StoreApp("com.kunzisoft.keepass.libre", "KeePassDX", "Password manager", "Security"),
        StoreApp("com.beemdevelopment.aegis", "Aegis", "Two-factor sign-in codes", "Security"),
        StoreApp("com.aurora.store", "Aurora Store", "Install Google Play apps without a Google account", "Tools"),
        StoreApp("org.fdroid.fdroid", "F-Droid", "The full F-Droid app store", "Tools")
    )

    /** Apps whose name, package, summary or category contain every word of [query], in shelf order. */
    fun search(query: String, category: String? = null): List<StoreApp> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        return APPS.filter { app ->
            (category == null || app.category == category) &&
                words.all { w -> listOf(app.name, app.packageName, app.summary, app.category).any { it.lowercase().contains(w) } }
        }
    }

    fun apiUrl(packageName: String) = "$FDROID/api/v1/packages/$packageName"
    fun pageUrl(packageName: String) = "$FDROID/packages/$packageName/"
    fun playUrl(packageName: String) = "https://play.google.com/store/apps/details?id=$packageName"
    fun playSearch(query: String) = "https://play.google.com/store/search?c=apps&q=" + java.net.URLEncoder.encode(query, "UTF-8")

    /**
     * Reads F-Droid's `/api/v1/packages/{name}` reply: the suggested version, or else the newest
     * listed one. Null when the reply has neither.
     */
    fun release(json: String): StoreRelease? {
        val suggested = Regex("\"suggestedVersionCode\"\\s*:\\s*(\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull()
        val versions = Regex("\\{[^{}]*\"versionName\"\\s*:\\s*\"([^\"]*)\"[^{}]*\"versionCode\"\\s*:\\s*(\\d+)[^{}]*\\}")
            .findAll(json).map { StoreRelease(it.groupValues[1], it.groupValues[2].toLong()) }.toList()
        return versions.firstOrNull { it.versionCode == suggested }
            ?: suggested?.let { StoreRelease("", it) }
            ?: versions.maxByOrNull { it.versionCode }
    }

    /** Package names are letters, digits, underscores and dots only, so they are safe in a URL path and a file name. */
    fun validPackage(name: String) = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+").matches(name)
}
