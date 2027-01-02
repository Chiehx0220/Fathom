// No-reload router: screen = { render(root, params, scope), skeleton?(params, scope), keepFor?(params), calmReturn?, ready? }.
import { api } from './api.js';
import { player } from './player.js';
import { screens } from './screens.js';
import { motion } from './layout.js';
import { PACE, ease } from './pace.js';
import { menu } from './menu.js';
import { focus } from './focus.js';
import { loading, failure } from './ui.js';
import { away } from './offline.js';
import { snapshot } from './handover.js';
import { phone } from './phone.js';
import { searchHash, store } from './store.js';
import { TABS, ownerTab } from './tabbar.js';
import { $ } from './util.js';
import { renderTop } from './topbar.js';
import { takeThumb } from './card-source.js';
// Per-key offset; manual restoration: browser's precedes `hashchange`.
const scrolls = new Map();
history.scrollRestoration = 'manual';
const place = (key) => scrollTo({ top: scrolls.get(key) || 0, behavior: 'instant' });
// Detached `keepFor` screens.
const kept = new Map();
const KEPT_MAX = 4;
// Kept-page lifetime.
/** @type {any} */
let current = null;
let fresh = false;
/** @type {((el: any) => void) | null} */
let screenSelect = null;

export const route = { name: '', params: {}, key: '', tab: '' };

