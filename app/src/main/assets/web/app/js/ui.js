// Screen builders: cards, rows, shelves, buttons; item on `el.item`.
import { FT } from './ft.js';
const h = FT.h;

// Video/channel/playlist link target (native anchors).
FT.link = {
    // `local`: finished download from phone file.
    watch: (video) => `#/watch?s=${video.serviceId ?? FT.serviceOfUrl(video.url)}&u=${FT.enc(video.url)}${video.local ? '&local=1' : ''}`,
    channel: (url, service) => `#/channel?s=${service ?? FT.serviceOfUrl(url)}&u=${FT.enc(url)}`,
    playlist: (item) => item.isLocal ? `#/mylist?u=${FT.enc(item.id)}` : `#/playlist?s=${item.serviceId ?? FT.store.service}&u=${FT.enc(item.id)}`,
};

const meta = (v) => [v.channelName, FT.views(v.viewCount), FT.date(v.uploadDate)].filter(Boolean).join(' · ');
FT.meta = meta;

const thumb = (v, badge) => {
    const box = h('div', { class: 'thumb' }, v.thumbnailUrl ? h('img', { src: FT.cardThumb(v.thumbnailUrl), alt: '', loading: 'lazy', decoding: 'async' }) : null);
    if (v.isLive) box.append(h('span', { class: 'dur live' }, FT.t('live')));
    else if (v.duration > 0) box.append(h('span', { class: 'dur' }, FT.duration(v.duration)));
    if (v.progress > 0 && v.progress < 100) box.append(h('div', { class: 'prog' }, h('i', { style: `width:${v.progress}%` })));
    if (badge !== false) box.append(h('span', { class: 'opt' }, FT.icon('menu'), FT.t('options')));
    return box;
};

// Video card.
FT.videoCard = (v, key) => {
    const el = h('a', { class: 'card', href: FT.link.watch(v), tabindex: '-1', data: { f: '', key: key || v.url } },
        thumb(v), h('div', { class: 'card-title' }, v.title), h('div', { class: 'card-meta' }, meta(v)));
    el.item = v;
    el.kind = 'video';
    if (v.ghost) return FT.ghost.card(el);
    FT.dearrow.card(el);
    FT.aiList.card(el);
    return el;
};

// Video list row; `onSelect(item)`.
FT.videoRow = (v, key) => {
    const el = h('a', { class: 'row-item', href: FT.link.watch(v), tabindex: '-1', data: { f: '', key: key || v.url } },
        thumb(v, false), h('div', { class: 'row-text' }, h('div', { class: 'card-title' }, v.title), h('div', { class: 'card-meta' }, meta(v))));
    el.item = v;
    el.kind = 'video';
    if (v.ghost) return FT.ghost.card(el);
    FT.dearrow.card(el);
    FT.aiList.card(el);
    return el;
};

FT.channelCard = (c) => {
    const box = h('div', { class: 'thumb' }, c.thumbnailUrl ? h('img', { src: c.thumbnailUrl, alt: '', loading: 'lazy', decoding: 'async' }) : null);
    const el = h('a', { class: 'card channel', href: FT.link.channel(c.id, c.serviceId), tabindex: '-1', data: { f: '', key: c.id } },
        box, h('div', { class: 'card-title' }, c.name), h('div', { class: 'card-meta' }, c.subscriberCount >= 0 ? FT.t('count_subscribers', { count: FT.count(c.subscriberCount) }) : ''));
    el.item = c;
    el.kind = 'channel';
    return el;
};

FT.playlistCard = (p) => {
    const box = h('div', { class: 'thumb' },
        p.thumbnailUrl ? h('img', { src: p.thumbnailUrl, alt: '', loading: 'lazy', decoding: 'async' }) : null,
        p.videoCount ? h('span', { class: 'dur' }, FT.tn('count_videos', p.videoCount)) : null);
    const el = h('a', { class: 'card', href: FT.link.playlist(p), tabindex: '-1', data: { f: '', key: p.id } }, box, h('div', { class: 'card-title' }, p.name));
    el.item = p;
    el.kind = 'playlist';
    return p.ghost ? FT.ghost.card(el) : el;
};

