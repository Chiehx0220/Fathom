// Persisted: chosen source.
import { local } from './util.js';

const rawServices = (window.FATHOM_CONFIG?.services) || [[0, 'YouTube']];
export const services = rawServices.map(([id, name]) => ({ id, name }));

export const store = {
    service: (() => {
        const stored = parseInt(local.get('fathom-service'), 10);
        return services.some((s) => s.id === stored) ? stored : services[0].id;
    })(),
    setService(id) {
        if (!services.some((s) => s.id === id)) return;
        store.service = id;
        local.set('fathom-service', String(id));
    },
    serviceName: (id) => (services.find((s) => s.id === id) || {}).name || '',
};

// Phone remote connected here (kept by remote layer).
export const remote = { active: false };
// Phone-local browser flag.
export const onPhone = () => ['localhost', '127.0.0.1', '[::1]'].includes(location.hostname);
