package io.github.aedev.flow.localserver.remote

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.safePreferencesDataStore
import io.github.aedev.flow.data.profile.StoreScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Screen destinations, default order. */
internal enum class RemotePlace(
    val command: String,
    val label: Int,
    val icon: ImageVector,
) {
    SUBSCRIPTIONS("goto:subscriptions", R.string.remote_subscriptions, Icons.Default.Subscriptions),
    LIBRARY("goto:library", R.string.library, Icons.Default.VideoLibrary),
    SHORTS("goto:shorts", R.string.nav_shorts, Icons.Default.PlayArrow),
    NOTIFICATIONS("goto:notifications", R.string.notifications, Icons.Default.Notifications),
    PROFILES("profiles", R.string.remote_switch_profile, Icons.Default.Person),
    SETTINGS("goto:settings", R.string.remote_settings, Icons.Default.Settings),
}

/** Leading places on the Directions page; the rest in the More sheet. */
internal const val PLACES_ON_PAGE = 2

/** Stored order: unknown names dropped, missing places appended. */
internal fun placesFrom(stored: String?): List<RemotePlace> {
    val named = stored.orEmpty().split(',').mapNotNull { name -> RemotePlace.entries.find { it.name == name } }
    return (named + RemotePlace.entries).distinct()
}

internal fun List<RemotePlace>.stored(): String = joinToString(",") { it.name }

private val Context.remotePlaces by safePreferencesDataStore(name = "remote_places", scope = StoreScope.DEVICE)
private val PlaceOrder = stringPreferencesKey("order")

internal class RemotePlaces(
    val order: List<RemotePlace>,
    val arrange: (List<RemotePlace>) -> Unit,
)

@Composable
internal fun rememberRemotePlaces(): RemotePlaces {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val order by remember(context) { context.remotePlaces.data.map { placesFrom(it[PlaceOrder]) } }
        .collectAsState(initial = RemotePlace.entries)
    return RemotePlaces(order) { places -> scope.launch { context.remotePlaces.edit { it[PlaceOrder] = places.stored() } } }
}
