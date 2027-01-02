// Shorts: reel text (channel, title, description) and action rail.
import { api } from './api.js';
import { motion } from './layout.js';
import { PACE, ease } from './pace.js';
import { menu } from './menu.js';
import { link, button as makeButton } from './ui.js';
import { t, count, date, views, toast, shareLink, avatar, h, description } from './util.js';
// New reel: staggered ease-out entrance (WAAPI; replays per switch).
const rise = (nodes) => {
    if (motion.still()) return;
    nodes.forEach((node, i) => node.animate?.([{ opacity: 0, translate: '0 28px', scale: 0.85 }, {}],
        { duration: PACE.nav, delay: i * 45, easing: ease(), fill: 'backwards' }));
};

// Rail entry: round button, caption.
const tool = (icon, label, run, key) => {
    const button = makeButton(label, icon, run, 'round', 'reel-' + key);
    const caption = h('span', { class: 'reel-cap' }, label);
    return { button, caption, box: h('div', { class: 'reel-tool' }, button, caption) };
};
const pressed = (entry, on) => {
    entry.button.classList.toggle('primary', on);
    entry.button.setAttribute('aria-pressed', String(on));
};

// reel(): reel on screen; onDrop(event, message): queue removal.
export const shortsDetails = ({ reel, onComments, onDrop }) => {
    const channel = h('a', { class: 'reel-channel' });
    const title = h('button', { type: 'button', class: 'reel-title', 'aria-expanded': 'false' });
    const about = h('div', { class: 'reel-about reel-scroll', hidden: true });

    const failed = () => toast(t('could_not_save'));
    const paint = (state) => {
        pressed(like, state.liked);
        pressed(save, state.saved);
        subscribe.hidden = !reel().info?.channelId;
        subscribe.classList.toggle('primary', !state.subscribed);
        subscribe.textContent = t(state.subscribed ? 'subscribed' : 'subscribe');
    };
    // Stale responses discarded.
    const act = (event, restore) => {
        const own = reel();
        api.shortsEvent(own.item.id, event).then((state) => { if (reel() === own) paint(state); }).catch(() => {
            if (reel() === own && restore) restore();
            failed();
        });
    };
    // Optimistic press; failure restores.
    const flip = (entry, event) => {
        const on = !entry.button.classList.contains('primary');
        pressed(entry, on);
        entry.button.classList.toggle('pop', on);
        act(event, () => pressed(entry, !on));
    };

    const like = tool('thumb_up', t('shorts_like'), () => flip(like, 'like'), 'like');
    const talk = tool('chat', t('comments'), () => onComments(), 'comments');
    const save = tool('bookmark', t('shorts_save'), () => flip(save, 'save'), 'save');
    const share = tool('share', t('share'), () => shareLink(reel().info?.title || reel().item.title, reel().item.url), 'share');
    const more = tool('more_vert', t('more'), () => menu.open([
        { icon: 'not_interested', label: t('shorts_not_interested'), key: 'reel-not-interested', run: () => onDrop('not_interested', t('shorts_less')) },
        { icon: 'person_remove', label: t('shorts_block'), key: 'reel-block', run: () => onDrop('block', t('shorts_hidden')) },
        { icon: 'open_in_new', label: t('shorts_open'), key: 'reel-open', run: () => { location.hash = link.watch({ url: reel().item.url, serviceId: 0 }); } },
    ], { anchor: more.button }), 'more');
    const subscribe = makeButton(t('subscribe'), null, () => act('subscribe'), 'primary reel-subscribe', 'reel-subscribe');

    const showAbout = (open) => {
        about.hidden = !open;
        title.setAttribute('aria-expanded', String(open));
    };
    title.addEventListener('click', () => showAbout(about.hidden));

    return {
        text: h('div', { class: 'reel-text' }, h('div', { class: 'reel-by' }, channel, subscribe), title, about),
        rail: h('div', { class: 'reel-actions' }, like.box, talk.box, save.box, share.box, more.box),
        paint,
        commentsButton: talk.button,
        // Double tap: like only; true on new like.
        like() {
            if (like.button.classList.contains('primary')) return false;
            flip(like, 'like');
            return true;
        },
        commentsOpen(on) { talk.button.classList.toggle('primary', on); },
        // true: description was open.
        collapse() {
            if (about.hidden) return false;
            showAbout(false);
            return true;
        },
        // Queue fields: pre-detail placeholder.
        reset(item) {
            showAbout(false);
            title.textContent = item.title;
            channel.replaceChildren(h('span', {}, item.channelName));
            channel.removeAttribute('href');
            subscribe.hidden = true;
            like.caption.textContent = t('shorts_like');
            pressed(like, false);
            pressed(save, false);
            rise([channel.parentElement, title, ...like.box.parentElement.children].filter(Boolean));
        },
        describe(info) {
            title.textContent = info.title;
            channel.replaceChildren(avatar(info.channelName, info.channelThumbnailUrl), h('span', {}, info.channelName));
            if (info.channelId) channel.href = link.channel(info.channelId, 0);
            if (info.likeCount > 0) like.caption.textContent = count(info.likeCount);
            about.replaceChildren(
                h('div', { class: 'reel-about-meta' }, [views(info.viewCount), date(info.uploadDate)].filter(Boolean).join('  ')),
                description(info.description));
        },
    };
};
