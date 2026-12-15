const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const home = { '/api/v1/recommendations': { videos: [video(1)], hasMore: false }, '/api/v1/history': { videos: [] } };
const list = [1, 2, 3, 4].map((n) => video(n));
const titles = (videos) => Array.from(videos, (v) => v.title);
const plain = (value) => JSON.parse(JSON.stringify(value));

test('starting a queue dedupes, opens the first video and reports the position', async () => {
  const { app, window } = await open({ routes: home });
  app.queue.start([...list, list[0]]);
  assert.ok(window.location.hash.includes(encodeURIComponent(list[0].url)));
  assert.strictEqual(app.queue.active(), true);
  assert.deepStrictEqual(plain(app.queue.position()), { at: 1, of: 4 });
  assert.deepStrictEqual(titles(app.queue.upcoming()), ['Video 2', 'Video 3', 'Video 4']);
});

test('next and previous follow the list; the end is null unless looping all', async () => {
  const { app } = await open({ routes: home });
  app.queue.start(list, { from: 2 });
  assert.strictEqual(app.queue.current().title, 'Video 3');
  assert.strictEqual(app.queue.previous().title, 'Video 2');
  assert.strictEqual(app.queue.next().title, 'Video 4');
  app.queue.visit(list[3].url);
  assert.strictEqual(app.queue.next(), null);
  app.queue.setLoop('all');
  assert.strictEqual(app.queue.next().title, 'Video 1');
});

test('visiting a video of the queue moves the position, an unrelated video leaves it alone', async () => {
  const { app } = await open({ routes: home });
  app.queue.start(list);
  app.queue.visit(list[2].url);
  assert.strictEqual(app.queue.position().at, 3);
  app.queue.visit('https://www.youtube.com/watch?v=other');
  assert.strictEqual(app.queue.position().at, 3);
});

test('shuffle keeps the current video first and every video once, and turning it off restores list order', async () => {
  const { app } = await open({ routes: home });
  app.queue.start(list, { shuffle: true, from: 1 });
  assert.strictEqual(app.queue.current().title, 'Video 2');
  assert.deepStrictEqual(titles([app.queue.current(), ...app.queue.upcoming()]).sort(), ['Video 1', 'Video 2', 'Video 3', 'Video 4']);
  app.queue.toggleShuffle();
  assert.strictEqual(app.queue.shuffle(), false);
  assert.strictEqual(app.queue.current().title, 'Video 2');
  assert.deepStrictEqual(titles(app.queue.upcoming()), ['Video 3', 'Video 4']);
  assert.strictEqual(app.queue.previous().title, 'Video 1');
});

test('clearing the queue ends it', async () => {
  const { app } = await open({ routes: home });
  app.queue.start(list);
  app.queue.clear();
  assert.strictEqual(app.queue.active(), false);
  assert.strictEqual(app.queue.next(), null);
});

test('Play all on a saved list starts a queue with its videos', async () => {
  const page = await open({ routes: { ...home, '/api/v1/library': { channels: [], playlists: [], mine: [], watchLater: list } }, hash: '#/library?tab=later' });
  page.window.document.querySelector('[data-key="play-all"]').click();
  assert.strictEqual(page.app.queue.active(), true);
  assert.strictEqual(page.app.queue.position().of, 4);
  page.window.document.querySelector('[data-key="shuffle-all"]');
});

const ended = async (loop, queueList = list, extra = {}) => {
  const page = await open({ routes: { ...home, ...extra } });
  const { requests, sockets, settle } = page;
  const { app, window } = page;
  app.queue.start(queueList);
  if (loop) app.queue.setLoop(loop);
  const calls = [];
  app.player.seekTo = (t) => calls.push(['seek', t]);
  app.player.snapshot = () => ({ paused: true });
  app.player.toggle = () => calls.push(['toggle']);
  const P = app.playerCore;
  P.current = { info: { related: [video(9)] } };
  P.tree = { skin: window.document.createElement('div') };
  P.dockMode = 'full';
  return { app, P, calls, requests, sockets, settle };
};

test('when a video ends, the queue decides what comes next', async () => {
  const { P } = await ended();
  P.upNext.schedule();
  assert.strictEqual(P.tree.skin.querySelector('.upnext-title').textContent, 'Video 2');
  P.upNext.cancel();
});

