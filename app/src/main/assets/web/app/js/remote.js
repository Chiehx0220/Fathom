// Phone-remote endpoint: pairing, WebSocket commands, HTTP state reports; per-tab code (sessionStorage), takeover by newest tab.
import { P } from './player-state.js';
import { api } from './api.js';
import { player } from './player.js';
import { command, input } from './focus.js';
import { setSource, route, reload, forgetScreens } from './router.js';
import { layout } from './layout.js';
import { menu } from './menu.js';
import { link } from './ui.js';
import { searchHash, store, onPhone, remote } from './store.js';
import { $, h, icon, serviceOfUrl, toast, t, local, session } from './util.js';
import { events } from './events.js';
const KEY = 'server_play_release_code';
// Explicit disconnect; suppresses auto-pair until a manual connect.
const OPT_OUT = 'fathom_remote_opt_out';
/** @type {WebSocket | null} */
let socket = null;
let pairing = false;
let reportTimer = 0;
let idleTimer = 0;
let pointerIdleTimer = 0;
let pointerX = innerWidth / 2;
let pointerY = innerHeight / 2;

const code = () => session.get(KEY);
const setCode = (value) => (value ? session.set(KEY, value) : session.remove(KEY));
const optedOut = () => local.get(OPT_OUT) === '1';
const setOptOut = (value) => (value ? local.set(OPT_OUT, '1') : local.remove(OPT_OUT));

// ---- Layout suggestion ----

const LAYOUT_ASKED = 'fathom-remote-layout-asked';
// One-time suggestion of the shelf (tv) layout.
const suggestLayout = () => {
    if (layout.current() === 'tv' || local.get(LAYOUT_ASKED) === '1') return false;
    local.set(LAYOUT_ASKED, '1');
    const path = t('remote_layout_path');
    menu.confirm({
        title: t('remote_connected_toast'),
        lines: [t('remote_layout_body'), path],
        ok: t('remote_layout_switch'),
        decline: t('remote_layout_keep'),
        suggest: true,
        run: () => { layout.setMode('tv'); forgetScreens(); reload(); toast(t('remote_layout_switched')); },
        onDecline: () => toast(t('remote_layout_kept')),
    });
    return true;
};

// ---- Pointer and key hints ----

const HINTS = [['open_with', t('hint_move')], ['OK', t('open')], ['menu', t('options')], ['undo', t('hint_back')]];

const paintState = () => {
    const on = remote.active;
    const hints = $('#keyhints');
    hints.hidden = !on;
    if (on) {
        hints.replaceChildren(...HINTS.map(([key, label]) => h('span', {},
            h('span', { class: 'k' }, key.length > 2 ? icon(key) : key), label)));
    }
    if (!on) { clearTimeout(pointerIdleTimer); $('#vptr').hidden = true; }
};

// Key-hint idle fade; reset per command.
const wake = () => {
    const hints = $('#keyhints');
    hints.classList.remove('idle');
    clearTimeout(idleTimer);
    idleTimer = setTimeout(() => hints.classList.add('idle'), 4000);
};

// Pointer idle fade; reset per activity.
const showPointer = () => {
    const p = $('#vptr');
    p.hidden = false;
    p.classList.remove('idle');
    p.style.left = pointerX + 'px';
    p.style.top = pointerY + 'px';
    clearTimeout(pointerIdleTimer);
    pointerIdleTimer = setTimeout(() => p.classList.add('idle'), 2500);
};
const movePointer = (dx, dy) => {
    pointerX = Math.max(0, Math.min(innerWidth, pointerX + dx));
    pointerY = Math.max(0, Math.min(innerHeight, pointerY + dy));
    showPointer();
};
const clickPointer = () => {
    const p = $('#vptr');
    p.classList.add('press');
    setTimeout(() => p.classList.remove('press'), 150);
    const target = document.elementFromPoint(pointerX, pointerY);
    if (target && target !== p) /** @type {HTMLElement} */ (target).click();
};

// Phone commands

const KEYS = { up: 'up', down: 'down', left: 'left', right: 'right', ok: 'ok', menu: 'menu' };
const PAGES = { home: '#/home', subscriptions: '#/subscriptions', library: '#/library', history: '#/library?tab=history' };

