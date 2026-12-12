// Shorts: reel text (channel, title, description) and action rail.
(() => {
// New reel: staggered spring entrance (WAAPI; replays per switch).
const rise = (nodes) => {
    if (FT.motion.still()) return;
    nodes.forEach((node, i) => node.animate?.([{ opacity: 0, translate: '0 28px', scale: 0.85 }, {}],
        { duration: 480, delay: i * 45, easing: 'cubic-bezier(0.34, 1.56, 0.64, 1)', fill: 'backwards' }));
};
const h = FT.h;

// Rail entry: round button, caption.
const tool = (icon, label, run, key) => {
    const button = FT.button(label, icon, run, 'round', 'reel-' + key);
    const caption = h('span', { class: 'reel-cap' }, label);
    return { button, caption, box: h('div', { class: 'reel-tool' }, button, caption) };
};
const pressed = (entry, on) => {
    entry.button.classList.toggle('primary', on);
    entry.button.setAttribute('aria-pressed', String(on));
};

// reel(): reel on screen; onDrop(event, message): queue removal.
FT.shorts.details = ({ reel, onComments, onDrop }) => {
    const channel = h('a', { class: 'reel-channel' });
    const title = h('button', { type: 'button', class: 'reel-title', 'aria-expanded': 'false' });
    const about = h('div', { class: 'reel-about reel-scroll', hidden: true });

    const failed = () => FT.toast(FT.t('could_not_save'));
    const paint = (state) => {
        pressed(like, state.liked);
        pressed(save, state.saved);
        subscribe.hidden = !reel().info?.channelId;
        subscribe.classList.toggle('primary', !state.subscribed);
        subscribe.textContent = FT.t(state.subscribed ? 'subscribed' : 'subscribe');
    };
    // Late answers: ignored after a switch.
    const act = (event, restore) => {
        const own = reel();
        FT.api.shortsEvent(own.item.id, event).then((state) => { if (reel() === own) paint(state); }).catch(() => {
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

    const like = tool('thumb_up', FT.t('shorts_like'), () => flip(like, 'like'), 'like');
    const talk = tool('chat', FT.t('comments'), () => onComments(), 'comments');
    const save = tool('bookmark', FT.t('shorts_save'), () => flip(save, 'save'), 'save');
    const share = tool('share', FT.t('share'), () => FT.copyText(reel().item.url).then((ok) => FT.toast(FT.t(ok ? 'link_copied' : 'could_not_save'))), 'share');
    const more = tool('more_vert', FT.t('more'), () => FT.menu.open([
        { icon: 'not_interested', label: FT.t('shorts_not_interested'), key: 'reel-not-interested', run: () => onDrop('not_interested', FT.t('shorts_less')) },
        { icon: 'person_remove', label: FT.t('shorts_block'), key: 'reel-block', run: () => onDrop('block', FT.t('shorts_hidden')) },
        { icon: 'open_in_new', label: FT.t('shorts_open'), key: 'reel-open', run: () => { location.hash = FT.link.watch({ url: reel().item.url, serviceId: 0 }); } },
    ], { anchor: more.button }), 'more');
    const subscribe = FT.button(FT.t('subscribe'), null, () => act('subscribe'), 'primary reel-subscribe', 'reel-subscribe');

    const showAbout = (open) => {
        about.hidden = !open;
        title.setAttribute('aria-expanded', String(open));
    };
    title.addEventListener('click', () => showAbout(about.hidden));

    return {
        text: h('div', { class: 'reel-text' }, h('div', { class: 'reel-by' }, channel, subscribe), title, about),
        rail: h('div', { class: 'reel-actions' }, like.box, talk.box, save.box, share.box, more.box),
        paint,
        // Double tap: like only.
        like() { if (!like.button.classList.contains('primary')) flip(like, 'like'); },
        commentsOpen(on) { talk.button.classList.toggle('primary', on); },
        // true: description was open.
        collapse() {
            if (about.hidden) return false;
            showAbout(false);
            return true;
        },
        // Queue fields until the stream detail arrives.
        reset(item) {
            showAbout(false);
            title.textContent = item.title;
            channel.replaceChildren(h('span', {}, item.channelName));
            channel.removeAttribute('href');
            subscribe.hidden = true;
            like.caption.textContent = FT.t('shorts_like');
            pressed(like, false);
            pressed(save, false);
            rise([channel.parentElement, title, ...like.box.parentElement.children].filter(Boolean));
        },
        describe(info) {
            title.textContent = info.title;
            channel.replaceChildren(FT.avatar(info.channelName, info.channelThumbnailUrl), h('span', {}, info.channelName));
            if (info.channelId) channel.href = FT.link.channel(info.channelId, 0);
            if (info.likeCount > 0) like.caption.textContent = FT.count(info.likeCount);
            about.replaceChildren(
                h('div', { class: 'reel-about-meta' }, [FT.views(info.viewCount), FT.date(info.uploadDate)].filter(Boolean).join('  ')),
                FT.description(info.description, info.descriptionType));
        },
    };
};
})();
