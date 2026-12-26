// Dock state off | full | mini; P.dock.set: sole P.dockMode writer.
import { route } from './router.js';
import { player } from './player.js';
import { link } from './ui.js';
import { $, $$, icon, t, frame } from './util.js';
import { P } from './player-state.js';
import { motion } from './layout.js';
const MINI_CTRL = '.mini-ctrl';
const GLIDE_MS = 300;
// Own click handler: no drag, no expand.
const SKIP = '.skip-btn';
/** @type {{ x: number, y: number } | null} */
let miniPos = null; // {x, y} over CSS default; not persisted
/** @type {{ pointerId: number, startX: number, startY: number, originX: number, originY: number, moved: boolean } | null} */
let drag = null; // {pointerId, startX, startY, originX, originY, moved}
let miniDismissed = false; // dismissed from mini on watch page: paused, restored at scroll top

const clampMiniPos = (x, y) => {
    const stage = P.stage();
    return {
        x: Math.max(8, Math.min(innerWidth - stage.offsetWidth - 8, x)),
        y: Math.max(8, Math.min(innerHeight - stage.offsetHeight - 8, y)),
    };
};

const place = () => {
    const stage = P.stage();
    if (!stage.classList.contains('mini') || !miniPos) { stage.style.left = stage.style.top = stage.style.right = stage.style.bottom = ''; return; }
    stage.style.right = stage.style.bottom = 'auto';
    stage.style.left = miniPos.x + 'px';
    stage.style.top = miniPos.y + 'px';
};

// Stage visibility: off, dismissed mini, native picture-in-picture.
const paintVisible = () => {
    P.stage().hidden = P.dockMode === 'off' || (P.dockMode === 'mini' && (miniDismissed || P.pip.active()));
};

/** @type {Animation | null} */
let gliding = null;
const radiusOf = (el) => parseFloat(getComputedStyle(el).borderTopLeftRadius) || 0;
// FLIP from the previous box; radius counter-scaled, clip-path off meanwhile.
const glide = (stage, from, fromRadius) => {
    const to = stage.getBoundingClientRect();
    if (!to.width || !to.height) return;
    const sx = from.width / to.width;
    const sy = from.height / to.height;
    stage.style.clipPath = 'none';
    stage.style.transformOrigin = '0 0';
    const run = gliding = stage.animate([
        { transform: `translate(${from.left - to.left}px, ${from.top - to.top}px) scale(${sx}, ${sy})`, borderRadius: `${fromRadius / sx}px / ${fromRadius / sy}px` },
        { transform: 'none', borderRadius: `${radiusOf(stage)}px` },
    ], { duration: GLIDE_MS, easing: getComputedStyle(document.documentElement).getPropertyValue('--ease').trim() });
    // Late cancel event of a replaced glide must not clear the current one.
    run.onfinish = run.oncancel = () => {
        if (gliding !== run) return;
        gliding = null;
        stage.style.clipPath = stage.style.transformOrigin = '';
    };
};

const paintPlay = () => {
    const btn = $('#mini-play');
    if (!btn) return;
    const paused = P.media().paused;
    btn.replaceChildren(icon(paused ? 'play_arrow' : 'pause'));
    btn.setAttribute('aria-label', t(paused ? 'play' : 'pause'));
};

// Same-video route: scroll to top.
const expand = () => {
    if (!P.current) return;
    if (route.name === 'watch' && route.params.u === P.current.url) scrollTo({ top: 0, behavior: 'smooth' });
    else location.hash = link.watch({ url: P.current.url, serviceId: P.current.service });
};

const onPointerDown = (e) => {
    const stage = P.stage();
    if (!stage.classList.contains('mini') || e.target.closest(`${MINI_CTRL}, ${SKIP}`)) return;
    const rect = stage.getBoundingClientRect();
    drag = { pointerId: e.pointerId, startX: e.clientX, startY: e.clientY, originX: rect.left, originY: rect.top, moved: false };
    try { stage.setPointerCapture(e.pointerId); } catch {}
};
const onPointerMove = (e) => {
    if (!drag || drag.pointerId !== e.pointerId) return;
    const dx = e.clientX - drag.startX, dy = e.clientY - drag.startY;
    if (!drag.moved && Math.hypot(dx, dy) < 6) return;
    if (!drag.moved) { drag.moved = true; P.stage().classList.add('dragging'); }
    e.preventDefault();
    miniPos = clampMiniPos(drag.originX + dx, drag.originY + dy);
    place();
};
const onPointerUp = (e) => {
    if (!drag || drag.pointerId !== e.pointerId) return;
    const stage = P.stage();
    try { stage.releasePointerCapture(e.pointerId); } catch {}
    stage.classList.remove('dragging');
    if (!drag.moved) drag = null; // kept: onClick swallows trailing click
};
// Mini tap: drag and skip ignored; play, close, else expand.
const onClick = (e) => {
    if (drag?.moved) { drag = null; return; }
    if (!P.stage().classList.contains('mini') || e.target.closest(SKIP)) return;
    if (e.target.closest('#mini-play')) player.toggle();
    else if (e.target.closest('#mini-close')) player.dismissMini();
    else expand();
};

addEventListener('resize', frame(() => { if (miniPos) { miniPos = clampMiniPos(miniPos.x, miniPos.y); place(); } }));

const surface = P.stage();
surface.addEventListener('pointerdown', onPointerDown);
surface.addEventListener('pointermove', onPointerMove);
surface.addEventListener('pointerup', onPointerUp);
surface.addEventListener('pointercancel', onPointerUp);
surface.addEventListener('click', onClick);

export const part = {
    expand,
    paintPlay,
    set(mode) {
        P.dockMode = P.current || P.requested ? mode : 'off';
        if (P.dockMode === 'mini' && miniDismissed && route.name !== 'watch') return player.close();
        if (P.dockMode !== 'mini') miniDismissed = false;
        const el = P.stage();
        const toMini = P.dockMode === 'mini';
        const gliable = !el.hidden && el.classList.contains('mini') !== toMini && !drag && !motion.still();
        const from = gliable ? el.getBoundingClientRect() : null;
        const fromRadius = gliable ? radiusOf(el) : 0;
        gliding?.cancel();
        if (!toMini) P.pip.exit();
        paintVisible();
        el.classList.toggle('mini', toMini);
        if (P.tree) P.tree.skin.toggleAttribute('data-mini', toMini);
        $$(MINI_CTRL).forEach((btn) => { btn.hidden = !toMini; });
        if (toMini) paintPlay();
        place();
        if (from && !el.hidden) glide(el, from, fromRadius);
        if (P.dockMode === 'off') P.upNext.cancel();
        else P.upNext.sync();
    },
    refresh: paintVisible,
    // Watch route: stage in place, mini emptied, media paused.
    dismiss() {
        if (route.name !== 'watch') return player.close();
        P.media().pause();
        miniDismissed = true;
        P.progress.report();
        P.dock.set('mini');
    },
};
P.dock = part;
