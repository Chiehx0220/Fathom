package io.github.aedev.flow.localserver.phone

/** Head size compared for "differs from shown". */
private const val HEAD = 10

/** Served recommendations: applied snapshot, one held candidate; swapped only by [apply]. */
internal class HomeFeedBook<T>(
    private val key: (T) -> String,
) {
    class Snapshot<T>(
        val rev: Long,
        val items: List<T>,
    )

    var snapshot: Snapshot<T>? = null
        private set

    var pending: List<T>? = null
        private set

    /** Engine output: first non-empty = snapshot, differing head = held; true when held changed. */
    fun offer(candidate: List<T>): Boolean {
        if (candidate.isEmpty()) return false
        val shown = snapshot
        if (shown == null) {
            snapshot = Snapshot(1, candidate)
            return false
        }
        if (sameHead(shown.items, candidate)) return false.also { pending = null }
        if (pending?.let { sameHead(it, candidate) } == true) return false
        pending = candidate
        return true
    }

    /** Later page: new keys only; held list covered by it: dropped. */
    fun extend(page: List<T>) {
        val shown = snapshot ?: return
        val known = shown.items.mapTo(HashSet(), key)
        val added = page.filter { known.add(key(it)) }
        if (added.isNotEmpty()) snapshot = Snapshot(shown.rev, shown.items + added)
        pending = pending?.takeUnless { held -> held.take(HEAD).all { key(it) in known } }
    }

    /** The viewer's accept: held candidate replaces the snapshot. Null without one. */
    fun apply(): Snapshot<T>? {
        val next = pending ?: return snapshot
        return Snapshot(snapshot?.rev?.plus(1) ?: 1, next).also {
            snapshot = it
            pending = null
        }
    }

    private fun sameHead(
        a: List<T>,
        b: List<T>,
    ) = a.take(HEAD).map(key) == b.take(HEAD).map(key)
}
