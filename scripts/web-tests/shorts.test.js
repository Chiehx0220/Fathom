const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll } = require('./dom-harness');

afterEach(closeAll);

const reel = (n) => ({ id: `r${n}`, url: `https://www.youtube.com/shorts/r${n}`, thumbnailUrl: '', title: `Reel ${n}`, channelName: 'Channel' });
const detail = { title: 'Reel', channelName: 'Channel', channelId: 'UC1', channelThumbnailUrl: '', likeCount: 0, viewCount: 0, uploadDate: '', description: '', playback: {}, url: 'u' };

// Shorts page on a scripted player: sent events, media of the current reel.
const reels = async ({ intervalSeconds = 0, autoNext = false, loop = !autoNext, play = async () => {} } = {}) => {
    const page = await open({
        routes: {
            '/api/v1/recommendations': { videos: [] }, '/api/v1/history': { videos: [] },
            '/api/v1/shorts': { enabled: true, autoNext, loop, intervalSeconds, playbackSpeed: 1, boostSpeed: 2, completeFraction: 0.9, items: [reel(1), reel(2), reel(3)] },
            '/api/v1/shorts/play': detail,
        },
    });
    const { window, app } = page;
    const sent = [];
    app.api.shortsEvent = async (id, event) => { sent.push(`${event}:${id}`); return { liked: false, saved: false, subscribed: false }; };
    app.playerCore.stream.plan = async () => ({});
    app.playerCore.build.media = async () => {
        const media = window.document.createElement('div');
        Object.assign(media, { className: 'fake', currentTime: 0, duration: 20, paused: false, play, pause: () => {} });
        return media;
    };
    window.location.hash = '#/shorts';
    await page.settle();
    const media = () => window.document.querySelector('.reel-slide[aria-current] > .fake');
    const at = (seconds) => { media().currentTime = seconds; media().dispatchEvent(new window.Event('timeupdate')); };
    const press = async (key) => { window.document.querySelector(`[data-key="${key}"]`).click(); await page.settle(); };
    const title = () => window.document.querySelector('.reel-slide[aria-current] > .fake') && window.document.querySelector('.reel-title').textContent;
    return { page, window, sent, media, at, press, title, only: (event) => sent.filter((entry) => entry.startsWith(event + ':')) };
};

test('progress at 1.5 s then every 5 s, watched once at nine tenths', async () => {
    const s = await reels();
    s.at(1);
    assert.deepStrictEqual(s.only('progress'), []);
    s.at(1.6);
    s.at(4);
    assert.strictEqual(s.only('progress').length, 1);
    s.at(7);
    assert.strictEqual(s.only('progress').length, 2);
    s.at(18);
    s.at(19);
    assert.deepStrictEqual(s.only('watched'), ['watched:r1']);
});

test('leaving early reports an abandonment, leaving after completion does not', async () => {
    const s = await reels();
    s.at(3);
    await s.press('reel-next');
    assert.deepStrictEqual(s.only('abandoned'), ['abandoned:r1']);
    s.at(19);
    await s.press('reel-next');
    assert.deepStrictEqual(s.only('abandoned'), ['abandoned:r1']);
});

test('a loop wrap counts as watched, a seek back by the viewer does not', async () => {
    const s = await reels();
    s.at(14);
    s.window.document.body.dispatchEvent(new s.window.KeyboardEvent('keydown', { key: 'j', bubbles: true }));
    s.at(2);
    assert.deepStrictEqual(s.only('watched'), []);
    s.at(14);
    s.at(0.2);
    assert.deepStrictEqual(s.only('watched'), ['watched:r1']);
});

test('timed mode advances at the interval and counts the reel', async () => {
    const s = await reels({ intervalSeconds: 5, autoNext: true });
    s.at(5.1);
    await s.page.settle();
    assert.deepStrictEqual(s.only('watched'), ['watched:r1']);
    assert.ok(s.sent.includes('state:r2'));
});

