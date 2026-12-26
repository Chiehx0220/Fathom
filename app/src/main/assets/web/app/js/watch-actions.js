// Watch-page action row: rating, save, share, overflow.
import { P } from './player-state.js';
import { api } from './api.js';
import { player } from './player.js';
import { subscribeButton, channelMenu } from './subscribe.js';
import { playlistPicker } from './playlists.js';
import { dislikeCounts } from './rating.js';
import { cast } from './cast.js';
import { menu } from './menu.js';
import { button } from './ui.js';
import { t, count, toast, shareLink, followState, editGuard, h, icon } from './util.js';
import { downloadButton } from './watch-download.js';

export const actionRow = (service, info, scope) => {
    const video = { url: info.url, title: info.title, channelName: info.channelName, thumbnailUrl: info.thumbnailUrl, channelId: info.channelId, serviceId: service };
    const channel = { id: info.channelId, name: info.channelName, thumbnailUrl: info.channelThumbnailUrl };
    const st = { later: false, like: null };
    const liked = () => st.like === 'LIKED' || st.like === 'like';
    const disliked = () => st.like === 'DISLIKED' || st.like === 'dislike';

    // Icon button; label on wide (watch.css).
    const tool = (label, glyph, onclick, key, extra = '') => h('button', { type: 'button', class: ('btn tool ' + extra).trim(), data: { f: '', key }, onclick, 'aria-label': label, title: label },
        icon(glyph), h('span', { class: 'lbl' }, label));
    const subscribe = subscribeButton(channel);
    const block = channelMenu(channel);
    const like = button(info.likeCount > 0 ? count(info.likeCount) : t('like'), 'thumb_up', null, '', 'like');
    like.setAttribute('aria-label', t('like'));
    const dislike = button(t('dislike'), 'thumb_down', null, 'round', 'dislike');
    if (service === 0) dislikeCounts(info, like, dislike);
    const later = tool(t('watch_later'), 'schedule', null, 'later');
    const paint = () => {
        like.classList.toggle('on', liked());
        dislike.classList.toggle('on', disliked());
        const laterLabel = t(st.later ? 'saved' : 'watch_later');
        later.replaceChildren(icon(st.later ? 'bookmark_added' : 'schedule'), h('span', { class: 'lbl' }, laterLabel));
        later.setAttribute('aria-label', laterLabel);
        later.title = laterLabel;
        later.classList.toggle('on', st.later);
    };
    const guard = editGuard();
    const flip = (key, request) => { const was = st[key]; st[key] = !was; paint(); guard.run(request(!was)).catch(() => { st[key] = was; paint(); toast(t('action_failed')); }); };
    later.onclick = () => flip('later', (on) => api.watchLater(video, on));
    const rate = (kind) => {
        const was = st.like;
        const active = kind === 'like' ? liked() : disliked();
        st.like = active ? null : kind;
        paint();
        guard.run(api.rate(video, active ? 'remove' : kind)).catch(() => { st.like = was; paint(); toast(t('action_failed')); });
    };
    like.onclick = () => rate('like');
    dislike.onclick = () => rate('dislike');
    // Used by remote.js.
    P.rating = {
        state: () => (liked() ? 'like' : disliked() ? 'dislike' : 'none'),
        toggle: rate,
    };

    const share = tool(t('share'), 'share', () => shareLink(info.title, info.url), 'share', 'tier-mid compact');
    const playlist = tool(t('playlist'), 'playlist_play', () => playlistPicker(video), 'playlist', 'tier-mid');

    // Narrow overflow: More (<480px: playlist, share), lit when active.
    let downloadActive = false;
    const syncMore = () => more.classList.toggle('on', downloadActive || audio.classList.contains('on'));
    const audio = tool(t('audio_only'), 'music_note', () => { audio.classList.toggle('on', player.toggleAudioOnly()); syncMore(); }, 'audio', 'wide-only compact');
    const castBtn = tool(t('cast'), 'cast', () => cast.open(info), 'cast', 'wide-only compact');
    const download = service === 0 ? downloadButton(service, info, scope) : null;
    const hidden = (el) => !el.getClientRects().length;
    const more = tool(t('more'), 'more_vert', () => menu.open([
        ...(hidden(playlist) ? [{ icon: 'playlist_play', label: t('playlist'), run: () => playlist.click() }] : []),
        ...(hidden(share) ? [{ icon: 'share', label: t('share'), run: () => share.click() }] : []),
        { icon: 'music_note', label: t('audio_only'), run: () => audio.click() },
        { icon: 'cast', label: t('cast'), run: () => castBtn.click() },
        ...(download ? [{ ...download.describe(), run: () => download.click() }] : []),
    ], { anchor: more }), 'more', 'narrow-only');
    if (download) {
        download.moreAnchor = more;
        download.onState = (state) => { downloadActive = state !== 'none' && state !== 'failed'; syncMore(); };
    }
    paint();

    const sync = () => {
        const since = performance.now();
        return api.state(info.url, info.channelId).then((s) => {
            subscribe.set(s, since);
            block.set(s, since);
            if (guard.stale(since)) return;
            st.later = !!s.watchLater;
            st.like = s.like || null;
            paint();
        });
    };
    sync().catch(() => {});
    followState(scope, sync, { topics: ['subscriptions', 'likes', 'later'], covered: true });
    const row = h('div', { class: 'watch-actions' }, h('div', { class: 'rate', role: 'group' }, like, dislike), later, playlist, h('span', { class: 'rule', 'aria-hidden': 'true' }), share, audio, castBtn, download, more);
    return { subscribe, block, row };
};
