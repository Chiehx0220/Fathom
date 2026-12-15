// Phone settings mirror of /api/v1/settings; push, reconnect, tab-show reread.
import { api } from './api.js';
import { events } from './events.js';
import { t, on, toast } from './util.js';

/** @type {Record<string, any>} */
let values = {};

export const phone = {
    get: (field) => values[field],

    // Body adoption; 'fathom:phone' on change.
    adopt(body) {
        if (JSON.stringify(body) === JSON.stringify(values)) return;
        values = body;
        dispatchEvent(new Event('fathom:phone'));
    },

    send: (changes) => api.settings(changes).then((body) => { phone.adopt(body); return body; }),

    // Optimistic write; rollback and toast on failure.
    set(changes) {
        const before = values;
        phone.adopt({ ...values, ...changes });
        return phone.send(changes).catch((error) => {
            phone.adopt(before);
            toast(t('could_not_save'));
            throw error;
        });
    },

    // Refresh past the burst memo.
    sync() {
        api.fresh();
        return api.settings().then(phone.adopt).catch(() => {});
    },

    onChange: (handler) => on('fathom:phone', handler),

    // Settings topic (incl. reconnect), visibility.
    watch() {
        events.on('settings', () => { if (!document.hidden) phone.sync(); });
        document.addEventListener('visibilitychange', () => { if (!document.hidden) phone.sync(); });
        if (!document.hidden) phone.sync();
    },
};
