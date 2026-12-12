const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const routes = { '/api/v1/home': {}, '/api/v1/settings': { hideWatched: false, hideShorts: false, deepFlow: false, deepFlowEndsAt: 0 } };
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

test('the page opens the events socket and tells listeners which topic changed', async () => {
  const { app, sockets } = await open({ routes });
  assert.strictEqual(sockets.length, 1);
  assert.ok(sockets[0].url.endsWith('/events'));
  assert.strictEqual(app.events.connected(), true);
  const seen = [];
  app.events.on('settings', () => seen.push('settings'));
  app.events.on('subscriptions', () => seen.push('subscriptions'));
  sockets[0].message('subscriptions');
  sockets[0].message('unknown');
  assert.deepStrictEqual(seen, ['subscriptions']);
});

test('an unsubscribed listener hears nothing', async () => {
  const { app, sockets } = await open({ routes });
  let calls = 0;
  const off = app.events.on('settings', () => { calls += 1; });
  sockets[0].message('settings');
  off();
  sockets[0].message('settings');
  assert.strictEqual(calls, 1);
});

test('a lost socket reconnects and every listener re-reads once', async () => {
  const { app, sockets } = await open({ routes });
  let calls = 0;
  app.events.on('settings', () => { calls += 1; });
  sockets[0].close();
  assert.strictEqual(app.events.connected(), false);
  await sleep(1100);
  assert.strictEqual(sockets.length, 2);
  assert.strictEqual(app.events.connected(), true);
  assert.strictEqual(calls, 1);
});

test('a pushed settings change syncs Deep Flow without waiting for a poll', async () => {
  const { sockets, requests, settle } = await open({ routes });
  const before = requests.filter((r) => r.path === '/api/v1/settings').length;
  sockets[0].message('settings');
  await settle();
  assert.strictEqual(requests.filter((r) => r.path === '/api/v1/settings').length, before + 1);
});

test('followState re-reads on its topics only', async () => {
  const { app, sockets } = await open({ routes });
  let calls = 0;
  app.followState({ live: () => true, dispose() {} }, () => { calls += 1; return Promise.resolve(); }, { topics: ['subscriptions'], covered: true });
  sockets[0].message('settings');
  assert.strictEqual(calls, 0);
  sockets[0].message('subscriptions');
  assert.strictEqual(calls, 1);
});

const count = (requests, path) => requests.filter((r) => r.path === path).length;

test('pushed profile and settings changes reload the profile list', async () => {
  const profiles = { running: 'a', profiles: [{ id: 'a', name: 'Mum' }], switching: false, refused: null, showInTopBar: true };
  const { sockets, requests, settle } = await open({ routes: { ...routes, '/api/v1/profiles': profiles } });
  const before = count(requests, '/api/v1/profiles');
  sockets[0].message('profiles');
  sockets[0].message('settings');
  await settle();
  assert.strictEqual(count(requests, '/api/v1/profiles'), before + 2);
});

test('a pushed shelf change re-reads and repaints continue watching', async () => {
  let rows = [];
  const page = await open({ routes: { ...routes, '/api/v1/recommendations': { videos: [video(1)], hasMore: false }, '/api/v1/continue': () => ({ videos: rows }) } });
  const shelves = () => [...page.window.document.querySelectorAll('#screen .shelf-head h2')].map((el) => el.textContent);
  assert.ok(!shelves().includes('Continue watching'));
  rows = [video(2, { progress: 40 })];
  page.sockets[0].message('continue');
  await page.settle();
  assert.ok(shelves().includes('Continue watching'));
});

test('a pushed progress card repaints without re-reading the shelf', async () => {
  const page = await open({ routes: { ...routes, '/api/v1/recommendations': { videos: [video(1)], hasMore: false }, '/api/v1/continue': { videos: [video(2, { progress: 40 })] } } });
  const asked = () => page.requests.filter((r) => r.path === '/api/v1/continue').length;
  const bar = () => page.window.document.querySelector('#screen .shelf [style*="width"]').getAttribute('style');
  const before = asked();
  assert.ok(before > 0);
  assert.match(bar(), /40%/);
  page.sockets[0].message(`progress ${JSON.stringify({ url: video(2).url, progress: 55 })}`);
  await page.settle();
  assert.strictEqual(asked(), before);
  assert.match(bar(), /55%/);
});
