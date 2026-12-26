// Playback relay: where a view picks up (history, phone command, catch-up) and the hand to the phone.
import { api } from './api.js';
import { events } from './events.js';
import { P } from './player-state.js';
import { t, toast } from './util.js';

// Closer than this: same place.
const SAME_PLACE_S = 5;
// Phone command wait for its view.
const SENT_TTL_MS = 15_000;
/** @type {{ url: string, sec: number, until: number } | null} */
let sent = null;

const sameVideo = (a, b) => a === b || (new URL(a, location.href).searchParams.get('v') || a) === (new URL(b, location.href).searchParams.get('v') || b);

// play_video_at position of this video (overrides history).
const takeSent = (owner, media, url) => {
    const at = sent;
    sent = null;
    if (!at || Date.now() > at.until || !sameVideo(at.url, url)) return false;
    const seek = () => { if (P.live(owner)) media.currentTime = at.sec; };
    if (media.readyState >= 1) seek(); else media.addEventListener('loadedmetadata', seek, { once: true });
    return true;
};

// The page's one report: what plays here, plus whatever `extras` adds (remote pairing).
export const pageState = {
    /** @type {() => Record<string, unknown>} */
    extras: () => ({}),
    /** @param {boolean} [stopped] the video is going away */
    send(stopped) {
        const owner = P.current;
        const media = owner ? P.media() : null;
        const own = owner && media ? { view: owner.view, url: owner.url, t: media.currentTime || 0, d: isFinite(media.duration) ? media.duration : 0 } : {};
        const state = { ...own, ...pageState.extras(), ...(media ? { paused: stopped || media.paused ? '1' : '0' } : {}) };
        if (Object.keys(state).length) events.send('state ' + JSON.stringify(state));
    },
};
P.on('release', () => pageState.send(true));

// History resume; no pre-playback report (0% overwrite).
const open = (owner, media, info) => {
    media.addEventListener('play', () => { pageState.send(); catchUp(true); });
    media.addEventListener('pause', () => { if (P.media() === media) pageState.send(); });
    if (info.isLive || info.playback.liveRoom) return;
    if (takeSent(owner, media, info.url)) return;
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

// Open view starting (`take`: the phone yields) or refocused: follow whoever moved on.
const catchUp = (take) => {
    const owner = P.current;
    if (!owner || P.isLive()) return;
    api.resume(owner.url, owner.view, owner.since, take).then(({ positionMs, elsewhere, at }) => {
        owner.since = at || owner.since;
        const media = P.media();
        if (!P.live(owner) || !elsewhere || !positionMs || Math.abs(media.currentTime - positionMs / 1000) < SAME_PLACE_S) return;
        media.currentTime = positionMs / 1000;
        toast(t('relay_caught_up'));
    }).catch(() => {});
};
document.addEventListener('visibilitychange', () => { if (!document.hidden && P.media().paused) catchUp(false); });

// The phone started this video: one side plays.
// No payload: reconnected, presence anew.
events.on('taken', (taken) => {
    if (!taken && !P.media().paused) pageState.send();
    if (!taken || !P.current || P.media().paused || !sameVideo(P.current.url, taken.url)) return;
    P.controls.toggle();
    toast(t('relay_phone_took'));
});

// Phone-sent video: seek here when already open (true), else held for its view.
const take = (url, sec) => {
    if (P.current?.url === url) {
        P.controls.seekTo(sec);
        if (P.media().paused) P.controls.toggle();
        return true;
    }
    sent = { url, sec, until: Date.now() + SENT_TTL_MS };
    return false;
};

// Continue on phone: pause here, resume here unless the phone opened it.
const give = async (info) => {
    const wasPlaying = !P.media().paused;
    if (wasPlaying) P.controls.toggle();
    const now = P.controls.snapshot();
    let outcome;
    try { outcome = await api.handoff(info.url, now.t, now.d, info.title, P.current?.view); } catch (e) { toast(t('action_failed')); }
    if (outcome === 'opened') { toast(t('handoff_sent')); return; }
    if (wasPlaying) P.controls.toggle();
    if (outcome) toast(t(outcome === 'notified' ? 'handoff_notified' : 'handoff_unreachable'));
};

export const part = { open, take, give };
P.relay = part;
P.on('player', (owner, media) => open(owner, media, owner.info));
