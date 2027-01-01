package io.github.aedev.flow.localserver.web

import io.github.aedev.flow.localserver.media.LocalServerMedia

/** SPA HTML template fill (assets/web/app/index.html): phone colours + sources. */
object WebShell {
    /** HTML document with phone colours, sources; [offered]: selectable ones. */
    fun appPage(offered: List<Int>): String {
        val services =
            LocalServerMedia.SUPPORTED_SERVICE_IDS.joinToString(",") { id ->
                "[$id,${WebFormat.jsonString(WebFormat.getServiceName(id))}]"
            }
        return WebAssets.appShell
            .replace("{{version}}", WebAssets.appVersion)
            .replace("{{deviceColors}}", WebTheme.deviceColors(":root[data-scheme=\"light\"]", ":root[data-scheme=\"dark\"]"))
            .replace("{{services}}", "[$services]")
            .replace("{{offered}}", "$offered")
            .replace("{{strings}}", WebAssets.appStrings)
    }
}
