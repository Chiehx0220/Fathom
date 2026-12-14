const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const picks = [video(1), video(2), video(3, { isShort: true }), video(4)];
const base = { '/api/v1/recommendations': { videos: picks, hasMore: false } };
const text = (nodes) => [...nodes].map((node) => node.textContent);
const tick = () => new Promise((done) => { setTimeout(done, 20); });

test('grid home is one recommendation list under a pill row, with no featured video or shelves', async () => {
  const { window } = await open({ routes: base, pointer: true });
  const { document } = window;
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .home-tabs .pill')), ['All']);
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .grid .card-title')), ['Video 1', 'Video 2', 'Video 4']);
  assert.strictEqual(document.querySelector('#screen .hero'), null);
  assert.strictEqual(document.querySelector('#screen .shelf'), null);
});

test('continue watching is one sideways row of rows with the remaining share', async () => {
  const seen = [1, 2, 3, 4, 5].map((n) => video(10 + n, { progress: 20 * n - 10 }));
  const { window } = await open({ routes: { ...base, '/api/v1/continue': { videos: seen } }, pointer: true });
  const { document } = window;
  assert.strictEqual(document.querySelector('#screen .resume h2').textContent, 'Continue watching');
  assert.strictEqual(document.querySelectorAll('#screen .resume .row-wrap > .row .row-item').length, 5);
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .resume .resume-left')), ['90% left', '70% left', '50% left', '30% left', '10% left']);
});

test('watch later and subscriptions become pills that swap the list in place', async () => {
  const later = [video(21), video(22)];
  const feed = [video(31)];
  const routes = { ...base, '/api/v1/library': { watchLater: later }, '/api/v1/feed': { videos: feed } };
  const { window } = await open({ routes, pointer: true });
  const { document } = window;
  await tick();
  assert.deepStrictEqual(text(document.querySelectorAll('.home-tabs .pill')), ['All', 'Subscriptions', 'Watch later2']);
  const titles = () => text(document.querySelectorAll('#screen .grid .card-title'));

  document.querySelector('.home-tabs [data-tab="later"]').click();
  await tick();
  assert.deepStrictEqual(titles(), ['Video 21', 'Video 22']);
  assert.ok(document.querySelector('.home-tabs [data-tab="later"]').classList.contains('on'));
  assert.ok(!document.querySelector('.home-tabs [data-tab="all"]').classList.contains('on'));

  document.querySelector('.home-tabs [data-tab="subs"]').click();
  await tick();
  assert.deepStrictEqual(titles(), ['Video 31']);

  document.querySelector('.home-tabs [data-tab="all"]').click();
  await tick();
  assert.deepStrictEqual(titles(), ['Video 1', 'Video 2', 'Video 4']);
});

test('shelf layout keeps the featured video and sideways shelves', async () => {
  const { window } = await open({ routes: { ...base, '/api/v1/library': { watchLater: [video(21)] } } });
  const { document } = window;
  assert.strictEqual(document.querySelector('#screen .hero h1').textContent, 'Video 1');
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .shelf h2')), ['Watch later', 'Recommended']);
  assert.strictEqual(document.querySelector('#screen .home-tabs'), null);
});

test('a recommendation failure in the grid shows the error under the pills and the other tabs still work', async () => {
  const routes = { '/api/v1/recommendations': { status: 500, body: { error: 'down' } }, '/api/v1/home': { status: 500, body: { error: 'down' } }, '/api/v1/library': { watchLater: [video(21)] } };
  const { window } = await open({ routes, pointer: true });
  const { document } = window;
  await tick();
  assert.ok(document.querySelector('#screen .home-tabs'), 'pills stay');
  assert.strictEqual(document.querySelector('#screen .grid'), null);
  document.querySelector('.home-tabs [data-tab="later"]').click();
  await tick();
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .grid .card-title')), ['Video 21']);
});
