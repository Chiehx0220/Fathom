// Shorts: comments panel (side; bottom sheet at phone width).
import { FT } from './ft.js';
const h = FT.h;

FT.shorts.comments = (scope, close) => {
    const body = h('div', { class: 'reel-panel-body reel-scroll' });
    const el = h('aside', { class: 'reel-panel', hidden: true },
        h('div', { class: 'reel-panel-head' }, h('h2', {}, FT.t('comments')), FT.button(FT.t('close'), 'close', close, 'round', 'reel-comments-close')), body);
    /** @type {any} */
    let shownFor = null;
    /** @type {any} */
    let own = null;
    const drop = () => {
        if (own) own.end();
        own = null;
        shownFor = null;
    };
    // Per-reel scope: pager observers end with the reel.
    const reelScope = () => {
        let live = true;
        const cleanups = [];
        return {
            live: () => live && scope.live(),
            dispose: (fn) => cleanups.push(fn),
            end: () => { live = false; cleanups.splice(0).forEach((fn) => fn()); },
        };
    };
    return {
        el,
        drop,
        get open() { return !el.hidden; },
        set open(on) {
            el.hidden = !on;
            if (!on) drop();
        },
        load(url) {
            if (el.hidden || shownFor === url) return;
            drop();
            shownFor = url;
            own = reelScope();
            const holder = FT.comments.ghost();
            body.replaceChildren(holder);
            body.scrollTop = 0;
            FT.comments.load(holder, 0, url, own, []);
        },
    };
};
