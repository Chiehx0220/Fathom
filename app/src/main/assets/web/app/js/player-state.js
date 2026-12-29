// player state `P`: shared player state and helpers.
// Module-private state excluded.
// Placeholder media while idle.
import { $, icon } from './util.js';
const IDLE = {
    paused: true, currentTime: 0, duration: 0, volume: 1, muted: false,
    play: () => Promise.resolve(), pause() {}, addEventListener() {}, removeEventListener() {},
};

let hudTimer = 0;

// Lifecycle hooks (`release`, `video`, `player`) registered by the parts.
/** @type {Record<string, Function[]>} */
const hooks = { release: [], video: [], player: [] };

/**
 * Parts, assigned by their modules at load.
 * @typedef {object} PlayerParts
 * @property {typeof import('./player-build.js').part} build
 * @property {typeof import('./player-controls.js').part} controls
 * @property {typeof import('./player-danmaku.js').part} danmaku
 * @property {typeof import('./player-dock.js').part} dock
 * @property {typeof import('./player-menu.js').part} menu
 * @property {typeof import('./player-pip.js').part} pip
 * @property {typeof import('./player-prefs.js').part} prefs
 * @property {typeof import('./player-progress.js').part} progress
 * @property {typeof import('./player-relay.js').part} relay
 * @property {typeof import('./player-segments.js').part} segments
 * @property {typeof import('./player-stream.js').part} stream
 * @property {typeof import('./player-upnext.js').part} upNext
 */
/** @typedef {{ host: any, skin: any, media: any, chapterUrl?: string }} PlayerTree */
/** @typedef {{ service: number, url: string, info: Json, chapters: any[], segments: any[], chapterTrack: boolean, audioOnly: boolean, view: string, since: number, auto: boolean, startAt?: number }} PlayerSession */

const parts = /** @type {PlayerParts} */ ({});

export const P = {
    ...parts,
    // Hook registration, in order.
    on: (/** @type {'release' | 'video' | 'player'} */ kind, /** @type {Function} */ fn) => { hooks[kind].push(fn); },
    run: (/** @type {'release' | 'video' | 'player'} */ kind, /** @type {any[]} */ ...args) => hooks[kind].forEach((fn) => fn(...args)),
    // Owner is the current session.
    live: (/** @type {any} */ owner) => P.current === owner,

    // Watch-page like/dislike handle { toggle, state } while mounted.
    /** @type {any} */
    rating: null,
    // host.store: fullscreen, renditions, tracks
    /** @type {PlayerTree | null} */
    tree: null,
    /** @type {PlayerSession | null} */
    current: null,
    // Requested video: stage thumbnail until first frame.
    /** @type {any} */
    requested: null,
    // URL of the video with its first frame on stage.
    /** @type {string | null} */
    firstFrame: null,
    // 'off' | 'full' | 'mini'; written only by P.dock.set
    dockMode: 'off',

    // Live room stream (no time slider, seeking or speed).
    isLive: () => !!P.tree?.skin.hasAttribute('data-live'),

    stage: () => $('#stage'),
    media: () => (P.tree ? P.tree.media : IDLE),

    hud(glyph, text) {
        const box = $('#hud');
        if (!box) return;
        box.replaceChildren(icon(glyph), text);
        box.hidden = false;
        clearTimeout(hudTimer);
        hudTimer = setTimeout(() => { box.hidden = true; }, 1100);
    },

    isFullscreen: () => document.body.classList.contains('remote-fs') || !!document.fullscreenElement || !!(/** @type {any} */ (document)).webkitFullscreenElement
        || !!P.tree?.host.store?.isFullscreen,

    track(kind, label, lang, src, isDefault) {
        const el = document.createElement('track');
        el.kind = kind;
        el.label = label;
        el.srclang = lang;
        el.src = src;
        el.default = !!isDefault;
        return el;
    },
};
