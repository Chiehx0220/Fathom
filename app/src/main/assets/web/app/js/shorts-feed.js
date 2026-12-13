// Shorts: slide per queued reel; native snapping (touch), stepped wheel, tap gestures.
import { motion } from './layout.js';
import { h } from './util.js';
const DOUBLE_TAP = 220;
// Smooth scroll start allowance; unrendered page: no animation frames.
const ARRIVE_MS = 700;
// scrollend fallback: quiet interval.
const REST_MS = 120;
// Wheel: gesture lockout, momentum gap, minimum delta.
const LOCK_MS = 400;
const MOMENTUM_MS = 150;
const MIN_DELTA = 20;
// Hold: delay; cancelling travel (scroll).
const HOLD_MS = 450;
const HOLD_SLOP = 10;

// onSettle(index): swipe landed; onStep(delta): wheel; onHold(on): press-and-hold.
export const shortsFeed = ({ onSettle, onStep, onTap, onDoubleTap, onHold }) => {
    const el = h('div', { class: 'reel-feed', tabindex: '-1' });
    const slides = new Map();
    let at = 0;
    // Index of a programmatic scroll in flight.
    let target = null;
    let overdue = 0;

    const slide = (item) => {
        if (!slides.has(item.id)) slides.set(item.id, h('div', { class: 'reel-slide' }, h('img', { src: item.thumbnailUrl, alt: '' })));
        return slides.get(item.id);
    };
    // Queue order; unchanged nodes untouched (media reload).
    const sync = (items) => {
        items.forEach((item, index) => {
            const node = slide(item);
            if (el.children[index] !== node) el.insertBefore(node, el.children[index] || null);
        });
        while (el.children.length > items.length) el.lastChild.remove();
    };
    const select = (items, index) => {
        const smooth = Math.abs(index - at) === 1 && !motion.still();
        at = index;
        sync(items);
        const chosen = slide(items[index]);
        for (const node of el.children) {
            if (node === chosen) node.setAttribute('aria-current', 'true'); else node.removeAttribute('aria-current');
        }
        const top = index * el.clientHeight;
        if (!el.scrollTo || Math.abs(el.scrollTop - top) < 1) return;
        target = index;
        const start = el.scrollTop;
        el.scrollTo({ top, behavior: smooth ? 'smooth' : 'instant' });
        clearTimeout(overdue);
        // Unstarted scroll only (overshoot over running animation).
        overdue = setTimeout(() => { if (target === index && Math.abs(el.scrollTop - start) < 1) el.scrollTo({ top, behavior: 'instant' }); }, ARRIVE_MS);
    };

    const settled = () => {
        if (!el.clientHeight) return;
        const index = Math.round(el.scrollTop / el.clientHeight);
        if (target !== null) {
            if (index === target) target = null;
        } else if (index !== at) onSettle(index);
    };
    if ('onscrollend' in window) el.addEventListener('scrollend', settled);
    else {
        let rest = 0;
        el.addEventListener('scroll', () => { clearTimeout(rest); rest = setTimeout(settled, REST_MS); });
    }
    // Gesture override of in-flight scroll.
    for (const type of ['touchstart', 'pointerdown']) el.addEventListener(type, () => { target = null; }, { passive: true });

    // Hold end: trailing click swallowed.
    let holdTimer = 0;
    let holding = false;
    let swallow = false;
    /** @type {{ x: number, y: number } | null} */
    let origin = null;
    const endHold = () => {
        clearTimeout(holdTimer);
        origin = null;
        if (!holding) return;
        holding = false;
        swallow = true;
        onHold(false);
    };
    el.addEventListener('pointerdown', (e) => {
        if (e.button !== 0 || e.target.closest('button, a, input')) return;
        origin = { x: e.clientX, y: e.clientY };
        clearTimeout(holdTimer);
        holdTimer = setTimeout(() => { holding = true; onHold(true); }, HOLD_MS);
    });
    el.addEventListener('pointermove', (e) => {
        if (origin && !holding && Math.hypot(e.clientX - origin.x, e.clientY - origin.y) > HOLD_SLOP) { clearTimeout(holdTimer); origin = null; }
    });
    for (const type of ['pointerup', 'pointercancel', 'pointerleave']) el.addEventListener(type, endHold);
    // Long-press context menu suppressed.
    el.addEventListener('contextmenu', (e) => e.preventDefault());

    let tapTimer = 0;
    el.addEventListener('click', (e) => {
        if (swallow) { swallow = false; return; }
        if (e.target.closest('button, a')) return;
        if (tapTimer) {
            clearTimeout(tapTimer);
            tapTimer = 0;
            onDoubleTap();
        } else tapTimer = setTimeout(() => { tapTimer = 0; onTap(); }, DOUBLE_TAP);
    });

    // Stage-wide wheel; single notch below snap threshold.
    const wheel = (surface) => {
        let last = -Infinity;
        surface.addEventListener('wheel', (e) => {
            if (e.target.closest('.reel-scroll')) return;
            e.preventDefault();
            const now = performance.now();
            // One reel per gesture: trackpad momentum absorbed.
            if (now - last < LOCK_MS) { if (now - last < MOMENTUM_MS) last = now; return; }
            if (Math.abs(e.deltaY) < MIN_DELTA) return;
            last = now;
            onStep(Math.sign(e.deltaY));
        }, { passive: false });
    };

    return { el, slide, sync, select, wheel };
};
