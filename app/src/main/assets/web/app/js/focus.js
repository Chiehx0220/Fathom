// Focus engine: geometric key/remote selection; `data-f` stops, `[data-zone]` regions, `el.keyCommand(name)`.
import { menu } from './menu.js';
import { onSelect, back } from './router.js';
import { remote } from './store.js';
import { $, $$ } from './util.js';
/** @type {{ el: any, trap: any, memory: Map<string, string>, routeKey: string }} */
const state = { el: null, trap: null, memory: new Map(), routeKey: '' };

const visible = (el) => {
    if (el.closest('[hidden]')) return false;
    const r = el.getBoundingClientRect();
    return r.width > 0 && r.height > 0;
};

// Scope: open menu/dialog, else top bar + screen (paired: no top bar).
const stops = () => {
    const scope = state.trap ? [state.trap] : remote.active ? [$('#screen')] : [$('#top'), $('#screen')];
    return scope.flatMap((root) => $$('[data-f]', root)).filter(visible);
};

const box = (el) => {
    const r = el.getBoundingClientRect();
    return { l: r.left, r: r.right, t: r.top, b: r.bottom, cx: r.left + r.width / 2, cy: r.top + r.height / 2, w: r.width, h: r.height };
};

// Directional pick: axial distance, strong same-row/column preference.
const neighbour = (from, all, dir) => {
    const c = box(from);
    const horizontal = dir === 'left' || dir === 'right';
    const sign = dir === 'right' || dir === 'down' ? 1 : -1;
    /** @type {any} */
    let best = null;
    let bestScore = Infinity;
    for (const el of all) {
        if (el === from) continue;
        const r = box(el);
        const along = (horizontal ? r.cx - c.cx : r.cy - c.cy) * sign;
        if (along <= 4) continue;
        const across = Math.abs(horizontal ? r.cy - c.cy : r.cx - c.cx);
        // Sideways: same row only.
        if (horizontal && across > Math.max(c.h, r.h) * 0.6) continue;
        // Vertical: overlap, then lateral distance.
        const lined = Math.min(r.r, c.r) - Math.max(r.l, c.l) > 8;
        const score = horizontal ? along + across * 3 : lined ? along : along + across * 2 + 100000;
        if (score < bestScore) { bestScore = score; best = el; }
    }
    return best;
};

const inTop = (el) => !!el && !!el.closest('#top');

// Regions: intra-region movement first, then nearest region along the direction.
const zoneOf = (el) => (el ? el.closest('[data-zone]') : null);
const OPPOSITE = { left: 'right', right: 'left', up: 'down', down: 'up' };
// Directional gap between region boxes, overlap preferred; null: other side.
const gap = (a, b, dir) => {
    const d = dir === 'right' ? b.l - a.r : dir === 'left' ? a.l - b.r : dir === 'down' ? b.t - a.b : a.t - b.b;
    if (d < -4) return null;
    const shared = dir === 'left' || dir === 'right' ? Math.min(a.b, b.b) - Math.max(a.t, b.t) : Math.min(a.r, b.r) - Math.max(a.l, b.l);
    return d + (shared > 8 ? 0 : 100000);
};
const lastIn = new WeakMap(); // zone → last stop
const wayBack = new WeakMap(); // zone → { dir, el } of the crossing that entered it

// Remembered stop usable: any vertical move; sideways only on screen (no page jump).
const reachable = (el, dir) => { if (dir === 'up' || dir === 'down') return true; const r = box(el); return r.b > 0 && r.t < innerHeight; };
// Region entry: remembered stop; else sideways level with the origin, vertical first.
const entry = (inside, target, from, dir) => {
    const kept = inside.includes(lastIn.get(target)) ? lastIn.get(target) : null;
    if (kept && reachable(kept, dir)) return kept;
    if (dir === 'up' || dir === 'down') return inside[0];
    const level = box(from).t;
    return inside.reduce((best, el) => (Math.abs(box(el).t - level) < Math.abs(box(best).t - level) ? el : best));
};
// Region crossing target: way back, else region entry.
const across = (from, all, dir) => {
    const zone = zoneOf(from);
    const here = box(zone);
    /** @type {any} */
    let target = null;
    let best = Infinity;
    for (const other of new Set(all.map(zoneOf))) {
        if (!other || other === zone) continue;
        const d = gap(here, box(other), dir);
        if (d !== null && d < best) { best = d; target = other; }
    }
    const back = wayBack.get(zone);
    const returning = back?.dir === dir && all.includes(back.el) && reachable(back.el, dir) && gap(here, box(zoneOf(back.el)), dir) !== null ? back.el : null;
    let next = returning;
    if (!next && target) next = entry(all.filter((el) => zoneOf(el) === target), target, from, dir);
    // Unzoned stops (top bar): vertical only (tall region row tolerance).
    if (!next) return dir === 'up' || dir === 'down' ? neighbour(from, all.filter((el) => !zoneOf(el)), dir) : null;
    wayBack.set(zoneOf(next), { dir: OPPOSITE[dir], el: from });
    return next;
};

