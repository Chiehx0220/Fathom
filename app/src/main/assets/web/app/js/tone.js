// Poster edge colour: bright edge: lit half, dark text; else darkened strip, white text.
import { cardThumb } from './util.js';

const WIDTH = 32;
const HEIGHT = 18;
const STRIP = 3;
// Dark-text luminance threshold.
const BRIGHT = 0.3;
// Brightest channel cap: white text contrast.
const PEAK = 56;

const linear = (v) => (v <= 10 ? v / 3294.6 : ((v / 255 + 0.055) / 1.055) ** 2.4);

/** @param {number[]} colour */
const luminance = ([r, g, b]) => 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b);
/** @param {number[][]} pixels */
const average = (pixels) => [0, 1, 2].map((c) => pixels.reduce((sum, pixel) => sum + pixel[c], 0) / pixels.length);

/** @param {ArrayLike<number>} rgba */
export const edgeTone = (rgba) => {
    const pixels = Array.from({ length: rgba.length / 4 }, (_, i) => [rgba[i * 4], rgba[i * 4 + 1], rgba[i * 4 + 2]]);
    const mean = average(pixels);
    const bright = luminance(mean) >= BRIGHT;
    const scale = Math.min(1, PEAK / Math.max(1, ...mean));
    const lit = () => average(pixels.sort((a, b) => luminance(b) - luminance(a)).slice(0, Math.ceil(pixels.length / 2)));
    const colour = bright ? lit() : mean.map((v) => v * scale);
    return { bright, colour: `rgb(${colour.map(Math.round).join(', ')})` };
};

// Separate CORS request; refusal: default colour.
/** @param {HTMLElement} el @param {string} url */
export const toneFrom = async (el, url) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.src = cardThumb(url);
    try {
        await img.decode();
        const canvas = document.createElement('canvas');
        canvas.width = WIDTH;
        canvas.height = HEIGHT;
        const pen = canvas.getContext('2d');
        if (!pen) return;
        // Centred 16:9 crop: 4:3 thumbnails carry black bars.
        const tall = Math.min(img.naturalHeight, img.naturalWidth * 9 / 16);
        pen.drawImage(img, 0, (img.naturalHeight - tall) / 2, img.naturalWidth, tall, 0, 0, WIDTH, HEIGHT);
        const { bright, colour } = edgeTone(pen.getImageData(0, 0, STRIP, HEIGHT).data);
        el.style.setProperty('--edge', colour);
        el.classList.toggle('bright', bright);
    } catch { /* default colour */ }
};
