// Theme = palette + mode, attributes on <html> (FATHOM_setTheme, index.html); styles in tokens.css; per-browser.
import { local, t } from './util.js';

const root = document.documentElement;

export const palettes = [
    { id: 'fathom', name: t('palette_fathom_name'), note: t('palette_fathom_note') },
    { id: 'graphite', name: t('palette_graphite_name'), note: t('palette_graphite_note') },
    { id: 'ember', name: t('palette_ember_name'), note: t('palette_ember_note') },
    { id: 'moss', name: t('palette_moss_name'), note: t('palette_moss_note') },
    { id: 'lagoon', name: t('palette_lagoon_name'), note: t('palette_lagoon_note') },
    { id: 'orchid', name: t('palette_orchid_name'), note: t('palette_orchid_note') },
    { id: 'rose', name: t('palette_rose_name'), note: t('palette_rose_note') },
    { id: 'citrus', name: t('palette_citrus_name'), note: t('palette_citrus_note') },
    { id: 'device', name: t('palette_device_name'), note: t('palette_device_note') },
];

export const modes = [['light', t('mode_light')], ['dark', t('mode_dark')], ['oled', t('mode_oled')], ['auto', t('mode_auto')]];

// Chosen palette while another is previewed.
/** @type {any} */
let chosen = null;

export const theme = {
    palette: () => chosen || root.dataset.palette,
    mode: () => root.dataset.mode,
    setPalette(id) {
        if (!palettes.some((p) => p.id === id)) return;
        chosen = null;
        window.FATHOM_setTheme(id, theme.mode());
        local.set('fathom-palette', id);
    },
    // Unsaved look; null restores.
    preview(id) {
        const own = theme.palette();
        chosen = id && id !== own ? own : null;
        window.FATHOM_setTheme(id || own, theme.mode());
    },
    setMode(id) {
        if (!modes.some(([mode]) => mode === id)) return;
        window.FATHOM_setTheme(theme.palette(), id);
        local.set('fathom-mode', id);
    },
};

// Auto follows browser scheme changes.
matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
    if (theme.mode() === 'auto') window.FATHOM_setTheme(theme.palette(), 'auto');
});
