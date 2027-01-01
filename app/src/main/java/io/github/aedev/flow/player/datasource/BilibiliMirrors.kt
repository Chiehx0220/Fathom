package io.github.aedev.flow.player.datasource

/** Per-stream mirror URLs (own CDN, Akamai); fastest host first ([recordSpeed]), last winner on ties. */
object BilibiliMirrors {
    /** Mirrors of one stream in listed order + last winner. */
    class Group internal constructor(
        val urls: List<String>,
    ) {
        @Volatile
        private var preferred = 0

        /** Try order: measured speed, unmeasured, last winner on ties. */
        fun order(nowMs: Long = System.currentTimeMillis()): List<String> {
            val start = preferred
            return urls.indices
                .map { urls[(start + it) % urls.size] }
                .sortedByDescending { speedOf(it, nowMs) ?: Double.MAX_VALUE }
        }

        fun markWinner(url: String) {
            val index = urls.indexOf(url)
            if (index >= 0) preferred = index
        }
    }

    private const val MAX_GROUPS = 1024

    // Sample: bytes / read wait (network rate); short transfers ignored.
    private const val MIN_SAMPLE_BYTES = 128L * 1024
    private const val MIN_SAMPLE_NANOS = 100_000_000L
    private const val SMOOTHING = 0.5

    // Speed freshness TTL.
    private const val SPEED_TTL_MS = 90_000L

    private class Speed(
        val bytesPerSecond: Double,
        val updatedMs: Long,
    )

    private val speeds = HashMap<String, Speed>()

    private fun hostOf(url: String): String? = runCatching { java.net.URI(url).host }.getOrNull()

    /** Host speed update from a finished transfer. */
    fun recordSpeed(
        url: String,
        bytes: Long,
        readNanos: Long,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (bytes < MIN_SAMPLE_BYTES || readNanos < MIN_SAMPLE_NANOS) return
        val host = hostOf(url) ?: return
        val sample = bytes * 1e9 / readNanos
        synchronized(speeds) {
            val previous = speeds[host]
            val fresh = previous != null && nowMs - previous.updatedMs <= SPEED_TTL_MS
            val smoothed = if (fresh) previous.bytesPerSecond * (1 - SMOOTHING) + sample * SMOOTHING else sample
            speeds[host] = Speed(smoothed, nowMs)
        }
    }

    /** One transfer from [url]: bytes over read wait, reported on [finish]. */
    class Transfer(
        private val url: String,
    ) {
        private var bytes = 0L
        private var nanos = 0L

        fun read(source: () -> Long): Long {
            val startedNanos = System.nanoTime()
            val count = source()
            nanos += System.nanoTime() - startedNanos
            if (count > 0) bytes += count
            return count
        }

        fun finish() {
            recordSpeed(url, bytes, nanos)
            bytes = 0L
            nanos = 0L
        }
    }

    /** Bytes/s last measured on [url] host; null if no fresh measurement. */
    fun speedOf(
        url: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Double? {
        val host = hostOf(url) ?: return null
        val speed = synchronized(speeds) { speeds[host] } ?: return null
        return speed.bytesPerSecond.takeIf { nowMs - speed.updatedMs <= SPEED_TTL_MS }
    }

    // Access-ordered LRU.
    private val groups =
        object : LinkedHashMap<String, Group>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Group>?): Boolean = size > MAX_GROUPS
        }

    /** Stream registration; single URL: no group. */
    fun register(
        primary: String,
        backups: List<String>,
    ) {
        val urls = (listOf(primary) + backups).filter { it.isNotEmpty() }.distinct()
        if (urls.size < 2) return
        val group = Group(urls)
        synchronized(groups) { urls.forEach { groups[it] = group } }
    }

    /** Group of [url] (any of its mirrors); null if no other mirror. */
    fun groupFor(url: String): Group? = synchronized(groups) { groups[url] }

    internal fun clearForTest() {
        synchronized(groups) { groups.clear() }
        synchronized(speeds) { speeds.clear() }
    }
}
