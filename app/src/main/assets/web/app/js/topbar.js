// Top bar: brand, tab strip, source and account tools.
import { profiles } from './profiles.js';
import { deepFlow } from './deepflow.js';
import { inbox } from './inbox.js';
import { menu } from './menu.js';
import { services, store } from './store.js';
import { phone } from './phone.js';
import { tabs, light } from './tabbar.js';
import { $, appName, brandMark, refreshBrandMark, t, h, icon } from './util.js';
import { route, setService } from './router.js';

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

/** @type {Element | null} */
let brand = null;
/** @type {Element | null} */
let tools = null;
// Brand, tools rebuilt; tab strip persistent.
export const renderTop = () => {
    if (route.name !== 'watch') origin = route.name;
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
