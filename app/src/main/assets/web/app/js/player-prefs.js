// Volume, mute, rate persistence; `startSpeed`: phone rule, else browser rate.
import { P } from './player-state.js';
import { local } from './util.js';
const KEY = 'fathom-player';

const load = () => { try { return JSON.parse(local.get(KEY)) || {}; } catch (e) { return {}; } };
const store = (changes) => local.set(KEY, JSON.stringify({ ...load(), ...changes }));

// On-screen video rate, kept across player rebuilds.
let current = { url: '', rate: 1 };

export const part = {
    save(media) {
        current.rate = media.playbackRate;
        store({ volume: media.volume, muted: media.muted, rate: media.playbackRate });
    },
    restore(media, info) {
        const prefs = load();
        if (typeof prefs.volume === 'number') media.volume = prefs.volume;
        if (typeof prefs.muted === 'boolean') media.muted = prefs.muted;
        const rate = info.url === current.url ? current.rate : info.playback?.startSpeed ?? prefs.rate;
        if (typeof rate === 'number') media.playbackRate = rate;
        current = { url: info.url, rate: media.playbackRate };
    },
};
P.prefs = part;
