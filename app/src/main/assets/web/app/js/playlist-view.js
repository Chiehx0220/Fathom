// Own and followed playlists.
import { api } from './api.js';
import { listView } from './list.js';
import { ghost } from './ghost.js';
import { register, KEEP_MS } from './screens.js';
import { button } from './ui.js';
import { t, tn, toast, h } from './util.js';

const ownPlaylistHead = (id, meta) => {
    const title = h('h1', {}, meta.name);
    const rename = button(t('rename'), 'title', () => {
        const name = (prompt(t('playlist_name'), meta.name) || '').trim();
        if (!name || name === meta.name) return;
        api.playlistRename(id, name)
            .then(() => { meta.name = name; title.textContent = name; toast(t('playlist_renamed')); })
            .catch(() => toast(t('could_not_change')));
    }, '', 'rename');
    const remove = button(t('delete_playlist'), 'delete', () => {
        if (!confirm(t('confirm_delete_playlist', { name: meta.name }))) return;
        api.playlistDelete(id)
            .then(() => { toast(t('playlist_deleted')); location.hash = '#/library?tab=playlists'; })
            .catch(() => toast(t('could_not_remove')));
    }, '', 'delete-playlist');
    return h('div', { class: 'head' }, title, h('span', { class: 'card-meta' }, tn('count_videos', meta.videoCount)), h('span', { class: 'grow' }), rename, remove);
};

// Header placeholder with real buttons (layout parity).
const ghostHead = (...buttons) => ghost.quiet(h('div', { class: 'head', style: 'flex-wrap:nowrap' },
    h('h1', { style: 'flex:0 1 200px' }, ghost.line()), h('span', { class: 'card-meta', style: 'flex:0 1 120px' }, ghost.line('short')), h('span', { class: 'grow' }), ...buttons));

register('mylist', {
    async render(root, params, scope) {
        const id = params.u;
        await listView(root, {
            before: [],
            lead: [ghostHead(button(t('rename'), 'title', null), button(t('delete_playlist'), 'delete', null))],
            queue: true,
            empty: { art: 'boat', title: t('playlist_empty'), text: t('playlist_empty_hint') },
            decorate: (row) => { row.fromPlaylist = id; },
            fetch: async () => {
                const body = await scope.api.myList(id);
                return { items: body.videos, next: null, extra: [ownPlaylistHead(id, body.playlist)] };
            },
        }, scope);
    },
});

register('playlist', {
    keepFor: () => KEEP_MS,
    async render(root, params, scope) {
        const service = parseInt(params.s, 10);
        const id = params.u;
        /** @type {any} */
        let meta = null;
        await listView(root, {
            before: [],
            lead: [ghostHead(button(t('bookmark'), 'star', null))],
            queue: true,
            empty: { art: 'boat', title: t('playlist_empty'), text: t('playlist_empty_hint') },
            fetch: async (cursor) => {
                const body = await scope.api.playlist(service, id, cursor);
                if (!meta) {
                    meta = body.playlist;
                    const bookmark = button(t(meta.isBookmarked ? 'bookmarked' : 'bookmark'), 'star', () => {
                        const on = !meta.isBookmarked;
                        api.bookmarkPlaylist({ id, name: meta.name, service }, on).then(() => {
                            meta.isBookmarked = on;
                            toast(t(on ? 'playlist_bookmarked' : 'bookmark_removed'));
                            bookmark.classList.toggle('on', on);
                        }).catch(() => toast(t('could_not_change')));
                    }, meta.isBookmarked ? 'on' : '', 'bookmark');
                    const detail = [meta.uploaderName, meta.videoCount >= 0 ? tn('count_videos', meta.videoCount) : ''].filter(Boolean).join(' · ');
                    const head = h('div', { class: 'head' }, h('h1', {}, meta.name), h('span', { class: 'card-meta' }, detail), h('span', { class: 'grow' }), bookmark);
                    return { items: body.videos, next: body.nextPage, extra: [head] };
                }
                return { items: body.videos, next: body.nextPage };
            },
        }, scope);
    },
});
