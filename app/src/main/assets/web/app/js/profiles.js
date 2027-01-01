// Profile menu; switch restarts app (cover until reconnect).
import { renderTop } from './topbar.js';
import { api } from './api.js';
import { events } from './events.js';
import { offline } from './offline.js';
import { menu } from './menu.js';
import { focus } from './focus.js';
import { t, toast, h, sleep } from './util.js';
import { loader } from './loader.js';
const POLL_MS = 1000;
const POLL_TIMEOUT_MS = 3000;
// Old profile without switching: rollback.
const SETTLE_MS = 4000;
const GIVE_UP_MS = 90000;
const refusal = (reason) => {
    if (reason === 'car_connected') return t('profile_refused_car');
    if (reason === 'sync_running') return t('profile_refused_sync');
    if (reason === 'backup_running') return t('profile_refused_backup');
    return t('profile_switch_failed');
};

let list = [];
let running = '';
let shown = true;
/** @type {any} */
let cover = null;

const initial = (name) => Array.from(name.trim())[0] || '?';

// Contrast text colour.
const textOn = (hex) => {
    const [r, g, b] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
    return 0.299 * r + 0.587 * g + 0.114 * b > 160 ? '#111' : '#fff';
};

const avatar = (profile) => h('span', { class: 'pavatar', style: profile.color ? `--pa:${profile.color};--pc:${textOn(profile.color)}` : '' }, profile.emoji || initial(profile.name).toUpperCase());

const current = () => list.find((profile) => profile.id === running) || list[0];

const timeout = (promise) => Promise.race([promise, new Promise((_, reject) => setTimeout(() => reject(new Error('timeout')), POLL_TIMEOUT_MS))]);

// ---- Cover ----

const show = (...content) => {
    if (!cover) {
        cover = h('div', { class: 'switching', role: 'alertdialog', 'aria-live': 'polite' });
        document.body.append(cover);
        focus.trap(cover);
    }
    cover.replaceChildren(...content);
};

const hide = () => {
    if (!cover) return;
    cover.remove();
    cover = null;
    focus.trap(null);
    focus.clear();
};

const lost = () => {
    const view = offline(() => location.reload());
    show(view);
    focus.select(view.querySelector('[data-key="offline-retry"]'));
};

// Old-profile state drop.
const arrived = () => {
    api.forget();
    profiles.reopen();
};

const wait = async (target, from) => {
    const started = Date.now();
    while (Date.now() - started < GIVE_UP_MS) {
        await sleep(POLL_MS);
        const body = await timeout(api.profiles()).catch(() => null);
        if (!body) continue;
        if (body.running === target.id) return arrived();
        if (!body.switching && body.running === from && Date.now() - started > SETTLE_MS) {
            hide();
            toast(t('profile_switch_failed'));
            return;
        }
    }
    lost();
};

const switchTo = async (target) => {
    const from = running;
    show(loader(), h('strong', {}, t('profile_switching', { name: target.name })), h('p', { class: 'hint' }, t('profile_switching_hint')));
    let body;
    try {
        body = await api.profiles(target.id);
    } catch (e) {
        hide();
        toast(t('profile_switch_failed'));
        return;
    }
    if (body.refused) {
        hide();
        toast(refusal(body.refused));
        return;
    }
    wait(target, from);
};

// ---- Top bar ----

const choose = (anchor) => {
    menu.open(list.map((profile) => ({
        lead: avatar(profile), label: profile.name, on: profile.id === running, run: () => { if (profile.id !== running) switchTo(profile); },
    })), { title: t('profile_menu_title'), anchor });
};

export const profiles = {
    reopen() {
        location.hash = '#/home';
        location.reload();
    },

    button() {
        if (!shown || !list.length) return null;
        return h('button', { type: 'button', class: 'rbtn pbtn', 'aria-label': t('profile_switch'), data: { f: '', key: 'profile' }, onclick: (e) => choose(e.currentTarget) }, avatar(current()));
    },

    // Anchor-less: centred.
    open() { if (list.length) choose(document.querySelector('#top .pbtn')); },

    async load() {
        try {
            const body = await api.profiles();
            list = body.profiles;
            running = body.running;
            shown = body.showInTopBar !== false;
        } catch (e) {
            list = [];
        }
        renderTop();
    },
};

// Profile list / top-bar setting changes.
document.addEventListener('visibilitychange', () => { if (!document.hidden && !cover) profiles.load(); });
for (const topic of ['profiles', 'settings']) events.on(topic, () => { if (!document.hidden && !cover) profiles.load(); });
