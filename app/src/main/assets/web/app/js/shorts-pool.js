// Shorts: stream detail cache, media element pool (previous, current, next; phone preload parity).
import { api } from './api.js';
import { P } from './player-state.js';
const DETAIL_AHEAD = 2;

const release = (element) => {
    element.removeAttribute('src');
    element.remove();
};

export const shortsPool = () => {
    const details = new Map();
    const players = new Map();
    const detail = (id) => {
        if (!details.has(id)) details.set(id, api.shortsPlay(id).catch((error) => { details.delete(id); throw error; }));
        return details.get(id);
    };
    const build = async (id) => {
        const element = await P.build.media(await P.stream.plan(await detail(id), 0, false));
        element.preload = 'auto';
        element.muted = true;
        // Poster until first frame.
        element.addEventListener('loadeddata', () => element.classList.add('ready'), { once: true });
        return element;
    };
    // Others released; empty list: all.
    const keep = (ids) => {
        players.forEach((made, id) => {
            if (ids.includes(id)) return;
            players.delete(id);
            made.then(release, () => {});
        });
    };
    return {
        detail,
        keep,
        player(id) {
            if (!players.has(id)) {
                const made = build(id);
                made.catch(() => { if (players.get(id) === made) players.delete(id); });
                players.set(id, made);
            }
            return players.get(id);
        },
        warm(items) { items.slice(0, DETAIL_AHEAD).forEach((item) => { detail(item.id).catch(() => {}); }); },
    };
};
