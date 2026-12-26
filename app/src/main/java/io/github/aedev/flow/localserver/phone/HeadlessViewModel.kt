package io.github.aedev.flow.localserver.phone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore

/** Screenless phone ViewModel: lazy build, explicit clear. */
internal class HeadlessViewModel<T : ViewModel>(
    private val type: Class<T>,
    private val create: () -> T,
) {
    private var store: ViewModelStore? = null

    @Volatile var current: T? = null
        private set

    @Synchronized
    fun get(): T =
        current ?: run {
            val owner = ViewModelStore().also { store = it }
            val factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <V : ViewModel> create(modelClass: Class<V>): V = this@HeadlessViewModel.create() as V
                }
            ViewModelProvider(owner, factory)[type].also { current = it }
        }

    /** ViewModel scope cancelled. */
    @Synchronized
    fun release() {
        store?.clear()
        store = null
        current = null
    }
}

/** Server stop: every hosted ViewModel. */
internal fun releaseHeadlessViewModels() {
    releaseLocalServerHomes()
    releaseLocalServerRecap()
    releaseLocalServerShorts()
}
