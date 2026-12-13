// Library tabs, continue-watching list.
import { api } from './api.js';
import { listView } from './list.js';
import { layout } from './layout.js';
import { ghost, ghostBody } from './ghost.js';
import { notes } from './notes.js';
import { focus } from './focus.js';
import { reload } from './router.js';
import { register } from './screens.js';
import { playlistCard, button, tabRow, empty, pill } from './ui.js';
import { store } from './store.js';
import { h, t } from './util.js';

// `continuing`: unfinished only (Home shelf).
const historyList = (root, { before, continuing }, scope) => {
    const service = store.service;
    const load = async () => {
        if (!continuing) return (await scope.api.history()).videos || [];
        return ((await scope.api.continueWatching()).videos || []).filter((v) => v.serviceId === service);
    };
    const orderOf = (items) => items.map((v) => v.url).join();
    let order = '';
    // Remote change: reload on row or order change.
    const onChange = continuing ? api.onContinueChange : api.onHistoryChange;
    scope.subscribe(() => onChange(async (remote) => {
        if (remote && orderOf(await load().catch(() => [])) === order) return;
        if (scope.live()) reload();
    }));
    return listView(root, {
        before,
        empty: continuing
            ? { art: 'boat', title: t('nothing_in_progress'), text: t('nothing_in_progress_hint') }
            : { art: 'boat', title: t('nothing_watched'), text: t('nothing_watched_hint') },
        decorate: (row) => { row.fromHistory = true; },
        fetch: async () => {
            const items = await load();
            order = orderOf(items);
            return { items, next: null };
        },
    }, scope);
};

register('history', {
    async render(root, params, scope) {
        // Kept for ?filter=continuing and old links.
        if (params.filter !== 'continuing') { location.replace('#/library?tab=history'); return; }
        await historyList(root, { before: [h('div', { class: 'head' }, h('h1', {}, t('continue_watching')))], continuing: true }, scope);
    },
});

// Selecting re-renders with ?tab=.
const tabPills = (route, tabs, active) => tabRow(tabs.map(([id, label]) => pill(label, null, id === active, () => { location.hash = `#/${route}?tab=${id}`; }, 'pill-' + id)));
const ofService = (service) => (item) => item.serviceId === undefined || item.serviceId === service;

const LIBRARY_TABS = [['history', t('tab_history')], ['later', t('watch_later')], ['liked', t('liked_videos')], ['playlists', t('playlists')], ['downloads', t('tab_downloads')], ['notes', t('notes')]];

// Plain video-list tabs.
const LIBRARY_LISTS = {
    later: {
        empty: { art: 'boat', title: t('nothing_saved'), text: t('nothing_saved_hint') },
        load: async (service) => (await api.library(service)).watchLater,
        decorate: (row) => { row.inWatchLater = true; },
    },
    liked: {
        empty: { art: 'boat', title: t('no_liked'), text: t('no_liked_hint') },
        load: async () => (await api.liked()).videos,
        decorate: (row) => { row.fromLiked = true; },
    },
    downloads: {
        empty: { art: 'calm', title: t('no_downloads'), text: t('no_downloads_hint') },
        load: async () => (await api.downloads()).videos,
    },
};

register('library', {
    calmReturn: true,
    skeleton: (params) => {
        const tab = LIBRARY_TABS.some((t) => t[0] === params.tab) ? params.tab : 'history';
        const wide = layout.current() === 'grid';
        const body = tab === 'playlists' ? ghost.screenful('grid', 8, (p) => playlistCard(p)) : ghostBody(wide);
        return [h('div', { class: 'head' }, h('h1', {}, t('tab_library'))), ghost.quiet(tabPills('library', LIBRARY_TABS, tab)), body];
    },
    async render(root, params, scope) {
        const tab = LIBRARY_TABS.some((t) => t[0] === params.tab) ? params.tab : 'history';
        const service = store.service;
        const pills = tabPills('library', LIBRARY_TABS, tab);
        const head = h('div', { class: 'head' }, h('h1', {}, t('tab_library')), h('span', { class: 'grow' }),
            button(t('recap'), 'history', () => { location.hash = '#/recap'; }, '', 'recap'));
        const sameService = ofService(service);
        const before = [head, pills];

        if (tab === 'notes') {
            await notes.page(root, before, params, scope);
            return;
        }

        if (tab === 'history') {
            await historyList(root, { before, continuing: false }, scope);
            return;
        }

        const source = LIBRARY_LISTS[tab];
        if (source) {
            await listView(root, {
                before,
                queue: true,
                empty: source.empty,
                decorate: source.decorate,
                fetch: async () => ({ items: (await source.load(service)).filter(sameService), next: null }),
            }, scope);
            return;
        }

        const lib = await scope.api.library(service);
        if (!scope.live()) return;
        const cards = [...(lib.mine || []), ...(lib.playlists || []).filter(sameService)].map((item) => {
            const card = playlistCard(item);
            card.onRemoved = () => focus.remove(card);
            return card;
        });
        root.replaceChildren(...before, cards.length
            ? h('div', { class: 'grid' }, cards)
            : empty('boat', t('no_bookmarks'), t('no_bookmarks_hint')));
    },
});
