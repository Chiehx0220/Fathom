// Playback queue: play all, shuffle, loop; per tab (sessionStorage).
(() => {
const h = FT.h;
const KEY = 'fathom-queue';
const LOOPS = ['off', 'all', 'one'];
// Material Shuffle / Repeat / RepeatOne paths.
const SHUFFLE = 'M10.59 9.17 5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z';
const REPEAT = 'M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z';
const REPEAT_ONE = REPEAT + 'M13 15V9h-1l-2 1v1h1.5v4H13z';
const LOOP_LOOK = {
    off: () => [FT.t('queue_loop_off'), REPEAT],
    all: () => [FT.t('queue_loop_all'), REPEAT],
    one: () => [FT.t('queue_loop_one'), REPEAT_ONE],
};
const UPCOMING_ROWS = 20;
const KEEP = ['url', 'title', 'thumbnailUrl', 'channelName', 'channelId', 'serviceId', 'duration', 'viewCount', 'uploadDate', 'local'];

let state = null;
try { state = JSON.parse(sessionStorage.getItem(KEY)); } catch (e) { state = null; }
if (!state || !Array.isArray(state.items) || !Array.isArray(state.order)) state = null;

const save = () => {
    try { if (state) sessionStorage.setItem(KEY, JSON.stringify(state)); else sessionStorage.removeItem(KEY); } catch (e) {}
    dispatchEvent(new Event('ft:queue'));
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
    const btn = FT.button(label, null, press, `round ${state}`, key);
    btn.append(glyph);
    btn.title = label;
    return btn;
};

const step = (key, label, icon, video) => {
    const btn = control(key, label, FT.icon(icon), () => { if (video) location.hash = FT.link.watch(video); }, video ? '' : 'off');
    if (!video) btn.setAttribute('aria-disabled', 'true');
    return btn;
};

const toggle = (key, label, path, on, press) => {
    const btn = control(key, label, FT.pathIcon(path), press, on ? 'on' : '');
    btn.setAttribute('aria-pressed', String(on));
    return btn;
};

const header = () => h('div', { class: 'queue-head' },
    h('h2', {}, FT.t('queue')),
    h('span', { class: 'queue-place' }, FT.t('queue_position', FT.queue.position())),
    control('queue-close', FT.t('queue_close'), FT.icon('close'), () => FT.queue.clear()));

const controls = () => {
    const loop = FT.queue.loop();
    const [loopLabel, loopPath] = LOOP_LOOK[loop]();
    return h('div', { class: 'queue-bar' },
        step('queue-prev', FT.t('queue_previous'), 'skip_previous', FT.queue.previous()),
        step('queue-next', FT.t('queue_next'), 'skip_next', FT.queue.next()),
        toggle('queue-shuffle', FT.t('queue_shuffle'), SHUFFLE, FT.queue.shuffle(), () => FT.queue.toggleShuffle()),
        toggle('queue-loop', loopLabel, loopPath, loop !== 'off', () => FT.queue.setLoop(LOOPS[(LOOPS.indexOf(loop) + 1) % LOOPS.length])));
};

// Current video marked, then numbered upcoming.
const rows = () => {
    const { at: place } = FT.queue.position();
    const videos = [FT.queue.current(), ...FT.queue.upcoming().slice(0, UPCOMING_ROWS)];
    return FT.sideList(h('div', { class: 'list' }, videos.map((video, i) => {
        const row = FT.videoRow(video, 'q:' + video.url);
        row.classList.toggle('now', !i);
        row.prepend(h('span', { class: 'queue-no' }, i ? String(place + i) : FT.icon('play_arrow')));
        return row;
    })));
};

FT.queue = {
    active: () => !!state && !!at(state.pos),
    loop: () => (state ? state.loop : 'off'),
    shuffle: () => !!state && state.shuffle,
    position: () => (state ? { at: state.pos + 1, of: state.order.length } : null),

    // Start `videos` (url-deduped) at `from`.
    start(videos, { shuffle = false, from = 0 } = {}) {
        const seen = new Set();
        const items = videos.filter((v) => v && v.url && !seen.has(v.url) && seen.add(v.url)).map(clip);
        if (!items.length) return;
        const first = Math.min(from, items.length - 1);
        state = { items, ...arrange(items.length, first, shuffle), loop: state ? state.loop : 'off', shuffle };
        save();
        location.hash = FT.link.watch(items[first]);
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
    previous: () => (state && state.pos > 0 ? at(state.pos - 1) : null),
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
            if (!FT.queue.active()) holder.replaceChildren();
            else holder.replaceChildren(h('div', { class: 'queue-card' }, header(), controls(), rows()));
        };
        paint();
        holder.stop = FT.on('ft:queue', paint);
        return holder;
    },

    // Play all / Shuffle buttons.
    buttons(getVideos) {
        return h('div', { class: 'btns queue-start' },
            FT.button(FT.t('play_all'), 'play_arrow', () => FT.queue.start(getVideos()), 'primary', 'play-all'),
            FT.button(FT.t('queue_shuffle'), FT.pathIcon(SHUFFLE), () => { const list = getVideos(); FT.queue.start(list, { shuffle: true, from: Math.floor(Math.random() * list.length) }); }, '', 'shuffle-all'));
    },
};
})();
