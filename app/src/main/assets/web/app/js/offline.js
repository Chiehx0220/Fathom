// Unreachable phone: screen substitute, manual recheck.
import { api } from './api.js';
import { button, notice, art as artImage } from './ui.js';
import { t, h, localCopy } from './util.js';
// Minimum busy display.
const MIN_BUSY_MS = 600;
/** @type {Intl.DateTimeFormatOptions} */
const CLOCK = { hourCycle: 'h23', hour: '2-digit', minute: '2-digit', second: '2-digit' };
// Art local copy; deferred: ui.js import cycle.
let lighthouse;
const art = () => (lighthouse ??= artImage('/lighthouse.svg', 696, 588));
queueMicrotask(() => {
    const image = art();
    localCopy(image.src).then((url) => { image.src = url; }, () => {});
});

const pause = (ms) => new Promise((done) => setTimeout(done, ms));
const status = () => {
    if (navigator.onLine === false) return t('offline_device');
    return t('offline_checked', { time: new Date().toLocaleTimeString(document.documentElement.lang, CLOCK) });
};

export const offline = (retry) => {
    const tag = h('span', { class: 'notice-net', role: 'status' }, status());
    let busy = false;
    const check = async () => {
        if (busy) return;
        busy = true;
        tag.textContent = t('offline_checking');
        const [up] = await Promise.all([api.reachable(), pause(MIN_BUSY_MS)]);
        busy = false;
        // Screen left mid-check.
        if (!tag.isConnected) return;
        if (up) retry();
        else tag.textContent = status();
    };
    const steps = [t('offline_step_server'), t('offline_step_network'), t('offline_step_address')];
    return notice(art(), h('div', { class: 'notice-info' }, tag,
        h('h1', {}, t('offline_title')),
        h('p', {}, t('offline_body')),
        h('ol', { class: 'notice-steps' }, steps.map((text) => h('li', {}, text))),
        h('div', { class: 'notice-acts' }, button(t('try_again'), 'refresh', check, 'primary', 'offline-retry'))));
};
