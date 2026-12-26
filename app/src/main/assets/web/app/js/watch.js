// Watch screen: focus regions player, main, aside (queue, related), comments; placement in watch.css.
import { route } from './router.js';
import { posterFor } from './card-source.js';
import { player } from './player.js';
import { queue } from './queue.js';
import { watchSkeleton } from './ghost.js';
import { blocked } from './blocked.js';
import { notes } from './notes.js';
import { dearrow } from './dearrow.js';
import { menu } from './menu.js';
import { command, focus } from './focus.js';
import { register } from './screens.js';
import { remote } from './store.js';
import { shelf, relatedList, link } from './ui.js';
import { $, t, date, views, h, icon, avatar, duration, description, related } from './util.js';
import { comments } from './watch-comments.js';
import { actionRow } from './watch-actions.js';

/** @type {MutationObserver | IntersectionObserver | null} */
let observer = null;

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
    slot.keyCommand = (name) => {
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
        document.body.classList.remove('player-mode');
    });
    const service = parseInt(params.s, 10) || 0;
    const url = params.u;
    queue.visit(url);
    const slot = playerSlot();
    const panel = queue.panel();
    scope.dispose(panel.stop);
    const view = h('div', { class: 'watch' }, slot, ...watchSkeleton(panel), comments.ghost());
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
    const commentsHolder = comments.ghost();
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
    if (!info.hideComments) comments.load(commentsHolder, service, info.url, scope, pagers);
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
