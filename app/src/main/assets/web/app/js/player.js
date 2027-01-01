// Single per-visit player; screens open/dock/control. Parts: player-*.js; state: P (player-state.js).
import { enc, t, toast, $, cardThumb } from './util.js';
import { P } from './player-state.js';
// Parts attach to P on evaluation; imported here so they precede this module.
import './player-prefs.js';
import './player-progress.js';
import './player-relay.js';
import './player-segments.js';
import './player-stream.js';
import './player-menu.js';
import './player-danmaku.js';
import './player-upnext.js';
import './player-dock.js';
import './player-pip.js';
import './player-controls.js';
import './player-build.js';
// Artwork mode per session (`audioOnly`).
P.on('release', () => P.stage().classList.remove('audio-only'));

// Release: parts end own state, then element tree.
const release = () => {
    P.run('release');
    P.build.teardown();
    P.current = null;
};

export const player = {
    ...P.controls,
    get current() { return P.current; },
    isFullscreen: P.isFullscreen,
    expand: P.dock.expand,
    dock: P.dock.set,
    dismissMini: P.dock.dismiss,

    // Old stream released, thumbnail holds the stage until `open`.
    request(service, url, poster) {
        if (P.current?.url === url || P.requested?.url === url) return;
        release();
        P.requested = { service, url, poster, intent: P.relay.claim(url) };
        P.build.paintStage();
        P.upNext.syncSession();
    },
    // Request ended without a player.
    cancelRequest(url) {
        // Player under way keeps the stage.
        if (!P.requested || P.requested.url !== url || P.current) return;
        P.requested = null;
        P.build.paintStage();
        P.dock.set('off');
    },

    // /api/v1/video open; idempotent.
    async open(service, info) {
        if (P.current?.url === info.url) return;
        release();
        const intent = P.requested?.intent;
        if (P.requested?.url !== info.url) P.requested = { service, url: info.url, poster: cardThumb(info.thumbnailUrl) };
        P.build.paintStage();
        const owner = { service, url: info.url, info, chapters: info.chapters || [], segments: [], chapterTrack: false, audioOnly: false, view: Math.random().toString(36).slice(2), since: 0, auto: !!intent?.auto, startAt: intent?.sec };
        P.current = owner;
        // null if superseded
        const start = async (way) => {
            if (!P.live(owner) || !(await P.build.build(info, way, owner))) return null;
            const p = P.media();
            for (const sub of info.subtitles || []) {
                p.append(P.track('subtitles', sub.kind ? t('subtitle_' + sub.kind, { name: sub.displayName }) : sub.displayName, sub.languageTag || 'en', sub.url, sub.autoShow));
            }
            // seek-bar preview: WebVTT storyboard track
            if (info.hasPreview && !info.playback.liveRoom && !info.isLive) p.append(P.track('metadata', 'thumbnails', 'en', `/thumbnails?serviceId=${service}&id=${enc(info.url)}`, true));
            if (way.tag === 'hlsjs-video') p.source = { src: way.src, engine: { hlsJs: P.stream.HLS_SETTINGS } };
            else p.src = way.src;
            return p;
        };
        const way = await P.stream.plan(info, service);
        const p = await start(way);
        if (!p) return;
        if (way.local) {
            const media = p;
            media.addEventListener('error', async () => {
                if (!P.live(owner) || P.media() !== media) return;
                toast(t('download_not_playable'));
                const replay = await start(await P.stream.plan(info, service, false));
                if (replay) P.run('player', owner, replay);
            }, { once: true });
        }
        P.run('video', owner);
        P.run('player', owner, p);
        P.dock.set(P.dockMode === 'off' ? 'full' : P.dockMode);
    },

    close() {
        release();
        P.requested = null;
        P.build.paintStage();
        P.upNext.syncSession();
        document.body.classList.remove('remote-fs');
        P.dock.set('off');
    },

    // Artwork over video; stream continues.
    toggleAudioOnly() {
        if (!P.current) return false;
        const owner = P.current;
        owner.audioOnly = !owner.audioOnly;
        P.stage().classList.toggle('audio-only', owner.audioOnly);
        $('#audio-art-title').textContent = owner.audioOnly ? owner.info.title : '';
        return owner.audioOnly;
    },

    // Relay between phone and page.
    takeSent: P.relay.take,
    handToPhone: P.relay.give,

    setDanmaku: P.danmaku.set,
    toggleDanmaku: P.danmaku.toggle,

    get upNextActive() { return P.upNext.active(); },
    upNextBack: P.upNext.back,
    next: P.upNext.next,

    setQuality: P.stream.setQuality,
    stepChapter: P.segments.step,
    jumpChapter: P.segments.jump,
    skip: P.segments.skip,
    hasSkip: P.segments.hasSkip,
};

// Fullscreen ↔ landscape lock.
document.addEventListener('fullscreenchange', () => {
    if (!P.current || !screen.orientation) return;
    if (document.fullscreenElement) { if (screen.orientation.lock) screen.orientation.lock('landscape').catch(() => {}); }
    else if (screen.orientation.unlock) screen.orientation.unlock();
});
$('#skip-btn').addEventListener('click', () => player.skip());
