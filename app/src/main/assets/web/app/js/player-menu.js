// Skin settings-menu rows cloned from native.
import { shortcuts as shortcutsPanel } from './watch-shortcuts.js';
import { local, t, h, icon } from './util.js';
import { P } from './player-state.js';
const DANMAKU_ROW = 'danmaku-row';
const SHORTCUTS_ROW = 'shortcuts-row';
const DANMAKU_HINT_KEY = 'fathom-hint-danmaku';
const CHAT_ICON = '<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M20 2H4a2 2 0 0 0-2 2v18l4-4h14a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2z"/></svg>';
const KEYBOARD_ICON = '<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M20 5H4c-1.1 0-1.99.9-1.99 2L2 17c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm-9 3h2v2h-2V8zm0 3h2v2h-2v-2zM8 8h2v2H8V8zm0 3h2v2H8v-2zm-1 2H5v-2h2v2zm0-3H5V8h2v2zm9 7H8v-2h8v2zm0-4h-2v-2h2v2zm0-3h-2V8h2v2zm3 3h-2v-2h2v2zm0-3h-2V8h2v2z"/></svg>';
/** @type {MutationObserver | null} */
let observer = null;

// valued: switch row with value slot, else action row.
/** @param {any} content @param {{ id: string, svg: string, label: string, valued?: boolean, onSelect: (e?: any) => void }} row */
const buildRow = (content, { id, svg, label, valued, onSelect }) => {
    const model = content.querySelector(':scope > media-menu-item');
    if (!model) return null;
    const row = model.cloneNode(true);
    ['commandfor', 'aria-haspopup', 'aria-expanded', 'data-has-submenu', 'data-highlighted', 'data-availability', 'disabled', 'aria-disabled', 'hidden']
        .forEach((name) => row.removeAttribute(name));
    row.id = id;
    const text = row.querySelector('media-text');
    text.removeAttribute('token');
    text.textContent = label;
    const chevron = row.querySelector('media-icon[name="chevron"]');
    if (chevron) chevron.remove();
    if (!valued) {
        const hint = row.querySelector('.media-menu-hint');
        if (hint) hint.remove();
    }
    // <media-icon> name-only: inline SVG swap.
    const iconEl = row.querySelector('media-icon');
    if (iconEl) {
        const glyph = h('span', { class: iconEl.className });
        glyph.innerHTML = svg;
        iconEl.replaceWith(glyph);
    }
    row.addEventListener('select', onSelect);
    return row;
};

const paint = () => {
    const root = P.tree?.skin.shadowRoot;
    const content = root?.querySelector('media-menu-content');
    if (!content) return;

    let shortcuts = root.getElementById(SHORTCUTS_ROW);
    if (!shortcuts) {
        shortcuts = buildRow(content, { id: SHORTCUTS_ROW, svg: KEYBOARD_ICON, label: t('shortcuts_title'), onSelect: () => shortcutsPanel.open() });
        if (shortcuts) content.append(shortcuts);
    }

    // Live: no playback speed.
    content.querySelectorAll(':scope > media-menu-item').forEach((item) => {
        if (/^\s*speed/i.test(item.textContent)) item.hidden = P.isLive();
    });

    const danmaku = P.danmaku.current();
    let row = root.getElementById(DANMAKU_ROW);
    if (!danmaku) { if (row) row.remove(); return; }
    if (!row) {
        // select preventDefault: menu stays open.
        row = buildRow(content, {
            id: DANMAKU_ROW, svg: CHAT_ICON, label: t('danmaku'), valued: true,
            onSelect: (e) => { e.preventDefault(); P.danmaku.toggle(); },
        });
        if (!row) return;
        content.insertBefore(row, shortcuts || null);
    }
    row.setAttribute('aria-checked', String(danmaku.on));
    const value = row.querySelector('[data-part="value"]');
    const text = t(danmaku.on ? 'state_on' : 'state_off');
    if (value?.textContent !== text) value.textContent = text;
};

export const part = {
    paint,
    // Lazy menu re-render: re-assert per mutation.
    watch() {
        if (observer) observer.disconnect();
        observer = null;
        const root = P.tree?.skin.shadowRoot;
        if (!root) return;
        observer = new MutationObserver(paint);
        observer.observe(root, { childList: true, subtree: true });
        paint();
    },
    stop() {
        if (observer) observer.disconnect();
        observer = null;
    },
    // One-time hint (localStorage).
    hintDanmaku() {
        if (local.get(DANMAKU_HINT_KEY) || !P.tree) return;
        local.set(DANMAKU_HINT_KEY, '1');
        const tip = h('div', { class: 'dm-hint', role: 'status' }, icon('chat'), t('danmaku_hint'));
        tip.addEventListener('click', () => tip.remove());
        P.tree.skin.append(tip);
        setTimeout(() => tip.remove(), 8000);
    },
};
P.menu = part;
