const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const picks = [video(1), video(2), video(3, { isShort: true }), video(4)];
const base = { '/api/v1/recommendations': { videos: picks, hasMore: false } };
const text = (nodes) => [...nodes].map((node) => node.textContent);
const tick = () => new Promise((done) => { setTimeout(done, 20); });

test('grid home is one recommendation list with no title, pills, featured video or shelves', async () => {
  const { window } = await open({ routes: base, pointer: true });
  const { document } = window;
  assert.strictEqual(document.querySelector('#screen :is(.pill, h2)'), null);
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

test('scrolling on repeats rounds without new videos until one brings some', async () => {
  let rounds = 0;
  const feed = (params) => {
    if (params.more) rounds++;
    return { videos: rounds < 3 ? picks : [...picks, video(5)], hasMore: rounds < 3 };
  };
  const { window } = await open({ routes: { '/api/v1/recommendations': feed }, pointer: true });
  const { document } = window;
  // Arrival selects a card near the end: next page.
  await tick();
  assert.strictEqual(rounds, 3);
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .grid .card:not(.ghost) .card-title')), ['Video 1', 'Video 2', 'Video 4', 'Video 5']);
  assert.ok(!document.querySelector('#screen .more').classList.contains('manual'));
});

test('rounds that never bring a new video end in a retry button', async () => {
  let rounds = 0;
  const feed = (params) => { if (params.more) rounds++; return { videos: picks, hasMore: true }; };
  const { window } = await open({ routes: { '/api/v1/recommendations': feed }, pointer: true });
  await tick();
  assert.strictEqual(rounds, 5);
  assert.ok(window.document.querySelector('#screen .more').classList.contains('manual'));
});

test('shelf layout keeps the featured video and sideways shelves', async () => {
  const { window } = await open({ routes: { ...base, '/api/v1/library': { watchLater: [video(21)] } } });
  const { document } = window;
  assert.strictEqual(document.querySelector('#screen .hero h1').textContent, 'Video 1');
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .shelf h2')), ['Watch later', 'Recommended']);
  assert.strictEqual(document.querySelector('#screen .grid'), null);
});

test('a recommendation failure in the grid keeps the continue strip above the error', async () => {
  const routes = { '/api/v1/recommendations': { status: 500, body: { error: 'down' } }, '/api/v1/continue': { videos: [video(11, { progress: 40 })] } };
  const { window } = await open({ routes, pointer: true });
  const { document } = window;
  await tick();
  assert.ok(document.querySelector('#screen .resume'));
  assert.strictEqual(document.querySelector('#screen .grid'), null);
});
