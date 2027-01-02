// Durations of tokens.css for scripted motion (ms).
export const PACE = { press: 80, fast: 150, mid: 250, nav: 400 };
// Easing token of the stylesheet.
export const ease = () => getComputedStyle(document.documentElement).getPropertyValue('--ease').trim() || 'ease';
