// Home: featured video and shelves; slow shelf (subscriptions) late-filled.
import { api } from './api.js';
import { listView } from './list.js';
import { layout } from './layout.js';
import { ghost } from './ghost.js';
import { focus } from './focus.js';
import { reload, refresh } from './router.js';
import { register, KEEP_MS } from './screens.js';
import { videoCard, scroller, button, failure, link, meta, empty } from './ui.js';
import { store } from './store.js';
import { icon, fullImage, duration, t, toast, h, $, local } from './util.js';
// Change-detection sample size.
const NEW_CHECK = 10;
// Away threshold for recommendation recheck.
const STALE_MS = 5 * 60 * 1000;
// Row layout: cards per chunk on sideways scroll.
const SHELF_CHUNK = 14;
// Grid preview: card cap (widest layout, full rows).
const PREVIEW_MAX = 36;
// Recommendation grace period before early paint (cold build: seconds).
const PICKS_GRACE_MS = 400;
// Optional shelves of the last visit (skeleton layout).
const RESUME_KEY = 'fathom.home.resume';
const LATER_KEY = 'fathom.home.later';
const remember = (key, present) => local.set(key, present ? '1' : '0');
const recall = (key) => local.get(key) === '1';

// Grid preview: visible card count; full rows beyond the first.
const visibleCards = (columns, rows, count) => {
    const shown = Math.min(columns * rows, count);
    return shown > columns ? shown - (shown % columns) : shown;
};

// Grid preview: rows cap, single top-up round on shortfall, placeholders meanwhile.
/** @param {any} scope @param {any} row @param {any} items @param {any} add @param {{ rows?: number, topUp?: any }} options */
const previewGrid = (scope, row, items, add, { rows = 1, topUp }) => {
    let round = topUp;
    let ghosts = [];
    const fit = () => {
        const template = getComputedStyle(row).gridTemplateColumns;
        // Detached (kept screen): empty template; card visibility unchanged.
        if (!template || template === 'none') return;
        const columns = template.split(' ').length;
        const room = columns * rows;
        if (round && row.children.length < room) fill(room - row.children.length);
        round = null;
        const shown = ghosts.length ? room : visibleCards(columns, rows, row.children.length);
        [...row.children].forEach((card, i) => { card.hidden = i >= shown; });
    };
    const fill = (missing) => {
        ghosts = ghost.items(missing).map((item) => videoCard(item));
        row.append(...ghosts);
        round().catch(() => []).then((more) => {
            if (!scope.live()) return;
            ghosts.forEach((ghost) => ghost.remove());
            ghosts = [];
            add(more.slice(0, PREVIEW_MAX - row.children.length));
            fit();
        });
    };
    add(items.slice(0, PREVIEW_MAX));
    const resize = new ResizeObserver(fit);
    resize.observe(row);
    scope.dispose(() => resize.disconnect());
};

// Sideways strip: chunked append via tail sentinel.
const chunkStrip = (scope, row, items, add) => {
    let shown = 0;
    const io = new IntersectionObserver(([entry]) => {
        if (!entry.isIntersecting) return;
        io.unobserve(entry.target);
        entry.target.remove();
        step();
    }, { root: row, rootMargin: '150%' });
    const step = () => {
        add(items.slice(shown, shown + SHELF_CHUNK));
        shown += SHELF_CHUNK;
        if (shown >= items.length) return;
        const sentinel = h('div', { style: 'flex:none;width:1px' });
        row.append(sentinel);
        io.observe(sentinel);
    };
    scope.dispose(() => io.disconnect());
    step();
};

// Impressions: cards half in view, once each, batched.
const IMPRESSION_FLUSH_MS = 4000;
const trackImpressions = (scope, row, service) => {
    const pending = new Set();
    const counted = new Set();
    const flush = () => {
        if (pending.size) api.impressions(service, [...pending]);
        pending.clear();
    };
    const timer = setInterval(flush, IMPRESSION_FLUSH_MS);
    const io = new IntersectionObserver((entries) => {
        for (const entry of entries) {
            const id = /** @type {HTMLElement} */ (entry.target).dataset.vid;
            if (!entry.isIntersecting || !id || counted.has(id)) continue;
            counted.add(id);
            pending.add(id);
            io.unobserve(entry.target);
        }
    }, { threshold: 0.5 });
    new MutationObserver((records) => {
        for (const record of records) record.addedNodes.forEach((node) => { if (node instanceof HTMLElement && node.dataset.vid) io.observe(node); });
    }).observe(row, { childList: true });
    scope.dispose(() => { clearInterval(timer); flush(); io.disconnect(); });
};

