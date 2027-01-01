// Persisted source per page: home (mix included), search.
import { enc, local, t } from './util.js';

const rawServices = (window.FATHOM_CONFIG?.services) || [[0, 'YouTube']];
export const services = rawServices.map(([id, name]) => ({ id, name }));
/** @type {number[]} */
let offeredIds = window.FATHOM_CONFIG?.offered || services.map((s) => s.id);
// Sources to pick from; the rest: links and saved items only.
export const offered = () => services.filter((s) => offeredIds.includes(s.id));

// Home `serviceId` of both sources (server: MIX_SOURCE_ID).
export const MIX = -1;
export const BILIBILI = 5;
const KEYS = { home: 'fathom-home-source', recommended: 'fathom-home-source', search: 'fathom-service' };

export const store = {
    // Picker entries of a page; none: nothing to choose.
    choices(page) {
        if (offered().length < 2 || !KEYS[page]) return [];
        return page === 'search' ? offered() : [{ id: MIX, name: t('source_mix') }, ...offered()];
    },
    // Source of a page: named by its address, else stored; home starts mixed, search on home's single source.
    source(page, /** @type {Record<string, string>} */ params = {}) {
        const ids = store.choices(page).map((service) => service.id);
        const named = parseInt(params.s, 10);
        if (ids.includes(named)) return named;
        const stored = parseInt(local.get(KEYS[page]), 10);
        if (ids.includes(stored)) return stored;
        if (!ids.length) return services[0].id;
        const home = page === 'search' ? store.source('home') : MIX;
        return ids.includes(home) ? home : services[0].id;
    },
    // False without a change.
    pick(page, id) {
        if (id === store.source(page) || !store.choices(page).some((s) => s.id === id)) return false;
        local.set(KEYS[page], String(id));
        return true;
    },
    // Phone-side change; true when the set differs.
    offer(ids) {
        if (!ids || String(ids) === String(offeredIds)) return false;
        offeredIds = ids;
        return true;
    },
    serviceName: (id) => (services.find((s) => s.id === id) || {}).name || '',
};

// Search address, source always named: shown source, picker and next query agree after going back.
export const searchHash = (q, source = store.source('search'), kind = 'videos') => '#/search?q=' + enc(q) + '&s=' + source
    + (kind !== 'videos' ? '&type=' + kind : '');

// Phone remote connected here (kept by remote layer).
export const remote = { active: false };
// Phone-local browser flag.
export const onPhone = () => ['localhost', '127.0.0.1', '[::1]'].includes(location.hostname);
