// Persisted volume, mute, rate, autoplay.
import { FT } from './ft.js';
const KEY = 'fathom-player';

const load = () => { try { return JSON.parse(FT.local.get(KEY)) || {}; } catch (e) { return {}; } };
const store = (changes) => FT.local.set(KEY, JSON.stringify({ ...load(), ...changes }));

FT.playerCore.prefs = {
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
