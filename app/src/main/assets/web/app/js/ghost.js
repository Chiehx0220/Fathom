// Placeholders from real builders over ghost items.
import { videoCard, videoRow, relatedList, button } from './ui.js';
import { afterLayout, t, h, icon } from './util.js';

const lines = (box, count) => box.replaceChildren(...Array.from({ length: count }, () => h('i', { class: 'gh' })));

// Subtree without focus stops, links or screen-reader content.
const quiet = (el) => {
    el.setAttribute('aria-hidden', 'true');
    el.inert = true;
    for (const node of [el, ...el.querySelectorAll('[data-f], [href], [tabindex]')]) {
        node.removeAttribute('href');
        node.removeAttribute('tabindex');
        delete node.dataset.f;
    }
    return el;
};

// Viewport fill: tail ghost cloned until off screen (page, sideways strip).
const FILL_MAX = 120;
const fill = (host) => {
    afterLayout(() => {
        for (let n = 0; n < FILL_MAX && host.isConnected; n++) {
            const last = host.lastElementChild;
            const r = last?.getBoundingClientRect();
            // No tail, hidden host, covered, or settled tail.
            if (!r || !r.height || r.top >= innerHeight || r.left >= innerWidth) break;
            if (!last.matches('.ghost, [inert]') && !last.closest('[inert]')) break;
            host.append(last.cloneNode(true));
        }
    });
    return host;
};

// Ghost items for placeholder builds.
const items = (count) => Array.from({ length: count }, (_, i) => ({ ghost: true, url: 'ghost:' + i, title: '', serviceId: 0 }));
const line = (cls) => h('i', { class: 'gh ' + (cls || '') });
// Filled `.grid` / `.list` of ghost items.
const screenful = (cls, count, build) => fill(h('div', { class: cls }, items(count).map(build)));

export const ghost = {
    quiet,
    fill,
    items,
    line,
    screenful,
    // Media, badges, text to bars.
    card: (el) => {
        el.classList.add('ghost');
        el.querySelectorAll('img, .dur, .opt, .prog').forEach((node) => node.remove());
        lines(el.querySelector('.card-title'), 2);
        const meta = el.querySelector('.card-meta');
        if (meta) lines(meta, 1);
        return quiet(el);
    },
};

// Preview pane ghost (detail layout).
const pane = () => quiet(h('aside', { class: 'pane ghost' },
    h('div', { class: 'thumb' }), h('h2', {}, line()), h('p', {}, line('short')),
    h('div', { class: 'btns' }, button(t('play'), 'play_arrow', null, 'primary'), button(t('watch_later'), 'schedule', null), button(t('channel'), 'account_circle', null))));

// Loaded-page body around ghost items.
export const ghostBody = (wide) => (wide
    ? h('div', {}, screenful('grid', 12, (v) => videoCard(v)))
    : h('div', { class: 'split' }, h('div', {}, screenful('list', 6, (v) => videoRow(v))), pane()));

// Watch ghost: main, aside. `queue`: live local-data panel; non-empty: no skeleton fade.
export const watchSkeleton = (queue) => {
    const tool = (label, glyph, extra) => h('button', { type: 'button', class: 'btn tool ' + extra }, icon(glyph), h('span', { class: 'lbl' }, label));
    const about = h('div', { class: 'about' }, h('b', {}, ghost.line('short')), h('div', { class: 'about-text' }, ghost.line(), ghost.line('short')));
    const related = quiet(relatedList(ghost.items(5)));
    fill(related.querySelector('.list'));
    return [h('div', { class: 'watch-main loading skel' },
        quiet(h('div', { class: 'watch-info' },
            h('h1', {}, ghost.line()),
            h('div', { class: 'who-row' },
                h('span', { class: 'who-link' }, h('span', { class: 'avatar' }), h('div', { class: 'grow', style: 'width:9em' }, h('div', { class: 'who' }, ghost.line()))),
                h('span', { class: 'subscribe' }, button(t('subscribe'), null, null, 'primary')), button('', 'more_vert', null, 'round quiet')),
            h('div', { class: 'watch-actions' },
                h('div', { class: 'rate', role: 'group' }, button(t('like'), 'thumb_up', null), button(t('dislike'), 'thumb_down', null, 'round')),
                tool(t('watch_later'), 'schedule', ''), tool(t('playlist'), 'playlist_play', 'tier-mid'), h('span', { class: 'rule' }),
                tool(t('share'), 'share', 'tier-mid compact'), tool(t('audio_only'), 'music_note', 'wide-only compact'),
                tool(t('cast'), 'cast', 'wide-only compact'), tool(t('download'), 'download', 'wide-only compact'),
                tool(t('more'), 'more_vert', 'narrow-only')))),
        quiet(about)),
    h('aside', { class: 'watch-aside' + (queue.childElementCount ? '' : ' loading skel'), data: { zone: 'aside' } }, queue, related)];
};

// Tail placeholders after PENDING_MS; per-slot cross-fade, surplus fade-out.
const PENDING_MS = 300;
const FADE_MS = 600;
const fade = (el, cls) => {
    const gone = () => el.remove();
    el.classList.add(cls);
    el.addEventListener('animationend', gone, { once: true });
    setTimeout(gone, FADE_MS);
};
export const pending = (host, count, rows) => {
    const bones = ghost.items(count).map((item) => (rows ? videoRow(item) : videoCard(item)));
    const leaving = new Set();
    const timer = setTimeout(() => host.append(...bones), PENDING_MS);
    return {
        cancel: () => { clearTimeout(timer); bones.forEach((bone) => { if (!leaving.has(bone)) bone.remove(); }); },
        // `items`: in host, placeholder order.
        settle: (items) => {
            clearTimeout(timer);
            bones.forEach((bone, i) => {
                leaving.add(bone);
                if (!bone.isConnected) return;
                if (!items[i]) { fade(bone, 'sk-gone'); return; }
                bone.before(items[i]);
                items[i].append(bone);
                fade(bone, 'sk-out');
            });
        },
    };
};