// Titled shelf; full list behind `expand`.
// options.expand: full-list hash link
// options.later: cards already in Watch Later
// options.rows, options.topUp: grid preview (`previewGrid`)
// options.impressions: report seen cards
const shelfOf = (scope, title, sub, items, options = {}) => {
    const wide = layout.current() === 'grid';
    const row = h('div', { class: wide ? 'grid' : 'row' });
    const add = (list) => {
        for (const v of list) {
            const card = videoCard(v, title + ':' + v.url);
            if (options.impressions && v.id) card.dataset.vid = v.id;
            if (options.later) card.inWatchLater = true;
            row.append(card);
        }
    };
    // Placeholders report nothing.
    if (options.impressions && !items[0]?.ghost) trackImpressions(scope, row, store.service);
    if (wide) previewGrid(scope, row, items, add, options); else chunkStrip(scope, row, items, add);
    const head = options.expand
        ? h('a', { class: 'shelf-head expand', href: options.expand, 'aria-label': t('see_all_named', { title }), data: { f: '', key: 'shelf:' + title } },
            h('h2', {}, title), icon('chevron_right', 'shelf-chev'), sub ? h('span', { class: 'shelf-sub' }, sub) : null, h('em', { class: 'shelf-all' }, t('see_all')))
        : h('div', { class: 'shelf-head' }, h('h2', {}, title), sub ? h('span', {}, sub) : null);
    return h('section', { class: 'shelf' }, head, wide ? row : scroller(row));
};

// Named shelves, shared by page and skeleton.
const resumeShelf = (scope, items) => shelfOf(scope, t('continue_watching'), t('from_history'), items, { expand: '#/history?filter=continuing' });
const laterShelf = (scope, items) => shelfOf(scope, t('watch_later'), t('saved_by_you'), items, { expand: '#/library?tab=later', later: true });
const picksShelf = (scope, items, topUp) => shelfOf(scope, t('recommended'), t('for_you'), items, { expand: '#/recommended', rows: 3, topUp, impressions: true });
const feedShelf = (scope, items) => shelfOf(scope, t('from_subscriptions'), t('newest_first'), items, { expand: '#/subscriptions?tab=feed', rows: 3 });

const hero = (v, resuming) => h('div', { class: 'hero' },
    v.thumbnailUrl ? fullImage(v.thumbnailUrl) : null,
    h('div', { class: 'hero-cap' },
        h('div', { class: 'hero-kicker' }, resuming ? t('continue_left', { percent: 100 - v.progress }) : t('featured')),
        h('h1', {}, v.title),
        h('div', { class: 'card-meta' }, [meta(v), v.duration > 0 ? duration(v.duration) : ''].filter(Boolean).join(' · ')),
        h('div', { class: 'btns' },
            button(t(resuming ? 'resume' : 'play'), 'play_arrow', () => { location.hash = link.watch(v); }, 'primary', 'hero-play'),
            button(t('watch_later'), 'schedule', () => api.watchLater(v, true).then(() => toast(t('saved_to_later'))).catch(() => toast(t('could_not_save'))), '', 'hero-later'))));

