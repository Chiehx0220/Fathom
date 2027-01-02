// Home dispatch: grid or shelf layout; recommendation list.
import { listView } from './list.js';
import { layout } from './layout.js';
import { register, KEEP_MS } from './screens.js';
import { store } from './store.js';
import { t, h } from './util.js';
import { picksFetch } from './home-picks.js';
import { renderGrid, gridSkeleton } from './home-grid.js';
import { renderShelves, shelvesSkeleton } from './home-shelves.js';

const wide = () => layout.current() === 'grid';

register('home', {
    keepFor: () => Infinity,
    render: (root, params, scope) => (wide() ? renderGrid(root, scope) : renderShelves(root, scope)),
    skeleton: (params, scope) => (wide() ? gridSkeleton() : shelvesSkeleton(scope)),
});

register('recommended', {
    keepFor: () => KEEP_MS,
    render: (root, params, scope) => listView(root, {
        before: [h('div', { class: 'head' }, h('h1', {}, t('recommended')))],
        empty: { art: 'search', title: t('nothing_yet'), text: t('nothing_yet_hint') },
        fetch: picksFetch(store.source('home'), scope),
    }, scope),
});
