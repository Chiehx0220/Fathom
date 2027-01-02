// Item removal: inert copy fade-out, sibling FLIP; row change: in-place fade.
import { stillCopy } from './handover.js';
import { motion } from './layout.js';
import { PACE, ease } from './pace.js';

const onScreen = (/** @type {DOMRect} */ r) => r.bottom > 0 && r.top < innerHeight && r.right > 0 && r.left < innerWidth;

// `drop`: removal and selection hand-over, synchronous.
export const depart = (/** @type {HTMLElement} */ el, /** @type {() => void} */ drop) => {
    const home = el.parentElement;
    const box = el.getBoundingClientRect();
    if (motion.still() || !home || !onScreen(box)) { drop(); return; }
    const before = new Map([...home.children].filter((sibling) => sibling !== el).map((sibling) => [sibling, sibling.getBoundingClientRect()]));
    const copy = stillCopy({ nodes: [el], box, padding: '0' });
    copy.firstElementChild?.classList.remove('sel');
    drop();
    document.body.append(copy);
    copy.animate([{ opacity: 1 }, { opacity: 0, scale: 0.96 }], { duration: PACE.mid, easing: ease(), fill: 'forwards' });
    setTimeout(() => copy.remove(), PACE.mid);
    for (const [sibling, from] of before) {
        const to = sibling.getBoundingClientRect();
        const x = from.left - to.left;
        const y = from.top - to.top;
        if (!(x || y) || !(onScreen(from) || onScreen(to))) continue;
        const wraps = Math.abs(x) > 1 && Math.abs(y) > 1;
        sibling.animate(wraps ? [{ opacity: 0 }, { opacity: 1 }] : [{ translate: `${x}px ${y}px` }, { translate: '0 0' }], { duration: PACE.nav, easing: ease() });
    }
};
