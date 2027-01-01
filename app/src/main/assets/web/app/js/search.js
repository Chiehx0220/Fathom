// Search: suggestions, result kinds, video list.
import { api } from './api.js';
import { listView } from './list.js';
import { layout } from './layout.js';
import { ghostBody, ghost } from './ghost.js';
import { register, KEEP_MS } from './screens.js';
import { channelCard, playlistCard, pill, tabRow, empty, failure } from './ui.js';
import { reload } from './router.js';
import { phone } from './phone.js';
import { BILIBILI, offered, searchHash, store } from './store.js';
import { icon, t, h } from './util.js';

const searchField = (value, service) => {
    const input = h('input', { type: 'search', placeholder: t('search_placeholder'), value: value || '', enterkeyhint: 'search', autocomplete: 'off' });
    input.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' && input.value.trim()) { e.preventDefault(); input.blur(); location.hash = searchHash(input.value.trim(), service); }
    });
    return h('div', { class: 'searchbar' }, h('div', { class: 'field', data: { f: '', key: 'search-field' }, onclick: () => input.focus() }, icon('search'), input));
};

const suggestions = (history, onChange) => {
    if (!history.length) return h('div', {});
    return h('div', { class: 'suggest' }, history.map((q) => {
        const row = h('div', { class: 'suggest-row' },
            h('button', { type: 'button', class: 'suggest-item', data: { f: '', key: 'q:' + q }, onclick: () => { location.hash = searchHash(q); } }, icon('history'), h('span', {}, q)),
            h('button', {
                type: 'button', class: 'suggest-del', 'aria-label': t('remove_query', { query: q }), data: { f: '', key: 'del:' + q },
                onclick: () => api.forgetSearch(q).then(() => { row.remove(); onChange(); }),
            }, icon('close')));
        return row;
    }));
};

// YouTube query naming Bilibili: Bilibili on, search there.
const bilibiliHint = (q) => {
    if (q === undefined || q === null) return [];
    const open = async () => {
        if (!offered().some((s) => s.id === BILIBILI)) store.offer((await phone.set({ bilibili: true })).offered);
        store.pick('search', BILIBILI);
        location.hash = q ? searchHash(q, BILIBILI) : '#/search';
    };
    return [h('div', { class: 'pills filters' }, pill(t('search_service', { name: store.serviceName(BILIBILI) }), 'search', false, () => { open().catch(() => {}); }, 'bilibili-search'))];
};

register('search', {
    keepFor: (params) => (params.q ? KEEP_MS : 0),
    async render(root, params, scope) {
        const q = (params.q || '').trim();
        const service = store.source('search', params);
        const field = searchField(q, service);
        if (!q) {
            /** @type {string[]} */
            let history = [];
            try {
                history = await api.searchHistory();
            } catch (error) {
                if (!scope.live()) return;
                // No false empty history.
                if (error.unreachable) { root.replaceChildren(field, failure(error, reload)); return; }
            }
            if (!scope.live()) return;
            root.replaceChildren(...[field, suggestions(history, () => {}), history.length ? null : empty('search', t('search_service', { name: store.serviceName(service) }), t('search_empty_hint'))].filter(Boolean));
            return;
        }
        root.replaceChildren(field, ghost.quiet(tabRow(['videos', 'channels', 'playlists']
            .map((id, i) => pill(t(id), null, i === 0, null, 'ghost-' + id)))), ghostBody(layout.current() === 'grid'));
        // Result kinds from first page, videos first.
        const first = await scope.api.search(service, q, null);
        if (!scope.live()) return;
        const kinds = [['videos', t('videos'), first.videos], ['channels', t('channels'), first.channels], ['playlists', t('playlists'), first.playlists]]
            .filter(([id, , list]) => id === 'videos' || list?.length);
        const firstKind = kinds.find((k) => k[2] && k[2].length);
        const type = kinds.some((k) => k[0] === params.type) ? params.type : firstKind ? firstKind[0] : 'videos';
        const pills = tabRow(kinds.map(([id, label]) => pill(label, null, id === type,
            () => { location.hash = searchHash(q, service, id); }, 'kind-' + id)));
        const before = [field, ...bilibiliHint(first.bilibiliQuery), pills];
        if (type !== 'videos') {
            const cards = (type === 'channels' ? first.channels : first.playlists).map(type === 'channels' ? channelCard : playlistCard);
            root.replaceChildren(...before, h('div', { class: 'grid' }, cards));
            return;
        }
        let served = false;
        await listView(root, {
            before,
            empty: { art: 'search', title: t('no_results'), text: t('no_results_hint', { query: q }) },
            async fetch(cursor) {
                if (!cursor && !served) { served = true; return { items: first.videos || [], next: first.nextPage }; }
                const body = await scope.api.search(service, q, cursor);
                return { items: body.videos || [], next: body.nextPage };
            },
        }, scope);
    },
});
