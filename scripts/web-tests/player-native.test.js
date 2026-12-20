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

test('the stage thumbnail shows until the video has a first frame, then dissolves', async () => {
  const { app, window } = await open({ routes: home });
  const P = app.playerCore;
  const veils = () => [...window.document.querySelectorAll('#stage .stage-wait')];
  P.requested = { service: 0, url: 'a', poster: 'a.jpg' };
  P.build.paintStage();
  assert.strictEqual(veils().length, 1);
  P.build.paintStage();
  assert.strictEqual(veils().length, 1, 'repaint keeps the same element');

  P.firstFrame = 'other';
  P.build.paintStage();
  assert.strictEqual(veils().length, 1, 'another video\'s frame does not count');
  assert.ok(!veils()[0].classList.contains('gone'));

  P.firstFrame = 'a';
  P.build.paintStage();
  assert.ok(veils()[0].classList.contains('gone'));

  P.firstFrame = null;
  P.build.paintStage();
  assert.strictEqual(veils().length, 1, 'frame gone (rebuild): thumbnail returns, stale one replaced');
  assert.ok(!veils()[0].classList.contains('gone'));
});

test('a clicked card lends its loaded picture as the placeholder of the video it opens', async () => {
  const { app, window } = await open({ routes: home });
  const url = video(7).url;
  const card = window.document.createElement('a');
  card.className = 'card';
  card.item = { url };
  card.innerHTML = '<div class="thumb"><img src="https://img/7.jpg" alt=""></div>';
  window.document.body.append(card);
  card.dispatchEvent(new window.MouseEvent('click', { bubbles: true, cancelable: true }));
  assert.strictEqual(app.posterFor(url), 'https://img/7.jpg');
  assert.strictEqual(app.posterFor('https://www.youtube.com/watch?v=abc123'), 'https://i.ytimg.com/vi/abc123/hqdefault.jpg');
  assert.strictEqual(app.posterFor('https://www.bilibili.com/video/BV1'), '');
});

test('parts end their per-video state through release hooks, with the old player still in place', async () => {
  const { app, window } = await open({ routes: home });
  const P = app.playerCore;
  const old = 'https://www.youtube.com/watch?v=old';
  const seen = [];
  P.on('release', () => seen.push({ current: P.current?.url, tree: !!P.tree }));
  P.current = { url: old, service: 0, info: { title: 'Old' }, chapters: [], segments: [], audioOnly: false };
  P.tree = { host: window.document.createElement('div'), skin: window.document.createElement('div'), media: { paused: false, pause() {}, removeAttribute() {} }, chapterUrl: '' };

  assert.strictEqual(app.player.toggleAudioOnly(), true);
  assert.ok(window.document.querySelector('#stage').classList.contains('audio-only'));

  app.player.request(0, old, '');
  assert.deepStrictEqual(seen, [], 'same video: nothing ends');

  app.player.request(0, 'https://www.youtube.com/watch?v=new', '');
  assert.deepStrictEqual(seen, [{ current: old, tree: true }], 'hooks see the old video and its player');
  assert.strictEqual(P.current, null);
  assert.ok(!window.document.querySelector('#stage').classList.contains('audio-only'));

  app.player.close();
  assert.strictEqual(seen.length, 2);
  assert.ok(P.live(null) && !P.live({}), 'a session is live only while it is the current one');
});

test('the loading mark morphs and turns, sits on a base over images, and only turns with motion off', async () => {
  const { app, window } = await open({ routes: home });
  window.animations.length = 0;
  const plain = app.loading().firstChild;
  assert.strictEqual(plain.className, 'loader');
  const own = window.animations.filter((a) => a.element === plain.firstChild);
  assert.strictEqual(own.length, 2, 'outline morph and rotation');
  assert.strictEqual(own[0].keyframes.length, 6, 'five outlines, back to the first');
  assert.ok(own[0].keyframes.every((frame) => frame.clipPath.startsWith('polygon(')));

  app.playerCore.requested = { service: 0, url: 'a', poster: '' };
  app.playerCore.build.paintStage();
  assert.strictEqual(window.document.querySelector('#stage .stage-wait .loader').className, 'loader contained');

  window.document.documentElement.dataset.motion = 'off';
  window.animations.length = 0;
  const still = app.loading().firstChild;
  assert.strictEqual(window.animations.filter((a) => a.element === still.firstChild).length, 1, 'rotation only');
  assert.ok(still.firstChild.style.clipPath.startsWith('polygon('), 'fixed outline');
});

test('a replaced dock glide keeps the new one styled when the old cancel event arrives late', async () => {
  const { P, element } = await stage();
  const runs = [];
  element.getBoundingClientRect = () => (element.classList.contains('mini')
    ? { left: 700, top: 500, width: 280, height: 157 }
    : { left: 30, top: 96, width: 950, height: 534 });
  element.animate = () => {
    const run = { cancelled: false, cancel() { run.cancelled = true; setTimeout(() => run.oncancel?.(), 0); } };
    runs.push(run);
    return run;
  };
  P.dock.set('full');
  P.dock.set('mini');
  P.dock.set('full');
  assert.strictEqual(runs.length, 2);
  assert.ok(runs[0].cancelled);
  await tick();
  assert.strictEqual(element.style.clipPath, 'none');
  P.dock.set('mini');
  assert.ok(runs[1].cancelled);
});
