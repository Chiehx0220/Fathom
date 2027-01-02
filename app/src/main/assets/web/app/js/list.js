// Video list: rows with selection detail pane, auto load-more.
import { api } from './api.js';
import { queue } from './queue.js';
import { layout } from './layout.js';
import { ghost, ghostBody } from './ghost.js';
import { focus } from './focus.js';
import { link, meta, videoCard, videoRow, button, empty, pager as makePager } from './ui.js';
import { $, $$, fullImage, duration, t, toast, h } from './util.js';

// Detail pane of selected row.
const paneFor = (el) => {
    const v = el.item;
    return [
        h('div', { class: 'thumb' }, v.thumbnailUrl ? fullImage(v.thumbnailUrl) : null, v.duration > 0 ? h('span', { class: 'dur' }, duration(v.duration)) : null),
        h('h2', {}, v.title),
        h('p', {}, meta(v)),
        h('div', { class: 'btns' },
            button(t('play'), 'play_arrow', () => { location.hash = link.watch(v); }, 'primary', 'pane-play'),
            button(t(el.inWatchLater ? 'saved' : 'watch_later'), 'schedule', () => api.watchLater(v, !el.inWatchLater)
                .then(() => {
                    el.inWatchLater = !el.inWatchLater;
                    toast(t(el.inWatchLater ? 'saved_to_later' : 'removed_from_later'));
                })
                .catch(() => toast(t('could_not_save'))), '', 'pane-later'),
            v.channelId ? button(t('channel'), 'account_circle', () => { location.hash = link.channel(v.channelId, v.serviceId); }, '', 'pane-channel') : null),
    ];
};

// options: { fetch(cursor) -> { items, next }, decorate(el), empty: { art, title, text }, before: [elements], lead: [header placeholders until `extra`], queue: Play all / Shuffle }
// Grid layout: no detail pane; load near `more`.
export const listView = async (root, options, scope) => {
    const wide = layout.current() === 'grid';
    const itemSelector = wide ? '.card' : '.row-item';
    const list = h('div', { class: wide ? 'grid' : 'list' });
    const pane = h('aside', { class: 'pane', data: { zone: 'pane' } });
    const loaded = [];
    /** @type {any} */
    let pager = null;

    const showPane = (el) => { if (el?.item && el.kind === 'video') pane.replaceChildren(...paneFor(el)); };
    scope.onSelect((el) => {
        if (!list.contains(el)) return;
        showPane(el);
        pager.near(el);
    });

    const remove = (el) => {
        focus.remove(el, $$(itemSelector, list));
        if (!$(itemSelector, list)) root.replaceChildren(...(options.before || []), empty(options.empty.art, options.empty.title, options.empty.text));
    };

    const append = (items) => {
        const rows = [];
        for (const item of items) {
            loaded.push(item);
            const row = wide ? videoCard(item) : videoRow(item);
            if (options.decorate) options.decorate(row);
            row.onRemoved = () => remove(row);
            list.append(row);
            rows.push(row);
        }
        return rows;
    };

    pager = makePager({ list, selector: itemSelector, fetch: options.fetch, add: append, ghosts: [wide ? 12 : 6, !wide], auto: wide, scope });
    const { more } = pager;
    const ghostStart = options.queue ? ghost.quiet(queue.buttons(() => [])) : null;
    root.replaceChildren(...[...(options.before || []), ...(options.lead || []), ghostStart, ghostBody(wide)].filter(Boolean));
    const first = await options.fetch(null);
    if (!scope.live()) return;
    if (!first.items.length && !first.extra?.length) {
        root.replaceChildren(...(options.before || []), empty(options.empty.art, options.empty.title, options.empty.text));
        return;
    }
    append(first.items);
    pager.start(first.next);
    const body = wide ? h('div', {}, list, more) : h('div', { class: 'split' }, h('div', { data: { zone: 'list' } }, list, more), pane);
    const start = options.queue && first.items.length ? queue.buttons(() => loaded.filter((v) => v.kind !== 'channel')) : null;
    root.replaceChildren(...[...(options.before || []), ...(first.extra || []), start, first.items.length ? body : null].filter(Boolean));
    const firstRow = $(itemSelector, list);
    if (firstRow && !wide) showPane(firstRow);
};
