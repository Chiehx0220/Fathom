// Watch screen: focus regions player, main, aside (queue, related), comments; placement in watch.css.
import { FT } from './ft.js';
const h = FT.h;
/** @type {MutationObserver | IntersectionObserver | null} */
let observer = null;
let downloadTimer = 0;

const comment = (c, service, url) => {
    if (c.ghost) {
        return FT.ghost.quiet(h('div', { class: 'comment' }, h('span', { class: 'avatar' }),
            h('div', { class: 'comment-body' },
                h('div', { class: 'comment-head' }, FT.ghost.line('short')),
                h('div', { class: 'comment-text' }, FT.ghost.line(), FT.ghost.line('short')))));
    }
    const box = h('div', { class: 'comment', tabindex: '-1', data: { f: '', key: 'c:' + c.id } },
        FT.avatar(c.author, c.authorThumbnail),
        h('div', { class: 'comment-body' },
            h('div', { class: 'comment-head' }, h('b', {}, c.author), h('span', {}, c.publishedTime), c.isPinned ? FT.icon('push_pin') : null),
            h('div', { class: 'comment-text' }, FT.description(c.text, c.textType)),
            h('div', { class: 'comment-foot' },
                c.likeCount > 0 ? h('span', {}, FT.icon('thumb_up'), ' ' + FT.count(c.likeCount)) : null,
                c.replyCount > 0 && c.continuationToken ? h('span', {}, FT.icon('expand_more'), ' ' + FT.tn('count_replies', c.replyCount)) : null)));
    if (c.replyCount > 0 && c.continuationToken) {
        let opened = false;
        const replies = h('div', { class: 'replies' });
        box.querySelector('.comment-body').append(replies);
        box.addEventListener('click', async () => {
            opened = !opened;
            replies.hidden = !opened;
            if (opened && !replies.childElementCount) {
                try {
                    const body = await FT.api.comments(service, url, c.continuationToken);
                    replies.replaceChildren(...(body.comments || []).map((r) => comment(r, service, url)));
                } catch (e) { FT.toast(FT.t('could_not_load_replies')); opened = false; replies.hidden = true; }
            }
        });
    }
    return box;
};

const ghostComments = () => FT.ghost.fill(h('section', { class: 'comments', data: { zone: 'comments' } }, h('h2', {}, FT.t('comments')), ...FT.ghost.items(3).map((c) => comment(c))));

// Comments: first page, then pager auto load.
const loadComments = async (holder, service, url, scope, pagers) => {
    const list = h('div', {});
    const rows = (items) => items.map((c) => list.appendChild(comment(c, service, url)));
    const page = async (cursor) => {
        const body = await scope.api.comments(service, url, cursor);
        return { items: body.comments || [], next: body.nextPage, disabled: body.commentsDisabled };
    };
    const note = (text) => holder.replaceChildren(h('h2', {}, FT.t('comments')), h('p', { class: 'card-meta' }, text));
    try {
        const first = await page(null);
        if (!scope.live()) return;
        if (first.disabled) { note(FT.t('comments_off')); return; }
        if (!first.items.length && !first.next) { note(FT.t('comments_none')); return; }
        const pager = FT.pager({ list, selector: '.comment', fetch: page, add: rows, auto: true, scope });
        rows(first.items);
        pager.start(first.next);
        pagers.push(pager);
        holder.replaceChildren(h('h2', {}, FT.t('comments')), list, pager.more);
    } catch (e) {
        if (scope.live()) note(FT.t('could_not_load_comments'));
    }
};

