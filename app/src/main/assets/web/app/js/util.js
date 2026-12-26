// Shared helpers: DOM, storage, i18n, formatting.
import { api } from './api.js';
import { events } from './events.js';

export const sleep = (/** @type {number} */ ms) => new Promise((done) => setTimeout(done, ms));
export const $ = (selector, root = document) => root.querySelector(selector);
export const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

// Post-layout measurement; skipped without a frame clock.
export const afterLayout = (fn) => { if (window.requestAnimationFrame) window.requestAnimationFrame(fn); };

// Window event subscription; returns unsubscribe.
export const on = (type, handler) => {
    addEventListener(type, handler);
    return () => removeEventListener(type, handler);
};

// Element builder; text nodes only (no markup injection).
//   h('a', { class: 'card', href: '#/x', onclick: fn, data: { key: 'k' } }, child, 'text', [more])
export const h = (tag, props, ...kids) => {
    const el = document.createElement(tag);
    for (const [key, value] of Object.entries(props || {})) {
        if (value === undefined || value === null || value === false) continue;
        if (key === 'class') el.className = value;
        else if (key === 'data') Object.assign(el.dataset, value);
        else if (key.startsWith('on')) el.addEventListener(key.slice(2), value);
        else el.setAttribute(key, value === true ? '' : value);
    }
    for (const kid of kids.flat(Infinity)) {
        if (kid === undefined || kid === null || kid === false) continue;
        el.append(kid.nodeType ? kid : document.createTextNode(String(kid)));
    }
    return el;
};

// Browser storage; blocked: read null, write ignored.
const storage = (area) => ({
    get: (key) => { try { return area().getItem(key); } catch (e) { return null; } },
    set: (key, value) => { try { area().setItem(key, value); } catch {} },
    remove: (key) => { try { area().removeItem(key); } catch {} },
});
export const local = storage(() => localStorage);
// Per tab.
export const session = storage(() => sessionStorage);

// Material icon by name (bundled font); transport glyphs: filled.
const FILLED = new Set(['play_arrow', 'pause']);
export const icon = (name, extra = '') => h('span', { class: ['i', FILLED.has(name) ? 'fill' : '', extra].filter(Boolean).join(' '), 'aria-hidden': 'true' }, name);

// Path icon (24-unit grid): glyph absent from the subset font.
export const pathIcon = (d) => {
    const make = (tag, attributes) => {
        const el = document.createElementNS('http://www.w3.org/2000/svg', tag);
        Object.entries(attributes).forEach(([name, value]) => el.setAttribute(name, value));
        return el;
    };
    const svg = make('svg', { viewBox: '0 0 24 24', class: 'i', 'aria-hidden': 'true' });
    svg.append(make('path', { d, fill: 'currentColor' }));
    return svg;
};

// Build-specific app name (server-filled meta).
export const appName = () => /** @type {HTMLMetaElement} */ (document.querySelector('meta[name="application-name"]')).content;

// Asset held as a blob URL: usable once the phone is away.
export const localCopy = (/** @type {string} */ url, /** @type {RequestInit} */ options = {}) =>
    fetch(url, options).then((r) => (r.ok ? r.blob() : Promise.reject(r.status))).then((blob) => URL.createObjectURL(blob));

// Header mark = tab icon; local copy (icon is no-cache).
const markUrl = () => /** @type {HTMLLinkElement} */ (document.querySelector('link[rel="icon"]')).href;
let markSrc = '';
let markAsked = false;
const fetchMark = () => localCopy(markUrl(), { cache: 'reload' }).then((url) => { markSrc = url; }, () => {});
export const brandMark = () => {
    if (!markAsked) { markAsked = true; fetchMark(); }
    return h('img', { class: 'brand-mark', src: markSrc || markUrl(), alt: '', width: 32, height: 32 });
};

// Launcher icon switch: in-place swap.
export const refreshBrandMark = () => fetchMark().then(() => {
    if (markSrc) for (const img of document.querySelectorAll('img.brand-mark')) /** @type {HTMLImageElement} */ (img).src = markSrc;
});

export const enc = encodeURIComponent;

// Load fade-in (capture phase; load does not bubble).
for (const type of ['load', 'error']) document.addEventListener(type, (e) => { const t = /** @type {Element} */ (e.target); if (t.tagName === 'IMG') t.classList.add('ld'); }, true);

// Card picture: YouTube hq720 → hqdefault (480x360, cover-cropped, ~90% fewer bytes); other hosts unchanged.
export const cardThumb = (url) => (url || '').replace(/^(https:\/\/i\.ytimg\.com\/vi\/[\w-]+\/)hq720\.jpg$/, '$1hqdefault.jpg');

