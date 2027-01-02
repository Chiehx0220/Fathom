// State-screen hand-over: outgoing inert copy fades, incoming rises.
import { motion } from './layout.js';
import { h } from './util.js';

const OUT_MS = 320;
const OUT = { duration: OUT_MS, easing: 'cubic-bezier(0.37, 0, 0.63, 1)', fill: /** @type {FillMode} */ ('forwards') };
const IN = { duration: 600, delay: 100, easing: 'cubic-bezier(0.33, 0, 0.2, 1)', fill: /** @type {FillMode} */ ('backwards') };
// Text stagger after art.
const TRAIL_MS = 90;

const rise = (from) => [{ opacity: 0, translate: `0 ${from}px` }, { opacity: 1, translate: '0 0' }];

// Lazy capture: nodes, geometry; cloned on use.
export const snapshot = (/** @type {Element} */ el) => ({
    nodes: [...el.childNodes], box: el.getBoundingClientRect(), padding: getComputedStyle(el).padding,
});

// Inert lookalike at the captured place.
export const stillCopy = ({ nodes, box, padding }) => {
    const copy = h('div', { class: 'handover', 'aria-hidden': 'true' }, nodes.map((node) => node.cloneNode(true)));
    Object.assign(copy.style, { top: `${box.top}px`, left: `${box.left}px`, width: `${box.width}px`, padding });
    copy.inert = true;
    // No media reload.
    copy.querySelectorAll('video, audio, iframe').forEach((el) => el.remove());
    copy.querySelectorAll('[id], [data-f], [data-key], [role]').forEach((el) => ['id', 'data-f', 'data-key', 'role'].forEach((name) => el.removeAttribute(name)));
    return copy;
};

export const handOver = (/** @type {ReturnType<typeof snapshot>} */ before, /** @type {Element} */ next) => {
    if (motion.still()) return;
    const copy = stillCopy(before);
    document.body.append(copy);
    copy.animate([{ opacity: 1 }, { opacity: 0 }], OUT);
    setTimeout(() => copy.remove(), OUT_MS);
    next.animate(rise(10), IN);
    next.querySelector('.notice-info')?.animate(rise(8), { ...IN, delay: IN.delay + TRAIL_MS });
};
