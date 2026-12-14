// Loading mark: morphing outline, rotation (native `LoadingIndicator`).
// `contained`: accent base for imagery; size `--loader-size`.
import { h } from './util.js';

const POINTS = 48;
const CYCLE = 4200;
const EASE = 'cubic-bezier(0.2, 0, 0, 1)';

// Polar outline (radius 0..1 by angle), 48-point polygon.
const outline = (radius) => {
    const points = [];
    for (let k = 0; k < POINTS; k++) {
        const t = (2 * Math.PI * k) / POINTS;
        const a = t - Math.PI / 2;
        const r = radius(t, a);
        points.push(`${(50 + 50 * r * Math.cos(a)).toFixed(1)}% ${(50 + 50 * r * Math.sin(a)).toFixed(1)}%`);
    }
    return `polygon(${points.join(', ')})`;
};
const lobes = (n, amp) => (t) => 1 - amp + amp * Math.cos(n * t);
const pill = (t, a) => 0.62 / Math.sqrt((0.62 * Math.cos(a)) ** 2 + Math.sin(a) ** 2);
const square = (t, a) => 0.82 * (Math.cos(a) ** 4 + Math.sin(a) ** 4) ** -0.25;

/** @type {string[] | null} */
let shapes = null;
const outlines = () => shapes || (shapes = [outline(lobes(8, 0.12)), outline(lobes(9, 0.1)), outline(lobes(5, 0.1)), outline(pill), outline(square)]);

export const loader = ({ contained = false } = {}) => {
    const shape = h('i');
    const still = document.documentElement.dataset.motion === 'off';
    const list = outlines();
    // Motion off: fixed outline, rotation only.
    if (still) shape.style.clipPath = list[0];
    else shape.animate([...list, list[0]].map((clipPath, i) => ({ clipPath, offset: i / list.length, easing: EASE })), { duration: CYCLE, iterations: Infinity });
    shape.animate([{ rotate: '0deg' }, { rotate: '360deg' }], { duration: CYCLE, iterations: Infinity });
    return h('div', { class: contained ? 'loader contained' : 'loader', 'aria-hidden': 'true' }, shape);
};
