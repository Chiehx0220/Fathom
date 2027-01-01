// Up-next card on ended: shown in full dock, kept through mini.
import { player } from './player.js';
import { queue } from './queue.js';
import { focus } from './focus.js';
import { link } from './ui.js';
import { icon, fullImage, t, views, related, h, duration } from './util.js';
import { P } from './player-state.js';
import { phone } from './phone.js';
// Delay before the first settings read.
const UP_NEXT_SECONDS = 8;
// Phone autoplay delay; 0: immediate.
const delay = () => Number(phone.get('autoplayDelay') ?? UP_NEXT_SECONDS);
// Autoplay field: queue or related.
const autoplayKey = () => (queue.active() ? 'queueAutoplay' : 'autoplay');
const autoplay = () => phone.get(autoplayKey()) !== false;
/** @type {any} */
let upNext = null; // { el, next, play, fill, secs, paint, timer, endAt, shown }

const halt = () => {
    clearInterval(upNext.timer);
    upNext.timer = 0;
};

// Idempotent: stop countdown, release focus trap.
const hide = () => {
    if (!upNext || !upNext.shown) return;
    upNext.shown = false;
    halt();
    focus.trap(null);
    if (upNext.el.contains(focus.el)) focus.clear();
};

// Idempotent.
const cancel = () => {
    if (!upNext) return;
    hide();
    upNext.el.remove();
    upNext = null;
};

// auto: started by the player, not the viewer.
const playNext = (next, auto = false) => {
    cancel();
    P.relay.expect(next.url, { auto });
    location.hash = link.watch(next);
};

// Queue neighbour, else first related video.
const upcoming = () => (queue.active() ? queue.next() : related(P.current ? P.current.info : {})[0]);
const previous = () => (queue.active() ? queue.previous() : null);

// Media Session transport, present only with a target.
const syncSession = () => {
    if (!('mediaSession' in navigator)) return;
    const bind = (action, target, go) => {
        try { navigator.mediaSession.setActionHandler(action, P.current && target() ? go : null); } catch {}
    };
    bind('nexttrack', upcoming, () => part.next());
    bind('previoustrack', previous, () => { const back = previous(); if (back) playNext(back); });
};
addEventListener('fathom:queue', syncSession);

const tick = () => {
    if (!upNext) return;
    const left = Math.max(0, upNext.endAt - performance.now());
    upNext.secs.textContent = String(Math.ceil(left / 1000));
    upNext.fill.style.width = `${100 * (1 - left / (delay() * 1000))}%`;
    if (left <= 0) playNext(upNext.next, true);
};

// Full duration from the start; autoplay off: idle.
const countdown = () => {
    halt();
    upNext.fill.style.width = '0';
    upNext.secs.textContent = String(delay());
    if (!autoplay()) return;
    if (!delay()) { playNext(upNext.next, true); return; }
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
    focus.trap(upNext.el);
    focus.select(upNext.play);
};

const schedule = () => {
    // Loop one: replay; queue end: none.
    const queued = queue.active();
    if (queued && queue.loop() === 'one') {
        player.seekTo(0);
        if (player.snapshot().paused) player.toggle();
        return;
    }
    const next = upcoming();
    if (!next || upNext || !P.tree || P.dockMode === 'off') return;
    const counting = autoplay();
    const fill = h('span', { class: 'upnext-fill' });
    const secs = h('b', {}, String(delay()));
    const count = h('span', { class: 'upnext-n' }, h('span', { class: 'upnext-dot' }, ' · '), secs);
    count.hidden = !counting;
    const text = h('span', { class: 'upnext-play-text' }, t(counting ? 'play_now' : 'play_next'));
    const play = h('button', { type: 'button', class: 'upnext-btn primary upnext-play', 'aria-label': t(counting ? 'play_now' : 'play_next'), data: { f: '', key: 'upnext-play' }, onclick: () => playNext(next) },
        fill, icon('play_arrow'), text, count);
    const cancelBtn = h('button', { type: 'button', class: 'upnext-btn upnext-cancel', 'aria-label': t('cancel'), data: { f: '', key: 'upnext-cancel' }, onclick: cancel },
        icon('close'), h('span', { class: 'upnext-cancel-text' }, t('cancel')));
    // switch: restart or stop countdown.
    const auto = h('button', { type: 'button', class: 'upnext-auto' + (counting ? ' on' : ''), role: 'switch', 'aria-checked': String(counting), data: { f: '', key: 'upnext-auto' } },
        h('span', {}, t('autoplay')), h('span', { class: 'upnext-switch' }));
    // Switch and delay repaint; countdown restart.
    const paint = () => {
        const on = autoplay();
        auto.classList.toggle('on', on);
        auto.setAttribute('aria-checked', String(on));
        text.textContent = t(on ? 'play_now' : 'play_next');
        play.setAttribute('aria-label', text.textContent);
        count.hidden = !on;
        if (upNext?.shown) countdown();
    };
    auto.addEventListener('click', () => {
        phone.set({ [autoplayKey()]: !autoplay() }).catch(() => {});
    });
    const byline = [next.channelName, views(next.viewCount)].filter(Boolean).join(' · ');
    const el = h('div', { class: 'upnext', role: 'dialog', 'aria-label': t('up_next') },
        h('div', { class: 'upnext-head' }, h('span', { class: 'upnext-kicker' }, t('up_next')), auto),
        h('div', { class: 'upnext-top' },
            h('div', { class: 'upnext-thumb' },
                next.thumbnailUrl ? fullImage(next.thumbnailUrl) : null,
                next.duration > 0 ? h('span', { class: 'dur' }, duration(next.duration)) : null),
            h('div', { class: 'upnext-text' },
                h('div', { class: 'upnext-title' }, next.title),
                h('div', { class: 'upnext-channel' }, byline))),
        h('div', { class: 'upnext-actions' }, play, cancelBtn));
    P.tree.skin.append(el);
    upNext = { el, next, play, fill, secs, paint, endAt: 0, timer: 0, shown: false };
    sync();
};

phone.onChange(() => upNext?.paint());

P.on('release', cancel);
P.on('video', syncSession);

export const part = {
    schedule,
    syncSession,
    cancel,
    sync,
    upcoming: () => (P.current ? upcoming() : null),
    next() {
        const next = part.upcoming();
        if (next) playNext(next);
    },
    active: () => !!upNext?.shown,
    // Back/Escape: in-place cancel (true: consumed).
    back(name) {
        if (!upNext || !upNext.shown || name !== 'back') return false;
        cancel();
        return true;
    },
};
P.upNext = part;
