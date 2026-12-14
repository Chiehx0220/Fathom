const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const routes = {
  '/api/v1/recommendations': { videos: [video(1), video(2)], hasMore: false },
  '/send-link': { status: 200, body: { status: 'success', release_code: 'code' } },
};
const tick = () => new Promise((done) => { setTimeout(done, 30); });
const dialog = (document) => document.querySelector('#menu .menu-panel.confirm, .menu-panel.confirm');

test('the first phone connection on a grid layout suggests the TV layout, once, with the settings path', async () => {
  const { window, app } = await open({ routes, pointer: true });
  const { document } = window;
  await app.remote.pair({ silent: false });
  await tick();
  const panel = dialog(document);
  assert.ok(panel, 'suggestion shown');
  assert.match(panel.textContent, /TV layout/);
  assert.match(panel.textContent, /Settings › Layout/);
  assert.strictEqual(app.focus.el.dataset.key, 'confirm-ok', 'suggested choice preselected');
  assert.ok(document.querySelector('#screen .home-tabs'), 'grid layout still in place before choosing');

  document.querySelector('[data-key="confirm-ok"]').click();
  await tick();
  assert.strictEqual(app.layout.mode(), 'tv');
  assert.ok(document.querySelector('#screen .hero'), 'home redrawn as shelves');
  assert.strictEqual(document.querySelector('#screen .home-tabs'), null);

  window.localStorage.setItem('fathom-layout', 'grid');
  await app.remote.release();
  await app.remote.pair({ silent: false });
  await tick();
  assert.strictEqual(dialog(document), null, 'asked once only');
});

test('keeping the layout leaves it unchanged and still does not ask again', async () => {
  const { window, app } = await open({ routes, pointer: true });
  const { document } = window;
  await app.remote.pair({ silent: false });
  await tick();
  document.querySelector('[data-key="confirm-cancel"]').click();
  await tick();
  assert.strictEqual(app.layout.mode(), 'auto');
  assert.ok(document.querySelector('#screen .home-tabs'));
  assert.strictEqual(window.localStorage.getItem('fathom-remote-layout-asked'), '1');
});

test('no suggestion when the layout is already TV', async () => {
  const { window } = await open({ routes, pointer: false });
  await tick();
  assert.strictEqual(dialog(window.document), null);
});

test('choosing a layout in settings redraws kept screens', async () => {
  const { window, app } = await open({ routes: { ...routes, '/send-link': { status: 200, body: { status: 'busy', message: 'x' } } }, pointer: true });
  const { document } = window;
  assert.ok(document.querySelector('#screen .home-tabs'));
  window.location.hash = '#/settings';
  await tick();
  document.querySelector('[data-key="layout-tv"]').click();
  await tick();
  window.location.hash = '#/home';
  await tick();
  assert.ok(document.querySelector('#screen .hero'), 'home not served from the kept grid');
  assert.strictEqual(app.layout.mode(), 'tv');
});
