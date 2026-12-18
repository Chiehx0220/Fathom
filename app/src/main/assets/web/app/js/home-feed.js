// Home data and behaviour shared by the shelf and grid layouts.
import { api } from './api.js';
import { focus } from './focus.js';
import { refresh } from './router.js';
import { button } from './ui.js';
import { t, local } from './util.js';

// Recommendation recheck after this much time away.
export const STALE_MS = 5 * 60 * 1000;
const IMPRESSION_FLUSH_MS = 4000;

// Optional blocks of the last visit (skeleton layout).
export const RESUME_KEY = 'fathom.home.resume';
export const LATER_KEY = 'fathom.home.later';
export const remember = (key, present) => local.set(key, present ? '1' : '0');
export const recall = (key) => local.get(key) === '1';

const ofService = (service) => (v) => v.serviceId === service;

// Local blocks: continue-watching and watch-later of the source.
export const localShelves = async (service) => {
    const [shelf, lib] = await Promise.all([
        api.continueWatching().catch(() => ({ videos: [] })),
        api.library(service).catch(() => ({})),
    ]);
    const later = (lib.watchLater || []).filter(ofService(service));
    remember(LATER_KEY, later.length);
    return { seen: (shelf.videos || []).filter(ofService(service)), later };
};

export const feedItems = (service) => api.feed(service).then((body) => (body.videos || []).filter(ofService(service)));

// First recommendation page; the server's trending fallback is a failure, never shown as picks.
export const firstPicks = (service) => api.recommendations(service).then((body) => {
    if (body.kind === 'trending') throw new Error(t('recs_unavailable'));
    return body;
});

// Recommendation pages: first page, discovery rounds; URL dedupe.
export const picksFetch = (service) => {
    const known = new Set();
    let served = false;
    return async (cursor) => {
        const body = !cursor && !served ? await firstPicks(service) : await api.recommendations(service, true);
        served = true;
        const items = (body.videos || []).filter((v) => !v.isShort && !known.has(v.url));
        items.forEach((v) => known.add(v.url));
        return { items, next: body.hasMore !== false ? '1' : null };
    };
};

// Continue items synced to phone state; repaint on change, selection kept.
export const trackResume = (scope, service, initial, holds, paint) => {
    let items = initial;
    let painted = null;
    const stamp = (list) => list.map((v) => `${v.url}:${v.progress}`).join();
    const show = (force) => {
        if (!force && stamp(items) === painted) return;
        painted = stamp(items);
        remember(RESUME_KEY, items.length);
        const key = focus.el && holds(focus.el) ? focus.el.dataset.key : null;
        paint(items);
        if (!key) return;
        const stops = focus.stops();
        focus.select(stops.find((el) => el.dataset.key === key) || stops[0]);
    };
    const sync = () => api.continueWatching().then((fresh) => {
        if (!scope.live()) return;
        items = (fresh.videos || []).filter(ofService(service));
        show(false);
    }).catch(() => {});
    scope.subscribe(() => api.onContinueChange(sync));
    scope.subscribe(() => api.onProgress(({ url, progress }) => {
        const row = items.find((v) => v.url === url);
        if (!row) return;
        row.progress = progress;
        show(false);
    }));
    return { items: () => items, show, sync };
};

// Held-feed button: the server keeps a newer feed until it is accepted. Same read as the page's own (memoized).
export const offerHeld = (scope, service, slot) => {
    api.recommendations(service).then((body) => {
        if (!scope.live() || !body.pending) return;
        const accept = () => api.applyRecommendations(service).catch(() => {}).then(() => refresh());
        slot.replaceChildren(button(t('new_content'), 'refresh', accept, 'primary', 'new-content'));
        slot.hidden = false;
    }).catch(() => {});
};

// After time away: asked again, so the server may now hold one.
export const offerFresh = (scope, service, slot) => {
    api.forget();
    offerHeld(scope, service, slot);
};

// Impressions: half-visible cards, once each, batched.
export const trackImpressions = (scope, host, service) => {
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
        for (const record of records) {
            record.addedNodes.forEach((node) => {
                if (!(node instanceof HTMLElement)) return;
                for (const card of [node, ...node.querySelectorAll('[data-vid]')]) if (card instanceof HTMLElement && card.dataset.vid) io.observe(card);
            });
        }
    }).observe(host, { childList: true, subtree: true });
    scope.dispose(() => { clearInterval(timer); flush(); io.disconnect(); });
};
