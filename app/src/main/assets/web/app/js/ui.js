// Screen builders: cards, rows, shelves, buttons; item on `el.item`.
import { ghost, pending } from './ghost.js';
import { aiList } from './ailist.js';
import { away } from './offline.js';
import { dearrow } from './dearrow.js';
import { services, store } from './store.js';
import { loader } from './loader.js';
import { $$, enc, cardThumb, duration, t, tn, date, views, serviceOfUrl, h, icon, count } from './util.js';

// Video/channel/playlist link target (native anchors).
export const link = {
    // `local`: finished download from phone file.
    watch: (video) => `#/watch?s=${video.serviceId ?? serviceOfUrl(video.url)}&u=${enc(video.url)}${video.local ? '&local=1' : ''}`,
    channel: (url, service) => `#/channel?s=${service ?? serviceOfUrl(url)}&u=${enc(url)}`,
    playlist: (item) => item.isLocal ? `#/mylist?u=${enc(item.id)}` : `#/playlist?s=${item.serviceId ?? services[0].id}&u=${enc(item.id)}`,
};

export const meta = (v) => [v.channelName, views(v.viewCount), date(v.uploadDate)].filter(Boolean).join(' · ');

// Platform mark; CSS shows it on own-list screens.
const platform = (service) => (services.length > 1
    ? h('span', { class: 'platform', data: { service: String(service ?? services[0].id) } }, store.serviceName(service ?? services[0].id)) : null);

const metaLine = (v) => {
    const facts = meta({ ...v, channelName: '' });
    return h('div', { class: 'card-meta' }, v.channelName || '', platform(v.serviceId), v.channelName && facts ? ' · ' : '', facts);
};

const thumb = (v, badge) => {
    const box = h('div', { class: 'thumb' }, v.thumbnailUrl ? h('img', { src: cardThumb(v.thumbnailUrl), alt: '', loading: 'lazy', decoding: 'async' }) : null);
    if (v.isLive) box.append(h('span', { class: 'dur live' }, t('live')));
    else if (v.duration > 0) box.append(h('span', { class: 'dur' }, duration(v.duration)));
    if (v.progress > 0 && v.progress < 100) box.append(h('div', { class: 'prog' }, h('i', { style: `width:${v.progress}%` })));
    if (badge !== false) box.append(h('span', { class: 'opt' }, icon('menu'), t('options')));
    return box;
};

// Video card.
export const videoCard = (v, key) => {
    const el = h('a', { class: 'card', href: link.watch(v), tabindex: '-1', data: { f: '', key: key || v.url } },
        thumb(v), h('div', { class: 'card-title' }, v.title), metaLine(v));
    el.item = v;
    el.kind = 'video';
    if (v.ghost) return ghost.card(el);
    dearrow.card(el);
    aiList.card(el);
    return el;
};

// Video list row; `onSelect(item)`.
export const videoRow = (v, key) => {
    const el = h('a', { class: 'row-item', href: link.watch(v), tabindex: '-1', data: { f: '', key: key || v.url } },
        thumb(v, false), h('div', { class: 'row-text' }, h('div', { class: 'card-title' }, v.title), metaLine(v)));
    el.item = v;
    el.kind = 'video';
    if (v.ghost) return ghost.card(el);
    dearrow.card(el);
    aiList.card(el);
    return el;
};

export const channelCard = (c) => {
    const box = h('div', { class: 'thumb' }, c.thumbnailUrl ? h('img', { src: c.thumbnailUrl, alt: '', loading: 'lazy', decoding: 'async' }) : null);
    const el = h('a', { class: 'card channel', href: link.channel(c.id, c.serviceId), tabindex: '-1', data: { f: '', key: c.id } },
        box, h('div', { class: 'card-title' }, c.name), h('div', { class: 'card-meta' }, c.subscriberCount >= 0 ? t('count_subscribers', { count: count(c.subscriberCount) }) : ''));
    el.item = c;
    el.kind = 'channel';
    return el;
};

