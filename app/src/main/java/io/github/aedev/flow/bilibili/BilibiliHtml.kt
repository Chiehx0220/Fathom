package io.github.aedev.flow.bilibili

private val NUMERIC_ENTITY = Regex("&#(x?)([0-9a-fA-F]+);")

/** Named + numeric HTML entity decoding; `&amp;` last (no double decoding). */
internal fun String.unescapeHtml(): String {
    if (!contains('&')) return this
    val named =
        replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
    val numeric =
        NUMERIC_ENTITY.replace(named) { m ->
            val code = m.groupValues[2].toIntOrNull(if (m.groupValues[1].isEmpty()) 10 else 16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
    return numeric.replace("&amp;", "&")
}
