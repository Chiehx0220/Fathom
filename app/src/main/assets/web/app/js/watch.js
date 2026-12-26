// Watch screen: focus regions player, main, aside (queue, related), comments; placement in watch.css.
import { P } from './player-state.js';
import { route, posterFor } from './router.js';
import { api } from './api.js';
import { player } from './player.js';
import { subscribeButton, channelMenu } from './subscribe.js';
import { playlistPicker } from './playlists.js';
import { dislikeCounts } from './rating.js';
import { queue } from './queue.js';
import { ghost, watchSkeleton } from './ghost.js';
import { blocked } from './blocked.js';
import { cast } from './cast.js';
import { notes } from './notes.js';
import { dearrow } from './dearrow.js';
import { menu } from './menu.js';
import { command, focus } from './focus.js';
import { register } from './screens.js';
import { remote } from './store.js';
import { shelf, relatedList, button, link, loading, pager as makePager } from './ui.js';
import { $, t, tn, count, date, views, toast, shareLink, followState, editGuard, h, icon, avatar, duration, description, related } from './util.js';
/** @type {MutationObserver | IntersectionObserver | null} */
let observer = null;
let downloadTimer = 0;

const comment = (c, service, url) => {
    if (c.ghost) {
        return ghost.quiet(h('div', { class: 'comment' }, h('span', { class: 'avatar' }),
            h('div', { class: 'comment-body' },
                h('div', { class: 'comment-head' }, ghost.line('short')),
                h('div', { class: 'comment-text' }, ghost.line(), ghost.line('short')))));
    }
    const box = h('div', { class: 'comment', tabindex: '-1', data: { f: '', key: 'c:' + c.id } },
        avatar(c.author, c.authorThumbnail),
        h('div', { class: 'comment-body' },
            h('div', { class: 'comment-head' }, h('b', {}, c.author), h('span', {}, c.publishedTime), c.isPinned ? icon('push_pin') : null),
            h('div', { class: 'comment-text' }, description(c.text)),
            h('div', { class: 'comment-foot' },
                c.likeCount > 0 ? h('span', {}, icon('thumb_up'), ' ' + count(c.likeCount)) : null,
                c.replyCount > 0 && c.continuationToken ? h('span', {}, icon('expand_more'), ' ' + tn('count_replies', c.replyCount)) : null)));
    if (c.replyCount > 0 && c.continuationToken) {
        let opened = false;
        const replies = h('div', { class: 'replies' });
        box.querySelector('.comment-body').append(replies);
        box.addEventListener('click', async () => {
            opened = !opened;
            replies.hidden = !opened;
            if (opened && !replies.childElementCount) {
                try {
                    const body = await api.comments(service, url, c.continuationToken);
                    replies.replaceChildren(...(body.comments || []).map((r) => comment(r, service, url)));
                } catch (e) { toast(t('could_not_load_replies')); opened = false; replies.hidden = true; }
            }
        });
    }
    return box;
};

const ghostComments = () => ghost.fill(h('section', { class: 'comments', data: { zone: 'comments' } }, h('h2', {}, t('comments')), ...ghost.items(3).map((c) => comment(c))));

// Comments: first page, then pager auto load.
const loadComments = async (holder, service, url, scope, pagers) => {
    const list = h('div', {});
    const rows = (items) => items.map((c) => list.appendChild(comment(c, service, url)));
    const page = async (cursor) => {
        const body = await scope.api.comments(service, url, cursor);
        return { items: body.comments || [], next: body.nextPage, disabled: body.commentsDisabled };
    };
    const note = (text, retry) => holder.replaceChildren(h('h2', {}, t('comments')), h('p', { class: 'card-meta comments-note' }, text),
        ...(retry ? [button(t('try_again'), 'refresh', retry, 'primary')] : []));
    try {
        const first = await page(null);
        if (!scope.live()) return;
        if (first.disabled) { note(t('comments_off')); return; }
        if (!first.items.length && !first.next) { note(t('comments_none')); return; }
        const pager = makePager({ list, selector: '.comment', fetch: page, add: rows, auto: true, scope });
        rows(first.items);
        pager.start(first.next);
        pagers.push(pager);
        holder.replaceChildren(h('h2', {}, t('comments')), list, pager.more);
    } catch (e) {
        if (scope.live()) note(t('could_not_load_comments'), () => {
            holder.replaceChildren(h('h2', {}, t('comments')), loading());
            loadComments(holder, service, url, scope, pagers);
        });
    }
};

