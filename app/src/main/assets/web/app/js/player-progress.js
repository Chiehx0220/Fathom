// Progress reporting.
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
    api.progress(P.current.url, P.current.service, lastReported, live ? 0 : Math.round(p.duration), { notify, event, view: P.current.view, auto: P.current.auto });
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

export const part = { report, start, finish };
P.progress = part;
P.on('release', () => { finish(); lastReported = -1; viewing = false; });
