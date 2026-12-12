// Playback queue: play all, shuffle, loop; per tab (sessionStorage).
import { link, videoRow, sideList, button } from './ui.js';
import { session, pathIcon, t, h, icon, on } from './util.js';
const KEY = 'fathom-queue';
const LOOPS = ['off', 'all', 'one'];
// Material Shuffle / Repeat / RepeatOne paths.
const SHUFFLE = 'M10.59 9.17 5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z';
const REPEAT = 'M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z';
const REPEAT_ONE = REPEAT + 'M13 15V9h-1l-2 1v1h1.5v4H13z';
const LOOP_LOOK = {
    off: () => [t('queue_loop_off'), REPEAT],
    all: () => [t('queue_loop_all'), REPEAT],
    one: () => [t('queue_loop_one'), REPEAT_ONE],
};
const UPCOMING_ROWS = 20;
const KEEP = ['url', 'title', 'thumbnailUrl', 'channelName', 'channelId', 'serviceId', 'duration', 'viewCount', 'uploadDate', 'local'];

/** @type {any} */
let state = null;
try { state = JSON.parse(session.get(KEY)); } catch (e) { state = null; }
if (!state || !Array.isArray(state.items) || !Array.isArray(state.order)) state = null;

const save = () => {
    if (state) session.set(KEY, JSON.stringify(state)); else session.remove(KEY);
    dispatchEvent(new Event('fathom:queue'));
};

const shuffled = (list) => {
    const out = list.slice();
    for (let i = out.length - 1; i > 0; i--) {
        const j = Math.floor(Math.random() * (i + 1));
        [out[i], out[j]] = [out[j], out[i]];
    }
    return out;
};

const at = (pos) => (state && pos >= 0 && pos < state.order.length ? state.items[state.order[pos]] : null);

// Shuffle: `first`, then random; else list order from `first`.
const arrange = (count, first, shuffle) => {
    const all = [...Array(count).keys()];
    return shuffle ? { order: [first, ...shuffled(all.filter((i) => i !== first))], pos: 0 } : { order: all, pos: first };
};

const clip = (video) => Object.fromEntries(KEEP.filter((k) => video[k] !== undefined).map((k) => [k, video[k]]));

// Round icon control: label for assistive tech and hover.
const control = (key, label, glyph, press, state = '') => {
    const btn = button(label, null, press, `round ${state}`, key);
    btn.append(glyph);
    btn.title = label;
    return btn;
};

const step = (key, label, glyph, video) => {
    const btn = control(key, label, icon(glyph), () => { if (video) location.hash = link.watch(video); }, video ? '' : 'off');
    if (!video) btn.setAttribute('aria-disabled', 'true');
    return btn;
};

const toggle = (key, label, path, on, press) => {
    const btn = control(key, label, pathIcon(path), press, on ? 'on' : '');
    btn.setAttribute('aria-pressed', String(on));
    return btn;
};

const header = () => h('div', { class: 'queue-head' },
    h('h2', {}, t('queue')),
    h('span', { class: 'queue-place' }, t('queue_position', queue.position())),
    control('queue-close', t('queue_close'), icon('close'), () => queue.clear()));

const controls = () => {
    const loop = queue.loop();
    const [loopLabel, loopPath] = LOOP_LOOK[loop]();
    return h('div', { class: 'queue-bar' },
        step('queue-prev', t('queue_previous'), 'skip_previous', queue.previous()),
        step('queue-next', t('queue_next'), 'skip_next', queue.next()),
        toggle('queue-shuffle', t('queue_shuffle'), SHUFFLE, queue.shuffle(), () => queue.toggleShuffle()),
        toggle('queue-loop', loopLabel, loopPath, loop !== 'off', () => queue.setLoop(LOOPS[(LOOPS.indexOf(loop) + 1) % LOOPS.length])));
};

// Current video marked, then numbered upcoming.
const rows = () => {
    const { at: place } = /** @type {any} */ (queue.position());
    const videos = [queue.current(), ...queue.upcoming().slice(0, UPCOMING_ROWS)];
    return sideList(h('div', { class: 'list' }, videos.map((video, i) => {
        const row = videoRow(video, 'q:' + video.url);
        row.classList.toggle('now', !i);
        row.prepend(h('span', { class: 'queue-no' }, i ? String(place + i) : icon('play_arrow')));
        return row;
    })));
};

export const queue = {
    active: () => !!state && !!at(state.pos),
    loop: () => (state ? state.loop : 'off'),
    shuffle: () => !!state?.shuffle,
    position: () => (state ? { at: state.pos + 1, of: state.order.length } : null),

    // Start `videos` (url-deduped) at `from`.
    start(videos, { shuffle = false, from = 0 } = {}) {
        const seen = new Set();
        const items = videos.filter((v) => v?.url && !seen.has(v.url) && seen.add(v.url)).map(clip);
        if (!items.length) return;
        const first = Math.min(from, items.length - 1);
        state = { items, ...arrange(items.length, first, shuffle), loop: state ? state.loop : 'off', shuffle };
        save();
        location.hash = link.watch(items[first]);
    },

    // Position sync on watch open.
    visit(url) {
        if (!state) return;
        const pos = state.order.findIndex((i) => state.items[i].url === url);
        if (pos < 0 || pos === state.pos) return;
        state.pos = pos;
        save();
    },

    // Next video; null at unlooped end.
    next() {
        if (!state) return null;
        if (state.pos + 1 < state.order.length) return at(state.pos + 1);
        if (state.loop === 'all') return at(0);
        return null;
    },
    previous: () => (state?.pos > 0 ? at(state.pos - 1) : null),
    current: () => (state ? at(state.pos) : null),
    upcoming: () => (state ? state.order.slice(state.pos + 1).map((i) => state.items[i]) : []),

    setLoop(mode) {
        if (!state || !LOOPS.includes(mode)) return;
        state.loop = mode;
        save();
    },
    toggleShuffle() {
        if (!state) return;
        state.shuffle = !state.shuffle;
        Object.assign(state, arrange(state.items.length, state.order[state.pos], state.shuffle));
        save();
    },
    clear() {
        state = null;
        save();
    },

    // Watch-page card; empty without queue.
    panel() {
        const holder = h('div', { class: 'queue' });
        const paint = () => {
            if (!queue.active()) holder.replaceChildren();
            else holder.replaceChildren(h('div', { class: 'queue-card' }, header(), controls(), rows()));
        };
        paint();
        holder.stop = on('fathom:queue', paint);
        return holder;
    },

    // Play all / Shuffle buttons.
    buttons(getVideos) {
        return h('div', { class: 'btns queue-start' },
            button(t('play_all'), 'play_arrow', () => queue.start(getVideos()), 'primary', 'play-all'),
            button(t('queue_shuffle'), pathIcon(SHUFFLE), () => { const list = getVideos(); queue.start(list, { shuffle: true, from: Math.floor(Math.random() * list.length) }); }, '', 'shuffle-all'));
    },
};
