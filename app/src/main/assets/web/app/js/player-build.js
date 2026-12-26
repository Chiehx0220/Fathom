// Per-video player build: modules, skin, media, bindings.
import { cast } from './cast.js';
import { $ } from './util.js';
import { loader } from './loader.js';
import { P } from './player-state.js';

// Lazy player modules (1.8 MB), versioned by FATHOM_CONFIG.version.
const APP_VERSION = window.FATHOM_CONFIG.version || '';
const vendor = (path) => `/vendor/videojs/${path}?v=${APP_VERSION}`;
const SKIN_TAG = 'video-skin';
const LIVE_BUTTON = 'media-live-button';

// Element set and module list per stream. Live edge state: live player feature set only.
const partsOf = (way, live) => {
    const adapter = way.tag === 'video' ? null : way.tag;
    const playerTag = live ? 'live-video-player' : 'video-player';
    return {
        playerTag,
        modules: ['video.js', live && 'live-video.js', adapter && `media/${adapter}.js`].filter(Boolean),
        tags: [playerTag, SKIN_TAG, live && LIVE_BUTTON, adapter].filter(Boolean),
    };
};

const loadPlayer = async ({ modules, tags }) => {
    await Promise.all(modules.map((path) => import(vendor(path))));
    await Promise.all(tags.map((tag) => customElements.whenDefined(tag)));
};

// Skin shadow-root CSS: backdrop, mini mode, cast button, live button, SponsorBlock marks.
const SKIN_STYLE = `
.media-skin .media-container, .media-skin.media-container { background-color: transparent; }
:host([data-mini]) media-controls, :host([data-mini]) media-title { display: none !important; }
media-cast-button[hidden] { display: inline-flex !important; }
:host([data-live]) .video-time-slider-group media-time-slider, :host([data-live]) .video-time-slider-group media-time, :host([data-live]) media-seek-button { display: none !important; }
:host([data-live]) .video-time-slider-group { display: flex; align-items: center; justify-content: flex-start; }
.media-button.media-live-button { display: inline-flex; align-items: center; gap: 6px; width: auto; padding-inline: 10px; font-size: 12px; font-weight: 600; letter-spacing: 0.05em; line-height: 1; text-transform: uppercase; opacity: 1; }
.media-live-button::before { content: ''; width: 8px; height: 8px; flex-shrink: 0; border-radius: 50%; background: currentColor; opacity: 0.45; }
.media-live-button[data-live-edge]::before { background: #ff3b30; opacity: 1; }
.media-live-button[data-live-edge] { cursor: default; }
media-cast-button, media-cast-button[data-disabled], media-cast-button[aria-disabled] { opacity: 1 !important; pointer-events: auto !important; cursor: pointer; }
.sb-mark { position: absolute; top: 50%; height: 4px; transform: translateY(-50%); min-width: 3px; border-radius: 2px; pointer-events: none; background: #00D400; opacity: 0.9; }
.sb-mark.intro, .sb-mark.outro { background: #00FFFF; }
.sb-mark.interaction { background: #CC00FF; }
.sb-mark.selfpromo { background: #FFFF00; }
.sb-mark.music_offtopic { background: #FF9900; }`;

// Media Session (absent in Video.js).
const publishMediaSession = (info) => {
    if (!('mediaSession' in navigator) || typeof MediaMetadata === 'undefined') return;
    try {
        navigator.mediaSession.metadata = new MediaMetadata({
            title: info.title || '', artist: info.channelName || '', artwork: info.thumbnailUrl ? [{ src: info.thumbnailUrl }] : [],
        });
    } catch {}
};

// 16:9 frame within bleed tolerance: no letterbox.
const fillsCard = (media) => media.readyState >= 2 && Math.abs((media.videoWidth / media.videoHeight) * (9 / 16) - 1) < 0.004;

const bindMedia = (media, info) => {
    const { url } = info;
    let restored = false;
    // First frame or failure: thumbnail dissolve.
    const settle = () => {
        if (P.tree?.media !== media) return;
        P.firstFrame = url;
        paintStage();
    };
    ['loadeddata', 'error'].forEach((type) => media.addEventListener(type, settle, { once: true }));
    const paintBackdrop = () => P.stage().classList.toggle('fills', fillsCard(media));
    ['loadeddata', 'resize', 'emptied'].forEach((type) => media.addEventListener(type, paintBackdrop));
    media.addEventListener('loadedmetadata', () => { P.segments.addTrack(); P.segments.placeMarks(); });
    media.addEventListener('loadedmetadata', () => { P.prefs.restore(media, info); restored = true; }, { once: true });
    media.addEventListener('durationchange', P.segments.addTrack);
    media.addEventListener('timeupdate', P.segments.watch);
    media.addEventListener('playing', P.progress.start);
    media.addEventListener('pause', P.progress.report);
    media.addEventListener('ended', () => P.progress.finish());
    media.addEventListener('ended', P.upNext.schedule);
    // Replay: card obsolete.
    media.addEventListener('play', P.upNext.cancel);
    media.addEventListener('play', P.dock.paintPlay);
    media.addEventListener('pause', P.dock.paintPlay);
    media.addEventListener('volumechange', () => { if (restored) P.prefs.save(media); });
    media.addEventListener('ratechange', () => { if (restored) P.prefs.save(media); });
    media.addEventListener('canplay', () => { media.play().catch(() => {}); }, { once: true });
};

