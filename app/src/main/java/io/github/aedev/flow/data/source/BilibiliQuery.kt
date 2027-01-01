package io.github.aedev.flow.data.source

private val BilibiliName = Regex("bilibili|嗶哩嗶哩|哔哩哔哩|(?<![a-z])b站", RegexOption.IGNORE_CASE)
private val Spaces = Regex("\\s+")

/** [query] minus the site name (possibly empty); null: Bilibili not named. */
internal fun bilibiliQuery(query: String): String? =
    if (BilibiliName in query) query.replace(BilibiliName, " ").replace(Spaces, " ").trim() else null
