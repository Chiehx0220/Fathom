// Shorts: single-reel stage, input; queue and actions phone-side.
(() => {
const h = FT.h;

const MORE_WHEN_LEFT = 6;
const SEEK_STEP = 5;
const DOUBLE_TAP = 220;

let view = null;

// Rail entry: round button, caption.
const tool = (icon, label, run, key) => {
    const button = FT.button(label, icon, run, 'round', 'reel-' + key);
    const caption = h('span', { class: 'reel-cap' }, label);
    return { button, caption, box: h('div', { class: 'reel-tool' }, button, caption) };
};

const stage = (scope) => {
    const frame = h('div', { class: 'reel-frame' });
    const glow = h('img', { class: 'reel-glow', alt: '' });
    const flash = h('div', { class: 'reel-flash', 'aria-hidden': 'true' });
    const title = h('button', { type: 'button', class: 'reel-title', 'aria-expanded': 'false' });
    const about = h('div', { class: 'reel-about reel-scroll', hidden: true });
    const channel = h('a', { class: 'reel-channel' });
    const bar = h('input', { type: 'range', class: 'reel-seek', min: 0, max: 1000, value: 0, 'aria-label': FT.t('shorts_seek') });
    const unmute = h('button', { type: 'button', class: 'pill on reel-unmute', hidden: true }, FT.icon('volume_off'), FT.t('shorts_unmute'));
    const sound = FT.button(FT.t('shorts_mute'), 'volume_up', () => setMuted(!muted), 'round reel-glass', 'reel-sound');
    const preload = FT.shorts.preload();
    const comments = FT.shorts.comments(scope, () => toggleComments(false));
    let items = [];
    let at = 0;
    let media = null;
    let reel = null; // { item, info, signals }
    let autoNext = false;
    let interval = 0;
    let muted = false;
    let fetching = false;
    let dragging = false;

    const send = (event, id = reel.item.id) => FT.api.shortsEvent(id, event);
    const failed = () => FT.toast(FT.t('could_not_save'));
    const act = (event) => send(event).then(paint).catch(failed);

    const like = tool('thumb_up', FT.t('shorts_like'), () => act('like'), 'like');
    const talk = tool('chat', FT.t('comments'), () => toggleComments(), 'comments');
    const save = tool('bookmark', FT.t('shorts_save'), () => act('save'), 'save');
    const share = tool('share', FT.t('share'), () => FT.copyText(reel.item.url).then((ok) => FT.toast(FT.t(ok ? 'link_copied' : 'could_not_save'))), 'share');
    const more = tool('more_vert', FT.t('more'), () => FT.menu.open([
        { icon: 'not_interested', label: FT.t('shorts_not_interested'), key: 'reel-not-interested', run: () => drop('not_interested', FT.t('shorts_less')) },
        { icon: 'person_remove', label: FT.t('shorts_block'), key: 'reel-block', run: () => drop('block', FT.t('shorts_hidden')) },
        { icon: 'open_in_new', label: FT.t('shorts_open'), key: 'reel-open', run: () => { location.hash = FT.link.watch({ url: reel.item.url, serviceId: 0 }); } },
    ], { anchor: more.button }), 'more');
    const subscribe = FT.button(FT.t('subscribe'), null, () => act('subscribe'), 'primary reel-subscribe', 'reel-subscribe');
    const pressed = (entry, on) => {
        entry.button.classList.toggle('primary', on);
        entry.button.setAttribute('aria-pressed', String(on));
    };
    const paint = (state) => {
        pressed(like, state.liked);
        pressed(save, state.saved);
        subscribe.hidden = !reel.info?.channelId;
        subscribe.classList.toggle('primary', !state.subscribed);
        subscribe.textContent = FT.t(state.subscribed ? 'subscribed' : 'subscribe');
    };

    // Phone queue drop: advance; Undo restores both.
    const drop = (event, message) => {
        const gone = reel.item;
        const index = at;
        reel.signals.dropped();
        send(event).then(() => {
            items.splice(index, 1);
            show(Math.min(index, items.length - 1), 1);
            FT.toast(message, { label: FT.t('note_undo'), run: () => send('undo', gone.id).then(() => { items.splice(index, 0, gone); show(index, -1); }).catch(failed) });
        }).catch(failed);
    };

    const leave = () => {
        if (!reel || !media) return;
        reel.signals.left((media.currentTime || 0) * 1000, (media.duration || 0) * 1000);
        media.pause();
        FT.shorts.release(media);
        media = null;
    };

    const fill = (fraction) => {
        bar.value = Math.round(fraction * 1000);
        bar.style.setProperty('--at', fraction * 100 + '%');
    };

    const tick = () => {
        if (dragging) return;
        const position = media.currentTime * 1000;
        const duration = isFinite(media.duration) ? media.duration * 1000 : 0;
        if (duration) fill(position / duration);
        if (reel.signals.progress(position, duration, interval, comments.open)) step(1);
    };

    const seekTo = (seconds) => {
        if (!media || !isFinite(media.duration)) return;
        reel.signals.seeked();
        media.currentTime = Math.max(0, Math.min(media.duration - 0.1, seconds));
        fill(media.currentTime / media.duration);
    };
    const seekBy = (seconds) => seekTo((media ? media.currentTime : 0) + seconds);
    bar.addEventListener('input', () => {
        dragging = true;
        if (media) seekTo((bar.value / 1000) * media.duration);
    });
    bar.addEventListener('change', () => { dragging = false; });

    const pulse = (icon) => {
        flash.replaceChildren(FT.icon(icon));
        flash.classList.remove('go');
        void flash.offsetWidth;
        flash.classList.add('go');
    };
    const toggle = () => {
        if (!media) return;
        const resume = media.paused;
        if (resume) media.play().catch(() => {}); else media.pause();
        pulse(resume ? 'play_arrow' : 'pause');
        box.classList.toggle('paused', !resume);
    };
    const setMuted = (on) => {
        muted = on;
        if (media) {
            media.muted = on;
            if (!on) media.play().catch(() => {});
        }
        unmute.hidden = true;
        sound.replaceChildren(FT.icon(on ? 'volume_off' : 'volume_up'));
        sound.setAttribute('aria-label', FT.t(on ? 'shorts_unmute_button' : 'shorts_mute'));
    };
    unmute.addEventListener('click', () => setMuted(false));

    const showAbout = (open) => {
        about.hidden = !open;
        title.setAttribute('aria-expanded', String(open));
    };
    title.addEventListener('click', () => showAbout(about.hidden));

    const toggleComments = (open = !comments.open) => {
        comments.open = open;
        box.classList.toggle('talking', open);
        talk.button.classList.toggle('primary', open);
        if (reel) comments.load(reel.item.url);
        // Advance deferred while open (phone sheet parity).
        if (!open && autoNext && media && media.ended) step(1);
    };

    const refill = async () => {
        if (fetching || items.length - at > MORE_WHEN_LEFT) return;
        fetching = true;
        try {
            const body = await FT.api.shorts({ more: 1 });
            const known = new Set(items.map((item) => item.id));
            items.push(...body.items.filter((item) => !known.has(item.id)));
        } catch (e) { /* next swipe retries */ }
        fetching = false;
    };

    // Queue fields first, stream detail on arrival.
    const reset = (item, way) => {
        dragging = false;
        fill(0);
        showAbout(false);
        box.classList.remove('paused');
        title.textContent = item.title;
        channel.replaceChildren(h('span', {}, item.channelName));
        channel.removeAttribute('href');
        subscribe.hidden = true;
        like.caption.textContent = FT.t('shorts_like');
        pressed(like, false);
        pressed(save, false);
        previous.disabled = at === 0;
        glow.src = item.thumbnailUrl;
        frame.className = 'reel-frame' + (way ? (way > 0 ? ' from-below' : ' from-above') : '');
        frame.replaceChildren(h('img', { src: item.thumbnailUrl, alt: '' }), FT.loading());
    };
    const describe = (info) => {
        reel.info = info;
        title.textContent = info.title;
        channel.replaceChildren(FT.avatar(info.channelName, info.channelThumbnailUrl), h('span', {}, info.channelName));
        if (info.channelId) channel.href = FT.link.channel(info.channelId, 0);
        if (info.likeCount > 0) like.caption.textContent = FT.count(info.likeCount);
        about.replaceChildren(
            h('div', { class: 'reel-about-meta' }, [FT.views(info.viewCount), FT.date(info.uploadDate)].filter(Boolean).join('  ')),
            FT.description(info.description, info.descriptionType));
    };

    const attach = (own, element) => {
        const current = () => reel === own;
        media = element;
        media.loop = !autoNext;
        media.muted = muted;
        media.addEventListener('playing', () => own.signals.playing());
        media.addEventListener('timeupdate', () => { if (current()) tick(); });
        media.addEventListener('ended', () => {
            own.signals.ended(element.duration * 1000);
            if (current() && autoNext && !comments.open) step(1);
        });
        frame.replaceChildren(media);
        // Autoplay refusal: muted start.
        media.play().catch(() => {
            if (!current()) return;
            setMuted(true);
            unmute.hidden = false;
            media.play().catch(() => {});
        });
    };

    async function show(index, way = 0) {
        if (index < 0 || index >= items.length) return;
        leave();
        at = index;
        const item = items[at];
        const own = { item, info: null };
        const current = () => reel === own && scope.live();
        own.signals = FT.shorts.signals(item.id, current);
        reel = own;
        reset(item, way);
        comments.load(item.url);
        refill();
        try {
            const info = await preload.detail(item.id);
            if (!current()) return;
            describe(info);
            const element = await preload.take(item.id);
            if (!current()) { FT.shorts.release(element); return; }
            attach(own, element);
            send('state').then((state) => { if (current()) paint(state); }).catch(() => {});
            own.signals.shown();
            preload.prefetch(items.slice(at + 1));
        } catch (error) {
            if (current()) frame.replaceChildren(FT.failure(error, () => show(at)));
        }
    }

    // Single tap: pause; double tap: like.
    let tapTimer = 0;
    frame.addEventListener('click', (e) => {
        if (e.target.closest('button, a')) return;
        if (tapTimer) {
            clearTimeout(tapTimer);
            tapTimer = 0;
            if (!like.button.classList.contains('primary')) act('like');
            pulse('thumb_up');
            return;
        }
        tapTimer = setTimeout(() => { tapTimer = 0; if (!about.hidden) showAbout(false); else toggle(); }, DOUBLE_TAP);
    });

    const step = (delta) => show(at + delta, delta);
    const previous = FT.button(FT.t('shorts_prev'), FT.icon('expand_more', 'up'), () => step(-1), 'round', 'reel-prev');
    const next = FT.button(FT.t('shorts_next'), 'expand_more', () => step(1), 'round', 'reel-next');
    const box = h('div', { class: 'reel' },
        h('div', { class: 'reel-view' }, glow,
            h('div', { class: 'reel-screen' }, frame, flash, unmute,
                h('div', { class: 'reel-top' }, sound),
                h('div', { class: 'reel-text' }, h('div', { class: 'reel-by' }, channel, subscribe), title, about),
                bar)),
        h('div', { class: 'reel-actions' }, like.box, talk.box, save.box, share.box, more.box),
        comments.el,
        h('div', { class: 'reel-nav' }, previous, next),
        preload.holder);

    // Wheel and swipe: own scroll areas excluded.
    const scrollable = (target) => target.closest('.reel-scroll');
    let wheelAt = 0;
    let wheelSum = 0;
    box.addEventListener('wheel', (e) => {
        if (scrollable(e.target)) return;
        e.preventDefault();
        const now = performance.now();
        // One reel per gesture: trackpad momentum absorbed.
        if (now - wheelAt < 400) { if (now - wheelAt < 150) wheelAt = now; return; }
        wheelSum += e.deltaY;
        if (Math.abs(wheelSum) < 40) return;
        wheelAt = now;
        step(Math.sign(wheelSum));
        wheelSum = 0;
    }, { passive: false });
    let touchY = null;
    box.addEventListener('touchstart', (e) => { touchY = scrollable(e.target) || e.target === bar ? null : e.touches[0].clientY; }, { passive: true });
    box.addEventListener('touchend', (e) => {
        const moved = touchY === null ? 0 : touchY - e.changedTouches[0].clientY;
        touchY = null;
        if (Math.abs(moved) > 60) step(Math.sign(moved));
    });

    // Keyboard: Space/K pause, J/L seek, C comments.
    const shortcuts = { ' ': toggle, k: toggle, j: () => seekBy(-SEEK_STEP), l: () => seekBy(SEEK_STEP), c: () => toggleComments() };
    const keys = (e) => {
        const typing = e.target instanceof Element && e.target.matches('input:not([type="range"]), textarea');
        const run = shortcuts[e.key.toLowerCase()];
        if (!run || typing || e.ctrlKey || e.metaKey || e.altKey || FT.menu.isOpen()) return;
        run();
        e.preventDefault();
        e.stopImmediatePropagation();
    };
    addEventListener('keydown', keys, true);
    addEventListener('pagehide', leave);
    scope.dispose(() => {
        leave();
        preload.drop();
        comments.drop();
        reel = null;
        view = null;
        removeEventListener('pagehide', leave);
        removeEventListener('keydown', keys, true);
    });

    return {
        box,
        step,
        toggle,
        // Back: open layers first.
        back() {
            if (!about.hidden) { showAbout(false); return true; }
            if (comments.open) { toggleComments(false); return true; }
            return false;
        },
        start(body) {
            items = body.items;
            autoNext = body.autoNext;
            interval = body.intervalSeconds * 1000;
            show(0);
        },
    };
};

FT.register('shorts', {
    async render(root, params, scope) {
        // Long-video player closed.
        FT.player.close();
        const body = await FT.api.shorts({});
        if (!scope.live()) return;
        if (!body.enabled || !body.items.length) {
            root.replaceChildren(FT.empty('calm', FT.t(body.enabled ? 'shorts_none' : 'shorts_off'), body.enabled ? '' : FT.t('shorts_off_hint')));
            return;
        }
        view = stage(scope);
        root.replaceChildren(view.box);
        view.start(body);
    },
});

// Up/down: previous/next reel; OK on the stage: pause.
const watchKeys = FT.command.hook;
FT.command.hook = (name) => {
    if (FT.route.name !== 'shorts' || !view || FT.menu.isOpen()) return watchKeys(name);
    if (name === 'up' || name === 'down') { view.step(name === 'up' ? -1 : 1); return true; }
    if (name === 'back') return view.back();
    return false;
};
})();
