// Home own lists, impressions; shared by the shelf and grid layouts.
import { api } from './api.js';
import { focus } from './focus.js';
import { MIX, store } from './store.js';
import { local } from './util.js';

const IMPRESSION_FLUSH_MS = 4000;

// Optional blocks of the last visit (skeleton layout).
export const RESUME_KEY = 'fathom.home.resume';
export const LATER_KEY = 'fathom.home.later';
export const remember = (key, present) => local.set(key, present ? '1' : '0');
export const recall = (key) => local.get(key) === '1';

const ofSource = (source) => (v) => source === MIX || v.serviceId === source;
// Own lists: unfiltered without a picker.
const ownOf = (source) => (store.choices('home').length ? ofSource(source) : () => true);

// Continue-watching of the source.
export const resumeItems = (service) => api.continueWatching().then((body) => (body.videos || []).filter(ownOf(service)));

// Local blocks: continue-watching and watch-later of the source.
export const localShelves = async (service) => {
    const [seen, lib] = await Promise.all([resumeItems(service).catch(() => []), api.library().catch(() => ({}))]);
    const later = (lib.watchLater || []).filter(ownOf(service));
    remember(LATER_KEY, later.length);
    return { seen, later };
};

export const feedItems = (service) => api.feed().then((body) => (body.videos || []).filter(ofSource(service)));

// Continue items: phone state sync, repaint on change, selection kept.
// `paint`: number of items in the continue row.
export const trackResume = (scope, service, initial, holds, paint) => {
    let items = initial;
    let painted = null;
    const stamp = (list) => list.map((v) => `${v.url}:${v.progress}`).join();
    const show = (force) => {
        if (!force && stamp(items) === painted) return;
        painted = stamp(items);
        const held = focus.el && holds(focus.el) ? focus.el : null;
        remember(RESUME_KEY, paint(items));
        if (!held || held.isConnected) return;
        const stops = focus.stops();
        const at = (key) => stops.find((el) => el.dataset.key === key);
        focus.select(at(held.dataset.key) || at('hero-play') || stops[0]);
    };
    const sync = () => resumeItems(service).then((fresh) => {
        if (!scope.live()) return;
        items = fresh;
        show(false);
    }).catch(() => {});
    scope.subscribe(() => api.onContinueChange(sync));
    scope.subscribe(() => api.onProgress(({ url, progress }) => {
        const row = items.find((v) => v.url === url);
        if (!row) return;
        row.progress = progress;
        show(false);
    }));
    return { show, sync };
};

// Impressions: half-visible cards of `hosts`, once each, batched.
export const trackImpressions = (scope, hosts, service) => {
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
    const added = new MutationObserver((records) => {
        for (const record of records) {
            record.addedNodes.forEach((node) => {
                if (!(node instanceof HTMLElement)) return;
                for (const card of [node, ...node.querySelectorAll('[data-vid]')]) if (card instanceof HTMLElement && card.dataset.vid) io.observe(card);
            });
        }
    });
    hosts.forEach((host) => added.observe(host, { childList: true, subtree: true }));
    scope.dispose(() => { clearInterval(timer); flush(); added.disconnect(); io.disconnect(); });
};
