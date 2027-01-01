package io.github.aedev.flow.data.source

private val BilibiliName = Regex("bilibili|嗶哩嗶哩|哔哩哔哩|(?<![a-z])b站", RegexOption.IGNORE_CASE)
private val Spaces = Regex("\\s+")

/** [query] without the site name when it names Bilibili (possibly empty); null otherwise. */
internal fun bilibiliQuery(query: String): String? =
    if (BilibiliName in query) query.replace(BilibiliName, " ").replace(Spaces, " ").trim() else null