const parse = () => {
    const hash = location.hash.replace(/^#\/?/, '');
    const [name, query = ''] = hash.split('?');
    return { name: name || 'home', params: Object.fromEntries(new URLSearchParams(query)) };
};

// ---- Screen switching ----

// Screen scope: disposal, subscriptions (paused while kept), selection, resume.
const lifeOf = () => {
    /** @type {{ alive: boolean, disposers: Function[], subs: any[], resumes: Function[], select: any, abort: AbortController, scope?: any }} */
    const life = { alive: true, disposers: [], subs: [], resumes: [], select: null, abort: new AbortController() };
    life.scope = {
        live: () => life.alive,
        api: api.under(life.abort.signal),
        dispose: (fn) => { life.disposers.push(fn); },
        subscribe: (start) => { if (life.alive) life.subs.push({ start, stop: start() }); },
        onSelect: (fn) => { life.select = fn; screenSelect = fn; },
        onResume: (fn) => { life.resumes.push(fn); },
    };
    return life;
};
const pause = (life) => life.subs.forEach((sub) => { if (sub.stop) sub.stop(); sub.stop = null; });
const unpause = (life, age) => {
    life.subs.forEach((sub) => { sub.stop = sub.start(); });
    life.resumes.forEach((fn) => fn(age));
};
const end = (life) => {
    life.alive = false;
    life.abort.abort();
    pause(life);
    life.disposers.splice(0).forEach((fn) => fn());
};

const dropKept = (key) => {
    const entry = kept.get(key);
    if (!entry) return;
    kept.delete(key);
    end(entry.life);
};

const leaveCurrent = () => {
    const { screen, params, key, life, done } = current;
    const ttl = screen.keepFor ? screen.keepFor(params) : 0;
    // Unreachable failure: not kept.
    if (!fresh && done && ttl > 0 && !away.shown) {
        kept.set(key, { life, ttl, nodes: [...$('#screen').childNodes], at: Date.now() });
        pause(life);
        if (kept.size > KEPT_MAX) dropKept(kept.keys().next().value);
        return;
    }
    end(life);
};

// Order: selection reveal, then offset.
const arrive = (key) => {
    focus.restore(key);
    place(key);
};

// Kept screen reattachment.
const revive = (root, { nodes, at }) => {
    const { key, life } = current;
    kept.delete(key);
    root.classList.add('calm');
    root.replaceChildren(...nodes);
    screenSelect = life.select;
    arrive(key);
    unpause(life, Date.now() - at);
};

// Single fade per arrival: nested entrances ended.
const endFades = (covered) => $('#screen').getAnimations?.({ subtree: true }).forEach((a) => { if (a.animationName === 'fade-in' && covered(a)) a.finish(); });
const undelayed = (a) => !a.effect.getTiming().delay;
// Top-level section over its own cards.
const withSection = (a) => undelayed(a) && a.effect.target.parentElement !== $('#screen')
    && a.effect.target.closest('#screen > *').getAnimations().some((b) => b.animationName === 'fade-in');

// Fresh screen: skeleton and content at the key's offset.
const build = async (root) => {
    const { screen, params, key, life } = current;
    root.replaceChildren(...(screen.skeleton ? screen.skeleton(params, life.scope) : [loading()]));
    place(key);
    try {
        await screen.render(root, params, life.scope);
    } catch (error) {
        if (life.alive) root.replaceChildren(failure(error, reload));
    }
    if (!life.alive) return;
    current.done = true;
    endFades(withSection);
    arrive(key);
    if (screen.ready) screen.ready(root, params);
};

// Same screen, other tab or filter (watch: morph instead).
const sameScreen = (name) => name === route.name && name !== 'watch';

// `calmReturn` screens: fresh data on return, no entrance replay.
const visited = new Set();

// Outgoing page of the running route change (early-failure hand-over).
/** @type {(ReturnType<typeof snapshot> & { at: number }) | null} */
let left = null;
const outgoing = () => (left && performance.now() - left.at < PACE.nav ? left : snapshot($('#screen')));

const swap = () => {
    const forced = fresh;
    const { name, params } = parse();
    const screen = screens[name] || screens.home;
    const calm = (!!current && sameScreen(name)) || (!!screen.calmReturn && visited.has(name));
    visited.add(name);
    $('#screen').classList.toggle('calm', calm);
    $('#screen').dataset.dir = calm && tabStep ? (tabStep > 0 ? 'next' : 'prev') : '';
    tabStep = 0;
    const key = name + '?' + Object.keys(params).sort().map((k) => k + '=' + params[k]).join('&');
    left = current && !away.shown ? { ...snapshot($('#screen')), at: performance.now() } : null;
    if (current) {
        focus.remember();
        scrolls.set(route.key, scrollY);
        leaveCurrent();
    }
    away.clear();
    fresh = false;
    if (menu.isOpen()) menu.close();
    screenSelect = null;
    const tab = ownerTab(name, route.tab);
    history.replaceState({ ...history.state, tab }, '');
    Object.assign(route, { name, params, key, tab });
    document.body.dataset.route = name;
    if (player) player.dock(name === 'watch' ? 'full' : 'mini');
    renderTop();
    const root = $('#screen');
    focus.clear();
    const entry = forced ? null : kept.get(key);
    if (entry && Date.now() - entry.at <= entry.ttl) {
        current = { screen, params, key, life: entry.life, done: true };
        revive(root, entry);
        return null;
    }
    dropKept(key);
    current = { screen, params, key, life: lifeOf(), done: false };
    return build(root);
};

// Slide order: owner tab, listed sub-page, other page.
const rank = (name, owner) => {
    const depth = name === owner ? 0 : TABS.some((tab) => tab.match.includes(name)) ? 0.5 : 0.75;
    return TABS.findIndex((tab) => tab.name === owner) + depth;
};

// Tab step: clicked pill versus lit pill, slide direction.
let tabStep = 0;
addEventListener('click', (event) => {
    const pill = /** @type {Element} */ (event.target).closest?.('.pills .pill');
    const row = pill?.parentElement?.closest('.pills');
    const pills = row ? [...row.querySelectorAll('.pill')] : [];
    const lit = pills.findIndex((el) => el.classList.contains('on'));
    tabStep = pill && lit >= 0 ? pills.indexOf(pill) - lit : 0;
}, true);

// Browser-animated back swipe.
let swiped = false;
addEventListener('popstate', (event) => { swiped = !!event.hasUAVisualTransition; });

// Route change: screen slide; card-to-player: View Transition.
const show = () => {
    const { name } = parse();
    const still = !current || fresh || swiped || motion.still() || sameScreen(name);
    swiped = false;
    if (still) return swap();
    const step = rank(name, ownerTab(name, route.tab)) - rank(route.name, route.tab);
    document.documentElement.dataset.slide = step > 0 ? 'next' : step < 0 ? 'prev' : '';
    // Visible player: own morph instead.
    const thumb = takeThumb();
    const from = 'startViewTransition' in document && name === 'watch' && thumb?.isConnected && $('.stage')?.hidden !== false ? thumb : null;
    if (!from) {
        const result = swap();
        const dir = Math.sign(step);
        $('#screen').animate([
            { opacity: 0, translate: `${dir * 72}px ${dir ? 0 : 16}px` },
            { opacity: 1, translate: '0 0' },
        ], { duration: PACE.nav, easing: ease() });
        endFades(undelayed);
        return result;
    }
    from.style.viewTransitionName = 'morph';
    document.documentElement.dataset.vt = 'morph';
    /** @type {any} */
    let slot = null;
    // Render promise unreturned (else frozen frame until resolve).
    const transition = document.startViewTransition(() => {
        swap();
        from.style.viewTransitionName = '';
        // Landing target: stage placeholder, else slot.
        slot = $('#stage:not([hidden])') || $('.watch-slot');
        if (slot) slot.style.viewTransitionName = 'morph';
        // Whole-screen fades superseded.
        endFades(() => true);
    });
    transition?.finished.finally(() => {
        delete document.documentElement.dataset.vt;
        if (slot) slot.style.viewTransitionName = '';
    });
    return null;
};
// Full redraw (scroll, selection kept); refresh: top.
export const reload = () => { fresh = true; return show(); };
export const refresh = () => { scrolls.delete(route.key); return reload(); };
// Source data change: discard kept screens.
export const forgetScreens = () => [...kept.keys()].forEach(dropKept);

// Selection funnel: player ring state.
export const onSelect = (el) => {
    document.body.classList.toggle('player-mode', !!el?.matches('.watch-slot'));
    if (screenSelect) screenSelect(el);
};

// Page source pick; search: by address (per-source results kept), home: redraw.
export const setSource = (page, id) => {
    const changed = store.pick(page, id);
    if (page === 'search' && route.params.q) {
        location.hash = searchHash(route.params.q, id);
        return;
    }
    if (!changed) return;
    [...kept.keys()].filter((key) => /^(home|recommended)\?/.test(key)).forEach(dropKept);
    if (route.name === page) refresh();
};

// Phone-side Bilibili switch; watch, settings: top bar redraw only.
const followOffered = () => {
    if (!store.offer(phone.get('offered'))) return;
    forgetScreens();
    if (['watch', 'settings'].includes(route.name)) renderTop();
    else reload();
};

// Back: menu, fullscreen, history.
export const back = () => {
    if (menu.isOpen()) { menu.close(); return; }
    if (player?.isFullscreen()) { player.fullscreen(false); return; }
    if (route.name === 'home') return;
    if (history.length > 1) history.back();
    else location.hash = '#/home';
};

export const start = () => {
    if (!location.hash) history.replaceState(null, '', '#/home');
    addEventListener('hashchange', show);
    away.bind({ retry: () => { forgetScreens(); reload(); }, focus: (button) => focus.select(button), outgoing });
    phone.onChange(followOffered);
    show();
};