// Horizontal row: edge fade, pointer-only arrows (no data-f).
FT.scroller = (row) => {
    const wrap = h('div', { class: 'row-wrap' });
    const arrow = (dir) => h('button', { type: 'button', class: 'row-arrow ' + dir, tabindex: '-1', 'aria-label': FT.t(dir === 'left' ? 'scroll_left' : 'scroll_right'),
        onclick: () => row.scrollBy({ left: (dir === 'left' ? -1 : 1) * row.clientWidth * 0.85 }) }, FT.icon('chevron_right'));  // icon font has only used icons: left arrow = mirrored right (CSS)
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

FT.shelf = (title, sub, cards, extra = '') => h('section', { class: 'shelf' },
    h('div', { class: 'shelf-head' }, h('h2', {}, title), sub ? h('span', {}, sub) : null),
    FT.scroller(h('div', { class: ('row ' + extra).trim() }, cards)));

// Cursor pager: placeholders, stopped-page retry, optional auto load.
// options: { list, selector, fetch(cursor) -> { items, next }, add(items) -> rows, ghosts?: [count, rows], auto, scope }
FT.pager = ({ list, selector, fetch, add, ghosts, auto, scope }) => {
    const note = h('p', { class: 'more-note', hidden: true }, FT.t('could_not_load_more'));
    const button = FT.button(FT.t('load_more'), 'expand_more', () => load(), '', 'load-more');
    const more = h('div', { class: auto ? 'more auto' : 'more', hidden: true }, note, button);
    /** @type {any} */
    let cursor = null;
    let loading = false;
    const nearEnd = auto ? new IntersectionObserver(([entry]) => { if (entry.isIntersecting) load(); }, { rootMargin: '150%' }) : null;
    if (nearEnd) { nearEnd.observe(more); scope.dispose(() => nearEnd.disconnect()); }

    const retry = (on) => {
        more.classList.toggle('manual', on);
        note.hidden = !on;
        button.replaceChildren(FT.icon(on ? 'refresh' : 'expand_more'), FT.t(on ? 'try_again' : 'load_more'));
    };
    const start = (next) => { cursor = next || null; more.hidden = !cursor; };

    async function load() {
        if (loading || !cursor) return;
        loading = true;
        const pending = ghosts ? FT.pending(list, ...ghosts) : { settle() {}, cancel() {} };
        try {
            const page = await fetch(cursor);
            if (!scope.live()) return;
            pending.settle(add(page.items));
            start(page.next);
            retry(!!cursor && !page.items.length);
            // Still in range: observer re-arm.
            if (cursor && page.items.length && nearEnd) { nearEnd.unobserve(more); nearEnd.observe(more); }
        } catch (error) {
            if (scope.live()) retry(true);
        } finally {
            pending.cancel();
            loading = false;
        }
    }

    return {
        more,
        start,
        // Key selection within the last rows.
        near(el) {
            const rows = FT.$$(selector, list);
            const at = rows.indexOf(el);
            if (at >= 0 && rows.length - at <= 3) load();
        },
    };
};

// Watch aside list: side column or stacked strip (watch.css).
FT.sideList = (list, tail) => FT.scroller(h('div', { class: 'strip' }, list, tail || null));
// `paging`: { next, fetch, scope } → `section.pager`; absent: fixed list.
FT.relatedList = (videos, paging) => {
    const seen = new Set();
    const rows = (items) => items.filter((v) => !seen.has(v.url) && seen.add(v.url)).map((v) => FT.videoRow(v));
    const list = h('div', { class: 'list' }, rows(videos));
    /** @type {any} */
    let pager = null;
    if (paging) {
        pager = FT.pager({
            list, selector: '.row-item', fetch: paging.fetch, ghosts: [4, true], auto: true, scope: paging.scope,
            add: (items) => rows(items).map((row) => list.appendChild(row)),
        });
        pager.start(paging.next);
    }
    const section = h('section', { class: 'related' },
        h('div', { class: 'shelf-head' }, h('h2', {}, FT.t('related')), h('span', {}, FT.t('related_hint'))),
        FT.sideList(list, pager?.more));
    section.pager = pager;
    return section;
};

// Button; `icon`: glyph name | element; `variant`: 'primary' | 'round' | ''; focus: data-f.
FT.button = (label, icon, onclick, variant = '', key) => {
    const el = h('button', { type: 'button', class: ('btn ' + variant).trim(), data: { f: '', key: key || label }, onclick, 'aria-label': label },
        icon && (typeof icon === 'string' ? FT.icon(icon) : icon), variant.includes('round') ? null : label);
    return el;
};

FT.pill = (label, icon, on, onclick, key) => h('button', { type: 'button', class: 'pill' + (on ? ' on' : ''), data: { f: '', key: key || label }, onclick },
    icon ? FT.icon(icon) : null, label);

// Overflow row: selected pill revealed at the right edge.
const revealSelected = (row) => {
    const on = row.querySelector('.pill.on');
    if (!on || row.scrollWidth <= row.clientWidth) return;
    row.scrollLeft += on.getBoundingClientRect().right - row.getBoundingClientRect().right + parseFloat(getComputedStyle(row).paddingRight);
};
// Page tab row; filters: `.pills.filters`.
FT.tabRow = (pills) => {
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

FT.loading = (text) => h('div', { class: 'loading' }, h('div', { class: 'spinner' }), text ? h('div', { class: 'card-meta', style: 'margin-top:14px' }, text) : null);

// Art: `/empty-<art>.svg` (search | harbor | boat | calm).
FT.empty = (art, title, text) => h('div', { class: 'empty' }, h('img', { class: 'empty-art', src: `/empty-${art}.svg`, alt: '', width: 696, height: 588 }),
    h('h2', {}, title), text ? h('p', {}, text) : null);

// Illustrated state screen: art, `.notice-info` column.
FT.art = (src, width, height) => h('img', { class: 'notice-art', src, alt: '', width, height });
FT.notice = (art, info) => h('div', { class: 'notice' }, art, info);

FT.failure = (error, retry) => {
    if (error.unreachable) return FT.offline(retry);
    return h('div', { class: 'empty' }, FT.icon('cloud_off'), h('h2', {}, FT.t('load_failed_title')),
        h('p', {}, error.message || ''),
        retry ? FT.button(FT.t('try_again'), 'refresh', retry, 'primary') : null);
};
