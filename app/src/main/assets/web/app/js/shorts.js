// Shorts: queue and playback flow, keys, route; queue state and actions phone-side.
import { route } from './router.js';
import { shortsPool } from './shorts-pool.js';
import { shortsComments } from './shorts-comments.js';
import { shortsControls } from './shorts-controls.js';
import { shortsDetails } from './shorts-details.js';
import { shortsFeed } from './shorts-feed.js';
import { shortsSignals } from './shorts-signals.js';
import { api } from './api.js';
import { player } from './player.js';
import { command, focus } from './focus.js';
import { menu } from './menu.js';
import { register } from './screens.js';
import { button, empty, failure } from './ui.js';
import { icon, t, toast, h } from './util.js';

const MORE_WHEN_LEFT = 6;
const SEEK_STEP = 5;

/** @type {any} */
let view = null;
// Reel resumed on return.
/** @type {any} */
let lastId = null;

const stage = (scope) => {
    let items = [];
    let at = 0;
    /** @type {any} */
    let media = null;
    /** @type {any} */
    let reel = null; // { item, info, signals, events }
    let autoNext = false;
    let loop = true;
    let interval = 0;
    let speed = 1;
    let complete = 1;
    let fetching = false;

    const pool = shortsPool();
    const comments = shortsComments(scope, () => toggleComments(false));
    const controls = shortsControls({ media: () => media, onSeek: () => reel.signals.seeked() });
    const details = shortsDetails({ reel: () => reel, onComments: () => toggleComments(), onDrop: (event, message) => drop(event, message) });
    const feed = shortsFeed({
        onSettle: (index) => show(index),
        onStep: (delta) => step(delta),
        onTap: () => { if (!details.collapse()) controls.toggle(); },
        onDoubleTap: () => { if (details.like()) controls.mark('thumb_up'); },
        onHold: (on) => controls.boost(on),
    });
    const previous = button(t('shorts_prev'), icon('expand_more', 'up'), () => step(-1), 'round', 'reel-prev');
    const next = button(t('shorts_next'), 'expand_more', () => step(1), 'round', 'reel-next');
    const box = h('div', { class: 'reel' },
        h('div', { class: 'reel-view' },
            h('div', { class: 'reel-screen' }, feed.el, controls.spinner, controls.flash, controls.boostBadge, controls.unmute,
                h('div', { class: 'reel-top' }, controls.sound), details.text, controls.clock, controls.bar)),
        details.rail,
        comments.el,
        h('div', { class: 'reel-nav' }, previous, next));
    feed.wheel(box);

    const step = (delta) => show(at + delta);
    const edges = () => {
        previous.disabled = at === 0;
        next.disabled = at >= items.length - 1;
    };
    const refill = async () => {
        if (fetching || items.length - at > MORE_WHEN_LEFT) return;
        fetching = true;
        try {
            const body = await api.shorts({ more: 1 });
            const known = new Set(items.map((item) => item.id));
            items.push(...body.items.filter((item) => !known.has(item.id)));
            if (scope.live()) {
                feed.sync(items);
                edges();
            }
        } catch (e) { /* next swipe retries */ }
        fetching = false;
    };

    // Phone queue drop: advance; Undo restores both.
    const drop = (event, message) => {
        const gone = reel.item;
        const index = at;
        const failed = () => toast(t('could_not_save'));
        const restore = () => api.shortsEvent(gone.id, 'undo').then(() => { items.splice(index, 0, gone); show(index); }).catch(failed);
        reel.signals.dropped();
        api.shortsEvent(gone.id, event).then(() => {
            items.splice(index, 1);
            show(Math.min(index, items.length - 1));
            toast(message, { label: t('note_undo'), run: restore });
        }).catch(failed);
    };

    const toggleComments = (open = !comments.open) => {
        comments.open = open;
        box.classList.toggle('talking', open);
        details.commentsOpen(open);
        if (reel) comments.load(reel.item.url);
        // Keys: focus into panel, back to rail button.
        if (document.body.dataset.input === 'keys') focus.select(open ? comments.el.querySelector('[data-f]') : details.commentsButton, { reveal: true });
        // Advance deferred while open (phone sheet parity).
        if (!open && autoNext && media?.ended) step(1);
    };

    // Pooled element: last frame retained.
    const leave = () => {
        if (!reel || !media) return;
        reel.signals.left((media.currentTime || 0) * 1000, (media.duration || 0) * 1000);
        reel.events.abort();
        media.pause();
        media = null;
    };

    const tick = () => {
        const position = media.currentTime * 1000;
        const duration = isFinite(media.duration) ? media.duration * 1000 : 0;
        controls.position(position, duration);
        if (reel.signals.progress(position, duration, interval, comments.open)) step(1);
    };

    const place = (item, element) => {
        const slide = feed.slide(item);
        if (element.parentNode !== slide) slide.append(element);
    };
    const attach = (own, element) => {
        const listen = (type, run) => element.addEventListener(type, run, { signal: own.events.signal });
        media = element;
        media.loop = loop;
        media.muted = controls.muted;
        controls.speed(speed);
        if (media.currentTime) media.currentTime = 0;
        listen('playing', () => { own.signals.playing(); controls.buffering(false); });
        listen('waiting', () => controls.buffering(true));
        listen('timeupdate', tick);
        listen('ended', () => {
            own.signals.ended(element.duration * 1000);
            if (!autoNext) controls.mark('play_arrow', true);
            else if (!comments.open) step(1);
        });
        place(own.item, element);
        // Pooled element already loaded.
        if (element.readyState >= 3) controls.buffering(false);
        // NotAllowedError: autoplay refusal; others: viewer pause while loading.
        element.play().catch((error) => {
            if (reel !== own || error?.name !== 'NotAllowedError') return;
            controls.refused();
            element.play().catch(() => {});
        });
    };
    // Previous, current, next pooled; next buffered in its slide.
    const preloadAround = () => {
        const near = [items[at - 1], items[at], items[at + 1]];
        pool.keep(near.filter(Boolean).map((item) => item.id));
        const ahead = near[2];
        if (ahead) pool.player(ahead.id).then((element) => { if (scope.live() && items.includes(ahead) && items[at] !== ahead) place(ahead, element); }, () => {});
        pool.warm(items.slice(at + 1));
    };

    async function show(index) {
        if (index < 0 || index >= items.length) return;
        leave();
        at = index;
        const item = items[at];
        const own = { item, info: null, events: new AbortController() };
        const current = () => reel === own && scope.live();
        own.signals = shortsSignals(item.id, current, complete);
        reel = own;
        lastId = item.id;
        // Skipped reels released at once.
        pool.keep([items[at - 1], item, items[at + 1]].filter(Boolean).map((near) => near.id));
        feed.select(items, at);
        const slide = feed.slide(item);
        slide.querySelector('.reel-error')?.remove();
        controls.reset();
        details.reset(item);
        edges();
        comments.load(item.url);
        refill();
        try {
            own.info = await pool.detail(item.id);
            if (!current()) return;
            details.describe(own.info);
            const element = await pool.player(item.id);
            if (!current()) return;
            attach(own, element);
            api.shortsEvent(item.id, 'state').then((state) => { if (current()) details.paint(state); }).catch(() => {});
            own.signals.shown();
            preloadAround();
        } catch (error) {
            if (!current()) return;
            controls.buffering(false);
            slide.append(h('div', { class: 'reel-error' }, failure(error, () => show(at))));
        }
    }

    // Space/K pause, J/L seek, M mute, C comments.
    const shortcuts = {
        ' ': controls.toggle, k: controls.toggle, m: controls.toggleMute, c: () => toggleComments(),
        j: () => controls.seekBy(-SEEK_STEP), l: () => controls.seekBy(SEEK_STEP),
    };
    const keys = (e) => {
        const typing = e.target instanceof Element && e.target.matches('input:not([type="range"]), textarea');
        const run = shortcuts[e.key.toLowerCase()];
        if (!run || typing || e.ctrlKey || e.metaKey || e.altKey || menu.isOpen()) return;
        run();
        e.preventDefault();
        e.stopImmediatePropagation();
    };
    // Hidden tab: pause; resume if playing.
    let heldByTab = false;
    const visibility = () => {
        if (document.hidden) {
            heldByTab = !!media && !media.paused;
            if (heldByTab) media.pause();
        } else if (heldByTab) {
            heldByTab = false;
            media?.play().catch(() => {});
        }
    };
    addEventListener('keydown', keys, true);
    addEventListener('pagehide', leave);
    document.addEventListener('visibilitychange', visibility);
    scope.dispose(() => {
        leave();
        pool.keep([]);
        comments.drop();
        reel = null;
        view = null;
        removeEventListener('pagehide', leave);
        document.removeEventListener('visibilitychange', visibility);
        removeEventListener('keydown', keys, true);
    });

    return {
        box,
        step,
        // Back: open layers first.
        back() {
            if (details.collapse()) return true;
            if (!comments.open) return false;
            toggleComments(false);
            return true;
        },
        start(body) {
            items = body.items;
            autoNext = body.autoNext;
            loop = body.loop;
            interval = body.intervalSeconds * 1000;
            speed = body.playbackSpeed || 1;
            complete = body.completeFraction;
            controls.boostSpeed(body.boostSpeed);
            show(Math.max(0, items.findIndex((item) => item.id === lastId)));
        },
    };
};

register('shorts', {
    async render(root, params, scope) {
        // Long-video player closed.
        player.close();
        const body = await api.shorts({});
        if (!scope.live()) return;
        if (!body.enabled || !body.items.length) {
            root.replaceChildren(empty('calm', t(body.enabled ? 'shorts_none' : 'shorts_off'), body.enabled ? '' : t('shorts_off_hint')));
            return;
        }
        view = stage(scope);
        root.replaceChildren(view.box);
        view.start(body);
    },
});

// Up/down: previous/next reel; Back: open layers.
const watchKeys = command.hook;
command.hook = (name) => {
    if (route.name !== 'shorts' || !view || menu.isOpen()) return watchKeys?.(name);
    if (name === 'up' || name === 'down') { view.step(name === 'up' ? -1 : 1); return true; }
    if (name === 'back') return view.back();
    return false;
};
