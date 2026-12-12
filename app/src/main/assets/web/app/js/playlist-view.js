// Own and followed playlists.
import { FT } from './ft.js';
const h = FT.h;

const ownPlaylistHead = (id, meta) => {
    const title = h('h1', {}, meta.name);
    const rename = FT.button(FT.t('rename'), 'title', () => {
        const name = (prompt(FT.t('playlist_name'), meta.name) || '').trim();
        if (!name || name === meta.name) return;
        FT.api.playlistRename(id, name)
            .then(() => { meta.name = name; title.textContent = name; FT.toast(FT.t('playlist_renamed')); })
            .catch(() => FT.toast(FT.t('could_not_change')));
    }, '', 'rename');
    const remove = FT.button(FT.t('delete_playlist'), 'delete', () => {
        if (!confirm(FT.t('confirm_delete_playlist', { name: meta.name }))) return;
        FT.api.playlistDelete(id)
            .then(() => { FT.toast(FT.t('playlist_deleted')); location.hash = '#/library?tab=playlists'; })
            .catch(() => FT.toast(FT.t('could_not_remove')));
    }, '', 'delete-playlist');
    return h('div', { class: 'head' }, title, h('span', { class: 'card-meta' }, FT.tn('count_videos', meta.videoCount)), h('span', { class: 'grow' }), rename, remove);
};

// Header placeholder with real buttons (layout parity).
const ghostHead = (...buttons) => FT.ghost.quiet(h('div', { class: 'head' },
    h('h1', { style: 'min-width:200px' }, FT.ghost.line()), h('span', { class: 'card-meta', style: 'min-width:120px' }, FT.ghost.line('short')), h('span', { class: 'grow' }), ...buttons));

FT.register('mylist', {
    async render(root, params, scope) {
        const id = params.u;
        await FT.listView(root, {
            before: [],
            lead: [ghostHead(FT.button(FT.t('rename'), 'title', null), FT.button(FT.t('delete_playlist'), 'delete', null))],
            queue: true,
            empty: { art: 'boat', title: FT.t('playlist_empty'), text: FT.t('playlist_empty_hint') },
            decorate: (row) => { row.fromPlaylist = id; },
            fetch: async () => {
                const body = await scope.api.myList(id);
                return { items: body.videos, next: null, extra: [ownPlaylistHead(id, body.playlist)] };
            },
        }, scope);
    },
});

FT.register('playlist', {
    keepFor: () => FT.KEEP_MS,
    async render(root, params, scope) {
        const service = parseInt(params.s, 10);
        const id = params.u;
        /** @type {any} */
        let meta = null;
        await FT.listView(root, {
            before: [],
            lead: [ghostHead(FT.button(FT.t('bookmark'), 'star', null))],
            queue: true,
            empty: { art: 'boat', title: FT.t('playlist_empty'), text: FT.t('playlist_empty_hint') },
            fetch: async (cursor) => {
                const body = await scope.api.playlist(service, id, cursor);
                if (!meta) {
                    meta = body.playlist;
                    const bookmark = FT.button(FT.t(meta.isBookmarked ? 'bookmarked' : 'bookmark'), 'star', () => {
                        const on = !meta.isBookmarked;
                        FT.api.bookmarkPlaylist({ id, name: meta.name }, on).then(() => {
                            meta.isBookmarked = on;
                            FT.toast(FT.t(on ? 'playlist_bookmarked' : 'bookmark_removed'));
                            bookmark.classList.toggle('on', on);
                        }).catch(() => FT.toast(FT.t('could_not_change')));
                    }, meta.isBookmarked ? 'on' : '', 'bookmark');
                    const detail = [meta.uploaderName, meta.videoCount >= 0 ? FT.tn('count_videos', meta.videoCount) : ''].filter(Boolean).join(' · ');
                    const head = h('div', { class: 'head' }, h('h1', {}, meta.name), h('span', { class: 'card-meta' }, detail), h('span', { class: 'grow' }), bookmark);
                    return { items: body.videos, next: body.nextPage, extra: [head] };
                }
                return { items: body.videos, next: body.nextPage };
            },
        }, scope);
    },
});