test('open comments hold the reel in timed mode', async () => {
    const s = await reels({ intervalSeconds: 5, autoNext: true });
    await s.press('reel-comments');
    s.at(6);
    await s.page.settle();
    assert.ok(!s.sent.includes('state:r2'));
});

test('previous is disabled on the first reel', async () => {
    const s = await reels();
    const previous = () => s.window.document.querySelector('[data-key="reel-prev"]');
    assert.ok(previous().disabled);
    await s.press('reel-next');
    assert.ok(!previous().disabled);
});

test('a reel that ended under the comments advances when they close', async () => {
    const s = await reels({ autoNext: true });
    await s.press('reel-comments');
    s.media().ended = true;
    s.media().dispatchEvent(new s.window.Event('ended'));
    await s.page.settle();
    assert.ok(!s.sent.includes('state:r2'));
    await s.press('reel-comments-close');
    assert.ok(s.sent.includes('state:r2'));
});

test('play once: the reel stops at its end and stays', async () => {
    const s = await reels({ loop: false });
    assert.strictEqual(s.media().loop, false);
    s.media().dispatchEvent(new s.window.Event('ended'));
    await s.page.settle();
    assert.ok(s.window.document.querySelector('.reel-flash.held'));
    assert.ok(!s.sent.includes('state:r2'));
});

test('every queued reel has a slide, the neighbour is buffered in its own', async () => {
    const s = await reels();
    const slides = s.window.document.querySelectorAll('.reel-slide');
    assert.strictEqual(slides.length, 3);
    assert.ok(slides[0].hasAttribute('aria-current'));
    assert.ok(slides[1].querySelector('.fake'));
    await s.press('reel-next');
    assert.ok(slides[1].hasAttribute('aria-current'));
    assert.ok(slides[0].querySelector('.fake'), 'the previous reel keeps its frame');
    await s.press('reel-next');
    assert.ok(!slides[0].querySelector('.fake'), 'two back is released');
});

test('a like shows at once and is restored when saving fails', async () => {
    const s = await reels();
    const like = () => s.window.document.querySelector('[data-key="reel-like"]');
    let fail;
    s.window.app.api.shortsEvent = () => new Promise((resolve, reject) => { fail = reject; });
    like().click();
    assert.strictEqual(like().getAttribute('aria-pressed'), 'true');
    fail(new Error('offline'));
    await s.page.settle();
    assert.strictEqual(like().getAttribute('aria-pressed'), 'false');
});

test('one wheel notch moves one reel', async () => {
    const s = await reels();
    const wheel = () => s.window.document.querySelector('.reel-feed').dispatchEvent(new s.window.WheelEvent('wheel', { deltaY: 100, bubbles: true, cancelable: true }));
    wheel();
    wheel();
    await s.page.settle();
    assert.ok(s.window.document.querySelectorAll('.reel-slide')[1].hasAttribute('aria-current'));
});

test('only a refused autoplay falls back to muted playback', async () => {
    const rejecting = (name) => async () => { throw Object.assign(new Error(name), { name }); };
    const refused = await reels({ play: rejecting('NotAllowedError') });
    assert.strictEqual(refused.media().muted, true);
    const interrupted = await reels({ play: rejecting('AbortError') });
    assert.strictEqual(interrupted.media().muted, false);
});

test('a smooth scroll that never arrives is finished at once', async () => {
    const s = await reels();
    const feed = s.window.document.querySelector('.reel-feed');
    const calls = [];
    Object.defineProperty(feed, 'clientHeight', { value: 600 });
    feed.scrollTo = (options) => calls.push(options.behavior);
    await s.press('reel-next');
    await new Promise((resolve) => setTimeout(resolve, 800));
    assert.deepStrictEqual(calls, ['smooth', 'instant']);

    // Under way: left alone.
    calls.length = 0;
    let top = 600;
    Object.defineProperty(feed, 'scrollTop', { get: () => top });
    await s.press('reel-next');
    top = 800;
    await new Promise((resolve) => setTimeout(resolve, 800));
    assert.deepStrictEqual(calls, ['smooth']);
});
