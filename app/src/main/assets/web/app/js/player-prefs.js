// Persisted volume, mute, rate, autoplay.
import { P } from './player-state.js';
import { local } from './util.js';
const KEY = 'fathom-player';

const load = () => { try { return JSON.parse(local.get(KEY)) || {}; } catch (e) { return {}; } };
const store = (changes) => local.set(KEY, JSON.stringify({ ...load(), ...changes }));

P.prefs = {
    save: (media) => store({ volume: media.volume, muted: media.muted, rate: media.playbackRate }),
    restore(media) {
        const prefs = load();
        if (typeof prefs.volume === 'number') media.volume = prefs.volume;
        if (typeof prefs.muted === 'boolean') media.muted = prefs.muted;
        if (typeof prefs.rate === 'number') media.playbackRate = prefs.rate;
    },
    autoplay: () => load().autoplay !== false,
    setAutoplay: (on) => store({ autoplay: on }),
};
