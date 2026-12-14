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

test('leaving the watch page while playing hands the stream to picture-in-picture, and closing it brings the mini player back', async () => {
  const { P, media, element } = await stage();
  P.dock.set('mini', { native: true });
  await tick();
  assert.strictEqual(media.requested, 1);
  assert.strictEqual(element.hidden, true);
  media.isPictureInPicture = false;
  P.dock.refresh();
  assert.strictEqual(element.hidden, false);
});

test('returning to the watch page leaves picture-in-picture', async () => {
  const { P, media, element } = await stage();
  P.dock.set('mini', { native: true });
  await tick();
  P.dock.set('full');
  await tick();
  assert.strictEqual(media.isPictureInPicture, false);
  assert.strictEqual(element.hidden, false);
});

test('the mini player stays when picture-in-picture is unsupported, paused, not asked for, or not a user gesture', async () => {
  for (const [options, mode] of [
    [{ available: 'unsupported' }, { native: true }],
    [{ paused: true }, { native: true }],
    [{ active: false }, { native: true }],
    [{}, {}],
  ]) {
    const { P, media, element } = await stage(options);
    P.dock.set('mini', mode);
    await tick();
    assert.strictEqual(media.requested, 0);
    assert.strictEqual(element.hidden, false);
    await closeAll();
  }
});

test('moving between pages in the mini player does not reopen a closed picture-in-picture window', async () => {
  const { P, media } = await stage();
  P.dock.set('mini', { native: true });
  await tick();
  media.isPictureInPicture = false;
  P.dock.set('mini', { native: true });
  await tick();
  assert.strictEqual(media.requested, 1);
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