const teardown = () => {
    const holder = $('#overlay-holder');
    if (holder) holder.append($('#skip-btn'), $('#hud'));
    P.menu.stop();
    if (P.tree) {
        // Stop before removal (audio leak).
        try { P.tree.media.pause(); P.tree.media.removeAttribute('src'); } catch {}
        if (P.tree.chapterUrl) URL.revokeObjectURL(P.tree.chapterUrl);
        P.tree.host.remove();
        P.tree = null;
    }
    $('#player').replaceChildren();
    P.stage().classList.remove('fills');
    P.firstFrame = null;
};

// Official live button, time-slider slot of the on-demand skin.
const addLiveButton = (root) => {
    const group = root.querySelector('.video-time-slider-group');
    if (group) group.append(Object.assign(document.createElement(LIVE_BUTTON), { className: 'media-button media-live-button' }));
};

// Post-connect shadow-root injection.
const skinReady = (skin) => new Promise((/** @type {(value?: any) => void} */ resolve) => {
    const started = performance.now();
    const check = () => (skin.shadowRoot?.firstElementChild || performance.now() - started > 3000 ? resolve() : requestAnimationFrame(check));
    check();
});

// Control-bar visibility → skin host attribute (light-DOM overlay offset).
const followControls = (skin) => {
    const controls = skin.shadowRoot.querySelector('media-controls');
    if (!controls) return;
    const paint = () => skin.toggleAttribute('data-controls', controls.hasAttribute('data-visible'));
    new MutationObserver(paint).observe(controls, { attributes: true, attributeFilter: ['data-visible'] });
    paint();
};

// Player replacement; null if superseded.
const build = async (info, way, owner) => {
    teardown();
    const live = !!(info.isLive || way.liveRoom);
    const parts = partsOf(way, live);
    await loadPlayer(parts);
    if (!P.live(owner)) return null;
    const host = document.createElement(parts.playerTag);
    host.setAttribute('content-title', info.title || '');
    const skin = document.createElement(SKIN_TAG);
    skin.toggleAttribute('data-mini', P.dockMode === 'mini');
    skin.toggleAttribute('data-live', live);
    const media = document.createElement(way.tag);
    media.setAttribute('playsinline', '');
    media.setAttribute('crossorigin', '');
    skin.append(media, $('#skip-btn'), $('#hud'));
    host.append(skin);
    P.tree = { host, skin, media, chapterUrl: '' };
    $('#player').replaceChildren(host);
    await skinReady(skin);
    if (skin.shadowRoot) {
        const style = document.createElement('style');
        style.textContent = SKIN_STYLE;
        skin.shadowRoot.append(style);
        followControls(skin);
        if (live) addLiveButton(skin.shadowRoot);
        const castButton = skin.shadowRoot.querySelector('media-cast-button');
        if (castButton) {
            const open = (e) => { e.preventDefault(); e.stopImmediatePropagation(); cast.open(info); };
            castButton.addEventListener('click', open, true);
            castButton.addEventListener('keydown', (e) => { if (/** @type {KeyboardEvent} */ (e).key === 'Enter' || /** @type {KeyboardEvent} */ (e).key === ' ') open(e); }, true);
        }
    }
    P.menu.watch();
    bindMedia(media, info);
    return P.tree;
};

// Stage thumbnail: until first frame of the requested video.
const paintStage = () => {
    const want = P.requested && P.requested.url !== P.firstFrame ? P.requested : null;
    const stage = P.stage();
    const veils = [...stage.querySelectorAll('.stage-wait')];
    const keep = want ? veils.find((veil) => veil.dataset.url === want.url && !veil.classList.contains('gone')) : null;
    veils.forEach((veil) => {
        if (veil === keep) return;
        if (want) { veil.remove(); return; }
        veil.classList.add('gone');
        veil.addEventListener('transitionend', () => veil.remove(), { once: true });
    });
    if (!want || keep) return;
    const veil = document.createElement('div');
    veil.className = 'stage-wait';
    veil.dataset.url = want.url;
    if (want.poster) {
        const img = document.createElement('img');
        img.alt = '';
        img.src = want.poster;
        veil.append(img);
    }
    veil.append(loader({ contained: true }));
    stage.append(veil);
};

// Skinless media element (Shorts).
const media = async (way) => {
    await loadPlayer(partsOf(way, false));
    const el = document.createElement(way.tag);
    el.setAttribute('playsinline', '');
    el.setAttribute('crossorigin', '');
    if (way.tag === 'hlsjs-video') el.source = { src: way.src, engine: { hlsJs: P.stream.HLS_SETTINGS } };
    else el.src = way.src;
    return el;
};

P.on('video', ({ info }) => publishMediaSession(info));

export const part = { build, teardown, publishMediaSession, media, paintStage };
P.build = part;