export const playlistCard = (p) => {
    const box = h('div', { class: 'thumb' },
        p.thumbnailUrl ? h('img', { src: p.thumbnailUrl, alt: '', loading: 'lazy', decoding: 'async' }) : null,
        p.videoCount ? h('span', { class: 'dur' }, tn('count_videos', p.videoCount)) : null);
    const el = h('a', { class: 'card', href: link.playlist(p), tabindex: '-1', data: { f: '', key: p.id } }, box, h('div', { class: 'card-title' }, p.name));
    el.item = p;
    el.kind = 'playlist';
    return p.ghost ? ghost.card(el) : el;
};

// Horizontal row: edge fade, pointer-only arrows (no data-f).
export const scroller = (row) => {
    const wrap = h('div', { class: 'row-wrap' });
    const arrow = (dir) => h('button', { type: 'button', class: 'row-arrow ' + dir, tabindex: '-1', 'aria-label': t(dir === 'left' ? 'scroll_left' : 'scroll_right'),
        onclick: () => row.scrollBy({ left: (dir === 'left' ? -1 : 1) * row.clientWidth * 0.85 }) }, icon('chevron_right'));  // icon font has only used icons: left arrow = mirrored right (CSS)
    const update = () => {
        wrap.classList.toggle('can-left', row.scrollLeft > 4);
        wrap.classList.toggle('can-right', row.scrollLeft + row.clientWidth < row.scrollWidth - 4);
    };
    wrap.append(row, arrow('left'), arrow('right'));
    row.addEventListener('scroll', update, { passive: true });
    new ResizeObserver(update).observe(row);
    new MutationObserver(update).observe(row, { childList: true, subtree: true });
    return wrap;
};

// Shelf head, optional full-list link.
export const shelfHead = (title, sub, expand) => (expand
    ? h('a', { class: 'shelf-head expand', href: expand, 'aria-label': t('see_all_named', { title }), data: { f: '', key: 'shelf:' + title } },
        h('h2', {}, title), icon('chevron_right', 'shelf-chev'), sub ? h('span', { class: 'shelf-sub' }, sub) : null, h('em', { class: 'shelf-all' }, t('see_all')))
    : h('div', { class: 'shelf-head' }, h('h2', {}, title), sub ? h('span', {}, sub) : null));

export const shelf = (title, sub, cards, extra = '') => h('section', { class: 'shelf' },
    h('div', { class: 'shelf-head' }, h('h2', {}, title), sub ? h('span', {}, sub) : null),
    scroller(h('div', { class: ('row ' + extra).trim() }, cards)));

// Cursor pager: placeholders, stopped-page retry, optional auto load.
// options: { list, selector, fetch(cursor) -> { items, next }, add(items) -> rows, ghosts?: [count, rows], auto, scope }
/** @param {{list: any, selector: string, fetch: any, add: any, ghosts?: any, auto?: boolean, scope?: any}} options */
export const pager = ({ list, selector, fetch, add, ghosts, auto, scope }) => {
    const note = h('p', { class: 'more-note', hidden: true }, t('could_not_load_more'));
    const loadMore = button(t('load_more'), 'expand_more', () => load(), '', 'load-more');
    const more = h('div', { class: auto ? 'more auto' : 'more', hidden: true }, note, loadMore);
    /** @type {any} */
    let cursor = null;
    let loading = false;
    const nearEnd = auto ? new IntersectionObserver(([entry]) => { if (entry.isIntersecting) load(); }, { rootMargin: '150%' }) : null;
    if (nearEnd) { nearEnd.observe(more); scope.dispose(() => nearEnd.disconnect()); }

    const retry = (on) => {
        more.classList.toggle('manual', on);
        note.hidden = !on;
        loadMore.replaceChildren(icon(on ? 'refresh' : 'expand_more'), t(on ? 'try_again' : 'load_more'));
    };
    const start = (next) => { cursor = next || null; more.hidden = !cursor; };

    async function load() {
        if (loading || !cursor) return;
        loading = true;
        const wait = ghosts ? pending(list, ...ghosts) : { settle() {}, cancel() {} };
        try {
            const page = await fetch(cursor);
            if (!scope.live()) return;
            wait.settle(add(page.items));
            start(page.next);
            retry(!!cursor && !page.items.length);
            // Still in range: observer re-arm.
            if (cursor && page.items.length && nearEnd) { nearEnd.unobserve(more); nearEnd.observe(more); }
        } catch (error) {
            if (scope.live()) retry(true);
        } finally {
            wait.cancel();
            loading = false;
        }
    }

    return {
        more,
        start,
        // Key selection within the last rows.
        near(el) {
            const rows = $$(selector, list);
            const at = rows.indexOf(el);
            if (at >= 0 && rows.length - at <= 3) load();
        },
    };
};