const render = async (root, params, scope) => {
    const service = store.service;
    const wide = layout.current() === 'grid';
    // Settled recommendations: { body } | { error }; null: pending.
    /** @type {any} */
    let recs = null;
    const arriving = api.recommendations(service).catch(() => api.home(service))
        .then((body) => { recs = { body }; }, (error) => { recs = { error }; });
    const [shelf, lib] = await Promise.all([
        api.continueWatching().catch(() => ({ videos: [] })),
        api.library(service).catch(() => ({})),
    ]);

    let rows = shelf.videos || [];
    // Phone-filtered; service split.
    const resumable = () => rows.filter((v) => v.serviceId === service);
    const seen = resumable();
    const later = (lib.watchLater || []).filter((v) => v.serviceId === service);
    // Early paint: local shelves present; row layout: hero source required.
    const early = seen.length || (wide && later.length);
    await (early ? Promise.race([arriving, new Promise((done) => { setTimeout(done, PICKS_GRACE_MS); })]) : arriving);
    if (!scope.live()) return;
    if (recs?.error && !early) throw recs.error;
    let picks = [];
    remember(LATER_KEY, later.length);

    // Ordered slots for late or repainted blocks.
    const slotNew = h('div', { class: 'newbar', hidden: true });
    const slotHero = h('div', { style: 'display:contents' });
    const slotSeen = h('div', { style: 'display:contents' });
    const slotPicks = h('div', { style: 'display:contents' });
    const slotSubs = h('div', { hidden: true });

    const stampOf = (list) => list.map((v) => `${v.url}:${v.progress}`).join();
    let painted = '';
    const paintResume = (resuming) => {
        painted = stampOf(resuming);
        remember(RESUME_KEY, resuming.length);
        const first = resuming[0] || picks[0];
        slotHero.replaceChildren(...(first && !wide ? [hero(first, resuming[0] === first)] : []));
        slotSeen.replaceChildren(...(resuming.length ? [resumeShelf(scope, resuming)] : []));
    };
    // One discovery round (more=1) per render; unseen items only.
    const topUp = () => api.recommendations(service, true).then((body) => {
        const known = new Set(picks.map((v) => v.url));
        return (body.videos || []).filter((v) => !v.isShort && !known.has(v.url) && known.add(v.url));
    });
    const paintPicks = () => {
        const { body, error } = recs;
        if (error) { slotPicks.replaceChildren(failure(error, reload)); return; }
        picks = (body.videos || []).filter((v) => !v.isShort);
        slotPicks.replaceChildren(...(picks.length ? [picksShelf(scope, picks, body.hasMore === true ? topUp : null)] : []));
    };
    const pending = !recs;
    if (pending) slotPicks.replaceChildren(ghost.quiet(picksShelf(scope, ghost.items(SHELF_CHUNK))));
    else paintPicks();
    paintResume(seen);
    if (recs?.body && !seen.length && !picks.length) {
        root.replaceChildren(empty('search', t('nothing_yet'), t('nothing_yet_hint')));
        return;
    }

    const page = [
        slotNew,
        slotHero,
        slotSeen,
        later.length ? laterShelf(scope, later) : null,
        slotPicks,
        slotSubs,
    ];
    root.replaceChildren(...page.filter(Boolean));

    // Repaint on visible change; selection kept.
    const showResume = () => {
        const next = resumable();
        if (stampOf(next) === painted) return;
        const selected = focus.el;
        const key = selected && (slotHero.contains(selected) || slotSeen.contains(selected)) ? selected.dataset.key : null;
        paintResume(next);
        if (!key) return;
        const stops = focus.stops();
        focus.select(stops.find((el) => el.dataset.key === key) || stops[0]);
    };
    const syncResume = () => api.continueWatching().then((fresh) => {
        if (!scope.live()) return;
        rows = fresh.videos || [];
        showResume();
    }).catch(() => {});
    scope.subscribe(() => api.onContinueChange(syncResume));
    scope.subscribe(() => api.onProgress(({ url, progress }) => {
        const row = rows.find((v) => v.url === url);
        if (!row) return;
        row.progress = progress;
        showResume();
    }));

    if (pending) arriving.then(() => {
        if (!scope.live()) return;
        paintPicks();
        // Hero fallback.
        if (!resumable().length) paintResume([]);
    });

    api.feed(service).then((body) => {
        if (!scope.live()) return;
        const items = (body.videos || []).filter((v) => v.serviceId === service);
        if (!items.length) return;
        slotSubs.replaceChildren(feedShelf(scope, items));
        slotSubs.hidden = false;
    }).catch(() => {});

    // New picks offered, not swapped (no layout shift).
    scope.onResume((away) => {
        syncResume();
        if (away < STALE_MS) return;
        api.forget();
        api.recommendations(service).then((body) => {
            if (!scope.live() || !recs?.body) return;
            const urls = (list) => list.filter((v) => !v.isShort).slice(0, NEW_CHECK).map((v) => v.url).join();
            if (urls(body.videos || []) === urls(picks)) return;
            slotNew.replaceChildren(button(t('new_content'), 'refresh', () => refresh(), 'primary', 'new-content'));
            slotNew.hidden = false;
        }).catch(() => {});
    });
};

// Shelf placeholders.
const skeleton = (params, scope) => {
    // Filler shelf (untitled): viewport fill.
    const filler = shelfOf(scope, '', '', ghost.items(SHELF_CHUNK));
    $('.shelf-head h2', filler).replaceChildren(ghost.line());
    const shelves = [
        layout.current() === 'grid' ? null : h('div', { class: 'hero ghost' }),
        recall(RESUME_KEY) ? resumeShelf(scope, ghost.items(SHELF_CHUNK)) : null,
        recall(LATER_KEY) ? laterShelf(scope, ghost.items(SHELF_CHUNK)) : null,
        picksShelf(scope, ghost.items(PREVIEW_MAX)),
        filler,
    ];
    return [ghost.fill(h('div', {}, shelves.filter(Boolean).map(ghost.quiet)))];
};
register('home', { keepFor: () => Infinity, render, skeleton });

// Recommended shelf as a full list.
register('recommended', {
    keepFor: () => KEEP_MS,
    async render(root, params, scope) {
        const service = store.service;
        const known = new Set();
        const head = h('div', { class: 'head' }, h('h1', {}, t('recommended')));
        let served = false;
        await listView(root, {
            before: [head],
            empty: { art: 'search', title: t('nothing_yet'), text: t('nothing_yet_hint') },
            async fetch(cursor) {
                const body = !cursor && !served ? await api.recommendations(service) : await api.recommendations(service, true);
                served = true;
                const items = (body.videos || []).filter((v) => !v.isShort && !known.has(v.url));
                items.forEach((v) => known.add(v.url));
                return { items, next: body.hasMore !== false ? '1' : null };
            },
        }, scope);
    },
});
