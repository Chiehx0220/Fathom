// Playback relay: last mover holds the place; one side plays, paused copies follow.
import { api } from './api.js';
import { events } from './events.js';
import { P } from './player-state.js';
import { t, toast } from './util.js';

// Closer than this: same place.
const SAME_PLACE_S = 2;
// Next-open intent (autoplay, position): claimed once by its request.
/** @typedef {{ url: string, auto?: boolean, sec?: number }} OpenIntent */
/** @type {OpenIntent | null} */
let intent = null;
/** @param {string} url @param {{ auto?: boolean, sec?: number }} how */
const expect = (url, how) => { intent = { ...how, url }; };
/** @param {string} url */
const claim = (url) => {
    const found = intent;
    intent = null;
    return found && sameVideo(found.url, url) ? found : null;
};

// YouTube `v`, Bilibili id and part; other: whole url.
const videoKey = (url) => {
    const { pathname, searchParams } = new URL(url, location.href);
    const bvid = /\/video\/(BV\w+)/.exec(pathname)?.[1];
    return searchParams.get('v') || (bvid ? `${bvid}?p=${searchParams.get('p') || 1}` : url);
};
const sameVideo = (a, b) => a === b || videoKey(a) === videoKey(b);

// Live: yield only, no shared position.
const isLive = (info) => !!(info.isLive || info.playback?.liveRoom);

// Intent position (overrides history).
const seekTo = (owner, media, sec) => {
    const seek = () => { if (P.live(owner)) media.currentTime = sec; };
    if (media.readyState >= 1) seek(); else media.addEventListener('loadedmetadata', seek, { once: true });
};

// History resume; no pre-playback report (0% overwrite).
const open = (owner, media, info) => {
    media.addEventListener('play', () => catchUp({ take: true }));
    if (isLive(info)) return;
    if (Number.isFinite(owner.startAt)) { seekTo(owner, media, owner.startAt); return; }
    api.resume(info.url, owner.view).then(({ positionMs, at }) => {
        owner.since = at || 0;
        if (!positionMs) return;
        // Non-zero timeline start: relative 'unplayed'.
        const seek = (fresh) => {
            if (!P.live(owner) || !isFinite(media.duration)) return;
            const start = media.buffered.length ? media.buffered.start(0) : 0;
            if (!fresh && media.currentTime - start > 5) return;
            media.currentTime = positionMs / 1000;
        };
        if (media.readyState >= 1) seek(false);
        else media.addEventListener('loadedmetadata', () => seek(true), { once: true });
    }).catch(() => {});
};

// Follow the latest mover; `take`: starting, phone yields; `quiet`: no toast.
const catchUp = ({ take = false, quiet = false } = {}) => {
    const owner = P.current;
    if (!owner) return;
    api.resume(owner.url, owner.view, owner.since, take).then(({ positionMs, elsewhere, at }) => {
        owner.since = at || owner.since;
        const media = P.media();
        if (!P.live(owner) || isLive(owner.info) || !elsewhere || !positionMs || Math.abs(media.currentTime - positionMs / 1000) < SAME_PLACE_S) return;
        media.currentTime = positionMs / 1000;
        if (!quiet) toast(t('relay_caught_up'));
    }).catch(() => {});
};
document.addEventListener('visibilitychange', () => { if (!document.hidden && P.media().paused) catchUp(); });

// Phone takeover: one side plays.
events.on('taken', (taken) => {
    if (!taken || !P.current || P.media().paused || !sameVideo(P.current.url, taken.url)) return;
    P.controls.toggle();
    toast(t('relay_phone_took'));
});

// Stopped elsewhere: paused copy moves along. No payload (reconnect): moves missed.
events.on('moved', (moved) => {
    const owner = P.current;
    if (!owner || document.hidden || !P.media().paused) return;
    if (!moved || (moved.view !== owner.view && sameVideo(owner.url, moved.url))) catchUp({ quiet: true });
});

// Phone-sent video: open view seeks (true), else held.
const take = (url, sec) => {
    if (P.current?.url === url) {
        P.controls.seekTo(sec);
        if (P.media().paused) P.controls.toggle();
        return true;
    }
    expect(url, { sec });
    return false;
};

// Continue on phone: pause; resume unless opened there.
const give = async (info) => {
    const wasPlaying = !P.media().paused;
    if (wasPlaying) P.controls.toggle();
    const now = P.controls.snapshot();
    let outcome;
    try { outcome = await api.handoff(info.url, now.t, isLive(info) ? 0 : now.d, info.title, P.current?.view); } catch (e) { toast(t('action_failed')); }
    if (outcome === 'opened') { toast(t('handoff_sent')); return; }
    if (wasPlaying) P.controls.toggle();
    if (outcome) toast(t(outcome === 'notified' ? 'handoff_notified' : 'handoff_unreachable'));
};

export const part = { open, take, give, expect, claim };
P.relay = part;
P.on('player', (owner, media) => open(owner, media, owner.info));
