package io.github.aedev.flow.data.local

import kotlin.reflect.KProperty

/** Home state kept apart for the phone and the headless (web) build. */
internal class PerHomeBuild<T>(
    initial: T,
) {
    private var phone = initial
    private var headless = initial

    operator fun getValue(
        owner: Any?,
        property: KProperty<*>,
    ): T = if (IsolatedHomeFeed.headless) headless else phone

    operator fun setValue(
        owner: Any?,
        property: KProperty<*>,
        value: T,
    ) {
        if (IsolatedHomeFeed.headless) headless = value else phone = value
    }
}