// Full-size picture; missing YouTube hq720 (404 body: 120px placeholder): hqdefault.
export const fullImage = (url) => {
    const fallback = (e) => {
        const img = e.target;
        const small = cardThumb(url);
        if (small !== url && img.getAttribute('src') === url && (e.type === 'error' || img.naturalWidth <= 120)) img.setAttribute('src', small);
    };
    return h('img', { src: url, alt: '', onload: fallback, onerror: fallback });
};

export const duration = (seconds) => {
    const s = Math.max(0, Math.round(seconds || 0));
    const hours = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    const sec = String(s % 60).padStart(2, '0');
    return hours ? `${hours}:${String(m).padStart(2, '0')}:${sec}` : `${m}:${sec}`;
};

// i18n: window.FATHOM_STRINGS { <language code>: { key: text } } from strings/*.json; `en` fallback.
const STRINGS = window.FATHOM_STRINGS || {};

// BCP 47 tag -> file code: zh-TW -> zh_Hant, zh-CN -> zh_Hans, pt-BR -> pt_BR, pt.
const codesFor = (tag) => {
    const parts = String(tag).split('-');
    const base = parts[0].toLowerCase();
    if (base === 'zh') return [/hant|tw|hk|mo/i.test(tag) ? 'zh_Hant' : 'zh_Hans'];
    return [parts.join('_'), base];
};
const pickLang = () => {
    const tags = navigator.languages?.length ? navigator.languages : [navigator.language || 'en'];
    for (const tag of tags) {
        const found = codesFor(tag).find((code) => Object.keys(STRINGS[code] || {}).length);
        if (found) return found;
    }
    return 'en';
};
export const lang = pickLang();
document.documentElement.lang = lang.replace('_', '-');
const WORDS = STRINGS[lang] || {};
const BASE = STRINGS.en || {};
const BCP47 = lang.replace('_', '-');
const fill = (text, values) => (values ? text.replace(/\{(\w+)\}/g, (all, name) => (name in values ? values[name] : all)) : text);

const hasT = (key) => Boolean(WORDS[key]) || key in BASE;
// Key text with {name} substitution; empty or missing: English, then fallback, else key.
export const t = (key, values, fallback) => fill(WORDS[key] || BASE[key] || fallback || key, values);
// Plural by CLDR category: key_one, key_other, ...; {count} filled.
const plurals = new Intl.PluralRules(BCP47);
export const tn = (key, n, values) => {
    const form = `${key}_${plurals.select(n)}`;
    return t(hasT(form) ? form : `${key}_other`, { count: n, ...values });
};

const compact = new Intl.NumberFormat(BCP47, { notation: 'compact', maximumFractionDigits: 1 });
export const count = (n) => (n === undefined || n === null || n < 0 ? '' : compact.format(n));

// ISO timestamp → local date; relative text unchanged.
const dateFormat = new Intl.DateTimeFormat(BCP47, { dateStyle: 'medium' });
export const date = (text) => (/^\d{4}-\d\d-\d\d(T|$)/.test(text || '') ? dateFormat.format(new Date(text)) : text || '');

// 0: count absent.
export const views = (n) => (n > 0 ? t('count_views', { count: count(n) }) : '');

// Related list; first entry: up next (Shorts excluded).
export const related = (info) => (info.relatedVideos || []).filter((v) => !v.isShort);

// Service of a video/channel address (list from server).
export const serviceOfUrl = (url) => (/bilibili\.com|^BV/i.test(url || '') ? 5 : 0);

let toastTimer = 0;
// `undo`: { label, run } adds an action button.
export const toast = (message, undo) => {
    const el = $('#toast');
    if (!el) return;
    const close = () => el.classList.remove('show');
    el.replaceChildren(message);
    if (undo) el.append(h('button', { type: 'button', class: 'toast-undo', onclick: () => { close(); undo.run(); } }, undo.label));
    el.classList.toggle('actionable', !!undo);
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(close, undo ? 6000 : 2200);
};

// Per-frame throttle.
export const frame = (fn) => {
    let queued = false;
    return (...args) => {
        if (queued) return;
        queued = true;
        requestAnimationFrame(() => { queued = false; fn(...args); });
    };
};

