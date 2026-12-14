// Home, grid layout: continue strip, source pills, one infinite list.
import { listView } from './list.js';
import { ghost, ghostBody } from './ghost.js';
import { reload } from './router.js';
import { videoRow, scroller, shelfHead, failure, pill } from './ui.js';
import { store } from './store.js';
import { t, h, $ } from './util.js';
import { STALE_MS, RESUME_KEY, recall, localShelves, feedItems, picksFetch, trackResume, offerFresh, trackImpressions } from './home-feed.js';

// Strip item cap.
const RESUME_MAX = 12;
const TAB_ALL = 'all';
const TAB_SUBS = 'subs';
const TAB_LATER = 'later';

// Child scope for swappable content: own disposal, live until `end`.
const branch = (scope) => {
    const disposers = [];
    let alive = true;
    return {
        scope: { ...scope, live: () => alive && scope.live(), dispose: (fn) => { disposers.push(fn); } },
        end() { alive = false; disposers.splice(0).forEach((fn) => fn()); },
    };
};

// Remaining share under the title.
const resumeRow = (v) => {
    const el = videoRow(v, 'resume:' + v.url);
    if (!v.ghost) $('.row-text', el).append(h('div', { class: 'card-meta resume-left' }, t('percent_left', { percent: 100 - v.progress })));
    return el;
};
const resumeStrip = (items) => h('section', { class: 'shelf resume' },
    shelfHead(t('continue_watching'), t('from_history'), '#/history?filter=continuing'),
    scroller(h('div', { class: 'row resume-row' }, items.slice(0, RESUME_MAX).map(resumeRow))));

// tabs: [id, label, count?]
const sourcePills = (tabs, active, onPick) => h('div', { class: 'pills filters home-tabs' }, tabs.map(([id, label, count]) => {
    const el = pill(label, null, id === active, () => onPick(id), 'home-' + id);
    el.dataset.tab = id;
    if (count) el.append(h('small', {}, String(count)));
    return el;
}));

export const renderGrid = async (root, scope) => {
    const service = store.service;
    const { seen, later } = await localShelves(service);
    if (!scope.live()) return;
    /** @type {any[]} */
    let feed = [];
    /** @type {any[]} */
    let picks = [];
    let tab = TAB_ALL;
    /** @type {any} */
    let current = null;

    const slotNew = h('div', { class: 'newbar', hidden: true });
    const slotSeen = h('div', { style: 'display:contents' });
    const slotTabs = h('div', { style: 'display:contents' });
    const box = h('div');

    // Per source: listView options over a branch scope.
    const sources = {
        [TAB_ALL]: (inner) => {
            const next = picksFetch(service);
            trackImpressions(inner, box, service);
            return {
                async fetch(cursor) {
                    const page = await next(cursor);
                    if (!cursor) picks = page.items;
                    return page;
                },
                decorate: (card) => { if (card.item?.id) card.dataset.vid = card.item.id; },
                empty: { art: 'search', title: t('nothing_yet'), text: t('nothing_yet_hint') },
            };
        },
        [TAB_SUBS]: () => ({
            fetch: async () => ({ items: feed, next: null }),
            empty: { art: 'boat', title: t('no_subscriptions'), text: t('no_subscriptions_hint') },
        }),
        [TAB_LATER]: () => ({
            fetch: async () => ({ items: later, next: null }),
            decorate: (card) => { card.inWatchLater = true; },
            empty: { art: 'boat', title: t('nothing_saved'), text: t('nothing_saved_hint') },
        }),
    };
    const open = async (id) => {
        tab = id;
        slotTabs.querySelectorAll('.pill').forEach((el) => el.classList.toggle('on', /** @type {HTMLElement} */ (el).dataset.tab === id));
        if (current) current.end();
        const mine = branch(scope);
        current = mine;
        box.replaceChildren();
        try {
            await listView(box, sources[id](mine.scope), mine.scope);
        } catch (error) {
            if (mine.scope.live()) box.replaceChildren(failure(error, reload));
        }
    };
    scope.dispose(() => current?.end());
    const paintTabs = () => {
        const tabs = [[TAB_ALL, t('filter_all')]];
        if (feed.length) tabs.push([TAB_SUBS, t('tab_subscriptions')]);
        if (later.length) tabs.push([TAB_LATER, t('watch_later'), later.length]);
        slotTabs.replaceChildren(sourcePills(tabs, tab, (id) => { if (id !== tab) open(id); }));
    };

    const resume = trackResume(scope, service, seen, (el) => slotSeen.contains(el),
        (items) => slotSeen.replaceChildren(...(items.length ? [resumeStrip(items)] : [])));
    resume.show(true);
    paintTabs();
    root.replaceChildren(slotNew, slotSeen, slotTabs, box);
    // Subscriptions pill once the feed is known.
    feedItems(service).then((items) => {
        if (!scope.live()) return;
        feed = items;
        if (feed.length) paintTabs();
    }).catch(() => {});
    scope.onResume((away) => {
        resume.sync();
        if (away >= STALE_MS) offerFresh(scope, service, () => picks, slotNew);
    });
    await open(TAB_ALL);
};

export const gridSkeleton = () => {
    const tabs = h('div', { class: 'pills filters home-tabs' }, [pill(t('filter_all'), null, true, null)]);
    return [recall(RESUME_KEY) ? ghost.quiet(resumeStrip(ghost.items(2))) : null, ghost.quiet(tabs), ghostBody(true)].filter(Boolean);
};
