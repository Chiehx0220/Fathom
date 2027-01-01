// Top bar: brand, tab strip, source and account tools.
import { profiles } from './profiles.js';
import { deepFlow } from './deepflow.js';
import { inbox } from './inbox.js';
import { menu } from './menu.js';
import { offered, store } from './store.js';
import { phone } from './phone.js';
import { tabs, light } from './tabbar.js';
import { $, appName, brandMark, refreshBrandMark, t, h, icon } from './util.js';
import { route, setSource } from './router.js';

// Source picker of the current page; none without a choice.
const sourceChip = () => {
    const page = route.name;
    const choices = store.choices(page);
    if (!choices.length) return null;
    const active = store.source(page, route.params);
    const open = (/** @type {Element} */ anchor) => menu.open(choices.map(({ id, name }) => ({
        icon: id === active ? 'radio_button_checked' : 'radio_button_unchecked', label: name, run: () => setSource(page, id),
    })), { title: t('source'), anchor });
    return h('button', { type: 'button', class: 'chip', 'aria-haspopup': 'menu', data: { f: '', key: 'source' }, onclick: (e) => open(e.currentTarget) },
        h('span', {}, choices.find((s) => s.id === active)?.name), icon('expand_more'));
};

// Header mark follows the launcher icon.
let markIcon = phone.get('appIcon');
phone.onChange(() => {
    const now = phone.get('appIcon');
    if (markIcon !== undefined && now !== markIcon) refreshBrandMark();
    markIcon = now;
});

/** @type {Element | null} */
let brand = null;
/** @type {Element | null} */
let tools = null;
// Brand, tools rebuilt; tab strip persistent.
export const renderTop = () => {
    document.documentElement.dataset.sources = offered().length > 1 ? 'many' : 'one';
    const nextBrand = h('a', { class: 'brand', href: '#/home', 'aria-label': t('brand_home') }, brandMark(), h('span', {}, appName()));
    const nextTools = h('div', { class: 'tools' },
        sourceChip(),
        deepFlow.active ? h('a', { class: 'dfbadge', href: '#/settings', title: deepFlow.status(), 'aria-label': t('deep_flow_badge_label'), data: { f: '', key: 'deepflow' } },
            deepFlow.icon(), h('span', {}, t('deep_flow_badge'))) : null,
        inbox.button(route.name === 'notifications'),
        profiles.button(),
        h('a', { class: 'rbtn' + (route.name === 'search' ? ' on' : ''), href: '#/search', 'aria-label': t('search'), data: { f: '', key: 'search' } }, icon('search')));
    if (brand && tools) {
        brand.replaceWith(nextBrand);
        tools.replaceWith(nextTools);
    } else {
        $('#top').replaceChildren(nextBrand, tabs, nextTools);
    }
    brand = nextBrand;
    tools = nextTools;
    light(route.tab);
};
