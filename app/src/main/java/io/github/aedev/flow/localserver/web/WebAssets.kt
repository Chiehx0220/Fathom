package io.github.aedev.flow.localserver.web

import android.content.Context
import io.github.aedev.flow.R

/** `assets/web/app` stylesheet bundle (`/app.css`), ES modules (`/js/<name>.js`), embedded `strings/<language>.json`. */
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
            "app/css/tv.css",
        )
    private const val JS_DIR = "app/js"

    /** `import` statements naming a sibling module: `from './x.js'`, `import './x.js'`. */
    private val MODULE_IMPORT = Regex("""(\bfrom\s+|\bimport\s+)(['"])(\./[A-Za-z0-9._-]+\.js)\2""")

    private class Bundle(
        val appCss: String,
        val modules: Map<String, String>,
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
            val sources = moduleSources(app)
            val appName = app.getString(R.string.app_name)
            val appShell = join(app, listOf("app/index.html")).fillAppName(appName)
            val appStrings = stringsObject(app)
            // Player vendor files in version hash.
            val vendorVersion = join(app, listOf("vendor/videojs/VERSION"))
            // Content hash for `?v=` busting.
            val version =
                Integer.toHexString(
                    ((appCss.hashCode() * 31 + sources.hashCode()) * 31 + vendorVersion.hashCode()) * 31 + appStrings.hashCode(),
                )
            bundle =
                Bundle(
                    appCss,
                    sources.mapValues { (_, source) -> versioned(source, version) },
                    appShell,
                    appStrings,
                    version,
                    join(app, listOf("pair/index.html"))
                        .fillAppName(appName)
                        .replace("{{tokens}}", join(app, listOf("app/css/tokens.css"))),
                )
        }
    }

    val appCss: String get() = requireBundle().appCss
    val appShell: String get() = requireBundle().appShell

    /** Unpaired pairing page. */
    val pairPage: String get() = requireBundle().pairPage

    /** Script-safe combined language JSON. */
    val appStrings: String get() = requireBundle().appStrings

    /** Cache-busting tag for /app.css and the /js modules. */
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

    /** Module [name] (`main.js`), imports tagged with the cache-busting version; null if unknown. */
    fun module(name: String): String? = requireBundle().modules[name]

    /** `assets/web/app/js` sources by file name. */
    private fun moduleSources(context: Context): Map<String, String> =
        (context.assets.list("web/$JS_DIR") ?: emptyArray())
            .filter { it.endsWith(".js") }
            .sorted()
            .associateWith { name ->
                context.assets
                    .open("web/$JS_DIR/$name")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
            }

    /** Sibling imports gain `?v=`: one immutable cache entry per module and release. */
    internal fun versioned(
        source: String,
        version: String,
    ): String =
        MODULE_IMPORT.replace(source) { match ->
            val (prefix, quote, target) = match.destructured
            "$prefix$quote$target?v=$version$quote"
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
