// No-reload router: screen = { render(root, params, scope), skeleton?(params, scope), keepFor?(params), calmReturn?, ready? }.
import { api } from './api.js';
import { player } from './player.js';
import { screens } from './screens.js';
import { profiles } from './profiles.js';
import { motion } from './layout.js';
import { deepFlow } from './deepflow.js';
import { inbox } from './inbox.js';
import { menu } from './menu.js';
import { focus } from './focus.js';
import { loading, failure } from './ui.js';
import { away } from './offline.js';
import { snapshot } from './handover.js';
import { services, store } from './store.js';
import { phone } from './phone.js';
import { NAV_MS, TABS, tabs, light } from './tabbar.js';
import { $, appName, brandMark, refreshBrandMark, t, toast, h, icon } from './util.js';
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

export const route = { name: '', params: {}, key: '' };

const parse = () => {
    const hash = location.hash.replace(/^#\/?/, '');
    const [name, query = ''] = hash.split('?');
    return { name: name || 'home', params: Object.fromEntries(new URLSearchParams(query)) };
};

// ---- Top bar ----

const chooseService = (anchor) => {
    menu.open(services.map((s) => ({
        icon: s.id === store.service ? 'radio_button_checked' : 'radio_button_unchecked', label: s.name, run: () => setService(s.id),
    })), { title: t('source'), anchor });
};

// Watch route: origin tab active.
let origin = 'home';

// Header mark follows the launcher icon.
let markIcon = phone.get('appIcon');
phone.onChange(() => {
    const now = phone.get('appIcon');
    if (markIcon !== undefined && now !== markIcon) refreshBrandMark();
    markIcon = now;
});

// Easing token of the stylesheet.
const ease = () => getComputedStyle(document.documentElement).getPropertyValue('--ease').trim() || 'ease';

/** @type {Element | null} */
let brand = null;
/** @type {Element | null} */
let tools = null;
// Brand, tools rebuilt; tab strip persistent.
export const renderTop = () => {
    const shown = route.name === 'watch' ? origin : route.name;
    const nextBrand = h('a', { class: 'brand', href: '#/home', 'aria-label': t('brand_home') }, brandMark(), h('span', {}, appName()));
    const nextTools = h('div', { class: 'tools' },
        h('button', { type: 'button', class: 'chip', data: { f: '', key: 'source' }, onclick: (e) => chooseService(e.currentTarget) },
            h('span', {}, store.serviceName(store.service)), icon('expand_more')),
        deepFlow.active ? h('a', { class: 'dfbadge', href: '#/settings', title: deepFlow.status(), 'aria-label': t('deep_flow_badge_label'), data: { f: '', key: 'deepflow' } },
            deepFlow.icon(), h('span', {}, t('deep_flow_badge'))) : null,
        inbox.button(shown === 'notifications'),
        profiles.button(),
        h('a', { class: 'rbtn' + (shown === 'search' ? ' on' : ''), href: '#/search', 'aria-label': t('search'), data: { f: '', key: 'search' } }, icon('search')));
    if (brand && tools) {
        brand.replaceWith(nextBrand);
        tools.replaceWith(nextTools);
    } else {
        $('#top').replaceChildren(nextBrand, tabs, nextTools);
    }
    brand = nextBrand;
    tools = nextTools;
    light(shown);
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
const outgoing = () => (left && performance.now() - left.at < NAV_MS ? left : snapshot($('#screen')));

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
    Object.assign(route, { name, params, key });
    if (name !== 'watch') origin = name;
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

// Slide direction: tab order, sub-pages after their tab, others last.
const rank = (name) => {
    const i = TABS.findIndex((tab) => tab.match.includes(name));
    return i < 0 ? TABS.length : i + (TABS[i].name === name ? 0 : 0.5);
};

// Morph source: clicked thumbnail.
/** @type {any} */
let picked = null;
// Clicked card's loaded image as stage placeholder.
/** @type {{ url: string, src: string } | null} */
let hint = null;
addEventListener('click', (event) => {
    const card = /** @type {any} */ (/** @type {Element} */ (event.target).closest?.('.card, .row-item'));
    picked = card?.querySelector('.thumb') || null;
    const img = picked?.querySelector('img');
    hint = card?.item?.url && img ? { url: card.item.url, src: img.currentSrc || img.getAttribute('src') || '' } : null;
}, true);

// Stage placeholder: clicked card's image, else default YouTube thumbnail.
export const posterFor = (/** @type {string} */ url) => {
    if (hint?.url === url && hint.src) return hint.src;
    const id = /youtube\.com|youtu\.be/.test(url) ? new URL(url, location.href).searchParams.get('v') : '';
    return id ? `https://i.ytimg.com/vi/${id}/hqdefault.jpg` : '';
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
    const still = !current || fresh || swiped || !document.startViewTransition || motion.still() || sameScreen(name);
    swiped = false;
    if (still) return swap();
    const step = rank(name) - rank(route.name);
    document.documentElement.dataset.slide = step > 0 ? 'next' : step < 0 ? 'prev' : '';
    // Visible player: own morph instead.
    const from = name === 'watch' && picked?.isConnected && $('.stage')?.hidden !== false ? picked : null;
    picked = null;
    if (!from) {
        const result = swap();
        const dir = Math.sign(step);
        $('#screen').animate([
            { opacity: 0, translate: `${dir * 72}px ${dir ? 0 : 16}px` },
            { opacity: 1, translate: '0 0' },
        ], { duration: NAV_MS, easing: ease() });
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
        $('#screen').getAnimations({ subtree: true }).forEach((a) => { if (a.animationName === 'fade-in') a.finish(); });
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

export const setService = (id) => {
    if (id === store.service) return;
    store.setService(id);
    forgetScreens();
    toast(t('source_changed', { name: store.serviceName(id) }));
    const name = route.name;
    // Source switch: channel/playlist exit, source-bound restart, others top-bar redraw.
    if (name === 'channel' || name === 'playlist') location.hash = '#/home';
    else if (['home', 'subscriptions', 'library', 'search'].includes(name)) reload();
    else renderTop();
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
    show();
};
