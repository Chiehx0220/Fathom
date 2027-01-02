// Home recommendations: pages, held feed, renewal.
import { api } from './api.js';
import { events } from './events.js';
import { focus } from './focus.js';
import { refresh, reload, route } from './router.js';
import { button } from './ui.js';
import { t, toast, on } from './util.js';

// First snapshot wait: poll interval, attempts.
const LOADING_POLL_MS = 5000;
const LOADING_TRIES = 36;
// Recommendation recheck after this much time away.
const STALE_MS = 5 * 60 * 1000;
// Retries of a round without new videos.
const EMPTY_ROUNDS = 4;

// Phone setting; off: held feed taken on load.
const offersHeld = () => api.settings().then((values) => values.newVideosButton !== false, () => true);

// First page: snapshot wait (`recs` push, poll fallback); unavailable: unmemoized failure.
export const firstPicks = async (service) => {
    for (let attempt = 0; attempt < LOADING_TRIES; attempt++) {
        const body = await api.recommendations(service);
        if (body.kind !== 'loading' && body.kind !== 'unavailable') {
            return body.pending && !(await offersHeld()) ? api.applyRecommendations(service).catch(() => body) : body;
        }
        if (body.kind === 'loading') await events.next('recs', LOADING_POLL_MS);
        api.forget();
        if (body.kind === 'unavailable') break;
    }
    throw new Error(t('recs_unavailable'));
};

// Failure recovery: redraw on `recs`.
export const awaitPicks = (scope) => scope.subscribe(() => events.on('recs', reload));

// Paged fetch: first page, discovery rounds, URL dedupe.
export const picksFetch = (service, scope) => {
    const known = new Set();
    let served = false;
    const round = async (first) => {
        const body = first ? await firstPicks(service) : await api.recommendations(service, true);
        served = true;
        const items = (body.videos || []).filter((v) => !v.isShort && !known.has(v.url));
        items.forEach((v) => known.add(v.url));
        return { items, next: body.hasMore !== false ? '1' : null };
    };
    return async (cursor) => {
        let page = await round(!cursor && !served);
        for (let left = EMPTY_ROUNDS; left && cursor && page.next && !page.items.length && scope.live(); left--) page = await round(false);
        return page;
    };
};

// Swap action: busy state, failure retry; `fresh`: new batch, transient button.
const swapButton = (service, slot, fresh = false) => {
    const el = button(t(fresh ? 'new_content_loading' : 'new_content'), 'refresh', async () => {
        if (el.classList.contains('busy')) return;
        el.classList.add('busy');
        const here = route.key;
        const shown = fresh && await api.recommendations(service).catch(() => null);
        const body = await api.applyRecommendations(service, fresh).catch(() => null);
        el.classList.remove('busy');
        slot.hidden = fresh || !!body;
        if (route.key !== here) return;
        if (!body) toast(t('new_content_failed'));
        else if (fresh && (!body.videos?.length || body.rev === shown?.rev)) toast(t('no_new_content'));
        else refresh();
    }, 'primary', 'new-content');
    return el;
};

// Held-feed button visibility; memoized page response.
const offerHeld = async (scope, service, slot) => {
    const body = await api.recommendations(service).catch(() => null);
    const held = !!body?.pending && await offersHeld();
    if (!body || !scope.live() || held !== slot.hidden || slot.querySelector('.busy')) return;
    if (held) slot.replaceChildren(swapButton(service, slot));
    else if (slot.contains(focus.el)) focus.first();
    slot.hidden = !held;
};

// Tab reselect at the top: held feed, else new batch.
const renew = (service, slot) => {
    if (slot.hidden) slot.replaceChildren(swapButton(service, slot, true));
    slot.hidden = false;
    /** @type {HTMLElement} */ (slot.firstElementChild).click();
};

// Held-feed check: load, `recs`, return past STALE_MS; resume sync per return.
export const trackHeld = (scope, service, slot, resume) => {
    const offer = () => offerHeld(scope, service, slot);
    const offerFresh = () => { api.forget(); offer(); };
    offer();
    scope.subscribe(() => events.on('recs', offerFresh));
    scope.subscribe(() => on('fathom:reselect', () => renew(service, slot)));
    scope.onResume((away) => {
        resume.sync();
        if (away >= STALE_MS) offerFresh();
    });
};