const handle = (cmd) => {
    wake();
    if (cmd.startsWith('play_video_at:')) {
        // play_video_at:<seconds>:<url>
        const rest = cmd.slice('play_video_at:'.length);
        const split = rest.indexOf(':');
        const url = rest.slice(split + 1);
        // Empty seconds (live): NaN, no seek.
        if (!player.takeSent(url, parseFloat(rest.slice(0, split)))) location.hash = link.watch({ url, serviceId: serviceOfUrl(url) });
    } else if (cmd.startsWith('play_video:')) {
        const url = cmd.slice('play_video:'.length);
        location.hash = link.watch({ url, serviceId: serviceOfUrl(url) });
    } else if (cmd.startsWith('pointer_move:')) {
        const [dx, dy] = cmd.slice('pointer_move:'.length).split(',').map((n) => parseFloat(n) || 0);
        input('pointer');
        movePointer(dx, dy);
    } else if (cmd === 'pointer_click') {
        showPointer();
        clickPointer();
    } else if (cmd.startsWith('pointer_scroll:')) {
        scrollBy({ top: parseFloat(cmd.slice('pointer_scroll:'.length)) || 0, behavior: 'instant' });
    } else if (cmd === 'back') {
        command('back');
    } else if (cmd === 'play_pause') {
        player.toggle();
    } else if (cmd === 'forward') {
        player.seek(10);
    } else if (cmd === 'rewind') {
        player.seek(-10);
    } else if (cmd.startsWith('key:')) {
        const name = KEYS[cmd.slice('key:'.length)];
        if (name) command(name);
    } else if (cmd === 'chapter:next' || cmd === 'chapter:prev') {
        player.stepChapter(cmd === 'chapter:next' ? 1 : -1);
    } else if (cmd.startsWith('chapter:jump:')) {
        const index = parseInt(cmd.slice('chapter:jump:'.length), 10);
        if (!isNaN(index)) player.jumpChapter(index);
    } else if (cmd === 'skip') {
        player.skip();
    } else if (cmd.startsWith('search:')) {
        const query = cmd.slice('search:'.length).trim();
        if (query) location.hash = searchHash(query);
    } else if (cmd.startsWith('service:')) {
        setSource(route.name, parseInt(cmd.slice('service:'.length), 10));
    } else if (cmd.startsWith('goto:')) {
        // Whitelisted routes only.
        const target = PAGES[cmd.slice('goto:'.length)];
        if (target) location.hash = target;
    } else if (cmd.startsWith('seek_to:')) {
        player.seekTo(parseFloat(cmd.slice('seek_to:'.length)));
    } else if (cmd.startsWith('volume:')) {
        player.volume(parseFloat(cmd.slice('volume:'.length)) || 0);
    } else if (cmd.startsWith('quality:')) {
        player.setQuality(cmd.slice('quality:'.length));
    } else if (cmd.startsWith('rate:')) {
        player.setRate(cmd.slice('rate:'.length));
    } else if (cmd.startsWith('danmaku:')) {
        player.setDanmaku(cmd.endsWith(':1'));
    } else if (cmd === 'like' || cmd === 'dislike') {
        if (P.rating) P.rating.toggle(cmd);
    } else if (cmd === 'mute') {
        player.mute();
    } else if (cmd === 'fullscreen') {
        player.fullscreen();
    } else if (cmd === 'expand') {
        player.expand();
    }
    // Immediate report.
    if (!cmd.startsWith('pointer_')) setTimeout(report, 100);
};

// Phone reporting

