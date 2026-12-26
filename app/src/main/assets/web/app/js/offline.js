// Phone-unreachable state: `away` page-level singleton, `offline` view.
import { api } from './api.js';
import { handOver, snapshot } from './handover.js';
import { button, notice, art as artImage } from './ui.js';
import { t, h, localCopy, $ } from './util.js';
// Minimum busy display.
const MIN_BUSY_MS = 600;
/** @type {Intl.DateTimeFormatOptions} */
const CLOCK = { hourCycle: 'h23', hour: '2-digit', minute: '2-digit', second: '2-digit' };
// Blob-cached art; one element per view (DOM nodes are single-parent).
let artSrc = '/lighthouse.svg';
localCopy(artSrc).then((url) => { artSrc = url; }, () => {});
const art = () => artImage(artSrc, 696, 588);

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

// Page-level singleton; screens report only.
/** @type {HTMLElement | null} */
let shown = null;
/** @type {{ retry: () => void, focus: (button: Element | null) => void, outgoing: () => ReturnType<typeof snapshot> }} */
let wire;
export const away = {
    get shown() { return !!shown; },
    // Router-injected redraw, focus, outgoing page (no import cycle).
    bind(hooks) { wire = hooks; },
    show() {
        if (shown) return;
        const before = wire.outgoing();
        const page = h('div', { id: 'away' }, offline(() => {
            const notice = snapshot(page);
            away.clear();
            wire.retry();
            handOver(notice, $('#screen'));
        }));
        shown = page;
        $('#screen').hidden = true;
        $('#screen').after(page);
        wire.focus(page.querySelector('[data-key="offline-retry"]'));
        handOver(before, page);
    },
    clear() {
        if (!shown) return;
        shown.remove();
        shown = null;
        $('#screen').hidden = false;
    },
};
