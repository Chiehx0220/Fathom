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

test('the search page says the phone is unreachable instead of showing an empty history', async () => {
  const refused = () => { throw new TypeError('Failed to fetch'); };
  const page = await open({ routes: { '/search-history': refused }, hash: '#/search' });
  await page.settle();
  const screen = page.window.document.querySelector('#screen');
  assert.ok(screen.querySelector('input'));
  assert.ok(screen.querySelector('.notice-art'));
  assert.ok(!screen.querySelector('.empty-art'));
});

test('an answered history with nothing in it still gets the empty state', async () => {
  const page = await open({ routes: { '/search-history': [] }, hash: '#/search' });
  await page.settle();
  assert.ok(page.window.document.querySelector('#screen .empty-art'));
});

test('the search page is not kept while it shows the phone-away notice', async () => {
  const refused = () => { throw new TypeError('Failed to fetch'); };
  const page = await open({ routes: { '/search-history': refused }, hash: '#/search' });
  await page.settle();
  assert.strictEqual(page.app.screens.search.keepFor({}), 0);
});
