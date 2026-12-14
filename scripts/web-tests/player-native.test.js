const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const home = { '/api/v1/recommendations': { videos: [video(1)], hasMore: false }, '/api/v1/history': { videos: [] } };
const list = [1, 2, 3].map((n) => video(n));
const tick = () => new Promise((resolve) => setTimeout(resolve, 0));

const stage = async ({ available = 'available', paused = false, active = true } = {}) => {
  const page = await open({ routes: home });
  const { app, window } = page;
  const P = app.playerCore;
  const watchers = [];
  const media = {
    pictureInPictureAvailability: available,
    isPictureInPicture: false,
    requested: 0,
    async requestPictureInPicture() { media.requested++; media.isPictureInPicture = true; },
    async exitPictureInPicture() { media.isPictureInPicture = false; watchers.forEach((watch) => watch()); },
    subscribe(watch) { watchers.push(watch); return () => watchers.splice(watchers.indexOf(watch), 1); },
  };
  P.current = { info: { relatedVideos: [video(9)] } };
  P.tree = { host: { store: media }, skin: window.document.createElement('div'), media: { paused } };
  Object.defineProperty(window.navigator, 'userActivation', { value: { isActive: active }, configurable: true });
  return { P, media, watchers, element: window.document.querySelector('#stage') };
};

test('leaving the watch page keeps the in-page mini player and never opens picture-in-picture by itself', async () => {
  const { P, media, element } = await stage();
  P.dock.set('mini');
  await tick();
  assert.strictEqual(media.requested, 0);
  assert.strictEqual(element.hidden, false);
  assert.ok(element.classList.contains('mini'));
});

test('a picture-in-picture window opened by the button hides the mini player until it closes', async () => {
  const { P, media, element } = await stage();
  P.dock.set('mini');
  media.isPictureInPicture = true;
  P.dock.refresh();
  assert.strictEqual(element.hidden, true);
  media.isPictureInPicture = false;
  P.dock.refresh();
  assert.strictEqual(element.hidden, false);
});

test('returning to the watch page leaves picture-in-picture', async () => {
  const { P, media, element } = await stage();
  P.dock.set('mini');
  media.isPictureInPicture = true;
  P.dock.refresh();
  P.dock.set('full');
  await tick();
  assert.strictEqual(media.isPictureInPicture, false);
  assert.strictEqual(element.hidden, false);
});

test('the media keys offer next and previous only where the queue has a neighbour', async () => {
  const { app, window } = await open({ routes: home });
  const P = app.playerCore;
  const handlers = {};
  Object.defineProperty(window.navigator, 'mediaSession', { value: { setActionHandler: (action, handler) => { handlers[action] = handler; } }, configurable: true });
  P.current = { info: { relatedVideos: [video(9)] } };
  P.upNext.syncSession();
  assert.ok(handlers.nexttrack, 'related video');
  assert.strictEqual(handlers.previoustrack, null);

  app.queue.start(list, { from: 1 });
  P.upNext.syncSession();
  assert.ok(handlers.nexttrack && handlers.previoustrack);
  handlers.nexttrack();
  assert.ok(window.location.hash.includes(encodeURIComponent(list[2].url)));

  app.queue.visit(list[2].url);
  P.upNext.syncSession();
  assert.strictEqual(handlers.nexttrack, null);
  assert.ok(handlers.previoustrack);

  P.current = null;
  P.upNext.syncSession();
  assert.strictEqual(handlers.previoustrack, null);
});

test('requesting another video releases the old one at once and the new thumbnail holds the stage', async () => {
  const { app, window } = await open({ routes: home });
  const P = app.playerCore;
  const calls = [];
  const old = 'https://www.youtube.com/watch?v=old';
  P.current = { url: old, service: 0, info: {}, chapters: [], segments: [] };
  P.tree = { host: window.document.createElement('div'), skin: window.document.createElement('div'), media: { paused: false, pause: () => calls.push('pause'), removeAttribute() {} }, chapterUrl: '' };
  const veil = () => window.document.querySelector('#stage .stage-wait');

  app.player.request(0, old, 'same.jpg');
  assert.strictEqual(veil(), null, 'same video keeps playing');
  assert.ok(P.tree);

  app.player.request(0, 'https://www.youtube.com/watch?v=new', 'https://i.ytimg.com/vi/new/hqdefault.jpg');
  assert.deepStrictEqual(calls, ['pause']);
  assert.strictEqual(P.tree, null, 'old element tree released, its position can no longer be reported');
  assert.strictEqual(P.current, null);
  assert.strictEqual(veil().querySelector('img').getAttribute('src'), 'https://i.ytimg.com/vi/new/hqdefault.jpg');
  assert.ok(veil().querySelector('.spinner'));

  app.player.request(0, 'https://www.youtube.com/watch?v=new', 'other.jpg');
  assert.strictEqual(window.document.querySelectorAll('#stage .stage-wait').length, 1, 're-render of the same request is a no-op');

  app.player.request(0, 'https://www.youtube.com/watch?v=newer', '');
  assert.strictEqual(window.document.querySelectorAll('#stage .stage-wait').length, 1);
  assert.strictEqual(veil().querySelector('img'), null);

  app.player.dock('full');
  assert.strictEqual(window.document.querySelector('#stage').hidden, false);
  app.player.cancelRequest('https://www.youtube.com/watch?v=stale');
  assert.ok(veil(), 'another URL cannot cancel');
  app.player.cancelRequest('https://www.youtube.com/watch?v=newer');
  assert.ok(veil().classList.contains('gone'), 'dissolves instead of vanishing');
  assert.strictEqual(window.document.querySelector('#stage').hidden, true);
});

test('a linked video leaves its thumbnail for the placeholder, and a YouTube address has one without a link', async () => {
  const { app } = await open({ routes: home });
  app.link.watch(video(7, { thumbnailUrl: 'https://img/7.jpg' }));
  assert.strictEqual(app.posterOf(video(7).url), 'https://img/7.jpg');
  assert.strictEqual(app.posterOf('https://www.youtube.com/watch?v=abc123'), 'https://i.ytimg.com/vi/abc123/hqdefault.jpg');
  assert.strictEqual(app.posterOf('https://www.bilibili.com/video/BV1'), '');
});
