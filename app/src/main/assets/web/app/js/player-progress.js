// Progress reporting, resume position.
import { api } from './api.js';
import { P } from './player-state.js';
let lastReported = -1;
// Server view session: start → progress → end.
let viewing = false;

const send = (event, notify) => {
    const p = P.media();
    // Live: duration 0.
    const live = P.isLive();
    if (!P.current || (!live && (!p.duration || !isFinite(p.duration)))) return false;
    lastReported = Math.round(p.currentTime);
    api.progress(P.current.url, P.current.service, lastReported, live ? 0 : Math.round(p.duration), { notify, event });
    return true;
};
const moved = () => Math.round(P.media().currentTime) !== lastReported;

// History notify: pause, close, switch.
const report = (quiet) => {
    // Ended: `pause` precedes `ended`; [finish] reports.
    if (!P.media().ended && moved() && send(undefined, quiet !== true)) viewing = true;
};
// Playback heartbeat; self-stopping on pause.
let timer = 0;
const tick = () => {
    if (P.media().paused) { clearInterval(timer); timer = 0; return; }
    report(true);
};
const start = () => {
    if (!viewing) viewing = send('start', false);
    if (!timer) timer = setInterval(tick, 15000);
};
// Close, switch, ended: `end`; page teardown: `left`.
const finish = (event = 'end') => {
    if (!viewing && (!moved() || (lastReported < 0 && !P.media().currentTime))) return;
    if (send(event, true)) viewing = false;
};
addEventListener('pagehide', () => finish('left'));

const sameVideo = (a, b) => a === b || (new URL(a, location.href).searchParams.get('v') || a) === (new URL(b, location.href).searchParams.get('v') || b);

// play_video_at start (overrides history).
const startFromPhone = (owner, media, info) => {
    const at = P.startAt;
    P.startAt = null;
    if (!at || !sameVideo(at.url, info.url)) return false;
    const seek = () => { if (P.live(owner)) media.currentTime = at.sec; };
    if (media.readyState >= 1) seek(); else media.addEventListener('loadedmetadata', seek, { once: true });
    return true;
};

// History resume; no pre-playback report (0% overwrite).
const resume = (owner, media, info) => {
    if (info.isLive || info.playback.liveRoom) return;
    if (startFromPhone(owner, media, info)) return;
    api.resume(info.url).then(({ positionMs }) => {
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

export const part = { report, start, finish, resume };
P.progress = part;
P.on('release', () => { finish(); lastReported = -1; viewing = false; });
P.on('player', (owner, media) => resume(owner, media, owner.info));
