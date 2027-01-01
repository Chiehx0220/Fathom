// Home shelf layout: hero, sideways shelves.
import { api } from './api.js';
import { ghost } from './ghost.js';
import { reload } from './router.js';
import { videoCard, scroller, shelfHead, button, failure, link, meta, empty } from './ui.js';
import { store } from './store.js';
import { fullImage, duration, t, toast, h, $ } from './util.js';
import { STALE_MS, LATER_KEY, RESUME_KEY, recall, localShelves, feedItems, firstPicks, trackResume, trackHeld, offerFresh, trackImpressions } from './home-feed.js';

// Cards per chunk on sideways scroll.
const SHELF_CHUNK = 14;
// Recommendation grace before early paint (cold build: seconds).
const PICKS_GRACE_MS = 400;

// Chunked append via tail sentinel.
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

// Options: expand, later, impressions.
const shelfOf = (scope, title, sub, items, options = {}) => {
    const row = h('div', { class: 'row' });
    const add = (list) => {
        for (const v of list) {
            const card = videoCard(v, title + ':' + v.url);
            if (options.impressions && v.id) card.dataset.vid = v.id;
            if (options.later) card.inWatchLater = true;
            row.append(card);
        }
    };
    if (options.impressions && !items[0]?.ghost) trackImpressions(scope, row, store.source('home'));
    chunkStrip(scope, row, items, add);
    return h('section', { class: 'shelf' }, shelfHead(title, sub, options.expand), scroller(row));
};

const resumeShelf = (scope, items) => shelfOf(scope, t('continue_watching'), t('from_history'), items, { expand: '#/history?filter=continuing' });
const laterShelf = (scope, items) => shelfOf(scope, t('watch_later'), t('saved_by_you'), items, { expand: '#/library?tab=later', later: true });
const picksShelf = (scope, items) => shelfOf(scope, t('recommended'), t('for_you'), items, { expand: '#/recommended', impressions: true });
const feedShelf = (scope, items) => shelfOf(scope, t('from_subscriptions'), t('newest_first'), items, { expand: '#/subscriptions?tab=feed' });

const hero = (v, resuming) => h('div', { class: 'hero' },
    v.thumbnailUrl ? fullImage(v.thumbnailUrl) : null,
    h('div', { class: 'hero-cap' },
        h('div', { class: 'hero-kicker' }, resuming ? t('continue_left', { percent: 100 - v.progress }) : t('featured')),
        h('h1', {}, v.title),
        h('div', { class: 'card-meta' }, [meta(v), v.duration > 0 ? duration(v.duration) : ''].filter(Boolean).join(' · ')),
        h('div', { class: 'btns' },
            button(t(resuming ? 'resume' : 'play'), 'play_arrow', () => { location.hash = link.watch(v); }, 'primary', 'hero-play'),
            button(t('watch_later'), 'schedule', () => api.watchLater(v, true).then(() => toast(t('saved_to_later'))).catch(() => toast(t('could_not_save'))), '', 'hero-later'))));

export const renderShelves = async (root, scope) => {
    const service = store.source('home');
    // Recommendations settled: { body } | { error }; null while pending.
    /** @type {any} */
    let recs = null;
    const arriving = firstPicks(service)
        .then((body) => { recs = { body }; }, (error) => { recs = { error }; });
    const { seen, later } = await localShelves(service);
    // Early paint with local blocks; hero source required.
    await (seen.length ? Promise.race([arriving, new Promise((done) => { setTimeout(done, PICKS_GRACE_MS); })]) : arriving);
    if (!scope.live()) return;
    if (recs?.error && !seen.length) throw recs.error;
    let picks = [];

    // Ordered slots for late or repainted blocks.
    const slotNew = h('div', { class: 'newbar', hidden: true });
    const slotHero = h('div', { style: 'display:contents' });
    const slotSeen = h('div', { style: 'display:contents' });
    const slotPicks = h('div', { style: 'display:contents' });
    const slotSubs = h('div', { hidden: true });

    const resume = trackResume(scope, service, seen, (el) => slotHero.contains(el) || slotSeen.contains(el), (resuming) => {
        const first = resuming[0] || picks[0];
        slotHero.replaceChildren(...(first ? [hero(first, resuming[0] === first)] : []));
        slotSeen.replaceChildren(...(resuming.length ? [resumeShelf(scope, resuming)] : []));
    });
    const paintPicks = () => {
        const { body, error } = recs;
        if (error) { slotPicks.replaceChildren(failure(error, reload)); return; }
        picks = (body.videos || []).filter((v) => !v.isShort);
        slotPicks.replaceChildren(...(picks.length ? [picksShelf(scope, picks)] : []));
    };
    const pending = !recs;
    if (pending) slotPicks.replaceChildren(ghost.quiet(picksShelf(scope, ghost.items(SHELF_CHUNK))));
    else paintPicks();
    resume.show(true);
    if (recs?.body && !seen.length && !picks.length) {
        root.replaceChildren(empty('search', t('nothing_yet'), t('nothing_yet_hint')));
        return;
    }
    root.replaceChildren(...[slotNew, slotHero, slotSeen, later.length ? laterShelf(scope, later) : null, slotPicks, slotSubs].filter(Boolean));
    trackHeld(scope, service, slotNew);

    if (pending) arriving.then(() => {
        if (!scope.live()) return;
        paintPicks();
        // Hero fallback to the first recommendation.
        if (!resume.items().length) resume.show(true);
    });
    feedItems(service).then((items) => {
        if (!scope.live() || !items.length) return;
        slotSubs.replaceChildren(feedShelf(scope, items));
        slotSubs.hidden = false;
    }).catch(() => {});
    scope.onResume((away) => {
        resume.sync();
        if (away >= STALE_MS) offerFresh(scope, service, slotNew);
    });
};

export const shelvesSkeleton = (scope) => {
    // Untitled filler shelf: viewport fill.
    const filler = shelfOf(scope, '', '', ghost.items(SHELF_CHUNK));
    $('.shelf-head h2', filler).replaceChildren(ghost.line());
    const shelves = [
        h('div', { class: 'hero ghost' }),
        recall(RESUME_KEY) ? resumeShelf(scope, ghost.items(SHELF_CHUNK)) : null,
        recall(LATER_KEY) ? laterShelf(scope, ghost.items(SHELF_CHUNK)) : null,
        picksShelf(scope, ghost.items(SHELF_CHUNK)),
        filler,
    ];
    return [ghost.fill(h('div', {}, shelves.filter(Boolean).map(ghost.quiet)))];
};