export const focus = {
    get el() { return state.el; },
    stops,

    // `reveal` (arrival, directional input, removal); otherwise page stationary.
    select(el, { reveal = false } = {}) {
        if (state.el && state.el !== el) state.el.classList.remove('sel');
        state.el = el || null;
        if (!el) return;
        el.classList.add('sel');
        const zone = zoneOf(el);
        if (zone) lastIn.set(zone, el);
        if (reveal) el.scrollIntoView({ block: 'nearest', inline: 'nearest', behavior: 'instant' });
        if (onSelect) onSelect(el);
    },

    clear() {
        if (state.el) state.el.classList.remove('sel');
        state.el = null;
    },

    // Confine to element (open menu); null releases.
    trap(el) { state.trap = el || null; },

    first(options) {
        const all = stops();
        // Initial focus: first control; search: first result.
        const content = all.filter((el) => !inTop(el));
        const lead = content[0];
        // Pill row: active tab focus
        const current = lead?.matches('.pill') ? content.find((el) => el.matches('.pill.on')) : null;
        const pick = current || (lead?.matches('.field') ? content.find((el) => el.matches('.row-item, .card')) || lead : lead || all[0]);
        if (pick) focus.select(pick, options);
        return pick || null;
    },

    // Remember selection per screen.
    remember() {
        if (state.routeKey && state.el?.dataset.key && !inTop(state.el)) state.memory.set(state.routeKey, state.el.dataset.key);
    },

    // Post-draw selection: restored, else first control.
    restore(routeKey) {
        state.routeKey = routeKey;
        focus.clear();
        const wanted = state.memory.get(routeKey);
        const all = stops();
        const match = wanted && all.find((el) => el.dataset.key === wanted);
        // Pills: active tab, not memory.
        if (match && !match.matches('.pill')) focus.select(match, { reveal: true });
        else focus.first({ reveal: true });
    },

    // Removal: selection passes to a neighbouring peer.
    remove(el, peers = $$(':scope > [data-f]', el.parentElement)) {
        const at = peers.indexOf(el);
        const next = peers[at + 1] || peers[at - 1];
        el.remove();
        if (next) focus.select(next, { reveal: true });
        else focus.first();
    },

    // Downward landing from top bar.
    below() {
        const wanted = state.memory.get(state.routeKey);
        const all = stops().filter((el) => !inTop(el));
        return (wanted && all.find((el) => el.dataset.key === wanted)) || all[0] || null;
    },

    move(dir) {
        const all = stops();
        const from = state.el && all.includes(state.el) ? state.el : null;
        if (!from) { focus.first({ reveal: true }); return; }
        if (dir === 'down' && inTop(from)) {
            const target = focus.below();
            if (target) focus.select(target, { reveal: true });
            return;
        }
        const zone = zoneOf(from);
        const next = zone ? neighbour(from, all.filter((el) => zoneOf(el) === zone), dir) || across(from, all, dir) : neighbour(from, all, dir);
        if (next) focus.select(next, { reveal: true });
    },

    activate() {
        const el = state.el;
        if (!el) return;
        const field = $('input', el);
        if (field) field.focus();
        else el.click();
    },
};

// ---- Keys and the input mode ----

export const input = (mode) => { if (document.body.dataset.input !== mode) document.body.dataset.input = mode; };


const DIRECTIONS = { ArrowUp: 'up', ArrowDown: 'down', ArrowLeft: 'left', ArrowRight: 'right' };

// Unified command entry (keyboard, remote).
/** @type {((name: string) => void) & {hook?: (name: string) => any}} */
export const command = (name) => {
    input('keys');
    if (command.hook && command.hook(name)) return;
    if (state.el?.keyCommand?.(name)) return;
    if (name === 'ok') focus.activate();
    else if (name === 'menu') menu.forSelected();
    else if (name === 'back') back();
    else focus.move(name);
};

document.addEventListener('keydown', (e) => {
    // Focused player consumed shortcut: skip.
    if (e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey) return;
    const inField = /** @type {any} */ (e.target)?.matches?.('input, textarea, select');
    const dir = DIRECTIONS[e.key];
    if (inField) {
        // Text field keys retained; up/down leave, Escape releases.
        if (e.key === 'Escape') { const t = /** @type {HTMLElement} */ (e.target); t.blur(); focus.select(t.closest('[data-f]'), { reveal: true }); e.preventDefault(); }
        else if (dir === 'up' || dir === 'down') { /** @type {HTMLElement} */ (e.target).blur(); command(dir); e.preventDefault(); }
        return;
    }
    if (dir) { command(dir); e.preventDefault(); }
    else if (e.key === 'Enter') { if (state.el) { command('ok'); e.preventDefault(); } }
    else if (e.key === 'Escape' || e.key === 'Backspace' || e.key === 'BrowserBack') { command('back'); e.preventDefault(); }
    else if (e.key === 'ContextMenu' || e.key === 'Menu' || e.key === 'm' || e.key === 'M') { command('menu'); e.preventDefault(); }
    else if (e.key === 'Tab') { command(e.shiftKey ? 'left' : 'right'); e.preventDefault(); }
});

// Mouse movement reclaims selection.
let lastX = -1;
let lastY = -1;
document.addEventListener('mousemove', (e) => {
    if (e.clientX === lastX && e.clientY === lastY) return;
    lastX = e.clientX;
    lastY = e.clientY;
    input('pointer');
});
document.addEventListener('mouseover', (e) => {
    // Scroll-induced mouseover ignored.
    if (document.body.dataset.input !== 'pointer') return;
    const stop = /** @type {Element | null} */ (e.target)?.closest?.('[data-f]');
    if (stop && stop !== state.el && (!state.trap || state.trap.contains(stop))) focus.select(stop);
});
