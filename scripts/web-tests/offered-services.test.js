const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll } = require('./dom-harness');

afterEach(closeAll);

const video = (id, serviceId) => ({ id, url: 'https://v/' + id, title: id, channelName: 'c', serviceId, duration: 10 });
const routes = (state = {}) => ({
  '/api/v1/settings': () => ({ offered: state.offered }),
  '/api/v1/library': () => ({ channels: [{ id: 'y', name: 'y', serviceId: 0 }, { id: '7', name: 'b', serviceId: 5 }], playlists: [], mine: [], watchLater: [video('yt', 0), video('bv', 5)] }),
  '/api/v1/groups': () => ({ groups: [] }),
  '/api/v1/feed': () => ({ videos: [video('yt', 0), video('bv', 5)] }),
});
const chip = (page) => page.window.document.querySelector('#top [data-key="source"]');
const shown = (page) => chip(page)?.querySelector('span').textContent ?? null;
const choose = async (page, i) => {
  chip(page).click();
  page.window.document.querySelectorAll('#menu .menu-item')[i].click();
  await page.settle();
  await page.settle();
};
const cards = (page) => [...page.window.document.querySelectorAll('#screen [data-key^="https://v/"]')].map((el) => el.item.id);

test('one offered service: saved items of both stay listed', async () => {
  const page = await open({ routes: routes({ offered: [0] }), offered: [0], hash: '#/library?tab=later' });
  assert.strictEqual(page.window.document.documentElement.dataset.sources, 'one');
  assert.deepStrictEqual(cards(page), ['yt', 'bv']);
});

test('one offered service: subscriptions list both without source pills', async () => {
  const page = await open({ routes: routes({ offered: [0] }), offered: [0], hash: '#/subscriptions', stored: { 'fathom-subs-source': '0' } });
  assert.deepStrictEqual(cards(page), ['yt', 'bv']);
  assert.strictEqual(page.window.document.querySelector('[data-key^="src-"]'), null);
});

const found = { videos: [video('hit', 0)], channels: [], playlists: [], nextPage: null };
const searching = (state) => ({
  ...routes(),
  '/api/v1/settings': (params) => { if (params.bilibili === 'true') state.offered = [0, 5]; return { offered: state.offered }; },
  '/api/v1/search': (params) => ({ ...found, bilibiliQuery: params.serviceId === '0' && /b站/.test(params.q) ? params.q.replace('b站', '').trim() : undefined }),
  '/search-history': () => [],
});
const asked = (page) => page.requests.filter((r) => r.path === '/api/v1/search').map((r) => r.params.serviceId + ':' + r.params.q);

test('the phone switching Bilibili off and on redraws the picker', async () => {
  const state = { offered: [0, 5] };
  const page = await open({ routes: searching(state), hash: '#/search?q=cats' });
  assert.strictEqual(shown(page), 'YouTube');
  state.offered = [0];
  await page.app.phone.sync();
  await page.settle();
  assert.strictEqual(shown(page), null);
  state.offered = [0, 5];
  await page.app.phone.sync();
  await page.settle();
  assert.strictEqual(shown(page), 'YouTube');
});

test('switching the search source keeps the query, and the first results for the way back', async () => {
  const page = await open({ routes: searching({ offered: [0, 5] }), hash: '#/search?q=cats&s=0' });
  await choose(page, 1);
  assert.strictEqual(page.window.location.hash, '#/search?q=cats&s=5');
  await choose(page, 0);
  await choose(page, 1);
  assert.deepStrictEqual(asked(page), ['0:cats', '5:cats']);
});

test('after going back, the shown source is the one the next query and the picker use', async () => {
  const page = await open({ routes: searching({ offered: [0, 5] }), hash: '#/search?q=cats&s=0' });
  const { document, location } = page.window;
  const back = async () => { location.hash = '#/search?q=cats&s=0'; await page.settle(); await page.settle(); };
  await choose(page, 1);
  await back();
  assert.strictEqual(shown(page), 'YouTube');
  await choose(page, 1);
  assert.strictEqual(location.hash, '#/search?q=cats&s=5');
  await back();
  const input = document.querySelector('#screen .searchbar input');
  input.value = 'dogs';
  input.dispatchEvent(new page.window.KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
  await page.settle();
  assert.strictEqual(location.hash, '#/search?q=dogs&s=0');
  assert.deepStrictEqual(asked(page), ['0:cats', '5:cats', '0:dogs']);
});

test('a query naming Bilibili offers to turn it on and search there', async () => {
  const state = { offered: [0] };
  const page = await open({ routes: searching(state), offered: [0], hash: '#/search?q=' + encodeURIComponent('cats b站') });
  page.window.document.querySelector('[data-key="bilibili-search"]').click();
  await page.settle();
  await page.settle();
  assert.deepStrictEqual(state.offered, [0, 5]);
  assert.strictEqual(page.window.location.hash, '#/search?q=cats&s=5');
  assert.strictEqual(asked(page).at(-1), '5:cats');
  assert.strictEqual(shown(page), 'Bilibili');
  assert.strictEqual(page.window.document.querySelector('[data-key="bilibili-search"]'), null);
});

test('the card line has no trailing separator without view count or date', async () => {
  const page = await open({ routes: routes({ offered: [0, 5] }), hash: '#/library?tab=later' });
  const lines = [...page.window.document.querySelectorAll('#screen .card-meta')].map((el) => el.textContent);
  assert.deepStrictEqual(lines, ['cYouTube', 'cBilibili']);
});

test('the switch in settings turns Bilibili on for the other pages without redrawing itself', async () => {
  const state = { offered: [0] };
  const settings = (params) => {
    if (params.bilibili) state.offered = params.bilibili === 'true' ? [0, 5] : [0];
    return { offered: state.offered, bilibili: state.offered.length > 1 };
  };
  const page = await open({ routes: { ...searching(state), '/api/v1/settings': settings }, offered: [0], hash: '#/settings' });
  await page.app.phone.sync();
  const toggle = page.window.document.querySelector('[data-key="use-bilibili"]');
  assert.strictEqual(toggle.getAttribute('aria-checked'), 'false');
  toggle.click();
  await page.settle();
  assert.deepStrictEqual(state.offered, [0, 5]);
  assert.strictEqual(page.window.document.querySelector('[data-key="use-bilibili"]'), toggle);
  assert.strictEqual(toggle.getAttribute('aria-checked'), 'true');
  page.window.location.hash = '#/home';
  await page.settle();
  assert.strictEqual(shown(page), 'Mix');
});
