// Player shortcut list and screen keys.
import { route } from './router.js';
import { player } from './player.js';
import { menu } from './menu.js';
import { t, h } from './util.js';

// Skin hotkeys and local keys; listed by `?` and settings menu.
const SHORTCUTS = [
    [['Space', 'K'], t('shortcut_play_pause')],
    [['F'], t('shortcut_fullscreen')],
    [['M'], t('shortcut_mute')],
    [['D'], t('danmaku')],
    [['C'], t('shortcut_captions')],
    [['I'], t('shortcut_pip')],
    [['J'], t('shortcut_back')],
    [['L'], t('shortcut_forward')],
    [['0', '\u2013', '9'], t('shortcut_percent')],
    [['Home', 'End'], t('shortcut_edges')],
    [['\u2191', '\u2193', '+', '-'], t('shortcut_volume')],
    [['<', '>'], t('shortcut_speed')],
    [['?'], t('shortcut_help')],
];

export const shortcuts = {
    open() {
        const cap = (key) => h('kbd', {}, key === 'Space' ? t('key_space') : key);
        const rows = SHORTCUTS.map(([keys, label]) => h('div', { class: 'shortcut' }, h('span', { class: 'shortcut-keys' }, keys.map(cap)), h('span', {}, label)));
        menu.panel(t('shortcuts_title'), h('div', { class: 'shortcuts' }, rows));
    },
};

// Screen shortcuts (typing-disabled).
document.addEventListener('keydown', (e) => {
    // Focused-player shortcut dedupe.
    if (e.defaultPrevented || route.name !== 'watch' || e.ctrlKey || e.metaKey || e.altKey || menu.isOpen()) return;
    if (/** @type {any} */ (e.target)?.matches?.('input, textarea, select')) return;
    const key = e.key.toLowerCase();
    if (key === ' ' || key === 'k') player.toggle();
    else if (key === 'f') player.fullscreen();
    else if (key === 'd') player.toggleDanmaku();
    else if (key === '?') shortcuts.open();
    else if (key === 'j') player.seek(-10);
    else if (key === 'l') player.seek(10);
    else if (key === '+' || key === '=') player.volume(0.1);
    else if (key === '-') player.volume(-0.1);
    else return;
    e.preventDefault();
});
