// Channel screen: header, Subscribe, video list.
import { api } from './api.js';
import { listView } from './list.js';
import { subscribeButton, channelMenu } from './subscribe.js';
import { ghost } from './ghost.js';
import { aiList } from './ailist.js';
import { notes } from './notes.js';
import { register, KEEP_MS } from './screens.js';
import { t, followState, h, count, avatar } from './util.js';

register('channel', {
    keepFor: () => KEEP_MS,
    async render(root, params, scope) {
        const service = parseInt(params.s, 10) || 0;
        const id = params.u;
        let header = null;
        await listView(root, {
            before: [],
            lead: [ghost.quiet(h('div', { class: 'channel-head' }, h('span', { class: 'avatar lg' }),
                h('div', { style: 'flex:1;min-width:200px' }, h('h1', {}, ghost.line()), h('p', {}, ghost.line('short')))))],
            empty: { art: 'harbor', title: t('no_videos'), text: t('channel_empty') },
            fetch: async (cursor) => {
                const body = await scope.api.channel(service, id, cursor);
                if (header) return { items: body.videos || [], next: body.nextPage };
                const c = body.channel;
                header = c;
                const subscribe = subscribeButton({ id: c.id, name: c.name, thumbnailUrl: c.thumbnailUrl });
                subscribe.set({ subscribed: c.isSubscribed, notify: c.isNotifying });
                const block = channelMenu({ id: c.id, name: c.name });
                const sync = () => {
                    const since = performance.now();
                    return api.state('', c.id).then((s) => { subscribe.set(s, since); block.set(s, since); });
                };
                sync().catch(() => {});
                followState(scope, sync, { topics: ['subscriptions'], covered: true });
                const top = h('div', { class: 'channel-head' },
                    avatar(c.name, c.thumbnailUrl, 'lg'),
                    h('div', { style: 'flex:1;min-width:200px' }, h('h1', {}, c.name), h('p', {}, c.subscriberCount >= 0 ? t('count_subscribers', { count: count(c.subscriberCount) }) : '')),
                    subscribe.el, block.el);
                const subject = { title: c.name, channelId: c.id, thumbnailUrl: c.thumbnailUrl || '' };
                return {
                    items: body.videos || [],
                    next: body.nextPage,
                    extra: [top, aiList.notice({ id: c.id, name: c.name }), notes.panel('channel', c.id, subject, scope)],
                };
            },
        }, scope);
    },
});
