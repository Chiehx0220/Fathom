// Playback relay: view pickup (history, phone command, catch-up), hand to phone.
import { api } from './api.js';
import { events } from './events.js';
import { P } from './player-state.js';
import { t, toast } from './util.js';

// Closer than this: same place.
const SAME_PLACE_S = 5;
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

const sameVideo = (a, b) => a === b || (new URL(a, location.href).searchParams.get('v') || a) === (new URL(b, location.href).searchParams.get('v') || b);

// Live: yield only, no shared position.
const isLive = (info) => !!(info.isLive || info.playback?.liveRoom);

// Intent position (overrides history).
const seekTo = (owner, media, sec) => {
    const seek = () => { if (P.live(owner)) media.currentTime = sec; };
    if (media.readyState >= 1) seek(); else media.addEventListener('loadedmetadata', seek, { once: true });
};

// Single page report: playback plus `extras` (remote pairing).
export const pageState = {
    /** @type {() => Record<string, unknown>} */
    extras: () => ({}),
    /** @param {boolean} [stopped] the video is going away */
    send(stopped) {
        const owner = P.current;
        const media = owner ? P.media() : null;
        const own = owner && media ? { view: owner.view, url: owner.url, t: media.currentTime || 0, d: !isLive(owner.info) && isFinite(media.duration) ? media.duration : 0 } : {};
        const state = { ...own, ...pageState.extras(), ...(media ? { paused: stopped || media.paused ? '1' : '0' } : {}) };
        if (Object.keys(state).length) events.send('state ' + JSON.stringify(state));
    },
};
P.on('release', () => pageState.send(true));

// History resume; no pre-playback report (0% overwrite).
const open = (owner, media, info) => {
    media.addEventListener('play', () => { pageState.send(); catchUp(true); });
    media.addEventListener('pause', () => { if (P.media() === media) pageState.send(); });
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

// View start (`take`: phone yields) or refocus: follow the latest mover.
const catchUp = (take) => {
    const owner = P.current;
    if (!owner) return;
    api.resume(owner.url, owner.view, owner.since, take).then(({ positionMs, elsewhere, at }) => {
        owner.since = at || owner.since;
        const media = P.media();
        if (!P.live(owner) || isLive(owner.info) || !elsewhere || !positionMs || Math.abs(media.currentTime - positionMs / 1000) < SAME_PLACE_S) return;
        media.currentTime = positionMs / 1000;
        toast(t('relay_caught_up'));
    }).catch(() => {});
};
document.addEventListener('visibilitychange', () => { if (!document.hidden && P.media().paused) catchUp(false); });

// Phone takeover: one side plays.
events.on('taken', (taken) => {
    if (!taken && !P.media().paused) pageState.send();
    if (!taken || !P.current || P.media().paused || !sameVideo(P.current.url, taken.url)) return;
    P.controls.toggle();
    toast(t('relay_phone_took'));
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
