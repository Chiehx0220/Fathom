// Key/remote transport controls, remote state snapshot.
import { t } from './util.js';
import { P } from './player-state.js';

export const part = {
    toggle() {
        const p = P.media();
        if (!P.current) return;
        if (p.paused) p.play().catch(() => {}); else p.pause();
        P.hud(p.paused ? 'play_arrow' : 'pause', t(p.paused ? 'play' : 'pause'));
    },
    seek(delta) {
        const p = P.media();
        if (!P.current || P.isLive()) return;
        const limit = P.current.info.duration || p.duration || 0;
        p.currentTime = Math.max(0, Math.min(limit || Infinity, p.currentTime + delta));
        P.hud(delta > 0 ? 'fast_forward' : 'fast_rewind', t('hud_seconds', { value: (delta > 0 ? '+' : '') + delta }));
    },
    position: () => (P.current ? P.media().currentTime || 0 : 0),
    seekTo(sec) {
        if (P.current && isFinite(sec)) P.media().currentTime = Math.max(0, sec);
    },
    volume(delta) {
        const p = P.media();
        p.muted = false;
        p.volume = Math.max(0, Math.min(1, (p.volume || 0) + delta));
        P.hud(p.volume === 0 ? 'volume_off' : p.volume < 0.5 ? 'volume_down' : 'volume_up', Math.round(p.volume * 100) + '%');
    },
    mute() {
        const p = P.media();
        p.muted = !p.muted;
        P.hud(p.muted ? 'volume_off' : 'volume_up', p.muted ? t('muted') : Math.round(p.volume * 100) + '%');
    },
    setCaptions(on) {
        P.tree?.host.store?.toggleSubtitles?.(on);
        P.hud('subtitles', t(on ? 'set_on' : 'set_off', { name: t('shortcut_captions') }));
    },
    setRate(rate) {
        const value = parseFloat(rate);
        if (!(value >= 0.25 && value <= 4)) return;
        P.media().playbackRate = value;
        P.hud('speed', value + 'x');
    },
    async fullscreen(want) {
        if (!P.current) return;
        const enter = want === undefined ? !P.isFullscreen() : want;
        const store = P.tree?.host.store;
        if (!enter) {
            document.body.classList.remove('remote-fs');
            if (document.fullscreenElement && document.exitFullscreen) document.exitFullscreen().catch(() => {});
            try { const left = store?.isFullscreen && store.exitFullscreen(); left?.catch?.(() => {}); } catch {}
            return;
        }
        // Fullscreen gesture requirement (remote): window fill fallback.
        try { const asked = store?.requestFullscreen(); asked?.catch?.(() => {}); } catch {}
        setTimeout(() => { if (!P.isFullscreen()) document.body.classList.add('remote-fs'); }, 300);
    },
    snapshot() {
        const p = P.media();
        const current = P.current;
        const danmaku = P.danmaku.current();
        const next = P.upNext.upcoming();
        return {
            open: !!current, title: current ? current.info.title : '', t: p.currentTime || 0, d: p.duration || 0, paused: !!p.paused,
            vol: p.volume == null ? 1 : p.volume, muted: !!p.muted, fs: P.isFullscreen(),
            chapters: current ? current.chapters.map((c) => c.t) : [], chapi: P.segments.index(),
            skip: P.segments.skipLabel(),
            rate: p.playbackRate || 1,
            danmaku: danmaku ? danmaku.on : null,
            captions: current?.info.subtitles?.length ? !!P.tree?.host.store?.subtitlesShowing : null,
            thumb: current?.info.thumbnailUrl || '',
            next: next ? { title: next.title, thumb: next.thumbnailUrl || '' } : null,
            ...P.stream.snapshot(),
        };
    },
};
P.controls = part;
