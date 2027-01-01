// Subscriptions: feed and channel tabs, service and group filters.
import { api } from './api.js';
import { listView } from './list.js';
import { layout } from './layout.js';
import { ghost, ghostBody } from './ghost.js';
import { focus } from './focus.js';
import { register } from './screens.js';
import { channelCard, empty, pill, tabRow as pillRow } from './ui.js';
import { services, offered } from './store.js';
import { local, enc, h, t } from './util.js';

const SUBSCRIPTIONS_TABS = [['feed', t('tab_feed')], ['channels', t('channels')]];
const SOURCE_KEY = 'fathom-subs-source';
const GROUP_KEY = 'fathom-subs-group';

// 'all' | service id; `used`: services with subscriptions.
const subsSource = (params, used) => {
    const raw = params.src ?? local.get(SOURCE_KEY);
    return offered().length > 1 && used.some((s) => String(s.id) === raw) ? raw : 'all';
};

// Phone group key; '' = all.
const subsGroup = (params, groups) => {
    const name = params.grp ?? local.get(GROUP_KEY);
    return groups.some((g) => g.name === name) ? name : '';
};

const tabRow = (active, go) => pillRow(SUBSCRIPTIONS_TABS.map(([id, label]) => pill(label, null, id === active, go && go(id), 'pill-' + id)));

const subsPills = (tab, src, used, grp, groups, scoped, serviceOf) => {
    const go = (nextTab, nextSrc, nextGrp = grp) => () => {
        local.set(SOURCE_KEY, nextSrc);
        local.set(GROUP_KEY, nextGrp);
        location.hash = `#/subscriptions?tab=${nextTab}&src=${nextSrc}&grp=${enc(nextGrp)}`;
    };
    // Source pill: label, group-scoped count.
    const source = (id, name, count) => pill([name, h('small', {}, String(count))], null, src === id, go(tab, id), 'src-' + id);
    const sets = [
        offered().length > 1 && used.length > 1 && [source('all', t('source_mix'), scoped.length),
            ...used.map((s) => source(String(s.id), s.name, scoped.filter((c) => serviceOf(c) === s.id).length))],
        groups.length > 0 && [pill(t('groups_all'), null, !grp, go(tab, src, ''), 'grp-all'),
            ...groups.map((g) => pill(g.label ?? g.name, null, g.name === grp, go(tab, src, g.name), 'grp:' + g.name))],
    ].filter(Boolean);
    const tabs = tabRow(tab, (id) => go(id, src));
    if (!sets.length) return tabs;
    // Filter sets: inline with divider; narrow screen: stacked.
    const filters = sets.flatMap((pills, i) => [i ? h('span', { class: 'sep' }) : null, h('div', { class: 'filter-set' }, pills)]);
    return h('div', { class: 'pill-rows' }, tabs, h('div', { class: 'pills filters' }, filters));
};

register('subscriptions', {
    skeleton: (params) => [h('div', { class: 'head' }, h('h1', {}, t('tab_subscriptions'))),
        ghost.quiet(tabRow(params.tab || 'feed')),
        ghostBody(layout.current() === 'grid')],
    // Feed memo TTL.
    keepFor: (params) => (params.tab === 'channels' ? 0 : 5 * 60 * 1000),
    async render(root, params, scope) {
        const tab = SUBSCRIPTIONS_TABS.some((t) => t[0] === params.tab) ? params.tab : 'feed';
        const [lib, groupList] = await Promise.all([api.library(), api.groups().catch(() => ({ groups: [] }))]);
        if (!scope.live()) return;
        const groups = groupList.groups || [];
        const grp = subsGroup(params, groups);
        const members = grp ? new Set(groups.find((g) => g.name === grp).channels) : null;
        const serviceOf = (item) => item.serviceId ?? services[0].id;
        const used = services.filter((s) => (lib.channels || []).some((c) => serviceOf(c) === s.id));
        const src = subsSource(params, used);
        const scoped = (lib.channels || []).filter((c) => !members || members.has(c.id));
        const pills = subsPills(tab, src, used, grp, groups, scoped, serviceOf);
        const head = h('div', { class: 'head' }, h('h1', {}, t('tab_subscriptions')));
        const wanted = (item) => src === 'all' || String(serviceOf(item)) === src;

        if (tab === 'feed') {
            await listView(root, {
                before: [head, pills],
                empty: { art: 'harbor', title: t('no_recent_uploads'), text: t('no_recent_uploads_hint') },
                fetch: async () => ({ items: ((await api.feed(grp)).videos || []).filter(wanted), next: null }),
            }, scope);
            return;
        }

        const channels = scoped.filter(wanted);
        if (!channels.length) {
            root.replaceChildren(head, pills, empty('harbor', t('no_subscriptions'), t('no_subscriptions_hint')));
            return;
        }
        const titled = src === 'all' && used.length > 1;
        const sections = used.map((service) => {
            const own = channels.filter((c) => serviceOf(c) === service.id);
            if (!own.length) return null;
            const grid = h('div', { class: 'grid channels' }, own.map((item) => {
                const card = channelCard(item);
                card.onRemoved = () => { focus.remove(card); if (!grid.children.length) section.remove(); };
                return card;
            }));
            const section = h('section', { class: 'subs-group' }, titled ? h('h2', {}, service.name) : null, grid);
            return section;
        });
        root.replaceChildren(head, pills, ...sections.filter(Boolean));
    },
});