test('the up-next card survives the mini player and counts only in the full dock', async () => {
  const { app, P } = await ended();
  P.tree.media = { paused: true };
  const card = () => P.tree.skin.querySelector('.upnext');
  P.upNext.schedule();
  assert.strictEqual(P.upNext.active(), true);
  P.dock.set('mini');
  assert.ok(card());
  assert.strictEqual(P.upNext.active(), false);
  assert.strictEqual(P.upNext.back('back'), false);
  P.dock.set('full');
  assert.strictEqual(P.upNext.active(), true);
  P.dock.set('off');
  assert.strictEqual(card(), null);
  // Ended while mini: offered on return.
  P.dock.set('mini');
  P.upNext.schedule();
  assert.strictEqual(P.upNext.active(), false);
  P.dock.set('full');
  assert.strictEqual(P.upNext.active(), true);
  P.upNext.cancel();
  assert.strictEqual(app.player.upNextActive, false);
});

test('loop one replays the same video instead of offering another', async () => {
  const { P, calls } = await ended('one');
  P.upNext.schedule();
  assert.deepStrictEqual(calls, [['seek', 0], ['toggle']]);
  assert.strictEqual(P.tree.skin.querySelector('.upnext'), null);
});

test('the end of an unlooped queue offers nothing, not a related video', async () => {
  const { app, P } = await ended(null, [list[0]]);
  assert.strictEqual(app.queue.next(), null);
  P.upNext.schedule();
  assert.strictEqual(P.tree.skin.querySelector('.upnext'), null);
});

test('the phone autoplay delay sets the countdown, and none switches at once', async () => {
  const timed = await ended();
  timed.app.phone.adopt({ autoplayDelay: '3' });
  timed.P.upNext.schedule();
  assert.strictEqual(timed.P.tree.skin.querySelector('.upnext-n b').textContent, '3');
  timed.P.upNext.cancel();

  const { P, app } = await ended();
  app.phone.adopt({ autoplayDelay: '0' });
  P.upNext.schedule();
  assert.strictEqual(P.upNext.active(), false);
  assert.strictEqual(app.player.upNextActive, false);
});

test('the phone autoplay switch shows the card idle, and the card writes it back', async () => {
  const { P, requests, app } = await ended();
  app.queue.clear();
  P.current.info.relatedVideos = [video(9)];
  app.phone.adopt({ autoplay: false });
  P.upNext.schedule();
  assert.strictEqual(P.upNext.active(), true);
  assert.strictEqual(P.tree.skin.querySelector('.upnext-n').hidden, true);
  P.tree.skin.querySelector('.upnext-auto').click();
  assert.strictEqual(app.phone.get('autoplay'), true);
  assert.ok(requests.some((r) => r.path === '/api/v1/settings' && String(new URLSearchParams(r.params).get('autoplay')) === 'true'));
  P.upNext.cancel();
});

test('a pushed phone setting change updates the open up-next card', async () => {
  const phone = { queueAutoplay: true, autoplayDelay: '3' };
  const { P, sockets, settle } = await ended(undefined, list, { '/api/v1/settings': () => ({ ...phone }) });
  await settle();
  P.upNext.schedule();
  assert.strictEqual(P.tree.skin.querySelector('.upnext-auto').getAttribute('aria-checked'), 'true');
  Object.assign(phone, { queueAutoplay: false, autoplayDelay: '10' });
  sockets[0].message('settings');
  await settle();
  assert.strictEqual(P.tree.skin.querySelector('.upnext-auto').getAttribute('aria-checked'), 'false');
  assert.strictEqual(P.tree.skin.querySelector('.upnext-n').hidden, true);
  P.upNext.cancel();
});

test('with a queue the card switch is the queue autoplay, not the related one', async () => {
  const { P, requests, app } = await ended();
  app.phone.adopt({ autoplay: false, queueAutoplay: true });
  P.upNext.schedule();
  assert.strictEqual(P.tree.skin.querySelector('.upnext-auto').getAttribute('aria-checked'), 'true');
  P.tree.skin.querySelector('.upnext-auto').click();
  assert.strictEqual(app.phone.get('queueAutoplay'), false);
  assert.strictEqual(app.phone.get('autoplay'), false);
  assert.ok(requests.some((r) => r.path === '/api/v1/settings' && String(new URLSearchParams(r.params).get('queueAutoplay')) === 'false'));
  P.upNext.cancel();
});
