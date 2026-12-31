// Shorts: playback chrome over the video (seek, sound, pause mark, buffering).
import { button } from './ui.js';
import { loader } from './loader.js';
import { local, t, h, icon, duration } from './util.js';
const MUTE_KEY = 'ft.shortsMuted';

// media(): element on screen or null; onSeek(): viewer seek.
export const shortsControls = ({ media, onSeek }) => {
    const bar = h('input', { type: 'range', class: 'reel-seek', min: 0, max: 1000, value: 0, 'aria-label': t('shorts_seek') });
    const clock = h('div', { class: 'reel-time', hidden: true });
    const flash = h('div', { class: 'reel-flash', 'aria-hidden': 'true' });
    const boostText = h('span');
    const boostBadge = h('div', { class: 'reel-boost', 'aria-hidden': 'true' }, icon('fast_forward'), boostText);
    const spinner = h('div', { class: 'reel-spin' }, loader({ contained: true }));
    const unmute = h('button', { type: 'button', class: 'pill on reel-unmute', hidden: true }, icon('volume_off'), t('shorts_unmute'));
    const sound = button(t('shorts_mute'), 'volume_up', () => setMuted(!muted), 'round reel-glass', 'reel-sound');
    let muted = false;
    let scrubbing = false;
    // Phone rate; press-and-hold boost.
    let base = 1;
    let fast = 1;
    let boosted = false;
    const rate = () => {
        const element = media();
        if (element) element.playbackRate = boosted ? fast : base;
        boostBadge.classList.toggle('on', boosted);
    };

    const fill = (fraction) => {
        bar.value = Math.round(fraction * 1000);
        bar.style.setProperty('--at', fraction * 100 + '%');
    };
    const scrub = (on) => {
        scrubbing = on;
        clock.hidden = !on;
    };
    const seekTo = (seconds) => {
        const element = media();
        if (!element || !isFinite(element.duration)) return false;
        onSeek();
        element.currentTime = Math.max(0, Math.min(element.duration - 0.1, seconds));
        fill(element.currentTime / element.duration);
        return true;
    };
    bar.addEventListener('input', () => {
        const element = media();
        if (!element || !seekTo((bar.value / 1000) * element.duration)) return;
        scrub(true);
        clock.textContent = `${duration(element.currentTime)} / ${duration(element.duration)}`;
    });
    bar.addEventListener('change', () => scrub(false));

    // held: icon stays (paused).
    const mark = (glyph, held) => {
        flash.replaceChildren(icon(glyph));
        flash.classList.remove('go', 'held');
        void flash.offsetWidth;
        flash.classList.add(held ? 'held' : 'go');
    };
    const setMuted = (on, remember = true) => {
        muted = on;
        if (remember) local.set(MUTE_KEY, on ? '1' : '0');
        const element = media();
        if (element) {
            element.muted = on;
            if (!on) element.play().catch(() => {});
        }
        unmute.hidden = true;
        sound.replaceChildren(icon(on ? 'volume_off' : 'volume_up'));
        sound.setAttribute('aria-label', t(on ? 'shorts_unmute_button' : 'shorts_mute'));
    };
    unmute.addEventListener('click', () => setMuted(false));
    setMuted(local.get(MUTE_KEY) === '1', false);

    return {
        bar,
        clock,
        flash,
        boostBadge,
        spinner,
        unmute,
        sound,
        mark,
        get muted() { return muted; },
        toggleMute: () => setMuted(!muted),
        // Autoplay refusal: muted start, unmute offer; preference unchanged.
        refused() {
            setMuted(true, false);
            unmute.hidden = false;
        },
        toggle() {
            const element = media();
            if (!element) return;
            const resume = element.paused;
            if (resume) element.play().catch(() => {}); else element.pause();
            mark('play_arrow', !resume);
        },
        speed(value) { base = value > 0 ? value : 1; rate(); },
        boostSpeed(value) { fast = value; boostText.textContent = `${value}×`; },
        boost(on) { boosted = on; rate(); },
        seekBy: (seconds) => seekTo((media()?.currentTime || 0) + seconds),
        buffering(on) { spinner.hidden = !on; },
        position(position, duration) { if (!scrubbing && duration) fill(position / duration); },
        reset() {
            scrub(false);
            boosted = false;
            boostBadge.classList.remove('on');
            fill(0);
            flash.classList.remove('go', 'held');
            unmute.hidden = true;
            spinner.hidden = false;
        },
    };
};
