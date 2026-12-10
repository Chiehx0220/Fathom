// Shorts: stream detail cache, next reel buffered off screen (phone preload parity).
(() => {
const P = FT.playerCore;
const AHEAD = 2;

FT.shorts.release = (element) => {
    element.removeAttribute('src');
    element.remove();
};

FT.shorts.preload = () => {
    const holder = FT.h('div', { class: 'reel-ahead', hidden: true });
    const details = new Map();
    let ahead = null;
    const detail = (id) => {
        if (!details.has(id)) details.set(id, FT.api.shortsPlay(id).catch((error) => { details.delete(id); throw error; }));
        return details.get(id);
    };
    const build = async (id) => P.build.media(await P.stream.plan(await detail(id), 0, false));
    const drop = () => {
        if (ahead) ahead.element.then(FT.shorts.release, () => {});
        ahead = null;
    };
    return {
        holder,
        detail,
        drop,
        // Buffered element, else a fresh one.
        take(id) {
            if (!ahead || ahead.id !== id) return build(id);
            const { element } = ahead;
            ahead = null;
            return element.catch(() => build(id));
        },
        prefetch(upcoming) {
            upcoming.slice(0, AHEAD).forEach((item) => { detail(item.id).catch(() => {}); });
            const next = upcoming[0];
            if (!next || (ahead && ahead.id === next.id)) return;
            drop();
            const own = { id: next.id };
            ahead = own;
            own.element = build(next.id).then((element) => {
                element.preload = 'auto';
                element.muted = true;
                if (ahead === own) holder.append(element);
                return element;
            });
            own.element.catch(() => { if (ahead === own) ahead = null; });
        },
    };
};
})();
