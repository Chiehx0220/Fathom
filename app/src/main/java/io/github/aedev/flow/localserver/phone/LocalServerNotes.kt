package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.bilibili.serviceIdOfChannel
import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.data.notes.Note
import io.github.aedev.flow.data.notes.NoteKind
import io.github.aedev.flow.data.notes.NoteMoments
import io.github.aedev.flow.data.notes.NoteSubject
import io.github.aedev.flow.localserver.api.toDto
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.http.BadRequestException
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.serverScope
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.localserver.web.WebFormat
import io.github.aedev.flow.ui.screens.notes.NotesFilter
import io.github.aedev.flow.ui.screens.notes.NotesSort
import io.github.aedev.flow.ui.screens.notes.visibleNotes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable

// Notes bridge: repository, filter, sort setting, timestamps, backfill.

private const val MAX_NOTE_CHARS = 20_000

@Serializable
internal class MomentDto(
    val seconds: Long,
    val label: String,
)

@Serializable
internal class NoteDto(
    val kind: String,
    val id: String,
    val text: String,
    val updatedAt: Long,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val duration: Int,
    val url: String,
    val serviceId: Int,
    val moments: List<MomentDto>,
)

/** [enabled]: phone note switch for this kind. */
@Serializable
internal class NoteState(
    val enabled: Boolean,
    val note: NoteDto?,
)

@Serializable
internal class NotesDto(
    val sort: String,
    val notes: List<NoteDto>,
)

private fun Note.toDto(): NoteDto {
    val serviceId = if (kind == NoteKind.Video) serviceIdOfVideo(targetId) else serviceIdOfChannel(targetId)
    val duration = subject?.durationSeconds ?: 0
    return NoteDto(
        kind = kind.name.lowercase(),
        id = targetId,
        text = text,
        updatedAt = updatedAt,
        title = subject?.title.orEmpty(),
        channelName = subject?.channelName.orEmpty(),
        thumbnailUrl = WebFormat.getThumbnailUrl(subject?.thumbnailUrl.orEmpty()),
        duration = duration,
        url = if (kind == NoteKind.Video) videoIdToUrl(targetId, serviceId) else channelIdToUrl(targetId, serviceId),
        serviceId = serviceId,
        moments = NoteMoments.timeline(text, duration * 1000L).map { MomentDto(it.positionMs / 1000, it.label) },
    )
}

internal fun RequestContext.handleApiNotes(params: Query): NotesDto {
    val graph = localServerEntryPoint(dbHelper.appContext)
    val preferences = graph.playerPreferences()
    return runBlocking {
        params["sort"]?.let { preferences.setNotesSort(NotesSort.fromName(it).name) }
        val sort = NotesSort.fromName(preferences.notesSort.first())
        val filter = NotesFilter.entries.firstOrNull { it.name.equals(params["filter"], ignoreCase = true) } ?: NotesFilter.All
        val all = graph.notesRepository().observeAll().first()
        val backfill = dbHelper.noteBackfill
        serverScope.launch { runCatching { backfill.fill(all) } }
        NotesDto(sort.name, all.visibleNotes(params["query"].orEmpty(), filter, sort).map { it.toDto() })
    }
}

/** `id`: video or channel address. `text` (POST): save, blank: delete. */
internal fun RequestContext.handleApiNote(params: Query): NoteState {
    val kind =
        NoteKind.entries.firstOrNull { it.name.equals(params["kind"], ignoreCase = true) } ?: throw BadRequestException("Unknown kind")
    val address = params.required("id")
    val targetId =
        if (kind == NoteKind.Video) {
            LocalServerMedia.getVideoId(address).ifEmpty { throw BadRequestException("Not a video") }
        } else {
            channelUrlToId(address) ?: address
        }
    val graph = localServerEntryPoint(dbHelper.appContext)
    val preferences = graph.playerPreferences()
    val repository = graph.notesRepository()
    return runBlocking {
        params["text"]?.let { text ->
            if (text.length > MAX_NOTE_CHARS) throw BadRequestException("Note too long")
            repository.save(kind, targetId, text, params.noteSubject())
        }
        val switch = if (kind == NoteKind.Video) preferences.effectiveVideoNotesEnabled else preferences.effectiveChannelNotesEnabled
        NoteState(switch.first(), repository.get(kind, targetId)?.toDto())
    }
}

private fun Query.noteSubject(): NoteSubject? {
    val title = this["title"]?.takeIf { it.isNotBlank() } ?: return null
    return NoteSubject(
        title = title,
        channelName = this["channelName"].orEmpty(),
        channelId = channelUrlToId(this["channelId"]) ?: this["channelId"].orEmpty(),
        thumbnailUrl = this["thumbnailUrl"].orEmpty(),
        durationSeconds = int("duration") ?: 0,
        channelAvatarUrl = this["channelAvatarUrl"].orEmpty(),
    )
}
