// Watch-page download button.
import { api } from './api.js';
import { menu } from './menu.js';
import { t, toast, h, icon } from './util.js';

// Download button: phone-authoritative state, polling while active.
export const downloadButton = (service, info, scope) => {
    let state = 'none';
    let timer = 0;
    scope.dispose(() => { clearInterval(timer); timer = 0; });
    const label = h('span', { class: 'lbl' }, t('download'));
    const mark = h('span', {});
    const btn = h('button', { type: 'button', class: 'btn tool wide-only compact', data: { f: '', key: 'download' } }, mark, label);
    // Narrow: menus anchor to More.
    const anchorEl = () => (btn.getClientRects().length ? btn : btn.moreAnchor || btn);
    const paint = (s) => {
        state = s.state;
        btn.classList.toggle('primary', state === 'completed');
        const map = {
            pending: ['downloading', t('downloading', { percent: s.progress || 0 })], downloading: ['downloading', t('downloading', { percent: s.progress || 0 })],
            paused: ['pause_circle', t('paused_at', { percent: s.progress || 0 })], completed: ['download_done', t('downloaded')], failed: ['error', t('retry_download')],
        };
        const [ic, text] = map[state] || ['download', t('download')];
        mark.replaceChildren(icon(ic));
        label.textContent = text;
        btn.title = text;
        btn.setAttribute('aria-label', text);
        btn.describe = () => ({ icon: ic, label: text });
        if (btn.onState) btn.onState(state);
        const active = state === 'pending' || state === 'downloading' || state === 'paused';
        btn.classList.toggle('busy', active);
        if (active && !timer && scope.live()) timer = setInterval(refresh, 2000);
        if (!active && timer) { clearInterval(timer); timer = 0; }
    };
    const call = (action, choice) => api.download(action, service, info.url, choice);
    const refresh = () => call('status').then(paint).catch(() => {});
    const run = (action, choice) => call(action, choice).then(paint).catch((e) => toast(e.message || t('download_failed')));
    // [{ height, codecs }] tallest first; empty (combined stream only) → default quality
    const qualities = info.playback?.qualities || [];
    const CODEC_LABEL = { h264: t('codec_h264'), vp9: t('codec_vp9'), av1: t('codec_av1'), hevc: 'HEVC', vp8: 'VP8' };
    const pickCodec = (height, codecs) => menu.open(
        codecs.map((codec) => ({ icon: 'download', label: CODEC_LABEL[codec] || codec.toUpperCase(), run: () => run('start', { height, codec }) })),
        { title: t('download_format', { height }), anchor: anchorEl() });
    const choose = () => menu.open([
        { icon: 'download', label: t('download_best'), run: () => run('start', { height: 0 }) },
        ...qualities.map(({ height, codecs }) => ({
            icon: 'download', label: height + 'p',
            run: () => (codecs.length > 1 ? pickCodec(height, codecs) : run('start', { height })),
        })),
        { icon: 'music_note', label: t('audio_only'), run: () => run('start', { audio: 1 }) },
    ], { title: t('download_quality'), anchor: anchorEl() });
    btn.addEventListener('click', () => {
        if (state === 'none' || state === 'failed') { if (qualities.length) choose(); else run('start'); return; }
        if (state === 'completed') { if (confirm(t('confirm_delete_download'))) run('delete'); return; }
        run('cancel');
    });
    paint({ state: 'none' });
    refresh();
    return btn;
};
