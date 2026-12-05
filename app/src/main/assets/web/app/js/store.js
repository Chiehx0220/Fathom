// Persisted: chosen source.
(() => {

const services = (window.FT_CONFIG && window.FT_CONFIG.services) || [[0, 'YouTube']];
FT.services = services.map(([id, name]) => ({ id, name }));

FT.store = {
    service: (() => {
        const stored = parseInt(FT.local.get('fathom-service'), 10);
        return FT.services.some((s) => s.id === stored) ? stored : FT.services[0].id;
    })(),
    setService(id) {
        if (!FT.services.some((s) => s.id === id)) return;
        FT.store.service = id;
        FT.local.set('fathom-service', String(id));
    },
    serviceName: (id) => (FT.services.find((s) => s.id === id) || {}).name || '',
};

// Phone remote connected here (kept by remote layer).
FT.remote = { active: false };
// Phone-local browser flag.
FT.onPhone = () => ['localhost', '127.0.0.1', '[::1]'].includes(location.hostname);
})();
