// DeArrow titles and thumbnails on YouTube cards; phone lookup.
import { FT } from './ft.js';
const YOUTUBE_ID = /^[\w-]{11}$/;

// id → { title?, thumbnailUrl? } | null
const items = FT.phoneLookup(async (entries) => {
    const body = await FT.api.dearrow({ videos: entries.map(([id, duration]) => ({ id, duration })) });
    return { active: body.enabled, answers: body.items };
});

const eligible = (v) => !!v && YOUTUBE_ID.test(v.id || '') && (v.serviceId ?? 0) === 0 && !v.isLive && !v.local;

// Original kept: tooltip and card item (saves, feedback).
const retitle = (el, title) => {
    if (!title || el.textContent === title) return;
    el.title = el.textContent;
    el.textContent = title;
};

FT.dearrow = {
    card(el) {
        if (!eligible(el.item)) return;
        items.get(el.item.id, el.item.duration || 0).then((item) => {
            if (!item) return;
            retitle(FT.$('.card-title', el), item.title);
            const img = FT.$('.thumb img', el);
            if (item.thumbnailUrl && img) {
                const original = img.src;
                img.addEventListener('error', () => { img.src = original; }, { once: true });
                img.src = item.thumbnailUrl;
            }
        });
    },
    title(el, video) {
        if (eligible(video)) items.get(video.id, video.duration || 0).then((item) => item && retitle(el, item.title));
    },
    // Toggle change (either side): cache reset, on-screen state kept.
    reset: items.reset,
};

FT.events.on('settings', () => FT.dearrow.reset());