const remoteFields = (lock) => {
    const snap = player.snapshot();
    const watching = route.name === 'watch' && snap.open;
    // Mini-player video controllable.
    const q = /** @type {any} */ (new URLSearchParams(/** @type {any} */ ({
        release_code: lock, watching: watching ? 1 : 0, mini: snap.open && !watching ? 1 : 0, fs: snap.fs ? 1 : 0,
        svc: store.source(route.name, route.params), svcs: store.choices(route.name).map((s) => s.id + ':' + s.name).join(','),
    })));
    if (snap.open) {
        q.set('title', snap.title);
        q.set('t', snap.t);
        q.set('d', snap.d);
        q.set('paused', snap.paused ? 1 : 0);
        q.set('vol', snap.vol);
        q.set('muted', snap.muted ? 1 : 0);
        if (snap.chapters.length) { q.set('chapters', JSON.stringify(snap.chapters)); q.set('chapi', snap.chapi); }
        if (snap.skip) q.set('skip', snap.skip);
        q.set('rate', snap.rate);
        if (P.rating) q.set('like', P.rating.state());
        if (snap.danmaku !== null) q.set('danmaku', snap.danmaku ? 1 : 0);
        if (snap.qualities.length) {
            q.set('qualities', JSON.stringify(snap.qualities));
            q.set('quality', snap.quality);
            q.set('qchosen', snap.qchosen);
        }
    }
    return Object.fromEntries(q);
};
const report = () => {
    const lock = code();
    if (lock) events.send('state ' + JSON.stringify(remoteFields(lock)));
};
P.on('player', (owner, media) => ['play', 'pause'].forEach((type) => media.addEventListener(type, report)));
P.on('release', () => setTimeout(report, 300));
// Phone-side release: end; re-pair on wake. No payload: reconnect.
events.on('released', (released) => { if (released) remote.end(); });

// Report cadence: 1 s playing, 5 s idle, 8 s hidden (< PAGE_ALIVE_MS).
const reportDelay = () => {
    const snap = player.snapshot();
    if (snap.open && !snap.paused) return 1000;
    return document.hidden ? 8000 : 5000;
};
const tick = () => {
    report();
    reportTimer = setTimeout(tick, reportDelay());
};
const restartReports = () => {
    clearTimeout(reportTimer);
    tick();
};

const connect = () => {
    if (socket) return;
    socket = new WebSocket('ws://' + location.host + '/remote');
    socket.onmessage = (event) => handle(String(event.data));
    socket.onclose = (event) => {
        socket = null;
        if (event.reason === 'taken_over') {
            remote.end();
            toast(t('remote_taken_over'));
            return;
        }
        // Retry while locked (server restart).
        setTimeout(() => { if (code()) connect(); }, 1500);
    };
    restartReports();
};

Object.assign(remote, {
    // takeover: replace holder; else busy.
    async pair({ silent = false, takeover = !silent } = {}) {
        if (!silent) setOptOut(false);
        if (pairing) return;
        pairing = true;
        try {
            const body = await api.sendLink({ id: '__connect_only__', release_code: code() || '', title: document.title, takeover: takeover ? 1 : 0 });
            if (body.status === 'success') {
                const fresh = !remote.active;
                setCode(body.release_code);
                remote.active = true;
                if (fresh) { paintState(); wake(); }
                connect();
                if (fresh && suggestLayout()) { /* dialog replaces the toast */ } else if (!silent) toast(t('remote_connected_toast'));
            } else if (body.status === 'busy') {
                // Busy: local session drop.
                if (remote.active) remote.end();
                if (!silent) toast(body.message || t('remote_other_device'));
            } else if (!silent) {
                toast(body.message || t('remote_could_not_connect'));
            }
        } catch (e) {
            if (!silent) toast(t(e.unreachable ? 'remote_unreachable' : 'remote_could_not_connect'));
        } finally {
            pairing = false;
        }
    },

    toggle() { if (remote.active) remote.release(); else remote.pair(); },

    // Local end with phone notify.
    async release() {
        setOptOut(true);
        const lock = code();
        if (lock) { try { await api.releaseLock(lock); } catch {} }
        remote.end();
    },

    // Lock reset: hide connection UI, stop reports.
    end() {
        setCode(null);
        remote.active = false;
        clearTimeout(reportTimer);
        reportTimer = 0;
        clearTimeout(idleTimer);
        if (socket) { const s = socket; socket = null; s.onclose = null; s.close(); }
        paintState();
    },

    // Auto-pair unless opted out or on phone.
    auto({ takeover = false } = {}) {
        if (optedOut() || onPhone()) return;
        remote.pair({ silent: true, takeover });
    },

    // Load: takeover pairing.
    resume() {
        if (code()) {
            remote.active = true;
            paintState();
            wake();
            // No auto-pair: socket reconnect for held lock.
            if (optedOut() || onPhone()) connect();
        }
        remote.auto({ takeover: true });
    },
});

// Wake reclaim; no-op while held.
document.addEventListener('visibilitychange', () => {
    if (document.hidden) return;
    remote.auto();
    if (remote.active) restartReports();
});
addEventListener('online', () => remote.auto());
addEventListener('hashchange', () => { if (remote.active) setTimeout(report, 300); });