// Download button: phone-authoritative state, polling while active.
const downloadButton = (service, info) => {
    let state = 'none';
    const label = h('span', { class: 'lbl' }, FT.t('download'));
    const icon = h('span', {});
    const btn = h('button', { type: 'button', class: 'btn tool wide-only compact', data: { f: '', key: 'download' } }, icon, label);
    // Narrow: menus anchor to More.
    const anchorEl = () => (btn.getClientRects().length ? btn : btn.moreAnchor || btn);
    const paint = (s) => {
        state = s.state;
        btn.classList.toggle('primary', state === 'completed');
        const map = {
            pending: ['downloading', FT.t('downloading', { percent: s.progress || 0 })], downloading: ['downloading', FT.t('downloading', { percent: s.progress || 0 })],
            paused: ['pause_circle', FT.t('paused_at', { percent: s.progress || 0 })], completed: ['download_done', FT.t('downloaded')], failed: ['error', FT.t('retry_download')],
        };
        const [ic, text] = map[state] || ['download', FT.t('download')];
        icon.replaceChildren(FT.icon(ic));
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
    const call = (action, choice) => FT.api.download(action, service, info.url, choice);
    const refresh = () => call('status').then(paint).catch(() => {});
    const run = (action, choice) => call(action, choice).then(paint).catch((e) => FT.toast(e.message || FT.t('download_failed')));
    // [{ height, codecs }] tallest first; empty (combined stream only) → default quality
    const qualities = info.playback?.qualities || [];
    const CODEC_LABEL = { h264: FT.t('codec_h264'), vp9: FT.t('codec_vp9'), av1: FT.t('codec_av1'), hevc: 'HEVC', vp8: 'VP8' };
    const pickCodec = (height, codecs) => FT.menu.open(
        codecs.map((codec) => ({ icon: 'download', label: CODEC_LABEL[codec] || codec.toUpperCase(), run: () => run('start', { height, codec }) })),
        { title: FT.t('download_format', { height }), anchor: anchorEl() });
    const choose = () => FT.menu.open([
        { icon: 'download', label: FT.t('download_best'), run: () => run('start', { height: 0 }) },
        ...qualities.map(({ height, codecs }) => ({
            icon: 'download', label: height + 'p',
            run: () => (codecs.length > 1 ? pickCodec(height, codecs) : run('start', { height })),
        })),
        { icon: 'music_note', label: FT.t('audio_only'), run: () => run('start', { audio: 1 }) },
    ], { title: FT.t('download_quality'), anchor: anchorEl() });
    btn.addEventListener('click', () => {
        if (state === 'none' || state === 'failed') { if (qualities.length) choose(); else run('start'); return; }
        if (state === 'completed') { if (confirm(FT.t('confirm_delete_download'))) run('delete'); return; }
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
    const tool = (label, icon, onclick, key, extra = '') => h('button', { type: 'button', class: ('btn tool ' + extra).trim(), data: { f: '', key }, onclick, 'aria-label': label, title: label },
        FT.icon(icon), h('span', { class: 'lbl' }, label));
    const subscribe = FT.subscribeButton(channel);
    const block = FT.channelMenu(channel);
    const like = FT.button(info.likeCount > 0 ? FT.count(info.likeCount) : FT.t('like'), 'thumb_up', null, '', 'like');
    like.setAttribute('aria-label', FT.t('like'));
    const dislike = FT.button(FT.t('dislike'), 'thumb_down', null, 'round', 'dislike');
    if (service === 0) FT.dislikeCounts(info, like, dislike);
    const later = tool(FT.t('watch_later'), 'schedule', null, 'later');
    const paint = () => {
        like.classList.toggle('on', liked());
        dislike.classList.toggle('on', disliked());
        const laterLabel = FT.t(st.later ? 'saved' : 'watch_later');
        later.replaceChildren(FT.icon(st.later ? 'bookmark_added' : 'schedule'), h('span', { class: 'lbl' }, laterLabel));
        later.setAttribute('aria-label', laterLabel);
        later.title = laterLabel;
        later.classList.toggle('on', st.later);
    };
    const guard = FT.editGuard();
    const flip = (key, request) => { const was = st[key]; st[key] = !was; paint(); guard.run(request(!was)).catch(() => { st[key] = was; paint(); FT.toast(FT.t('action_failed')); }); };
    later.onclick = () => flip('later', (on) => FT.api.watchLater(video, on));
    const rate = (kind) => {
        const was = st.like;
        const active = kind === 'like' ? liked() : disliked();
        st.like = active ? null : kind;
        paint();
        guard.run(FT.api.rate(video, active ? 'remove' : kind)).catch(() => { st.like = was; paint(); FT.toast(FT.t('action_failed')); });
    };
    like.onclick = () => rate('like');
    dislike.onclick = () => rate('dislike');
    // Used by remote.js.
    FT.rating = {
        state: () => (liked() ? 'like' : disliked() ? 'dislike' : 'none'),
        toggle: rate,
    };

    // navigator.share() gesture requirement (remote): FT.copyText fallback.
    const share = tool(FT.t('share'), 'share', async () => {
        const link = info.url;
        if (navigator.share) {
            try { await navigator.share({ title: info.title, url: link }); return; } catch (/** @type {any} */ e) { if (e?.name === 'AbortError') return; }
        }
        FT.toast(await FT.copyText(link) ? FT.t('link_copied') : link);
    }, 'share', 'tier-mid compact');
    const playlist = tool(FT.t('playlist'), 'playlist_play', () => FT.playlistPicker(video), 'playlist', 'tier-mid');

    // Narrow overflow: More (<480px: playlist, share), lit when active.
    let downloadActive = false;
    const syncMore = () => more.classList.toggle('on', downloadActive || audio.classList.contains('on'));
    const audio = tool(FT.t('audio_only'), 'music_note', () => { audio.classList.toggle('on', FT.player.toggleAudioOnly()); syncMore(); }, 'audio', 'wide-only compact');
    const cast = tool(FT.t('cast'), 'cast', () => FT.cast.open(info), 'cast', 'wide-only compact');
    const download = service === 0 ? downloadButton(service, info) : null;
    const hidden = (el) => !el.getClientRects().length;
    const more = tool(FT.t('more'), 'more_vert', () => FT.menu.open([
        ...(hidden(playlist) ? [{ icon: 'playlist_play', label: FT.t('playlist'), run: () => playlist.click() }] : []),
        ...(hidden(share) ? [{ icon: 'share', label: FT.t('share'), run: () => share.click() }] : []),
        { icon: 'music_note', label: FT.t('audio_only'), run: () => audio.click() },
        { icon: 'cast', label: FT.t('cast'), run: () => cast.click() },
        ...(download ? [{ ...download.describe(), run: () => download.click() }] : []),
    ], { anchor: more }), 'more', 'narrow-only');
    if (download) {
        download.moreAnchor = more;
        download.onState = (state) => { downloadActive = state !== 'none' && state !== 'failed'; syncMore(); };
    }
    paint();

    const sync = () => {
        const since = performance.now();
        return FT.api.state(info.url, info.channelId).then((s) => {
            subscribe.set(s, since);
            block.set(s, since);
            if (guard.stale(since)) return;
            st.later = !!s.watchLater;
            st.like = s.like || null;
            paint();
        });
    };
    sync().catch(() => {});
    FT.followState(scope, sync, { topics: ['subscriptions', 'likes', 'later'], covered: true });
    const row = h('div', { class: 'watch-actions' }, h('div', { class: 'rate', role: 'group' }, like, dislike), later, playlist, h('span', { class: 'rule', 'aria-hidden': 'true' }), share, audio, cast, download, more);
    return { subscribe, block, row };
};

const chapterCards = (info) => info.chapters.map((c, i) => {
    const card = h('div', { class: 'card', tabindex: '-1', data: { f: '', key: 'ch' + i }, onclick: () => { FT.player.seekTo(c.s); FT.focus.select(FT.$('.watch-slot')); scrollTo({ top: 0 }); } },
        h('div', { class: 'thumb' }, (c.thumb || info.thumbnailUrl) ? h('img', { src: c.thumb || info.thumbnailUrl, alt: '', loading: 'lazy' }) : null),
        h('div', { class: 'card-title' }, h('span', { class: 'tt' }, FT.duration(c.s)), ' ' + c.t));
    return card;
});

// Player keys; fullscreen adds sideways seek.
const PLAYER_KEYS = {
    ok: () => (FT.player.hasSkip() ? FT.player.skip() : FT.player.toggle()),
    menu: () => FT.player.fullscreen(),
};
const FULLSCREEN_KEYS = { ...PLAYER_KEYS, left: () => FT.player.seek(-10), right: () => FT.player.seek(10) };

// Player stop: in-flow slot under the docked stage.
const playerSlot = () => {
    const slot = h('div', { class: 'watch-slot ghost', tabindex: '-1', data: { f: '', zone: 'player', key: 'player' } });
    slot.command = (name) => {
        if (name === 'up') {
            // Paired remote: no top bar.
            const tab = !FT.remote.active && (FT.$('#top .tab.on') || FT.$('#top [data-f]'));
            if (tab) FT.focus.select(tab, { reveal: true });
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
    FT.queue.visit(url);
    const slot = playerSlot();
    const queue = FT.queue.panel();
    scope.dispose(queue.stop);
    const view = h('div', { class: 'watch' }, slot, ...FT.watchSkeleton(queue), ghostComments());
    root.replaceChildren(view);
    FT.player.dock('full');

    const info = await FT.blocked.video(root, service, url, scope);
    if (!info || !scope.live()) return;
    await FT.player.open(service, info);
    if (!scope.live()) return;
    FT.player.dock('full');

    // Folded description: block toggle, overflow hint.
    const aboutText = h('div', { class: 'about-text' }, FT.description(info.description, info.descriptionType));
    const aboutHint = h('div', { class: 'about-hint', hidden: true }, FT.icon('expand_more'), h('span', {}, FT.t('show_more')));
    const about = h('div', { class: 'about', tabindex: '-1', data: { f: '', key: 'about' } },
        h('b', {}, [FT.views(info.viewCount), FT.date(info.uploadDate)].filter(Boolean).join(' · ') || FT.t('about')), aboutText, aboutHint);
    about.addEventListener('click', () => {
        if (aboutHint.hidden && !about.classList.contains('open')) return;
        const open = about.classList.toggle('open');
        aboutHint.querySelector('span:not(.i)').textContent = FT.t(open ? 'show_less' : 'show_more');
    });
    const commentsHolder = ghostComments();
    const related = FT.related(info);
    const actions = actionRow(service, info, scope);
    const heading = h('h1', {}, info.title);
    FT.dearrow.title(heading, info);
    const main = h('div', { class: 'watch-main', data: { zone: 'main' } },
        h('div', { class: 'watch-info' },
            heading,
            h('div', { class: 'who-row' },
                h('a', { class: 'who-link', href: info.channelId ? FT.link.channel(info.channelId, service) : '#', tabindex: '-1', data: { f: '', key: 'channel' } },
                    FT.avatar(info.channelName, info.channelThumbnailUrl), h('div', { class: 'grow' }, h('div', { class: 'who' }, info.channelName))),
                actions.subscribe.el, actions.block.el),
            actions.row),
        info.chapters.length ? FT.shelf(FT.t('chapters'), FT.t('chapters_hint'), chapterCards(info), 'chapters') : null,
        about,
        FT.notes.panel('video', info.url, {
            title: info.title, channelName: info.channelName, channelId: info.channelId || '', thumbnailUrl: info.thumbnailUrl || '',
            duration: info.duration || 0, channelAvatarUrl: info.channelThumbnailUrl || '',
        }, scope));
    const relatedSection = related.length && !info.hideRelated ? FT.relatedList(related, {
        next: info.relatedNextPage, scope,
        fetch: (cursor) => scope.api.related(service, info.url, cursor).then((body) => ({ items: FT.related({ relatedVideos: body.videos }), next: body.nextPage })),
    }) : null;
    const aside = h('aside', { class: 'watch-aside', data: { zone: 'aside' } }, queue, relatedSection);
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
        if (FT.route.name !== 'watch' || FT.player.isFullscreen()) return;
        FT.player.dock(entry.intersectionRatio < 0.3 ? 'mini' : 'full');
    }, { threshold: [0, 0.3, 1] });
    observer.observe(slot);
};

// Reused by the Shorts side panel.
FT.comments = { load: loadComments, ghost: ghostComments };

FT.register('watch', {
    render,
    // Keys start on player.
    ready(root) {
        const slot = FT.$('.watch-slot', root);
        if (slot) FT.focus.select(slot);
    },
});

// Screen-wide keys: up-next; fullscreen (focus movement suspended, Back passthrough).
FT.command.hook = (name) => {
    // Up-next owns keys; Back only.
    if (FT.player.upNextActive) return FT.player.upNextBack(name);
    if (name === 'back' || FT.menu.isOpen() || FT.route.name !== 'watch' || !FT.player.isFullscreen()) return false;
    if (FULLSCREEN_KEYS[name]) FULLSCREEN_KEYS[name]();
    return true;
};

// Skin hotkeys and local keys; listed by `?` and settings menu.
const SHORTCUTS = [
    [['Space', 'K'], FT.t('shortcut_play_pause')],
    [['F'], FT.t('shortcut_fullscreen')],
    [['M'], FT.t('shortcut_mute')],
    [['D'], FT.t('danmaku')],
    [['C'], FT.t('shortcut_captions')],
    [['I'], FT.t('shortcut_pip')],
    [['J'], FT.t('shortcut_back')],
    [['L'], FT.t('shortcut_forward')],
    [['0', '\u2013', '9'], FT.t('shortcut_percent')],
    [['Home', 'End'], FT.t('shortcut_edges')],
    [['\u2191', '\u2193', '+', '-'], FT.t('shortcut_volume')],
    [['<', '>'], FT.t('shortcut_speed')],
    [['?'], FT.t('shortcut_help')],
];

FT.shortcuts = {
    open() {
        const cap = (key) => h('kbd', {}, key === 'Space' ? FT.t('key_space') : key);
        const rows = SHORTCUTS.map(([keys, label]) => h('div', { class: 'shortcut' }, h('span', { class: 'shortcut-keys' }, keys.map(cap)), h('span', {}, label)));
        FT.menu.panel(FT.t('shortcuts_title'), h('div', { class: 'shortcuts' }, rows));
    },
};

// Screen shortcuts (typing-disabled).
document.addEventListener('keydown', (e) => {
    // Focused-player shortcut dedupe.
    if (e.defaultPrevented || FT.route.name !== 'watch' || e.ctrlKey || e.metaKey || e.altKey || FT.menu.isOpen()) return;
    if (/** @type {any} */ (e.target)?.matches?.('input, textarea, select')) return;
    const key = e.key.toLowerCase();
    if (key === ' ' || key === 'k') FT.player.toggle();
    else if (key === 'f') FT.player.fullscreen();
    else if (key === 'd') FT.player.toggleDanmaku();
    else if (key === '?') FT.shortcuts.open();
    else if (key === 'j') FT.player.seek(-10);
    else if (key === 'l') FT.player.seek(10);
    else if (key === '+' || key === '=') FT.player.volume(0.1);
    else if (key === '-') FT.player.volume(-0.1);
    else return;
    e.preventDefault();
});
