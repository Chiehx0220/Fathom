// Library tabs, continue-watching list.
(() => {
const h = FT.h;

// `continuing`: unfinished only (Home shelf).
const historyList = (root, { before, continuing }, scope) => {
    const service = FT.store.service;
    const load = async () => {
        if (!continuing) return (await FT.api.history()).videos || [];
        return ((await FT.api.continueWatching()).videos || []).filter((v) => v.serviceId === service);
    };
    const orderOf = (items) => items.map((v) => v.url).join();
    let order = '';
    // Remote change: reload on row or order change.
    const onChange = continuing ? FT.api.onContinueChange : FT.api.onHistoryChange;
    scope.subscribe(() => onChange(async (remote) => {
        if (remote && orderOf(await load().catch(() => [])) === order) return;
        if (scope.live()) FT.reload();
    }));
    return FT.listView(root, {
        before,
        empty: continuing
            ? { art: 'boat', title: FT.t('nothing_in_progress'), text: FT.t('nothing_in_progress_hint') }
            : { art: 'boat', title: FT.t('nothing_watched'), text: FT.t('nothing_watched_hint') },
        decorate: (row) => { row.fromHistory = true; },
        fetch: async () => {
            const items = await load();
            order = orderOf(items);
            return { items, next: null };
        },
    }, scope);
};

FT.register('history', {
    async render(root, params, scope) {
        // Kept for ?filter=continuing and old links.
        if (params.filter !== 'continuing') { location.replace('#/library?tab=history'); return; }
        await historyList(root, { before: [h('div', { class: 'head' }, h('h1', {}, FT.t('continue_watching')))], continuing: true }, scope);
    },
});

// Selecting re-renders with ?tab=.
const tabPills = (route, tabs, active) => FT.tabRow(tabs.map(([id, label]) => FT.pill(label, null, id === active, () => { location.hash = `#/${route}?tab=${id}`; }, 'pill-' + id)));
const ofService = (service) => (item) => item.serviceId === undefined || item.serviceId === service;

const LIBRARY_TABS = [['history', FT.t('tab_history')], ['later', FT.t('watch_later')], ['liked', FT.t('liked_videos')], ['playlists', FT.t('playlists')], ['downloads', FT.t('tab_downloads')], ['notes', FT.t('notes')]];

// Plain video-list tabs.
const LIBRARY_LISTS = {
    later: {
        empty: { art: 'boat', title: FT.t('nothing_saved'), text: FT.t('nothing_saved_hint') },
        load: async (service) => (await FT.api.library(service)).watchLater,
        decorate: (row) => { row.inWatchLater = true; },
    },
    liked: {
        empty: { art: 'boat', title: FT.t('no_liked'), text: FT.t('no_liked_hint') },
        load: async () => (await FT.api.liked()).videos,
        decorate: (row) => { row.fromLiked = true; },
    },
    downloads: {
        empty: { art: 'calm', title: FT.t('no_downloads'), text: FT.t('no_downloads_hint') },
        load: async () => (await FT.api.downloads()).videos,
    },
};

FT.register('library', {
    skeleton: (params) => {
        const tab = LIBRARY_TABS.some((t) => t[0] === params.tab) ? params.tab : 'history';
        const wide = FT.layout.current() === 'grid';
        const body = tab === 'playlists' ? FT.ghost.screenful('grid', 8, (p) => FT.playlistCard(p)) : FT.ghostBody(wide);
        return [h('div', { class: 'head' }, h('h1', {}, FT.t('tab_library'))), FT.ghost.quiet(tabPills('library', LIBRARY_TABS, tab)), body];
    },
    async render(root, params, scope) {
        // Legacy ?tab=feed|channels.
        if (params.tab === 'feed' || params.tab === 'channels') { location.replace('#/subscriptions?tab=' + params.tab); return; }
        const tab = LIBRARY_TABS.some((t) => t[0] === params.tab) ? params.tab : 'history';
        const service = FT.store.service;
        const pills = tabPills('library', LIBRARY_TABS, tab);
        const head = h('div', { class: 'head' }, h('h1', {}, FT.t('tab_library')), h('span', { class: 'grow' }),
            FT.button(FT.t('recap'), 'history', () => { location.hash = '#/recap'; }, '', 'recap'));
        const sameService = ofService(service);
        const before = [head, pills];

        if (tab === 'notes') {
            await FT.notes.page(root, before, params, scope);
            return;
        }

        if (tab === 'history') {
            await historyList(root, { before, continuing: false }, scope);
            return;
        }

        const source = LIBRARY_LISTS[tab];
        if (source) {
            await FT.listView(root, {
                before,
                queue: true,
                empty: source.empty,
                decorate: source.decorate,
                fetch: async () => ({ items: (await source.load(service)).filter(sameService), next: null }),
            }, scope);
            return;
        }

        const lib = await FT.api.library(service);
        if (!scope.live()) return;
        const cards = [...(lib.mine || []), ...(lib.playlists || []).filter(sameService)].map((item) => {
            const card = FT.playlistCard(item);
            card.onRemoved = () => FT.focus.remove(card);
            return card;
        });
        root.replaceChildren(...before, cards.length
            ? h('div', { class: 'grid' }, cards)
            : FT.empty('boat', FT.t('no_bookmarks'), FT.t('no_bookmarks_hint')));
    },
});
})();
