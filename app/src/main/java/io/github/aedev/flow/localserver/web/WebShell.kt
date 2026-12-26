package io.github.aedev.flow.localserver.web

import io.github.aedev.flow.localserver.media.LocalServerMedia

/** SPA HTML template fill (assets/web/app/index.html): phone colours + sources. */
object WebShell {
    /** HTML document with phone colours and sources. */
    fun appPage(): String {
        val services =
            LocalServerMedia.SUPPORTED_SERVICE_IDS.joinToString(",") { id ->
                "[$id,${WebFormat.jsonString(WebFormat.getServiceName(id))}]"
            }
        return WebAssets.appShell
            .replace("{{version}}", WebAssets.appVersion)
            .replace("{{deviceColors}}", WebTheme.deviceColors(":root[data-scheme=\"light\"]", ":root[data-scheme=\"dark\"]"))
            .replace("{{services}}", "[$services]")
            .replace("{{strings}}", WebAssets.appStrings)
    }
}
