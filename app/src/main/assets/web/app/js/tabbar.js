// Persistent tab strip; lit state: clipped duplicate layer (pixel-exact colour change).
import { h, icon, t } from './util.js';

export const TABS = [
    { name: 'home', label: t('tab_home'), icon: 'home', match: ['home'] },
    { name: 'shorts', label: 'Shorts', icon: 'play_arrow', match: ['shorts'] },
    { name: 'subscriptions', label: t('tab_subscriptions'), icon: 'subscriptions', match: ['subscriptions', 'channel'] },
    { name: 'library', label: t('tab_library'), icon: 'video_library', match: ['library', 'playlist', 'mylist', 'history', 'recap'] },
    { name: 'settings', label: t('tab_settings'), icon: 'settings', match: ['settings'] },
];

const AT_TOP_PX = 8;
// Page reselect (lit tab, remote): scroll top; at the top: `fathom:reselect`.
export const reselect = () => {
    if (scrollY < AT_TOP_PX) dispatchEvent(new Event('fathom:reselect'));
    scrollTo({ top: 0, behavior: document.documentElement.dataset.motion === 'off' ? 'instant' : 'smooth' });
};
const onTab = (/** @type {string} */ name) => (/** @type {Event} */ event) => {
    const here = location.hash === '#/' + name || (name === 'home' && (location.hash === '' || location.hash === '#/'));
    if (!here) return;
    event.preventDefault();
    reselect();
};

const face = (tab, glyph) => [icon(tab.icon, glyph), h('span', {}, tab.label)];
const faces = TABS.map((tab) => h('span', { class: 'tab' }, face(tab, 'fill')));
// Mid-width label hiding: aria-label, title.
const links = TABS.map((tab) => h('a', {
    class: 'tab', href: '#/' + tab.name, title: tab.label, 'aria-label': tab.label, onclick: onTab(tab.name), data: { f: '', key: 'tab-' + tab.name },
}, face(tab, '')));
// Press state mirrored to lit layer.
links.forEach((link, i) => {
    link.addEventListener('pointerdown', () => faces[i].classList.add('press'));
    for (const end of ['pointerup', 'pointerleave', 'pointercancel']) link.addEventListener(end, () => faces[i].classList.remove('press'));
});
const pill = h('div', { class: 'tabs-lit', 'aria-hidden': 'true' }, faces);
export const tabs = h('nav', { class: 'tabs' }, links, pill);

/** @type {HTMLElement | null} */
let lit = null;
// Clip window; `still`: no transition; no lit tab: fade, geometry kept.
const place = (still) => {
    pill.style.opacity = lit ? '1' : '0';
    if (!lit) return;
    if (still) pill.style.transition = 'none';
    pill.style.setProperty('--x', `${lit.offsetLeft}px`);
    pill.style.setProperty('--y', `${lit.offsetTop}px`);
    pill.style.setProperty('--w', `${lit.offsetWidth}px`);
    pill.style.setProperty('--h', `${lit.offsetHeight}px`);
    if (still) { void pill.offsetWidth; pill.style.transition = ''; }
};
// Font/breakpoint reflow: re-measure without transition.
if (typeof ResizeObserver !== 'undefined') new ResizeObserver(() => place(true)).observe(tabs);

// @mirrors ownerTab: root → itself; sub-page → owner (history state); deep link → `match`.
export const ownerTab = (/** @type {string} */ name, /** @type {string=} */ over) => TABS.find((tab) => tab.name === name)?.name
    || history.state?.tab || over || TABS.find((tab) => tab.match.includes(name))?.name || 'home';

export const light = (/** @type {string} */ owner) => {
    const next = TABS.findIndex((tab) => tab.name === owner);
    const first = !lit;
    lit = links[next] ?? null;
    links.forEach((link, i) => {
        link.classList.toggle('on', i === next);
        if (i === next) link.setAttribute('aria-current', 'page');
        else link.removeAttribute('aria-current');
    });
    place(first);
};
