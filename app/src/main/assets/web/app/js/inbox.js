// Notification inbox: bell, unread count, upload list.
import { api } from './api.js';
import { listView } from './list.js';
import { events } from './events.js';
import { layout } from './layout.js';
import { ghostBody } from './ghost.js';
import { reload, route } from './router.js';
import { renderTop } from './topbar.js';
import { register } from './screens.js';
import { button } from './ui.js';
import { icon, t, toast, h } from './util.js';
let unread = 0;

const when = new Intl.RelativeTimeFormat(document.documentElement.lang || undefined, { numeric: 'auto' });
const ago = (timestamp) => {
    const minutes = Math.round((timestamp - Date.now()) / 60000);
    if (Math.abs(minutes) < 60) return when.format(minutes, 'minute');
    const hours = Math.round(minutes / 60);
    if (Math.abs(hours) < 48) return when.format(hours, 'hour');
    return when.format(Math.round(hours / 24), 'day');
};

const refresh = async () => {
    try { unread = (await api.notifications({ count: 'true' })).unread; } catch (e) { return; }
    // Pre-open count.
    if (route.name === 'notifications') unread = 0;
    renderTop();
};

export const inbox = {
    button(active) {
        const badge = unread > 0 ? h('span', { class: 'badge' }, unread > 99 ? '99+' : String(unread)) : null;
        return h('a', { class: 'rbtn bell' + (active ? ' on' : ''), href: '#/notifications', 'aria-label': t('notifications'), data: { f: '', key: 'notifications' } },
            icon(unread > 0 ? 'notifications_active' : 'notifications'), badge);
    },
    refresh,
};

document.addEventListener('visibilitychange', () => { if (!document.hidden) refresh(); });
events.on('inbox', () => { if (!document.hidden) refresh(); });

register('notifications', {
    skeleton: () => [h('div', { class: 'head' }, h('h1', {}, t('notifications'))), ghostBody(layout.current() === 'grid')],
    async render(root, params, scope) {
        const body = await api.notifications();
        if (!scope.live()) return;
        unread = 0;
        renderTop();
        const clear = () => api.notifications({ clear: 'true' }).then(() => reload()).catch(() => toast(t('could_not_save')));
        const head = h('div', { class: 'head' }, h('h1', {}, t('notifications')),
            body.items.length ? button(t('clear_all'), 'delete', clear, '', 'clear-all') : null);
        await listView(root, {
            before: [head],
            empty: { art: 'calm', title: t('inbox_empty'), text: t('inbox_empty_hint') },
            fetch: async () => ({ items: body.items.map((entry) => ({ ...entry.video, uploadDate: ago(entry.timestamp), isNew: entry.isNew })), next: null }),
            decorate: (row) => { if (row.item.isNew) row.classList.add('fresh'); },
        }, scope);
    },
});