// Download button: phone-authoritative state, polling while active.
const downloadButton = (service, info) => {
    let state = 'none';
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
        if (active && !downloadTimer) downloadTimer = setInterval(refresh, 2000);
        if (!active && downloadTimer) { clearInterval(downloadTimer); downloadTimer = 0; }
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

const actionRow = (service, info, scope) => {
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
    const download = service === 0 ? downloadButton(service, info) : null;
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

const chapterCards = (info) => info.chapters.map((c, i) => {
    const card = h('div', { class: 'card', tabindex: '-1', data: { f: '', key: 'ch' + i }, onclick: () => { player.seekTo(c.s); focus.select($('.watch-slot')); scrollTo({ top: 0 }); } },
        h('div', { class: 'thumb' }, (c.thumb || info.thumbnailUrl) ? h('img', { src: c.thumb || info.thumbnailUrl, alt: '', loading: 'lazy' }) : null),
        h('div', { class: 'card-title' }, h('span', { class: 'tt' }, duration(c.s)), ' ' + c.t));
    return card;
});

// Player keys; fullscreen adds sideways seek.
const PLAYER_KEYS = {
    ok: () => (player.hasSkip() ? player.skip() : player.toggle()),
    menu: () => player.fullscreen(),
};
const FULLSCREEN_KEYS = { ...PLAYER_KEYS, left: () => player.seek(-10), right: () => player.seek(10) };

// Player stop: in-flow slot under the docked stage.
const playerSlot = () => {
    const slot = h('div', { class: 'watch-slot ghost', tabindex: '-1', data: { f: '', zone: 'player', key: 'player' } });
    slot.command = (name) => {
        if (name === 'up') {
            // Paired remote: no top bar.
            const tab = !remote.active && ($('#top .tab.on') || $('#top [data-f]'));
            if (tab) focus.select(tab, { reveal: true });
            return true;
        }
        if (!PLAYER_KEYS[name]) return false;
        PLAYER_KEYS[name]();
        return true;
    };
    return slot;
};

const render = async (root, params, scope) => {
    scope.dispose(() => {
        if (observer) { observer.disconnect(); observer = null; }
        if (downloadTimer) { clearInterval(downloadTimer); downloadTimer = 0; }
        document.body.classList.remove('player-mode');
    });
    const service = parseInt(params.s, 10) || 0;
    const url = params.u;
    queue.visit(url);
    const slot = playerSlot();
    const panel = queue.panel();
    scope.dispose(panel.stop);
    const view = h('div', { class: 'watch' }, slot, ...watchSkeleton(panel), ghostComments());
    root.replaceChildren(view);
    player.request(service, url, posterFor(url));
    player.dock('full');
    scope.dispose(() => player.cancelRequest(url));

    // Failure: stage freed, router shows error.
    let info;
    try {
        info = await blocked.video(root, service, url, scope);
        if (!info || !scope.live()) return;
        await player.open(service, info);
    } catch (error) {
        player.cancelRequest(url);
        throw error;
    }
    if (!scope.live()) return;
    player.dock('full');

    // Folded description: block toggle, overflow hint.
    const aboutText = h('div', { class: 'about-text' }, description(info.description));
    const aboutHint = h('div', { class: 'about-hint', hidden: true }, icon('expand_more'), h('span', {}, t('show_more')));
    const about = h('div', { class: 'about', tabindex: '-1', data: { f: '', key: 'about' } },
        h('b', {}, [views(info.viewCount), date(info.uploadDate)].filter(Boolean).join(' · ') || t('about')), aboutText, aboutHint);
    about.addEventListener('click', (event) => {
        if (/** @type {Element} */ (event.target).closest('a') || (aboutHint.hidden && !about.classList.contains('open'))) return;
        const open = about.classList.toggle('open');
        aboutHint.querySelector('span:not(.i)').textContent = t(open ? 'show_less' : 'show_more');
    });
    const commentsHolder = ghostComments();
    const upNextPool = related(info);
    const actions = actionRow(service, info, scope);
    const heading = h('h1', {}, info.title);
    dearrow.title(heading, info);
    const main = h('div', { class: 'watch-main', data: { zone: 'main' } },
        h('div', { class: 'watch-info' },
            heading,
            h('div', { class: 'who-row' },
                h('a', { class: 'who-link', href: info.channelId ? link.channel(info.channelId, service) : '#', tabindex: '-1', data: { f: '', key: 'channel' } },
                    avatar(info.channelName, info.channelThumbnailUrl), h('div', { class: 'grow' }, h('div', { class: 'who' }, info.channelName))),
                actions.subscribe.el, actions.block.el),
            actions.row),
        info.chapters.length ? shelf(t('chapters'), t('chapters_hint'), chapterCards(info), 'chapters') : null,
        about,
        notes.panel('video', info.url, {
            title: info.title, channelName: info.channelName, channelId: info.channelId || '', thumbnailUrl: info.thumbnailUrl || '',
            duration: info.duration || 0, channelAvatarUrl: info.channelThumbnailUrl || '',
        }, scope));
    const relatedSection = upNextPool.length && !info.hideRelated ? relatedList(upNextPool, {
        next: info.relatedNextPage, scope,
        fetch: (cursor) => scope.api.related(service, info.url, cursor).then((body) => ({ items: related({ relatedVideos: body.videos }), next: body.nextPage })),
    }) : null;
    const aside = h('aside', { class: 'watch-aside', data: { zone: 'aside' } }, panel, relatedSection);
    // Key selection near a list tail: next page.
    const pagers = relatedSection ? [relatedSection.pager] : [];
    scope.onSelect((el) => pagers.forEach((pager) => pager.near(el)));
    slot.classList.remove('ghost');
    // Comments off on the phone: section omitted.
    view.replaceChildren(slot, main, aside, ...(info.hideComments ? [] : [commentsHolder]));
    if (!info.hideComments) loadComments(commentsHolder, service, info.url, scope, pagers);
    // Measure after layout and resize.
    new ResizeObserver(() => { const more = about.classList.contains('open') || aboutText.scrollHeight > aboutText.clientHeight + 1; aboutHint.hidden = !more; about.classList.toggle('foldable', more); }).observe(aboutText);

    // Off-view: mini; in view: restore.
    if (observer) observer.disconnect();
    observer = new IntersectionObserver(([entry]) => {
        if (route.name !== 'watch' || player.isFullscreen()) return;
        player.dock(entry.intersectionRatio < 0.3 ? 'mini' : 'full');
    }, { threshold: [0, 0.3, 1] });
    observer.observe(slot);
};

// Reused by the Shorts side panel.
export const comments = { load: loadComments, ghost: ghostComments };

register('watch', {
    render,
    // Keys start on player.
    ready(root) {
        const slot = $('.watch-slot', root);
        if (slot) focus.select(slot);
    },
});

// Screen-wide keys: up-next; fullscreen (focus movement suspended, Back passthrough).
command.hook = (name) => {
    // Up-next owns keys; Back only.
    if (player.upNextActive) return player.upNextBack(name);
    if (name === 'back' || menu.isOpen() || route.name !== 'watch' || !player.isFullscreen()) return false;
    if (FULLSCREEN_KEYS[name]) FULLSCREEN_KEYS[name]();
    return true;
};

// Skin hotkeys and local keys; listed by `?` and settings menu.
const SHORTCUTS = [
    [['Space', 'K'], t('shortcut_play_pause')],
    [['F'], t('shortcut_fullscreen')],
    [['M'], t('shortcut_mute')],
    [['D'], t('danmaku')],
    [['C'], t('shortcut_captions')],
    [['I'], t('shortcut_pip')],
    [['J'], t('shortcut_back')],
    [['L'], t('shortcut_forward')],
    [['0', '\u2013', '9'], t('shortcut_percent')],
    [['Home', 'End'], t('shortcut_edges')],
    [['\u2191', '\u2193', '+', '-'], t('shortcut_volume')],
    [['<', '>'], t('shortcut_speed')],
    [['?'], t('shortcut_help')],
];

export const shortcuts = {
    open() {
        const cap = (key) => h('kbd', {}, key === 'Space' ? t('key_space') : key);
        const rows = SHORTCUTS.map(([keys, label]) => h('div', { class: 'shortcut' }, h('span', { class: 'shortcut-keys' }, keys.map(cap)), h('span', {}, label)));
        menu.panel(t('shortcuts_title'), h('div', { class: 'shortcuts' }, rows));
    },
};

// Screen shortcuts (typing-disabled).
document.addEventListener('keydown', (e) => {
    // Focused-player shortcut dedupe.
    if (e.defaultPrevented || route.name !== 'watch' || e.ctrlKey || e.metaKey || e.altKey || menu.isOpen()) return;
    if (/** @type {any} */ (e.target)?.matches?.('input, textarea, select')) return;
    const key = e.key.toLowerCase();
    if (key === ' ' || key === 'k') player.toggle();
    else if (key === 'f') player.fullscreen();
    else if (key === 'd') player.toggleDanmaku();
    else if (key === '?') shortcuts.open();
    else if (key === 'j') player.seek(-10);
    else if (key === 'l') player.seek(10);
    else if (key === '+' || key === '=') player.volume(0.1);
    else if (key === '-') player.volume(-0.1);
    else return;
    e.preventDefault();
});
