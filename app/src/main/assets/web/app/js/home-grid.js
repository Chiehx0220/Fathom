// Home, grid layout: continue strip, one infinite list.
import { listView } from './list.js';
import { ghost, ghostBody } from './ghost.js';
import { reload } from './router.js';
import { videoRow, scroller, shelfHead, failure } from './ui.js';
import { store } from './store.js';
import { t, h, $ } from './util.js';
import { RESUME_KEY, recall, resumeItems, trackResume, trackImpressions } from './home-feed.js';
import { picksFetch, awaitPicks, trackHeld } from './home-picks.js';

// Strip item cap.
const RESUME_MAX = 12;

// Remaining share under the title.
const resumeRow = (v) => {
    const el = videoRow(v, 'resume:' + v.url);
    if (!v.ghost) $('.row-text', el).append(h('div', { class: 'card-meta resume-left' }, t('percent_left', { percent: 100 - v.progress })));
    return el;
};
const resumeStrip = (items) => h('section', { class: 'shelf resume' },
    shelfHead(t('continue_watching'), t('from_history'), '#/history?filter=continuing'),
    scroller(h('div', { class: 'row resume-row' }, items.slice(0, RESUME_MAX).map(resumeRow))));

export const renderGrid = async (root, scope) => {
    const service = store.source('home');
    const seen = await resumeItems(service).catch(() => []);
    if (!scope.live()) return;
    const slotNew = h('div', { class: 'newbar', hidden: true });
    const slotSeen = h('div', { style: 'display:contents' });
    const box = h('div');

    const resume = trackResume(scope, service, seen, (el) => slotSeen.contains(el),
        (items) => { slotSeen.replaceChildren(...(items.length ? [resumeStrip(items)] : [])); return items.length; });
    resume.show(true);
    root.replaceChildren(slotNew, slotSeen, box);
    trackHeld(scope, service, slotNew, resume);
    trackImpressions(scope, [box], service);
    try {
        await listView(box, {
            fetch: picksFetch(service, scope),
            decorate: (card) => { if (card.item?.id) card.dataset.vid = card.item.id; },
            empty: { art: 'search', title: t('nothing_yet'), text: t('nothing_yet_hint') },
        }, scope);
    } catch (error) {
        if (!scope.live()) return;
        box.replaceChildren(failure(error, reload));
        awaitPicks(scope);
    }
};

export const gridSkeleton = () => [recall(RESUME_KEY) ? ghost.quiet(resumeStrip(ghost.items(2))) : null, ghostBody(true)].filter(Boolean);
