// Theme preview: home-screen miniature on a 1280×780 grid; unit `--u` (css/settings.css).
import { layout } from './layout.js';
import { brandMark, h } from './util.js';

const u = (n) => `calc(${n} * var(--u))`;
const size = (w, ht) => `width:${u(w)};height:${u(ht)};`;
const radius = (r) => `border-radius:${u(r)};`;
const at = (x, y, w, ht) => `left:${u(x)};top:${u(y)};${size(w, ht)}`;
const box = (cls, x, y, w, ht, r = ht / 2, ...kids) => h('i', { class: cls, style: at(x, y, w, ht) + radius(r) }, ...kids);

// Shelf heading: title, chevron disc, subtitle.
const heading = (y, title, sub) => [
    box('pv-ink', 38, y + 4, title, 20, 6),
    box('pv-disc', 38 + title + 8, y, 28, 28),
    box('pv-soft', 38 + title + 48, y + 9, sub, 10),
];

// Per-card variation: title, channel-line widths (fraction), watched progress (%).
const TITLES = [0.74, 0.58, 0.82, 0.66, 0.7];
const METAS = [0.46, 0.52, 0.4, 0.5, 0.44];
const WATCHED = [40, 72, 18, 55, 33];

const watched = (percent, height) => h('s', { class: 'pv-prog', style: `height:${u(height)}` }, h('s', { style: `width:${percent}%` }));

// Video card: thumbnail (duration, optional progress), title, channel line.
const video = (x, y, w, thumb, i, progress) => [
    box('pv-thumb pv-tone' + (i % 4), x, y, w, thumb, 16,
        h('b', { class: 'pv-dur', style: `right:${u(8)};bottom:${u(8)};${size(44, 21)}${radius(7)}` }),
        progress ? watched(progress, 8) : null),
    box('pv-ink', x, y + thumb + 14, Math.round(w * TITLES[i % 5]), 13),
    box('pv-soft', x, y + thumb + 39, Math.round(w * METAS[i % 5]), 10),
];

const grid = () => [[106, 80, 78], [411, 80, 54], [716, 40, 52]].map(([y, title, sub], shelf) => [
    heading(y, title, sub),
    [38, 340, 642, 943].map((x, i) => video(x, y + 52, 284, 160, i + shelf, shelf ? 0 : WATCHED[i])),
]);

const tv = () => [
    box('pv-hero', 38, 86, 1188, 400, 26),
    box('pv-soft pv-lit', 80, 287, 106, 10),
    box('pv-ink pv-lit', 80, 311, 150, 26, 7),
    box('pv-soft pv-lit', 80, 350, 136, 10),
    box('pv-track', 80, 379, 280, 5, 3, watched(64, 5)),
    box('pv-primary', 80, 402, 100, 46, 23, h('b', { style: at(38, 17, 40, 12) + radius(6) })),
    box('pv-second', 190, 402, 130, 46, 23, h('b', { style: at(36, 17, 58, 12) + radius(6) })),
    [[506, 80, 78], [796, 80, 54]].map(([y, title, sub], shelf) => [
        heading(y, title, sub),
        [38, 299, 560, 821, 1082].map((x, i) => video(x, y + 56, 243, 137, i + shelf, shelf ? 0 : WATCHED[i])),
    ]),
];

// Top bar: islands, filled active tab, optional profile disc.
const top = (profile) => [
    box('pv-bar', 0, 0, 1280, 80, 0),
    box('pv-isle', 38, 12, 134, 56, 28),
    Object.assign(brandMark(), { className: 'pv-mark', style: at(50, 24, 32, 32) }),
    box('pv-ink', 92, 34, 62, 12),
    box('pv-isle', 420, 12, 425, 56, 28),
    box('pv-active', 427, 19, 96, 42),
    /** @type {[number, number, string][]} */ ([[427, 28, 'pv-on'], [527, 28, 'pv-soft'], [627, 42, 'pv-soft'], [741, 28, 'pv-soft']]).map(([x, label, cls]) => [
        box(cls, x + 21, 31, 18, 18, 6),
        box(cls, x + 47, 35, label, 10),
    ]),
    h('i', { class: 'pv-isle pv-tools', style: `right:${u(53)};top:${u(12)};height:${u(56)};${radius(28)}` },
        h('b', { class: 'pv-ink', style: size(62, 11) }),
        h('b', { class: 'pv-glyph' }), profile, h('b', { class: 'pv-glyph' })),
];

// `el.paint(layout)`, `el.profile(shown)`, `el.peek()`: transient scroll under the bar.
// Bar shape, glass: <html> attributes (CSS only).
export const themePreview = () => {
    const profile = h('b', { class: 'pv-avatar' });
    const el = h('div', { class: 'pv', 'aria-hidden': 'true' },
        h('div', { class: 'pv-layer pv-grid' }, grid()),
        h('div', { class: 'pv-layer pv-tv' }, tv()),
        h('div', { class: 'pv-layer pv-top' }, top(profile)));
    el.paint = (layout) => { el.dataset.layout = layout; };
    el.profile = (shown) => profile.classList.toggle('on', shown);
    let settle = 0;
    el.peek = () => {
        el.classList.add('peek');
        clearTimeout(settle);
        settle = setTimeout(() => el.classList.remove('peek'), 2600);
    };
    el.paint(layout.current());
    return el;
};
