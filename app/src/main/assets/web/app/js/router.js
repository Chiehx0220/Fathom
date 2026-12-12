// No-reload router: screen = { render(root, params, scope), skeleton?(params, scope), keepFor?(params), ready? }.
import { FT } from './ft.js';
const h = FT.h;
const screens = {};
// Per-key offset; manual restoration: browser's precedes `hashchange`.
const scrolls = new Map();
history.scrollRestoration = 'manual';
const place = (key) => scrollTo({ top: scrolls.get(key) || 0, behavior: 'instant' });
// Detached `keepFor` screens.
const kept = new Map();
const KEPT_MAX = 4;
// Kept-page lifetime.
FT.KEEP_MS = 30 * 60 * 1000;
/** @type {any} */
let current = null;
let fresh = false;

FT.register = (name, screen) => { screens[name] = screen; };
FT.route = { name: '', params: {}, key: '' };

const parse = () => {
    const hash = location.hash.replace(/^#\/?/, '');
    const [name, query = ''] = hash.split('?');
    return { name: name || 'home', params: Object.fromEntries(new URLSearchParams(query)) };
};

const TABS = [
    { name: 'home', label: FT.t('tab_home'), icon: 'home', match: ['home'] },
    { name: 'shorts', label: 'Shorts', icon: 'play_arrow', match: ['shorts'] },
    { name: 'subscriptions', label: FT.t('tab_subscriptions'), icon: 'subscriptions', match: ['subscriptions', 'channel'] },
    { name: 'library', label: FT.t('tab_library'), icon: 'video_library', match: ['library', 'playlist', 'mylist', 'history', 'recap'] },
    { name: 'settings', label: FT.t('tab_settings'), icon: 'settings', match: ['settings'] },
];

// ---- Top bar ----

const chooseService = (anchor) => {
    FT.menu.open(FT.services.map((s) => ({
        icon: s.id === FT.store.service ? 'radio_button_checked' : 'radio_button_unchecked', label: s.name, run: () => FT.setService(s.id),
    })), { title: FT.t('source'), anchor });
};

// Watch route: origin tab active.
let origin = 'home';

const renderTop = () => {
    const route = FT.route.name === 'watch' ? origin : FT.route.name;
    const top = FT.$('#top');
    const searching = route === 'search';
    top.replaceChildren(
        h('a', { class: 'brand', href: '#/home', 'aria-label': FT.t('brand_home') }, FT.brandMark(), h('span', {}, FT.appName())),
        h('nav', { class: 'tabs' }, TABS.map((tab) => h('a', {
            class: 'tab' + (tab.match.includes(route) ? ' on' : ''), href: '#/' + tab.name, data: { f: '', key: 'tab-' + tab.name },
        }, FT.icon(tab.icon, tab.match.includes(route) ? 'fill' : ''), h('span', {}, tab.label)))),
        h('div', { class: 'tools' },
            h('button', { type: 'button', class: 'chip', data: { f: '', key: 'source' }, onclick: (e) => chooseService(e.currentTarget) },
                h('span', {}, FT.store.serviceName(FT.store.service)), FT.icon('expand_more')),
            FT.deepFlow.active ? h('a', { class: 'dfbadge', href: '#/settings', title: FT.deepFlow.status(), 'aria-label': FT.t('deep_flow_badge_label'), data: { f: '', key: 'deepflow' } },
                FT.deepFlow.icon(), h('span', {}, FT.t('deep_flow_badge'))) : null,
            FT.inbox.button(route === 'notifications'),
            FT.profiles.button(),
            h('a', { class: 'rbtn' + (searching ? ' on' : ''), href: '#/search', 'aria-label': FT.t('search'), data: { f: '', key: 'search' } }, FT.icon('search'))));
};
FT.renderTop = renderTop;

// ---- Screen switching ----

// Screen scope: disposal, subscriptions (paused while kept), selection, resume.
const lifeOf = () => {
    /** @type {{ alive: boolean, disposers: Function[], subs: any[], resumes: Function[], select: any, abort: AbortController, scope?: any }} */
    const life = { alive: true, disposers: [], subs: [], resumes: [], select: null, abort: new AbortController() };
    life.scope = {
        live: () => life.alive,
        api: FT.api.under(life.abort.signal),
        dispose: (fn) => { life.disposers.push(fn); },
        subscribe: (start) => { if (life.alive) life.subs.push({ start, stop: start() }); },
        onSelect: (fn) => { life.select = fn; FT.screenSelect = fn; },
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
    if (!fresh && done && ttl > 0) {
        kept.set(key, { life, ttl, nodes: [...FT.$('#screen').childNodes], at: Date.now() });
        pause(life);
        if (kept.size > KEPT_MAX) dropKept(kept.keys().next().value);
        return;
    }
    end(life);
};

// Order: selection reveal, then offset.
const arrive = (key) => {
    FT.focus.restore(key);
    place(key);
};

// Kept screen reattachment.
const revive = (root, { nodes, at }) => {
    const { key, life } = current;
    kept.delete(key);
    root.replaceChildren(...nodes);
    FT.screenSelect = life.select;
    arrive(key);
    unpause(life, Date.now() - at);
};

// Fresh screen: skeleton and content at the key's offset.
const build = async (root) => {
    const { screen, params, key, life } = current;
    root.replaceChildren(...(screen.skeleton ? screen.skeleton(params, life.scope) : [FT.loading()]));
    place(key);
    try {
        await screen.render(root, params, life.scope);
    } catch (error) {
        if (life.alive) root.replaceChildren(FT.failure(error, FT.reload));
    }
    if (!life.alive) return;
    current.done = true;
    arrive(key);
    if (screen.ready) screen.ready(root, params);
};

const swap = () => {
    const reload = fresh;
    const { name, params } = parse();
    const screen = screens[name] || screens.home;
    const key = name + '?' + Object.keys(params).sort().map((k) => k + '=' + params[k]).join('&');
    if (current) {
        FT.focus.remember();
        scrolls.set(FT.route.key, scrollY);
        leaveCurrent();
    }
    fresh = false;
    if (FT.menu.isOpen()) FT.menu.close();
    FT.screenSelect = null;
    FT.route = { name, params, key };
    if (name !== 'watch') origin = name;
    document.body.dataset.route = name;
    if (FT.player) FT.player.dock(name === 'watch' ? 'full' : 'mini');
    renderTop();
    const root = FT.$('#screen');
    FT.focus.clear();
    const entry = reload ? null : kept.get(key);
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
/** @type {any} */
let picked = null;
addEventListener('click', (event) => { picked = /** @type {Element} */ (event.target).closest?.('.card, .row-item')?.querySelector('.thumb') || null; }, true);

// Browser-animated back swipe.
let swiped = false;
addEventListener('popstate', (event) => { swiped = !!event.hasUAVisualTransition; });

// Route change: View Transition; elsewise immediate (redraw, motion off, unsupported).
const show = () => {
    const still = !current || fresh || swiped || !document.startViewTransition || FT.motion.still();
    swiped = false;
    if (still) return swap();
    const { name } = parse();
    const step = rank(name) - rank(FT.route.name);
    document.documentElement.dataset.slide = step > 0 ? 'next' : step < 0 ? 'prev' : '';
    // Visible player: own morph instead.
    const from = name === 'watch' && picked?.isConnected && FT.$('.stage')?.hidden !== false ? picked : null;
    picked = null;
    if (from) from.style.viewTransitionName = 'morph';
    /** @type {any} */
    let slot = null;
    // Render promise unreturned (else frozen frame until resolve).
    const transition = document.startViewTransition(() => {
        swap();
        if (from) {
            from.style.viewTransitionName = '';
            slot = FT.$('.watch-slot');
            if (slot) slot.style.viewTransitionName = 'morph';
        }
        // Whole-screen fades superseded.
        FT.$('#screen').getAnimations({ subtree: true }).forEach((a) => { if (a.animationName === 'fade-in') a.finish(); });
    });
    transition?.finished.finally(() => { if (slot) slot.style.viewTransitionName = ''; });
    return null;
};
// Full redraw (scroll, selection kept); refresh: top.
FT.reload = () => { fresh = true; return show(); };
FT.refresh = () => { scrolls.delete(FT.route.key); return FT.reload(); };
// Source data change: discard kept screens.
FT.forgetScreens = () => [...kept.keys()].forEach(dropKept);

// Selection funnel: player ring state.
FT.onSelect = (el) => {
    document.body.classList.toggle('player-mode', !!el?.matches('.watch-slot'));
    if (FT.screenSelect) FT.screenSelect(el);
};

FT.setService = (id) => {
    if (id === FT.store.service) return;
    FT.store.setService(id);
    FT.forgetScreens();
    FT.toast(FT.t('source_changed', { name: FT.store.serviceName(id) }));
    const name = FT.route.name;
    // Source switch: channel/playlist exit, source-bound restart, others top-bar redraw.
    if (name === 'channel' || name === 'playlist') location.hash = '#/home';
    else if (['home', 'subscriptions', 'library', 'search'].includes(name)) FT.reload();
    else renderTop();
};

// Back: menu, fullscreen, history.
FT.back = () => {
    if (FT.menu.isOpen()) { FT.menu.close(); return; }
    if (FT.player?.isFullscreen()) { FT.player.fullscreen(false); return; }
    if (FT.route.name === 'home') return;
    if (history.length > 1) history.back();
    else location.hash = '#/home';
};

FT.start = () => {
    if (!location.hash) history.replaceState(null, '', '#/home');
    addEventListener('hashchange', show);
    show();
};
