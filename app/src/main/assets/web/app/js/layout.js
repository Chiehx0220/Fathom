// Layout: "tv" = shelves + detail pane, "grid" = grids, "auto" follows (hover: hover) and (pointer: fine); persisted per browser.
(() => {

const KEY = 'fathom-layout';
const pointer = window.matchMedia && matchMedia('(hover: hover) and (pointer: fine)');

FT.layouts = [['auto', FT.t('layout_auto')], ['grid', FT.t('layout_grid')], ['tv', FT.t('layout_tv')]];

FT.layout = {
    mode() {
        const stored = FT.local.get(KEY);
        return FT.layouts.some(([id]) => id === stored) ? stored : 'auto';
    },
    current() {
        const mode = FT.layout.mode();
        if (mode !== 'auto') return mode;
        return pointer && pointer.matches ? 'grid' : 'tv';
    },
    setMode(id) {
        if (!FT.layouts.some(([mode]) => mode === id)) return;
        FT.local.set(KEY, id);
    },
};

// Top bar shape and glass: <html> `data-nav` / `data-glass`, per browser.
const root = document.documentElement;

FT.topBar = {
    shapes: [['island', FT.t('nav_island')], ['bar', FT.t('nav_bar')]],
    shape: () => root.dataset.nav,
    glass: () => root.dataset.glass !== 'off',
    setShape(id) { root.dataset.nav = id; FT.local.set('fathom-nav', id); },
    setGlass(on) { root.dataset.glass = on ? 'on' : 'off'; FT.local.set('fathom-glass', root.dataset.glass); },
};
root.dataset.nav = FT.local.get('fathom-nav') === 'bar' ? 'bar' : 'island';
root.dataset.glass = FT.local.get('fathom-glass') === 'off' ? 'off' : 'on';

// Animations: <html> `data-motion`; per browser, off under system reduced motion.
const reduced = matchMedia('(prefers-reduced-motion: reduce)');
const paintMotion = () => { root.dataset.motion = FT.local.get('fathom-motion') === 'off' || reduced.matches ? 'off' : 'on'; };
FT.motion = {
    enabled: () => FT.local.get('fathom-motion') !== 'off',
    still: () => root.dataset.motion === 'off',
    set(on) { FT.local.set('fathom-motion', on ? 'on' : 'off'); paintMotion(); },
};
reduced.addEventListener?.('change', paintMotion);
paintMotion();
})();
