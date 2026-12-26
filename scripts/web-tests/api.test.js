const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const { APP, serverRoutes, load } = require('./harness');

const recording = (respond = () => ({ ok: true, status: 200, body: {} })) => {
  const urls = [];
  const fetch = async (url) => {
    urls.push(String(url));
    const answer = respond(String(url));
    return { ok: answer.ok, status: answer.status, json: async () => answer.body };
  };
  return { urls, fetch };
};

const api = (respond) => {
  const net = recording(respond);
  const { app } = load({ fetch: net.fetch });
  return { app, urls: net.urls };
};

test('requests drop empty parameters', async () => {
  const { app, urls } = api();
  await app.api.search(0, 'cats', undefined);
  await app.api.channel(5, '', null);
  assert.deepStrictEqual(urls, ['/api/v1/search?serviceId=0&q=cats', '/api/v1/channel?serviceId=5']);
});

test('remote and feed requests keep empty values and the server-built address', async () => {
  const { app, urls } = api();
  await app.api.sendLink({ id: '__connect_only__', release_code: '', takeover: 1 });
  await app.api.releaseLock('a b');
  await app.api.remoteState(new URLSearchParams({ release_code: 'k', title: 'a b', paused: 0 }));
  await app.api.danmaku('/danmaku?serviceId=5&id=x');
  await app.api.liveChat('/live_chat?id=r', null);
  await app.api.liveChat('/live_chat?id=r', 7);
  assert.deepStrictEqual(urls, [
    '/send-link?id=__connect_only__&release_code=&takeover=1',
    '/release-lock?release_code=a+b',
    '/remote-state?release_code=k&title=a+b&paused=0',
    '/danmaku?serviceId=5&id=x',
    '/live_chat?id=r',
    '/live_chat?id=r&since=7',
  ]);
});

test('a remote answer is read as it is, a failing one throws', async () => {
  const busy = api(() => ({ ok: true, status: 200, body: { status: 'busy' } }));
  assert.strictEqual((await busy.app.api.sendLink({})).status, 'busy');
  const down = api(() => ({ ok: false, status: 502, body: {} }));
  await assert.rejects(down.app.api.remoteState({}), /HTTP 502/);
});

test('a failing response throws the server message, else the status', async () => {
  const withBody = api(() => ({ ok: false, status: 400, body: { error: 'bad id' } }));
  await assert.rejects(withBody.app.api.video(0, 'x'), /bad id/);
  const bare = api(() => ({ ok: false, status: 500, body: {} }));
  await assert.rejects(bare.app.api.video(0, 'x'), /HTTP 500/);
});

test('slow lists are remembered, forgotten on request, and not kept after a failure', async () => {
  let fail = false;
  const { app, urls } = api(() => (fail ? { ok: false, status: 500, body: {} } : { ok: true, status: 200, body: { items: [] } }));
  await app.api.home(0);
  await app.api.home(0);
  assert.strictEqual(urls.length, 1);
  await app.api.home(5);
  assert.strictEqual(urls.length, 2);
  app.api.forget();
  await app.api.home(0);
  assert.strictEqual(urls.length, 3);

  fail = true;
  await assert.rejects(app.api.feed(0));
  fail = false;
  await app.api.feed(0);
  assert.strictEqual(urls.filter((u) => u.startsWith('/api/v1/feed')).length, 2);
});

test('loading more recommendations is never remembered', async () => {
  const { app, urls } = api();
  await app.api.recommendations(0, true);
  await app.api.recommendations(0, true);
  assert.deepStrictEqual(urls, ['/api/v1/recommendations?serviceId=0&more=1', '/api/v1/recommendations?serviceId=0&more=1']);
});

test('actions carry back=ajax and fail on a bad status', async () => {
  const ok = api();
  await ok.app.api.subscribe({ id: 'UC1', name: 'N', thumbnailUrl: 'u' }, true);
  assert.strictEqual(ok.urls[0], '/subscribe?action=subscribe&id=UC1&name=N&avatar=u&back=ajax');
  const bad = api(() => ({ ok: false, status: 403, body: {} }));
  await assert.rejects(bad.app.api.block('https://x', true), /HTTP 403/);
});

test('video actions send the fields the server saves', async () => {
  const { app, urls } = api();
  await app.api.watchLater({ url: 'U', title: 'T', channelName: 'C', thumbnailUrl: 'th', channelId: 'ch', duration: 19, serviceId: 5 }, true);
  const query = new URLSearchParams(urls[0].split('?')[1]);
  assert.strictEqual(urls[0].split('?')[0], '/watch_later_action');
  assert.deepStrictEqual(Object.fromEntries(query), {
    action: 'add', url: 'U', title: 'T', uploader: 'C', thumbnail: 'th', uploaderUrl: 'ch', duration: '19', type: 'video', serviceId: '5', back: 'ajax',
  });
});

test('progress is reported without waiting, and tells history listeners only when asked', async () => {
  const { app, urls } = api();
  let notified = 0;
  app.events = { on: () => () => {} };
  app.api.onHistoryChange(() => { notified++; });
  await app.api.progress('v', 0, 50, 120);
  assert.strictEqual(notified, 0);
  await app.api.progress('v', 0, 100, 120, { notify: true });
  assert.strictEqual(notified, 1);
  assert.match(urls[0], /^\/api\/v1\/watch_progress\?id=v&serviceId=0&positionSeconds=50&durationSeconds=120$/);
});

// Contract: every server path the scripts call must be a route the server serves.
test('every endpoint the scripts call exists in the server routes', () => {
  const routes = serverRoutes();
  const dir = path.join(APP, 'js');
  const used = new Map();
  for (const name of fs.readdirSync(dir).filter((n) => n.endsWith('.js'))) {
    const text = fs.readFileSync(path.join(dir, name), 'utf8');
    for (const m of text.matchAll(/\b(?:fetch|getJson|act|playlistAction)\(\s*['`](\/[A-Za-z0-9_\-/]+)/g)) used.set(m[1], name);
    for (const m of text.matchAll(/['`](\/api\/v1\/[a-z_/]+)/g)) used.set(m[1], name);
  }
  assert.ok(used.size > 20, `found only ${used.size} endpoints, the pattern is probably stale`);
  for (const [endpoint, file] of used) assert.ok(routes.has(endpoint), `${file} calls ${endpoint}, which the server does not serve`);
});

test('a screen-scoped api cancels reads with the screen but lets changes finish', async () => {
  const seen = {};
  const fetch = async (url, init) => {
    seen[String(url).split('?')[0]] = init?.signal;
    return { ok: true, status: 200, json: async () => ({}) };
  };
  const { app } = load({ fetch });
  const scoped = app.api.under(new AbortController().signal);
  await scoped.history();
  await scoped.settings({ theme: 'dark' });
  await scoped.playlistSet('p', { url: 'u', title: 't' }, true);
  await scoped.download('status', 0, 'u');
  await scoped.download('start', 0, 'u');
  assert.ok(seen['/api/v1/history'], 'reads carry the screen signal');
  assert.ok(seen['/api/v1/settings'] === undefined, 'a settings change is not cancelled');
  assert.ok(seen['/playlist_action'] === undefined, 'a playlist change is not cancelled');
  assert.ok(seen['/api/v1/download'] === undefined, 'the last download call (start) is not cancelled');
});

test('a handoff resolves to the delivery outcome the phone reports', async () => {
  const fetch = async () => ({ ok: true, status: 200, json: async () => ({ status: 'success', message: 'notified' }) });
  const { app } = load({ fetch });
  assert.equal(await app.api.handoff('u', 1, 2, 't'), 'notified');
});
