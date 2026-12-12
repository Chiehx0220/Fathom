// Return YouTube Dislike on rating buttons (phone toggle).
import { api } from './api.js';
import { h, icon, count } from './util.js';
export const dislikeCounts = (info, like, dislike) => api.dislikes({ id: info.url }).then((counts) => {
    if (!counts.enabled) return;
    if (counts.dislikes != null) dislike.append(h('span', { class: 'count' }, count(counts.dislikes)));
    if (!(info.likeCount > 0) && counts.likes > 0) like.replaceChildren(icon('thumb_up'), count(counts.likes));
}).catch(() => {});
