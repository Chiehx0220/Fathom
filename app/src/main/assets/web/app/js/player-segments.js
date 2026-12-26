// Chapters, SponsorBlock segments, skip button.
import { api } from './api.js';
import { icon, duration, toast, h, t, $ } from './util.js';
import { P } from './player-state.js';
/** @type {any} */
let skipTarget = null;

const vttTime = (sec) => {
    const ms = Math.round(sec * 1000);
    const pad = (n, len) => String(n).padStart(len, '0');
    return `${pad(Math.floor(ms / 3600000), 2)}:${pad(Math.floor(ms / 60000) % 60, 2)}:${pad(Math.floor(ms / 1000) % 60, 2)}.${pad(ms % 1000, 3)}`;
};

// Chapter VTT track: gaps and names.
const addTrack = () => {
    const p = P.media();
    const current = P.current;
    if (!current || !current.chapters.length || current.chapterTrack || !p.duration || !isFinite(p.duration)) return;
    current.chapterTrack = true;
    const list = current.chapters;
    let vtt = 'WEBVTT\n\n';
    list.forEach((ch, i) => {
        const end = i + 1 < list.length ? list[i + 1].s : p.duration;
        if (end > ch.s) vtt += `${vttTime(ch.s)} --> ${vttTime(end)}\n${ch.t.replace(/[\r\n]+/g, ' ')}\n\n`;
    });
    if (!P.tree) return;
    P.tree.chapterUrl = URL.createObjectURL(new Blob([vtt], { type: 'text/vtt' }));
    p.append(P.track('chapters', t('chapters'), 'en', P.tree.chapterUrl, true));
};

// Marks in skin <media-time-slider> shadow root (SKIN_STYLE). Skin internals: re-check on Video.js upgrade.
const placeMarks = () => {
    const p = P.media();
    if (!P.tree || !P.current || !P.current.segments.length || !p.duration) return;
    const slider = P.tree.skin.shadowRoot?.querySelector('media-time-slider');
    if (!slider) return;
    slider.querySelectorAll('.sb-mark').forEach((m) => m.remove());
    for (const seg of P.current.segments) {
        slider.append(h('div', { class: 'sb-mark ' + seg.c, style: `left:${(seg.s / p.duration) * 100}%;width:${(Math.max(seg.e - seg.s, 0) / p.duration) * 100}%` }));
    }
};

// segment_* i18n keys; fallback server label.
const segmentName = (label) => t('segment_' + String(label).replace(/[ -]/g, '_'), null, label);

const skippedOnce = new WeakSet();

const skipPast = (seg) => {
    const media = P.media();
    api.sponsorSkipped(seg.c, Math.max(0, Math.round((seg.e - media.currentTime) * 1000)));
    media.currentTime = seg.e;
};

// Skip button: content per segment, progress per tick.
const buildSkip = (btn, seg) => btn.replaceChildren(h('span', { class: 'skip-fill' }),
    h('span', {}, t('skip', { label: segmentName(seg.l) })), h('small', {}), icon('skip_next'));
const paintSkip = (btn, seg, t) => {
    btn.querySelector('.skip-fill').style.width = `${(((t - seg.s) / (seg.e - seg.s)) * 100).toFixed(1)}%`;
    btn.querySelector('small').textContent = duration(Math.ceil(seg.e - t));
};

// Segment action `a`: skip | once | button | show.
const watch = () => {
    const btn = $('#skip-btn');
    if (!P.current || !btn) return;
    const now = P.media().currentTime;
    const found = P.current.segments.find((s) => now >= s.s && now < s.e) || null;
    if (found && (found.a === 'skip' || (found.a === 'once' && !skippedOnce.has(found)))) {
        skippedOnce.add(found);
        skipPast(found);
        toast(t('skipped', { label: segmentName(found.l) }));
        return;
    }
    const seg = found && (!found.a || found.a === 'button') ? found : null;
    if (seg !== skipTarget) {
        skipTarget = seg;
        btn.hidden = !seg;
        if (seg) buildSkip(btn, seg);
    }
    if (seg) paintSkip(btn, seg, now);
};

const index = () => {
    const p = P.media();
    if (!P.current || !P.current.chapters.length) return -1;
    let found = 0;
    P.current.chapters.forEach((ch, i) => { if (p.currentTime >= ch.s) found = i; });
    return found;
};

export const part = {
    addTrack,
    placeMarks,
    watch,
    index,
    skip() {
        if (!skipTarget) return false;
        skipPast(skipTarget);
        $('#skip-btn').hidden = true;
        skipTarget = null;
        return true;
    },
    hasSkip: () => !!skipTarget,
    skipLabel: () => (skipTarget ? segmentName(skipTarget.l) : ''),
    step(direction) {
        const p = P.media();
        const list = P.current ? P.current.chapters : [];
        if (!list.length) return;
        const i = Math.max(0, index());
        if (direction > 0) { if (i + 1 < list.length) p.currentTime = list[i + 1].s; }
        else if (i > 0 && p.currentTime - list[i].s <= 3) p.currentTime = list[i - 1].s;
        else p.currentTime = list[i].s;
    },
    // Index step ±1 (remote picker).
    jump(i) {
        const target = P.current ? P.current.chapters[i] : null;
        if (target) P.media().currentTime = target.s;
    },
};
P.segments = part;

P.on('release', () => {
    skipTarget = null;
    $('#skip-btn').hidden = true;
});
// SponsorBlock segments of the opened video.
P.on('video', (owner) => {
    api.sponsor(owner.service, owner.url).then((body) => {
        if (!P.live(owner)) return;
        owner.segments = body.segments || [];
        placeMarks();
    }).catch(() => {});
});
