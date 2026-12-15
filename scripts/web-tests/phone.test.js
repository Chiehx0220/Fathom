const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll } = require('./dom-harness');

afterEach(closeAll);

const base = { '/api/v1/home': {}, '/api/v1/settings': () => ({ autoplay: true, deepFlow: false, deepFlowEndsAt: 0 }) };

test('adopting an unchanged body stays silent, a changed one notifies once', async () => {
  const { app, settle } = await open({ routes: base });
  await settle();
  let calls = 0;
  app.phone.onChange(() => { calls += 1; });
  app.phone.adopt({ autoplay: true, deepFlow: false, deepFlowEndsAt: 0 });
  assert.strictEqual(calls, 0);
  app.phone.adopt({ autoplay: false, deepFlow: false, deepFlowEndsAt: 0 });
  assert.strictEqual(calls, 1);
  assert.strictEqual(app.phone.get('autoplay'), false);
});

test('a write shows at once and is restored with a notice when the phone refuses', async () => {
  const { app, window, settle } = await open({ routes: { ...base, '/api/v1/settings': (params) => (params.autoplay ? { status: 500, body: {} } : { autoplay: true, deepFlow: false, deepFlowEndsAt: 0 }) } });
  await settle();
  const write = app.phone.set({ autoplay: false });
  assert.strictEqual(app.phone.get('autoplay'), false);
  await write.catch(() => {});
  assert.strictEqual(app.phone.get('autoplay'), true);
  assert.ok(window.document.querySelector('.toast'));
});

test('Deep Flow follows the shared settings', async () => {
  const { app } = await open({ routes: base });
  app.phone.adopt({ deepFlow: true, deepFlowEndsAt: 0 });
  assert.strictEqual(app.deepFlow.active, true);
  app.phone.adopt({ deepFlow: false, deepFlowEndsAt: 0 });
  assert.strictEqual(app.deepFlow.active, false);
});

test('a lost socket is not polled around: the reconnect rereads the mirror once', async () => {
  const { sockets, requests, settle } = await open({ routes: base });
  const reads = () => requests.filter((r) => r.path === '/api/v1/settings').length;
  await settle();
  const before = reads();
  sockets[0].close();
  await new Promise((resolve) => setTimeout(resolve, 1100));
  assert.strictEqual(sockets.length, 2);
  assert.strictEqual(reads(), before + 1);
  await new Promise((resolve) => setTimeout(resolve, 3200));
  assert.strictEqual(reads(), before + 1);
});