// Watch aside list: side column or stacked strip (watch.css).
export const sideList = (list, tail) => scroller(h('div', { class: 'strip' }, list, tail || null));
// `paging`: { next, fetch, scope } → `section.pager`; absent: fixed list.
export const relatedList = (videos, paging) => {
    const seen = new Set();
    const rows = (items) => items.filter((v) => !seen.has(v.url) && seen.add(v.url)).map((v) => videoRow(v));
    const list = h('div', { class: 'list' }, rows(videos));
    /** @type {any} */
    let paged = null;
    if (paging) {
        paged = pager({
            list, selector: '.row-item', fetch: paging.fetch, ghosts: [4, true], auto: true, scope: paging.scope,
            add: (items) => rows(items).map((row) => list.appendChild(row)),
        });
        paged.start(paging.next);
    }
    const section = h('section', { class: 'related' },
        h('div', { class: 'shelf-head' }, h('h2', {}, t('related')), h('span', {}, t('related_hint'))),
        sideList(list, paged?.more));
    section.pager = paged;
    return section;
};

// Button; `icon`: glyph name | element; `variant`: 'primary' | 'round' | ''; focus: data-f.
export const button = (label, glyph, onclick, variant = '', key) => {
    const el = h('button', { type: 'button', class: ('btn ' + variant).trim(), data: { f: '', key: key || label }, onclick, 'aria-label': label },
        glyph && (typeof glyph === 'string' ? icon(glyph) : glyph), variant.includes('round') ? null : label);
    return el;
};

export const pill = (label, glyph, on, onclick, key) => h('button', { type: 'button', class: 'pill' + (on ? ' on' : ''), data: { f: '', key: key || label }, onclick },
    glyph ? icon(glyph) : null, label);

// Overflow row: selected pill revealed at the right edge.
const revealSelected = (row) => {
    const on = row.querySelector('.pill.on');
    if (!on || row.scrollWidth <= row.clientWidth) return;
    row.scrollLeft += on.getBoundingClientRect().right - row.getBoundingClientRect().right + parseFloat(getComputedStyle(row).paddingRight);
};
// Page tab row; filters: `.pills.filters`.
export const tabRow = (pills) => {
    const row = h('div', { class: 'pills subtabs' }, pills);
    // First width: rows attached after a fetch included.
    const sized = new ResizeObserver(() => {
        if (!row.clientWidth) return;
        sized.disconnect();
        revealSelected(row);
    });
    sized.observe(row);
    return row;
};

export const loading = () => h('div', { class: 'loading' }, loader());

// Art: `/empty-<art>.svg` (search | harbor | boat | calm).
export const empty = (art, title, text) => h('div', { class: 'empty' }, h('img', { class: 'empty-art', src: `/empty-${art}.svg`, alt: '', width: 696, height: 588, onerror: (e) => { e.target.hidden = true; } }),
    h('h2', {}, title), text ? h('p', {}, text) : null);

// Illustrated state screen: art, `.notice-info` column.
export const art = (src, width, height) => h('img', { class: 'notice-art', src, alt: '', width, height });
export const notice = (art, info) => h('div', { class: 'notice' }, art, info);

// In-slot load failure; unreachable: page-level state.
export const failure = (error, retry) => {
    if (error.unreachable) {
        away.show();
        return document.createDocumentFragment();
    }
    return h('div', { class: 'empty' }, icon('cloud_off'), h('h2', {}, t('load_failed_title')),
        h('p', {}, error.message || ''),
        retry ? button(t('try_again'), 'refresh', retry, 'primary') : null);
};
