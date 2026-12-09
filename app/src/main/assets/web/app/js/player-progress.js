// Progress reporting, resume position.
(() => {
const P = FT.playerCore;
let lastReported = -1;

// History notify: pause, close, switch.
const report = (quiet) => {
    const p = P.media();
    if (!P.current || !p.duration || !isFinite(p.duration)) return;
    const position = Math.round(p.currentTime);
    if (position === lastReported) return;
    lastReported = position;
    FT.api.progress(P.current.url, P.current.service, position, Math.round(p.duration), { notify: quiet !== true });
};
setInterval(() => report(true), 15000);
addEventListener('pagehide', report);

const sameVideo = (a, b) => a === b || (new URL(a, location.href).searchParams.get('v') || a) === (new URL(b, location.href).searchParams.get('v') || b);

// play_video_at start (overrides history).
const startFromPhone = (owner, media, info) => {
    const at = FT.startAt;
    FT.startAt = null;
    if (!at || !sameVideo(at.url, info.url)) return false;
    const seek = () => { if (P.current === owner) media.currentTime = at.sec; };
    if (media.readyState >= 1) seek(); else media.addEventListener('loadedmetadata', seek, { once: true });
    return true;
};

// History resume; no pre-playback report (0% overwrite).
const resume = (owner, media, info) => {
    if (info.isLive || info.playback.liveRoom) return;
    if (startFromPhone(owner, media, info)) return;
    FT.api.resume(info.url).then(({ positionMs }) => {
        if (!positionMs) return;
        // Non-zero timeline start: relative 'unplayed'.
        const seek = (fresh) => {
            if (P.current !== owner || !isFinite(media.duration)) return;
            const start = media.buffered.length ? media.buffered.start(0) : 0;
            if (!fresh && media.currentTime - start > 5) return;
            media.currentTime = positionMs / 1000;
        };
        if (media.readyState >= 1) seek(false);
        else media.addEventListener('loadedmetadata', () => seek(true), { once: true });
    }).catch(() => {});
};

FT.playerCore.progress = { report, resume, reset: () => { lastReported = -1; } };
})();
