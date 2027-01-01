package io.github.aedev.flow.bilibili

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `x/v2/dm/view`: login-free subtitle list (web player: `need_login_subtitle`). */
@Serializable
internal data class DanmakuViewResponse(
    val code: Int = 0,
    val data: Data? = null,
) {
    @Serializable
    data class Data(
        val subtitle: Subtitles? = null,
    )

    @Serializable
    data class Subtitles(
        val subtitles: List<Track>? = null,
    )

    @Serializable
    data class Track(
        @SerialName("id_str") val id: String = "",
        val lan: String = "",
        @SerialName("lan_doc") val name: String = "",
        @SerialName("subtitle_url") val url: String = "",
        /** 1: generated. */
        val type: Int = 0,
        /** Generated only; 1: machine translation. */
        @SerialName("ai_type") val aiType: Int = 0,
    )

    fun toSubtitles(): List<BilibiliSubtitle> =
        data
            ?.subtitle
            ?.subtitles
            .orEmpty()
            .filter { it.url.isNotBlank() && it.lan.isNotBlank() }
            .map {
                BilibiliSubtitle(
                    id = it.id.ifBlank { it.lan },
                    languageTag = languageTag(it.lan),
                    name = it.name,
                    url = it.url.toHttps(),
                    isGenerated = it.type == 1,
                    isTranslated = it.type == 1 && it.aiType == 1,
                )
            }

    /** "ai-en" to "en"; unscripted Chinese: Hans. */
    private fun languageTag(lan: String): String = lan.removePrefix("ai-").let { if (it == "zh" || it == "zh-CN") "zh-Hans" else it }
}
