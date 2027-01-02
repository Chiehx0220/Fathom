// Layout: "tv" = shelves + detail pane, "grid" = grids, "auto" follows (hover: hover) and (pointer: fine); persisted per browser.
import { local, t } from './util.js';

const KEY = 'fathom-layout';
const pointer = matchMedia('(hover: hover) and (pointer: fine)');

export const layouts = [['auto', t('layout_auto')], ['grid', t('layout_grid')], ['tv', t('layout_tv')]];

export const layout = {
    mode() {
        const stored = local.get(KEY);
        return layouts.some(([id]) => id === stored) ? stored : 'auto';
    },
    current() {
        const mode = layout.mode();
        if (mode !== 'auto') return mode;
        return pointer.matches ? 'grid' : 'tv';
    },
    setMode(id) {
        if (!layouts.some(([mode]) => mode === id)) return;
        local.set(KEY, id);
        paintLayout();
    },
};

// <html> `data-layout`: couch-distance type scale (tv.css).
const root = document.documentElement;
const paintLayout = () => { root.dataset.layout = layout.current(); };
pointer.addEventListener?.('change', paintLayout);
paintLayout();

// Top bar shape and glass: <html> `data-nav` / `data-glass`, per browser.

export const topBar = {
    shapes: [['island', t('nav_island')], ['bar', t('nav_bar')]],
    shape: () => root.dataset.nav,
    glass: () => root.dataset.glass !== 'off',
    setShape(id) { root.dataset.nav = id; local.set('fathom-nav', id); },
    setGlass(on) { root.dataset.glass = on ? 'on' : 'off'; local.set('fathom-glass', root.dataset.glass); },
};
root.dataset.nav = local.get('fathom-nav') === 'bar' ? 'bar' : 'island';
root.dataset.glass = local.get('fathom-glass') === 'off' ? 'off' : 'on';

// Animations: <html> `data-motion`; per browser, off under system reduced motion.
const reduced = matchMedia('(prefers-reduced-motion: reduce)');
const paintMotion = () => { root.dataset.motion = local.get('fathom-motion') === 'off' || reduced.matches ? 'off' : 'on'; };
export const motion = {
    enabled: () => local.get('fathom-motion') !== 'off',
    still: () => root.dataset.motion === 'off',
    set(on) { local.set('fathom-motion', on ? 'on' : 'off'); paintMotion(); },
};
reduced.addEventListener?.('change', paintMotion);
paintMotion();
