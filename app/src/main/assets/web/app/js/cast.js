// Cast menu: DLNA via phone, Continue on phone (skin button, watch page).
import { api } from './api.js';
import { player } from './player.js';
import { focus } from './focus.js';
import { menu } from './menu.js';
import { onPhone } from './store.js';
import { $, t, toast, h, icon } from './util.js';
const POLL_MS = 2000;

const row = (glyph, label, key, run, on) => h('button', {
    type: 'button', class: 'menu-item' + (on ? ' on' : ''), data: { f: '', key }, onclick: run,
}, icon(glyph, on ? 'fill' : ''), label);

const start = async (info, device) => {
    menu.close();
    toast(t('cast_connecting', { name: device.name }));
    const now = player.snapshot();
    try {
        await api.castStart(device.usn, info.url, now.t, info.title);
        if (!now.paused) player.toggle();
        toast(t('cast_started', { name: device.name }));
    } catch (e) { toast(t('cast_failed')); }
};

const toPhone = async (info) => {
    menu.close();
    const wasPlaying = !player.snapshot().paused;
    if (wasPlaying) player.toggle();
    const now = player.snapshot();
    let outcome;
    try { outcome = await api.handoff(info.url, now.t, now.d, info.title); } catch (e) { toast(t('action_failed')); }
    if (outcome === 'opened') toast(t('handoff_sent'));
    else {
        if (wasPlaying) player.toggle();
        if (outcome) toast(t(outcome === 'notified' ? 'handoff_notified' : 'handoff_unreachable'));
    }
};

export const cast = {
    // info: video (url, title).
    open(info) {
        const body = h('div', { class: 'cast-list' });
        let shown = '';
        const paint = (state) => {
            const sig = JSON.stringify(state);
            if (sig === shown) return;
            shown = sig;
            const rows = state.devices.map((d) => row('cast', d.name, 'cast-' + d.usn, () => start(info, d), state.casting === d.usn));
            if (!rows.length) rows.push(h('div', { class: 'menu-title' }, t(state.discovering ? 'cast_searching' : 'cast_none')));
            if (state.casting) rows.push(row('close', t('cast_stop'), 'cast-stop', () => { menu.close(); api.castStop().catch(() => {}); }));
            if (!onPhone()) rows.push(row('play_circle', t('continue_on_phone'), 'cast-phone', () => toPhone(info)));
            // Initial focus: current device row, else first.
            const kept = focus.el && body.contains(focus.el) ? focus.el.dataset.key : '';
            body.replaceChildren(...rows);
            const same = kept.startsWith('cast-') && !['cast-phone', 'cast-stop'].includes(kept) ? $('[data-key="' + CSS.escape(kept) + '"]', body) : null;
            focus.select(same || $('[data-f]', body));
        };
        const poll = async (scan) => {
            try { paint(await api.castDevices(scan)); } catch (e) { paint({ devices: [], discovering: false, casting: null }); }
            if (body.isConnected) setTimeout(() => poll(false), POLL_MS);
        };
        paint({ devices: [], discovering: true, casting: null });
        menu.panel(t('cast_to'), body);
        poll(true);
    },
};
