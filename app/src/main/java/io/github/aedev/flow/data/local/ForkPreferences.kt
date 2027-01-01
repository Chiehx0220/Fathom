package io.github.aedev.flow.data.local

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.source.BilibiliUsage
import io.github.aedev.flow.utils.optional
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

// Fork preferences on player store (separate from upstream class, merge isolation).
private object ForkKeys {
    val HOME_CONTENT_SOURCE_FILTER = stringPreferencesKey("home_content_source_filter")
    val EXPLORE_SOURCE = stringPreferencesKey("explore_source")
    val SUBSCRIPTION_SOURCE = stringPreferencesKey("subscription_source")
    val SEARCH_SOURCE = stringPreferencesKey("search_source")
    val BILIBILI_ENABLED = booleanPreferencesKey("bilibili_enabled")
    val BILIBILI_OFFERED = booleanPreferencesKey("bilibili_offered")
}

private val PlayerPreferences.store get() = context.playerPreferencesDataStore

private suspend fun PlayerPreferences.pick(
    key: Preferences.Key<String>,
    source: HomeContentSourceFilter,
) {
    store.edit { it[key] = source.name }
}

/** Bilibili switch, app and web; unset after setup: [adoptBilibili]. */
val PlayerPreferences.bilibiliEnabled: Flow<Boolean>
    get() =
        store.data
            .map(::usesBilibili)
            .distinctUntilChanged()

private suspend fun PlayerPreferences.usesBilibili(stored: Preferences): Boolean =
    stored[ForkKeys.BILIBILI_ENABLED] ?: adoptBilibili(stored)

/** Pre-switch install: on by earlier pick or [BilibiliUsage]; persisted once. */
private suspend fun PlayerPreferences.adoptBilibili(stored: Preferences): Boolean {
    if (!onboardingDone.first()) return false
    val picked =
        listOf(ForkKeys.HOME_CONTENT_SOURCE_FILTER, ForkKeys.EXPLORE_SOURCE)
            .any { HomeContentSourceFilter.fromStoredName(stored[it]) != HomeContentSourceFilter.YOUTUBE }
    val used = picked || optional("Bilibili usage") { BilibiliUsage.of(context).any() } ?: return false
    store.edit { if (ForkKeys.BILIBILI_ENABLED !in it) it[ForkKeys.BILIBILI_ENABLED] = used }
    return used
}

/** First enable: mixed Home default. */
suspend fun PlayerPreferences.setBilibiliEnabled(enabled: Boolean) {
    store.edit {
        it[ForkKeys.BILIBILI_ENABLED] = enabled
        if (enabled && ForkKeys.HOME_CONTENT_SOURCE_FILTER !in it) {
            it[ForkKeys.HOME_CONTENT_SOURCE_FILTER] = HomeContentSourceFilter.MIX.name
        }
    }
}

/** One-shot per profile, Bilibili off only. */
suspend fun PlayerPreferences.takeBilibiliOffer(): Boolean {
    if (bilibiliEnabled.first()) return false
    var due = false
    store.edit {
        due = it[ForkKeys.BILIBILI_OFFERED] != true
        it[ForkKeys.BILIBILI_OFFERED] = true
    }
    return due
}

/** Stored pick; YouTube while Bilibili is off. */
private fun PlayerPreferences.source(key: Preferences.Key<String>): Flow<HomeContentSourceFilter> =
    store.data.map {
        if (usesBilibili(it)) HomeContentSourceFilter.fromStoredName(it[key]) else HomeContentSourceFilter.YOUTUBE
    }

/** Stored Home source; pinned source when isolated. */
val PlayerPreferences.homeContentSourceFilter: Flow<HomeContentSourceFilter>
    get() = IsolatedHomeFeed.source?.let(::flowOf) ?: source(ForkKeys.HOME_CONTENT_SOURCE_FILTER)

suspend fun PlayerPreferences.setHomeContentSourceFilter(filter: HomeContentSourceFilter) =
    pick(ForkKeys.HOME_CONTENT_SOURCE_FILTER, filter)

/** Explore source: YouTube or Bilibili. */
val PlayerPreferences.exploreSource: Flow<HomeContentSourceFilter>
    get() =
        source(ForkKeys.EXPLORE_SOURCE).map { source ->
            source.takeIf { it == HomeContentSourceFilter.BILIBILI } ?: HomeContentSourceFilter.YOUTUBE
        }

suspend fun PlayerPreferences.setExploreSource(source: HomeContentSourceFilter) = pick(ForkKeys.EXPLORE_SOURCE, source)

/** Subscriptions list source, mixed default; independent of the switch. */
val PlayerPreferences.subscriptionSource: Flow<HomeContentSourceFilter>
    get() =
        store.data
            .map { stored ->
                stored[ForkKeys.SUBSCRIPTION_SOURCE]?.let(HomeContentSourceFilter::fromStoredName)
                    ?: HomeContentSourceFilter.MIX
            }.distinctUntilChanged()

suspend fun PlayerPreferences.setSubscriptionSource(source: HomeContentSourceFilter) = pick(ForkKeys.SUBSCRIPTION_SOURCE, source)

/** Last searched service; fallback: single Home service, YouTube. */
suspend fun PlayerPreferences.searchServiceId(): Int {
    val stored = store.data.first()
    val name = stored[ForkKeys.SEARCH_SOURCE] ?: stored[ForkKeys.HOME_CONTENT_SOURCE_FILTER]
    return HomeContentSourceFilter.fromStoredName(name).serviceId ?: ServiceIds.YOUTUBE
}

suspend fun PlayerPreferences.setSearchService(serviceId: Int) =
    pick(ForkKeys.SEARCH_SOURCE, HomeContentSourceFilter.entries.first { it.serviceId == serviceId })
