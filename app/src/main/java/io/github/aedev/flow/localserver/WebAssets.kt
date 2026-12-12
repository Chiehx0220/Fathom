package io.github.aedev.flow.localserver

import android.content.Context
import io.github.aedev.flow.R

/** Ordered `assets/web/app` CSS/JS bundle (`/app.css`, `/app.js`) with embedded `strings/<language>.json`. */
object WebAssets {
    // SPA assets: stylesheet, script, HTML shell.
    private val APP_CSS_FILES =
        listOf(
            "app/css/fonts.css",
            "app/css/tokens.css",
            "app/css/shell.css",
            "app/css/cards.css",
            "app/css/screens.css",
            "app/css/shorts.css",
            "app/css/settings.css",
            "app/css/watch.css",
            "app/css/overlay.css",
            "app/css/motion.css",
        )
    private val APP_JS_FILES =
        listOf(
            "app/js/util.js",
            "app/js/store.js",
            "app/js/theme.js",
            "app/js/layout.js",
            "app/js/api.js",
            "app/js/events.js",
            "app/js/dearrow.js",
            "app/js/ailist.js",
            "app/js/rating.js",
            "app/js/ghost.js",
            "app/js/ui.js",
            "app/js/offline.js",
            "app/js/queue.js",
            "app/js/deepflow.js",
            "app/js/focus.js",
            "app/js/menu.js",
            "app/js/subscribe.js",
            "app/js/profiles.js",
            "app/js/cast.js",
            "app/js/playlists.js",
            "app/js/router.js",
            "app/js/inbox.js",
            "app/js/player-state.js",
            "app/js/player-prefs.js",
            "app/js/player-progress.js",
            "app/js/player-segments.js",
            "app/js/player-stream.js",
            "app/js/player-menu.js",
            "app/js/player-danmaku.js",
            "app/js/player-upnext.js",
            "app/js/player-dock.js",
            "app/js/player-controls.js",
            "app/js/player-build.js",
            "app/js/player.js",
            "app/js/remote.js",
            "app/js/home.js",
            "app/js/list.js",
            "app/js/search.js",
            "app/js/subscriptions.js",
            "app/js/notes.js",
            "app/js/recap.js",
            "app/js/library.js",
            "app/js/playlist-view.js",
            "app/js/blocked.js",
            "app/js/watch.js",
            "app/js/shorts-signals.js",
            "app/js/shorts-pool.js",
            "app/js/shorts-feed.js",
            "app/js/shorts-controls.js",
            "app/js/shorts-details.js",
            "app/js/shorts-comments.js",
            "app/js/shorts.js",
            "app/js/channel.js",
            "app/js/settings-preview.js",
            "app/js/settings-extra.js",
            "app/js/settings.js",
            "app/js/boot.js",
        )

    private class Bundle(
        val appCss: String,
        val appJs: String,
        val appShell: String,
        val appStrings: String,
        val appVersion: String,
        val pairPage: String,
    )

    @Volatile
    private var bundle: Bundle? = null

    /** One-time load at server creation. */
    fun init(context: Context) {
        if (bundle != null) return
        synchronized(this) {
            if (bundle != null) return
            val app = context.applicationContext
            val appCss = join(app, APP_CSS_FILES)
            val appJs = join(app, APP_JS_FILES)
            val appName = app.getString(R.string.app_name)
            val appShell = join(app, listOf("app/index.html")).fillAppName(appName)
            val appStrings = stringsObject(app)
            // Player vendor files in version hash.
            val vendorVersion = join(app, listOf("vendor/videojs/VERSION"))
            bundle =
                Bundle(
                    appCss,
                    appJs,
                    appShell,
                    appStrings,
                    // Content hash for `?v=` busting.
                    Integer.toHexString(
                        ((appCss.hashCode() * 31 + appJs.hashCode()) * 31 + vendorVersion.hashCode()) * 31 + appStrings.hashCode(),
                    ),
                    join(app, listOf("pair/index.html"))
                        .fillAppName(appName)
                        .replace("{{tokens}}", join(app, listOf("app/css/tokens.css"))),
                )
        }
    }

    val appCss: String get() = requireBundle().appCss
    val appJs: String get() = requireBundle().appJs
    val appShell: String get() = requireBundle().appShell

    /** Unpaired pairing page. */
    val pairPage: String get() = requireBundle().pairPage

    /** Script-safe combined language JSON. */
    val appStrings: String get() = requireBundle().appStrings

    /** Cache-busting tag for /app.css, /app.js. */
    val appVersion: String get() = requireBundle().appVersion

    private fun stringsObject(context: Context): String =
        (context.assets.list("web/app/strings") ?: emptyArray())
            .filter { it.endsWith(".json") }
            .sorted()
            .joinToString(",", "{", "}") { name ->
                val words =
                    context.assets
                        .open("web/app/strings/$name")
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                "\"${name.removeSuffix(".json")}\":${words.trim().replace("</", "<\\/")}"
            }

    /** Build-specific name (nightly superscript) in page templates. */
    private fun String.fillAppName(name: String) = replace("{{appName}}", name)

    private fun requireBundle(): Bundle = checkNotNull(bundle) { "WebAssets.init(context) must run before the web UI is served" }

    private fun join(
        context: Context,
        files: List<String>,
    ): String =
        files.joinToString("\n") { name ->
            context.assets
                .open("web/$name")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }
}
