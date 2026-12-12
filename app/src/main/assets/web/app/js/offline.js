// Unreachable phone: screen substitute, manual recheck.
import { FT } from './ft.js';
const h = FT.h;
// Minimum busy display.
const MIN_BUSY_MS = 600;
/** @type {Intl.DateTimeFormatOptions} */
const CLOCK = { hourCycle: 'h23', hour: '2-digit', minute: '2-digit', second: '2-digit' };
// Art preload (unfetchable offline).
const art = FT.art('/lighthouse.svg', 696, 588);

const pause = (ms) => new Promise((done) => setTimeout(done, ms));
const status = () => {
    if (navigator.onLine === false) return FT.t('offline_device');
    return FT.t('offline_checked', { time: new Date().toLocaleTimeString(document.documentElement.lang, CLOCK) });
};

FT.offline = (retry) => {
    const tag = h('span', { class: 'notice-net', role: 'status' }, status());
    let busy = false;
    const check = async () => {
        if (busy) return;
        busy = true;
        tag.textContent = FT.t('offline_checking');
        const [up] = await Promise.all([FT.api.reachable(), pause(MIN_BUSY_MS)]);
        busy = false;
        // Screen left mid-check.
        if (!tag.isConnected) return;
        if (up) retry();
        else tag.textContent = status();
    };
    const steps = [FT.t('offline_step_server'), FT.t('offline_step_network'), FT.t('offline_step_address')];
    return FT.notice(art, h('div', { class: 'notice-info' }, tag,
        h('h1', {}, FT.t('offline_title')),
        h('p', {}, FT.t('offline_body')),
        h('ol', { class: 'notice-steps' }, steps.map((text) => h('li', {}, text))),
        h('div', { class: 'notice-acts' }, FT.button(FT.t('try_again'), 'refresh', check, 'primary', 'offline-retry'))));
};
