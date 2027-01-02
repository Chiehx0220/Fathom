const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const picks = [video(1, { id: 'id1' }), video(2, { id: 'id2' }), video(3, { id: 'id3' })];
const routes = (seen, more = {}) => ({ '/api/v1/recommendations': { videos: picks, hasMore: false }, '/api/v1/continue': { videos: seen }, ...more });
const seen = (n, progress = 40) => video(n, { progress });
const view = ({ document }) => ({
  lead: document.querySelector('#screen .hero h1')?.textContent,
  bar: document.querySelector('#screen .hero .prog i')?.getAttribute('style'),
  rows: Object.fromEntries([...document.querySelectorAll('#screen .shelf')].map((row) => [
    row.querySelector('h2').textContent, [...row.querySelectorAll('.card-title')].map((el) => el.textContent)])),
});
const choose = async (page, label, target = '[data-key="hero-play"]') => {
  page.app.focus.select(page.window.document.querySelector(target));
  page.window.document.dispatchEvent(new page.window.KeyboardEvent('keydown', { key: 'm', bubbles: true, cancelable: true }));
  [...page.window.document.querySelectorAll('.menu-item')].find((el) => el.textContent.endsWith(label)).click();
  await page.settle();
};

test('the featured unfinished video carries its progress and leaves the continue row', async () => {
  const { window } = await open({ routes: routes([seen(11, 77), seen(12), seen(13)]) });
  assert.deepStrictEqual(view(window), {
    lead: 'Video 11', bar: 'width:77%', rows: { 'Continue watching': ['Video 12', 'Video 13'], Recommended: ['Video 1', 'Video 2', 'Video 3'] } });
});

test('a single unfinished video leaves no continue row, nor its placeholder on the next visit', async () => {
  const { window } = await open({ routes: routes([seen(11)]) });
  assert.deepStrictEqual(Object.keys(view(window).rows), ['Recommended']);
  assert.strictEqual(window.localStorage.getItem('fathom.home.resume'), '0');
});

test('a featured recommendation has no progress, leaves its row and still counts as shown', async () => {
  const { window } = await open({ routes: routes([]) });
  assert.deepStrictEqual(view(window), { lead: 'Video 1', bar: undefined, rows: { Recommended: ['Video 2', 'Video 3'] } });
  assert.deepStrictEqual([...window.document.querySelectorAll('#screen [data-vid]')].map((el) => el.dataset.vid), ['id1', 'id2', 'id3']);
});

test('a video started elsewhere takes the lead and the recommendation returns to its row', async () => {
  let rows = [];
  const page = await open({ routes: routes([], { '/api/v1/continue': () => ({ videos: rows }) }) });
  rows = [seen(11)];
  page.sockets[0].message('continue');
  await page.settle();
  assert.deepStrictEqual(view(page.window), { lead: 'Video 11', bar: 'width:40%', rows: { Recommended: ['Video 1', 'Video 2', 'Video 3'] } });
});

test('a selected card that becomes the featured video hands the selection to its button', async () => {
  let rows = [seen(11), seen(12), seen(13)];
  const page = await open({ routes: routes([], { '/api/v1/continue': () => ({ videos: rows }) }) });
  page.app.focus.select(page.window.document.querySelectorAll('#screen .card')[1]);
  rows = [rows[2], rows[0], rows[1]];
  page.sockets[0].message('continue');
  await page.settle();
  assert.strictEqual(view(page.window).lead, 'Video 13');
  assert.strictEqual(page.app.focus.el.dataset.key, 'hero-play');
});

test('the featured video keeps the options menu; dismissing it brings the next one forward', async () => {
  const page = await open({ routes: routes([seen(11), seen(12)], { '/video_feedback': {} }) });
  await choose(page, 'Not interested');
  assert.deepStrictEqual(view(page.window), { lead: 'Video 12', bar: 'width:40%', rows: { Recommended: ['Video 1', 'Video 2', 'Video 3'] } });
  assert.strictEqual(page.app.focus.el.dataset.key, 'hero-play');
});

test('blocking the featured channel drops its other videos too', async () => {
  const same = { channelId: 'UC11' };
  const page = await open({ routes: routes([seen(11), { ...seen(12), ...same }, seen(13)], { '/block_channel': {} }) });
  await choose(page, 'Block channel');
  assert.strictEqual(view(page.window).lead, 'Video 13');
  assert.deepStrictEqual(Object.keys(view(page.window).rows), ['Recommended']);
});

test('blocking a channel from a row drops its featured video too', async () => {
  const same = { channelId: 'UC11' };
  const page = await open({ routes: routes([seen(11), { ...seen(12), ...same }, seen(13), seen(14)], { '/block_channel': {} }) });
  await choose(page, 'Block channel', '#screen .card');
  const { lead, rows } = view(page.window);
  assert.strictEqual(lead, 'Video 13');
  assert.deepStrictEqual(rows['Continue watching'], ['Video 14']);
  assert.ok(page.app.focus.el.isConnected);
});
