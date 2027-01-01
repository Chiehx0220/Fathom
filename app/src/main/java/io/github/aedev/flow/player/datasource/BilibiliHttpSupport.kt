package io.github.aedev.flow.player.datasource

import android.net.Uri
import android.util.Log
import io.github.aedev.flow.bilibili.BilibiliCdn
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Bilibili CDN detection, headers, hedging parameters; separate from [YouTubeHttpDataSource]. */
object BilibiliHttpSupport {
    // Hedge delay (median ~0.2s, tail 2-7s).
    private const val HEDGE_DELAY_MS = 600L

    // Slow-open log threshold.
    const val SLOW_OPEN_LOG_MS = 1_000L

    private val hedgeExecutor: ExecutorService =
        Executors.newCachedThreadPool { runnable -> Thread(runnable, "bili-hedge").apply { isDaemon = true } }

    // Desktop UA matching localserver CDN proxy (Akamai UA check unconfirmed).
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val warnedNoMirrors = AtomicBoolean(false)

    fun isBilibiliCdnUri(uri: Uri): Boolean = uri.host?.let(BilibiliCdn::isCdnHost) == true

    // No Cookie header: 403 with cookie; proxy parity (User-Agent/Referer/Origin).
    fun headers(): Map<String, String> = BilibiliCdn.headers()

    /** First mirror of [url] to answer; player and web relay. [open] throws on refusal. */
    internal fun <T> openFastest(
        url: String,
        open: (String) -> T,
        close: (T) -> Unit,
    ): HedgedOpen.Winner<T> {
        val mirrors = BilibiliMirrors.groupFor(url)
        if (mirrors == null) {
            warnIfNoMirrors(url.toHttpUrlOrNull()?.host)
            return HedgedOpen.Winner(open(url), url, hedged = false)
        }
        return HedgedOpen.race(mirrors.order(), HEDGE_DELAY_MS, hedgeExecutor, open, close).also { mirrors.markWinner(it.url) }
    }

    private fun warnIfNoMirrors(host: String?) {
        if (warnedNoMirrors.compareAndSet(false, true)) {
            Log.w("BiliCdn", "no mirror group registered for host=$host; requests are not hedged")
        }
    }
}
