// Deep Flow mirror; phone owns state/timer; pushed, polled only as fallback.
import { renderTop } from './router.js';
import { api } from './api.js';
import { events } from './events.js';
import { t, on } from './util.js';
const SYNC_MS = 3000;
const SVG = 'http://www.w3.org/2000/svg';
// Material "visibility_off" path (absent from subset icon font).
const EYE_OFF = 'M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z';

let state = { active: false, endsAt: 0 };

const sameDay = (a, b) => new Date(a).toDateString() === new Date(b).toDateString();

export const deepFlow = {
    get active() { return state.active; },

    icon() {
        const svg = document.createElementNS(SVG, 'svg');
        svg.setAttribute('viewBox', '0 0 24 24');
        svg.setAttribute('width', '20');
        svg.setAttribute('height', '20');
        svg.setAttribute('aria-hidden', 'true');
        const path = document.createElementNS(SVG, 'path');
        path.setAttribute('d', EYE_OFF);
        path.setAttribute('fill', 'currentColor');
        svg.append(path);
        return svg;
    },

    // Localized end time; empty when off.
    status() {
        if (!state.active) return '';
        if (!state.endsAt) return t('deep_flow_until_off');
        const at = new Date(state.endsAt);
        const time = sameDay(state.endsAt, Date.now())
            ? at.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
            : at.toLocaleString([], { weekday: 'short', hour: 'numeric', minute: '2-digit' });
        return t('deep_flow_until', { time });
    },

    // Applies /api/v1/settings; top bar redraws on active change; 'fathom:deepflow' on active/end-time change.
    adopt(body) {
        const next = { active: !!body.deepFlow, endsAt: body.deepFlowEndsAt || 0 };
        const shown = state.active !== next.active;
        const moved = shown || state.endsAt !== next.endsAt;
        state = next;
        if (shown) renderTop();
        if (moved) dispatchEvent(new Event('fathom:deepflow'));
    },

    set: (on) => api.settings({ deepFlow: on }).then((body) => { deepFlow.adopt(body); return body; }),

    sync: () => api.settings().then(deepFlow.adopt).catch(() => {}),

    onChange: (handler) => on('fathom:deepflow', handler),

    // Sync: settings topic, visibility; polling only without push.
    watch() {
        /** @type {number | null} */
        let timer = null;
        const start = () => {
            if (timer) return;
            deepFlow.sync();
            timer = setInterval(() => { if (!events.connected()) deepFlow.sync(); }, SYNC_MS);
        };
        events.on('settings', () => { if (!document.hidden) deepFlow.sync(); });
        const stop = () => { clearInterval(timer ?? undefined); timer = null; };
        document.addEventListener('visibilitychange', () => (document.hidden ? stop() : start()));
        if (!document.hidden) start();
    },
};
