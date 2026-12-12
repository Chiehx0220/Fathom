// Shorts: per-reel reporting, phone pager rules.
// @mirrors ShortsReelEffects, ShortsPagerEffects: shown, progress, watched, dwell, abandon, timed advance
// Drift guard: ShortsMirrorTest.
// Timings (ms).
import { FT } from './ft.js';
const SHOWN_AFTER = 1000;
const HISTORY_FIRST = 1500;
const HISTORY_EVERY = 5000;
const DWELL_AFTER = 8000;
const COMPLETE = 0.9;
const ABANDON_FROM = 1000;

FT.shorts = {};

// current(): reel still on screen.
FT.shorts.signals = (id, current) => {
    const report = (event, position, duration) => { FT.api.shortsEvent(id, event, position, duration).catch(() => {}); };
    let started = false;
    let done = false;
    let dwelt = false;
    let advanced = false;
    let saved = null;
    let last = 0;
    const watched = (position, duration) => {
        if (done) return;
        done = true;
        report('watched', position, duration);
    };
    return {
        shown() { setTimeout(() => { if (current()) report('shown'); }, SHOWN_AFTER); },
        playing() { started = true; },
        // Viewer seek: not a loop wrap.
        seeked() { last = 0; },
        // Queue drop: no further grading.
        dropped() { done = true; },
        ended(duration) { watched(duration, duration); },
        // true: timed advance due.
        progress(position, duration, interval, held) {
            // Loop wrap = completion.
            if (duration && last > duration * 0.5 && position < last - duration * 0.5) watched(duration, duration);
            last = position;
            if (!done && (saved === null ? position >= HISTORY_FIRST : position - saved >= HISTORY_EVERY)) {
                saved = position;
                report('progress', position, duration);
            }
            if (duration && position >= duration * COMPLETE) watched(position, duration);
            if (!dwelt && position >= DWELL_AFTER) { dwelt = true; report('dwell'); }
            // Shorter reels play out.
            if (!interval || held || advanced || position < interval || (duration && duration <= interval)) return false;
            advanced = true;
            watched(position, duration || interval);
            return true;
        },
        // Early swipe: abandon signal.
        left(position, duration) {
            if (done || (!started && position < ABANDON_FROM)) return;
            report('progress', position, duration);
            report('abandoned', position, duration);
        },
    };
};