// Batched per-key phone lookups, cached; `load([[key, extra], …])` to { active, answers: { key: answer } }; failure: null answer, uncached.
export const phoneLookup = (load, { max = 50, wait = 40 } = {}) => {
    const cache = new Map();
    let waiting = new Map();
    /** @type {any} */
    let active = null; // null until the phone answers
    let timer = 0;
    const flush = async () => {
        timer = 0;
        const batch = [...waiting];
        waiting = new Map();
        let answers = {};
        try {
            const body = await load(batch.map(([key, entry]) => [key, entry.extra]));
            active = body.active;
            if (active) {
                answers = body.answers;
                for (const [key] of batch) cache.set(key, answers[key] || null);
            }
        } catch (e) { answers = {}; }
        for (const [key, entry] of batch) entry.done.forEach((resolve) => resolve(answers[key] || null));
    };
    const ask = (key, extra) => new Promise((resolve) => {
        const entry = waiting.get(key) || { extra, done: [] };
        entry.done.push(resolve);
        waiting.set(key, entry);
        if (waiting.size >= max) { clearTimeout(timer); flush(); } else if (!timer) timer = setTimeout(flush, wait);
    });
    return {
        get: (key, extra) => (active === false ? Promise.resolve(null) : cache.has(key) ? Promise.resolve(cache.get(key)) : ask(key, extra)),
        reset(on) { cache.clear(); active = on === undefined ? null : on; },
    };
};

// Clipboard copy: execCommand fallback (navigator.clipboard needs secure context).
export const copyText = async (text) => {
    try {
        if (navigator.clipboard?.writeText) {
            await navigator.clipboard.writeText(text);
            return true;
        }
    } catch (e) { /* fall through */ }
    try {
        const ta = document.createElement('textarea');
        ta.value = text;
        ta.setAttribute('readonly', '');
        ta.style.cssText = 'position:fixed;top:-9999px;left:-9999px';
        document.body.append(ta);
        ta.select();
        ta.setSelectionRange(0, text.length);
        const ok = document.execCommand('copy');
        ta.remove();
        if (ok) return true;
    } catch (e) { /* fall through */ }
    return false;
};

// System share; copy fallback (gesture requirement, remote).
export const shareLink = async (title, url) => {
    if (navigator.share) {
        try { await navigator.share({ title, url }); return; } catch (/** @type {any} */ e) { if (e?.name === 'AbortError') return; }
    }
    toast(await copyText(url) ? t('link_copied') : url);
};

// Plain-text http(s) URL, ASCII only (CJK boundary).
const URL_RE = /https?:\/\/[A-Za-z0-9\-._~:/?#[\]@!$&'()*+,;=%]+/g;
const TRAIL = /[.,;:!?'"]$/;
// Text/URL tokenizer; trailing punctuation, unbalanced closers excluded.
export const linkify = (text) => {
    const parts = [];
    let at = 0;
    for (const match of text.matchAll(URL_RE)) {
        let url = match[0];
        for (let prev = ''; prev !== url;) {
            prev = url;
            if (TRAIL.test(url)) url = url.slice(0, -1);
            for (const [open, close] of ['()', '[]']) {
                if (url.endsWith(close) && url.split(close).length > url.split(open).length) url = url.slice(0, -1);
            }
        }
        if (url === 'http://' || url === 'https://') continue;
        if (match.index > at) parts.push({ text: text.slice(at, match.index) });
        parts.push({ url });
        at = match.index + url.length;
    }
    if (at < text.length) parts.push({ text: text.slice(at) });
    return parts;
};

// Linkified text nodes, new-tab anchors; no markup parsing.
export const description = (text) => h('div', {}, text
    ? linkify(text).map((part) => part.url
        ? h('a', { href: part.url, target: '_blank', rel: 'noopener noreferrer' }, part.url)
        : part.text)
    : t('no_description'));

// Avatar: picture over coloured initial (missing picture still looks intentional).
export const avatar = (name, src, extra = '') => {
    const img = src ? h('img', { src, alt: '', loading: 'lazy' }) : null;
    // '@handle' authors: initial = first letter after @.
    const initial = (name || '?').trim().replace(/^@/, '').charAt(0).toUpperCase() || '?';
    const box = h('span', { class: ('avatar ' + extra).trim() }, initial, img);
    if (img) img.addEventListener('error', () => box.classList.add('failed'));
    return box;
};

// Visible-only refresh: `topics`, visibility; 3 s poll when not push-`covered`.
export const followState = (scope, refresh, { topics = /** @type {string[]} */ ([]), covered = false } = {}) => {
    const run = () => {
        if (document.hidden || !scope.live()) return;
        api.fresh();
        refresh().catch(() => {});
    };
    const unsubscribe = topics.map((topic) => events.on(topic, run));
    const timer = covered ? 0 : setInterval(run, 3000);
    document.addEventListener('visibilitychange', run);
    scope.dispose(() => { clearInterval(timer); unsubscribe.forEach((off) => off()); document.removeEventListener('visibilitychange', run); });
};

// Edit guard: overlapping reads stale.
export const editGuard = () => {
    let busy = 0;
    let last = 0;
    return {
        run: (request) => { busy += 1; last = performance.now(); return request.finally(() => { busy -= 1; last = performance.now(); }); },
        stale: (since) => busy > 0 || last >= since,
    };
};
