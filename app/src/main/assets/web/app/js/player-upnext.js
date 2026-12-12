// Up-next card on ended: shown in full dock, kept through mini.
import { FT } from './ft.js';
const P = FT.playerCore;
const h = FT.h;
// Fallback: detail without a delay.
const UP_NEXT_SECONDS = 8;
// Phone autoplay delay; 0: immediate.
const delay = () => P.current?.info?.autoplayDelaySeconds ?? UP_NEXT_SECONDS;
/** @type {any} */
let upNext = null; // { el, next, play, fill, secs, timer, endAt, shown }

const halt = () => {
    clearInterval(upNext.timer);
    upNext.timer = 0;
};

// Idempotent: stop countdown, release focus trap.
const hide = () => {
    if (!upNext || !upNext.shown) return;
    upNext.shown = false;
    halt();
    FT.focus.trap(null);
    if (upNext.el.contains(FT.focus.el)) FT.focus.clear();
};

// Idempotent.
const cancel = () => {
    if (!upNext) return;
    hide();
    upNext.el.remove();
    upNext = null;
};

const playNext = (next) => {
    cancel();
    location.hash = FT.link.watch(next);
};

const tick = () => {
    if (!upNext) return;
    const left = Math.max(0, upNext.endAt - performance.now());
    upNext.secs.textContent = String(Math.ceil(left / 1000));
    upNext.fill.style.width = `${100 * (1 - left / (delay() * 1000))}%`;
    if (left <= 0) playNext(upNext.next);
};

// Full duration from the start; autoplay off: idle.
const countdown = () => {
    halt();
    upNext.fill.style.width = '0';
    upNext.secs.textContent = String(delay());
    if (!P.prefs.autoplay()) return;
    if (!delay()) { playNext(upNext.next); return; }
    upNext.endAt = performance.now() + delay() * 1000;
    upNext.timer = setInterval(tick, 200);
};

// Dock follow: full → countdown and focus trap (OK, left/right, Back).
const sync = () => {
    if (P.dockMode !== 'full') return hide();
    if (!upNext || upNext.shown) return;
    upNext.shown = true;
    countdown();
    if (!upNext) return;
    FT.focus.trap(upNext.el);
    FT.focus.select(upNext.play);
};

const schedule = () => {
    // Loop one: replay; queue end: none.
    const queued = FT.queue.active();
    if (queued && FT.queue.loop() === 'one') {
        FT.player.seekTo(0);
        if (FT.player.snapshot().paused) FT.player.toggle();
        return;
    }
    const next = queued ? FT.queue.next() : FT.related(P.current ? P.current.info : {})[0];
    if (!next || upNext || !P.tree || P.dockMode === 'off') return;
    const counting = P.prefs.autoplay();
    const fill = h('span', { class: 'upnext-fill' });
    const secs = h('b', {}, String(delay()));
    const count = h('span', { class: 'upnext-n' }, h('span', { class: 'upnext-dot' }, ' · '), secs);
    count.hidden = !counting;
    const text = h('span', { class: 'upnext-play-text' }, FT.t(counting ? 'play_now' : 'play_next'));
    const play = h('button', { type: 'button', class: 'upnext-btn primary upnext-play', 'aria-label': FT.t(counting ? 'play_now' : 'play_next'), data: { f: '', key: 'upnext-play' }, onclick: () => playNext(next) },
        fill, FT.icon('play_arrow'), text, count);
    const cancelBtn = h('button', { type: 'button', class: 'upnext-btn upnext-cancel', 'aria-label': FT.t('cancel'), data: { f: '', key: 'upnext-cancel' }, onclick: cancel },
        FT.icon('close'), h('span', { class: 'upnext-cancel-text' }, FT.t('cancel')));
    // switch: restart or stop countdown.
    const auto = h('button', { type: 'button', class: 'upnext-auto' + (counting ? ' on' : ''), role: 'switch', 'aria-checked': String(counting), data: { f: '', key: 'upnext-auto' } },
        h('span', {}, FT.t('autoplay')), h('span', { class: 'upnext-switch' }));
    auto.addEventListener('click', () => {
        const on = !P.prefs.autoplay();
        P.prefs.setAutoplay(on);
        auto.classList.toggle('on', on);
        auto.setAttribute('aria-checked', String(on));
        text.textContent = FT.t(on ? 'play_now' : 'play_next');
        play.setAttribute('aria-label', text.textContent);
        count.hidden = !on;
        if (upNext) countdown();
    });
    const byline = [next.channelName, FT.views(next.viewCount)].filter(Boolean).join(' · ');
    const el = h('div', { class: 'upnext', role: 'dialog', 'aria-label': FT.t('up_next') },
        h('div', { class: 'upnext-head' }, h('span', { class: 'upnext-kicker' }, FT.t('up_next')), auto),
        h('div', { class: 'upnext-top' },
            h('div', { class: 'upnext-thumb' },
                next.thumbnailUrl ? FT.fullImage(next.thumbnailUrl) : null,
                next.duration > 0 ? h('span', { class: 'dur' }, FT.duration(next.duration)) : null),
            h('div', { class: 'upnext-text' },
                h('div', { class: 'upnext-title' }, next.title),
                h('div', { class: 'upnext-channel' }, byline))),
        h('div', { class: 'upnext-actions' }, play, cancelBtn));
    P.tree.skin.append(el);
    upNext = { el, next, play, fill, secs, endAt: 0, timer: 0, shown: false };
    sync();
};

FT.playerCore.upNext = {
    schedule,
    cancel,
    sync,
    active: () => !!upNext?.shown,
    // Back/Escape: in-place cancel (true: consumed).
    back(name) {
        if (!upNext || !upNext.shown || name !== 'back') return false;
        cancel();
        return true;
    },
};
