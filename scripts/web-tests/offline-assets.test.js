const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll } = require('./dom-harness');

afterEach(closeAll);

const marks = (page) => [...page.window.document.querySelectorAll('.brand-mark')].map((img) => img.getAttribute('src'));

test('the header mark is kept as a local copy, so a header rebuilt without the phone still shows it', async () => {
  const page = await open({ routes: { '/app-icon.png': 'png' } });
  assert.strictEqual(page.requests.filter((r) => r.path === '/app-icon.png').length, 1);
  page.app.renderTop();
  page.app.renderTop();
  assert.deepStrictEqual(marks(page), ['blob:mark']);
  assert.strictEqual(page.requests.filter((r) => r.path === '/app-icon.png').length, 1);
});

test('an icon the phone cannot give leaves the link address in place', async () => {
  const page = await open();
  page.app.renderTop();
  assert.deepStrictEqual(marks(page), ['http://localhost/app-icon.png']);
});

test('a launcher icon switch on the phone replaces the mark in place, without a reload', async () => {
  const page = await open({ routes: { '/app-icon.png': 'png', '/api/v1/settings': () => ({ appIcon: 'a' }) } });
  const before = page.requests.filter((r) => r.path === '/app-icon.png').length;
  let n = 0;
  page.window.URL.createObjectURL = () => 'blob:mark' + (++n);
  page.app.phone.adopt({ appIcon: 'b' });
  await page.settle();
  assert.strictEqual(page.requests.filter((r) => r.path === '/app-icon.png').length, before + 1);
  assert.deepStrictEqual(marks(page), ['blob:mark1']);
});

test('the unreachable-phone art is kept as a local copy too', async () => {
  const page = await open({ routes: { '/lighthouse.svg': '<svg/>' } });
  const view = page.app.offline(() => {});
  assert.strictEqual(view.querySelector('.notice-art').getAttribute('src'), 'blob:mark');
});

test('every phone-away screen keeps its own art', async () => {
  const page = await open({ routes: { '/lighthouse.svg': '<svg/>' } });
  const first = page.app.offline(() => {});
  const second = page.app.offline(() => {});
  for (const view of [first, second]) assert.ok(view.querySelector('.notice-art'));
});

test('the search page says the phone is unreachable instead of showing an empty history', async () => {
  const refused = () => { throw new TypeError('Failed to fetch'); };
  const page = await open({ routes: { '/search-history': refused }, hash: '#/search' });
  await page.settle();
  const doc = page.window.document;
  assert.ok(doc.querySelector('#away .notice-art'));
  assert.ok(doc.querySelector('#screen').hidden);
  assert.ok(!doc.querySelector('#screen .empty-art'));
});

test('an answered history with nothing in it still gets the empty state', async () => {
  const page = await open({ routes: { '/search-history': [] }, hash: '#/search' });
  await page.settle();
  assert.ok(page.window.document.querySelector('#screen .empty-art'));
});

test('one phone-away screen stands for the whole page, whoever reports it', async () => {
  const page = await open({ routes: { '/search-history': [] }, hash: '#/search' });
  await page.settle();
  const doc = page.window.document;
  const gone = Object.assign(new Error('Failed to fetch'), { unreachable: true });
  const slots = [page.app.failure(gone, () => {}), page.app.failure(gone, () => {})];
  assert.deepStrictEqual(slots.map((slot) => slot.childNodes.length), [0, 0]);
  assert.strictEqual(doc.querySelectorAll('#away').length, 1);
  assert.ok(doc.querySelector('#screen').hidden);
});

test('leaving the page puts the phone-away screen down and drops what failed', async () => {
  let down = true;
  const history = () => { if (down) throw new TypeError('Failed to fetch'); return []; };
  const page = await open({ routes: { '/search-history': history }, hash: '#/search' });
  await page.settle();
  down = false;
  page.window.location.hash = '#/settings';
  await page.settle();
  const doc = page.window.document;
  assert.ok(!doc.querySelector('#away'));
  assert.ok(!doc.querySelector('#screen').hidden);
  page.window.location.hash = '#/search';
  await page.settle();
  assert.ok(doc.querySelector('#screen .empty-art'), 'rendered again, not the failed copy');
});

test('the page being left lingers as an inert copy while the phone-away screen rises', async () => {
  const page = await open({ routes: { '/search-history': ['cats'] }, hash: '#/search' });
  await page.settle();
  const doc = page.window.document;
  page.app.away.show();
  const copy = doc.querySelector('.handover');
  assert.ok(copy.inert && copy.textContent.includes('cats'));
  assert.ok(!copy.querySelector('[data-f], [data-key], [id]'), 'out of reach of focus and lookups');
  assert.ok(page.window.animations.some((a) => a.element.id === 'away'));
  await new Promise((done) => setTimeout(done, 400));
  assert.ok(!doc.querySelector('.handover'));
});

test('with motion off the phone-away screen swaps in at once', async () => {
  const page = await open({ routes: { '/search-history': [] }, hash: '#/search' });
  await page.settle();
  page.window.document.documentElement.dataset.motion = 'off';
  page.app.away.show();
  assert.ok(!page.window.document.querySelector('.handover'));
});
