const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

// Phone moved to 90 s since last resume.
const routes = {
  '/api/v1/resume': { positionMs: 90_000, elsewhere: true, at: 5 },
  '/api/v1/recommendations': { videos: [], hasMore: false },
  '/api/v1/history': { videos: [] },
};

const stage = async (info) => {
  const page = await open({ routes });
  const P = page.app.playerCore;
  const listeners = {};
  const media = { paused: false, currentTime: 10, duration: Infinity, readyState: 1, buffered: { length: 0 }, addEventListener: (type, run) => { listeners[type] = run; } };
  const owner = { url: video(1).url, view: 'v1', since: 1, info: { url: video(1).url, playback: {}, ...info } };
  P.current = owner;
  P.tree = { media, skin: page.window.document.createElement('div') };
  P.relay.open(owner, media, owner.info);
  return { ...page, P, media, listeners, resumes: () => page.requests.filter((r) => r.path === '/api/v1/resume') };
};

for (const [name, info] of [['a live stream', { isLive: true }], ['a live room', { playback: { liveRoom: '1' } }]]) {
  test(`playing ${name} makes the phone yield and leaves the position alone`, async () => {
    const { listeners, media, resumes, settle } = await stage(info);
    await settle();
    assert.strictEqual(resumes().length, 0);
    listeners.play();
    await settle();
    assert.deepStrictEqual(resumes().map((r) => r.params.take), ['1']);
    assert.strictEqual(media.currentTime, 10);
  });
}

test('a video sent over without a position plays where it is', async () => {
  const { P, media } = await stage({ isLive: true });
  let toggled = 0;
  P.controls.toggle = () => { toggled++; };
  media.paused = true;
  assert.strictEqual(P.relay.take(video(1).url, NaN), true);
  assert.strictEqual(media.currentTime, 10);
  assert.strictEqual(toggled, 1);
});

test('how to open is claimed once, by the request for that video', async () => {
  const { app } = await open({ routes });
  const { relay } = app.playerCore;
  relay.expect(video(2).url, { auto: true });
  app.player.request(0, video(2).url);
  assert.strictEqual(app.playerCore.requested.intent.auto, true);
  assert.strictEqual(relay.claim(video(2).url), null);

  relay.expect(video(3).url, { sec: 42 });
  assert.strictEqual(relay.claim(video(4).url), null);
  assert.strictEqual(relay.claim(video(3).url), null);
});

test('a paused copy follows a stop elsewhere, a playing one and the mover do not', async () => {
  const { sockets, media, resumes, settle } = await stage({});
  const moved = (payload) => sockets.find((s) => s.url.endsWith('/events')).message('moved ' + JSON.stringify(payload));
  await settle();
  const opened = resumes().length;
  const { url } = video(1);
  moved({ url, view: 'phone' });
  await settle();
  assert.strictEqual(resumes().length, opened);

  media.paused = true;
  moved({ url, view: 'v1' });
  moved({ url: video(2).url, view: 'phone' });
  await settle();
  assert.strictEqual(resumes().length, opened);

  media.currentTime = 10;
  moved({ url, view: 'phone' });
  await settle();
  assert.strictEqual(media.currentTime, 90);
});
