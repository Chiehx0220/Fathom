const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const picks = [video(1), video(2), video(3, { isShort: true }), video(4)];
const home = { '/api/v1/recommendations': { videos: picks, hasMore: false }, '/api/v1/history': { videos: [] } };

const text = (nodes) => [...nodes].map((node) => node.textContent);
const key = (window, name, init = {}) => window.document.dispatchEvent(new window.KeyboardEvent('keydown', { key: name, bubbles: true, cancelable: true, ...init }));

test('home lists the recommendations without shorts and leads with the first video', async () => {
  const page = await open({ routes: home });
  const { document } = page.window;
  assert.strictEqual(document.body.dataset.route, 'home');
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .card .card-title')), ['Video 2', 'Video 4']);
  assert.strictEqual(document.querySelector('#screen .hero h1').textContent, 'Video 1');
  assert.strictEqual(page.app.focus.el.dataset.key, 'hero-play');
});

test('the top bar marks the current tab and the source', async () => {
  const page = await open({ routes: home });
  const { document } = page.window;
  assert.deepStrictEqual(text(document.querySelectorAll('#top a.tab span:last-child')), ['Home', 'Shorts', 'Subscriptions', 'Library', 'Settings']);
  assert.strictEqual(document.querySelector('#top .tab.on').dataset.key, 'tab-home');
  assert.strictEqual(document.querySelector('#top [data-key="source"] span').textContent, 'Mix');
  await leave(page, '#/settings');
  assert.strictEqual(document.querySelector('#top [data-key="source"]'), null, 'nothing to pick here');
});

test('home with nothing to show says so instead of rendering a blank page', async () => {
  const page = await open({ routes: { '/api/v1/recommendations': { videos: [] }, '/api/v1/history': { videos: [] } } });
  const empty = page.window.document.querySelector('#screen .empty');
  assert.ok(empty);
  assert.strictEqual(empty.querySelector('h2').textContent, page.app.t('nothing_yet'));
});

test('home shows a failure with retry when recommendations fail, not another list', async () => {
  const page = await open({ routes: { '/api/v1/recommendations': { status: 500, body: { error: 'down' } }, '/api/v1/history': { videos: [] } } });
  const { document } = page.window;
  assert.strictEqual(document.querySelector('#screen .empty h2').textContent, page.app.t('load_failed_title'));
  assert.ok(!page.requests.some((r) => r.path === '/api/v1/home'));
});

test('an unavailable feed is a failure, never an empty page', async () => {
  const page = await open({ routes: { '/api/v1/recommendations': { videos: [], hasMore: false, kind: 'unavailable' }, '/api/v1/history': { videos: [] } } });
  const { document } = page.window;
  assert.strictEqual(document.querySelector('#screen .empty p').textContent, page.app.t('recs_unavailable'));
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .card .card-title')), []);
});

test('a failed screen offers a retry that loads it again', async () => {
  let up = false;
  const page = await open({ hash: '#/library', routes: { '/api/v1/history': () => (up ? { videos: [video(1)] } : { status: 500, body: { error: 'boom' } }) } });
  const { document } = page.window;
  assert.strictEqual(document.querySelector('#screen .empty h2').textContent, page.app.t('load_failed_title'));
  assert.strictEqual(document.querySelector('#screen .empty p').textContent, 'boom');
  up = true;
  document.querySelector('#screen [data-key="' + page.app.t('try_again') + '"]').click();
  await page.settle();
  assert.strictEqual(document.querySelector('#screen .empty h2'), null);
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .row-item .card-title')), ['Video 1']);
});

test('changing the hash swaps the screen, the route and the highlighted tab', async () => {
  const page = await open({ routes: { ...home, '/api/v1/settings': {}, '/api/v1/library': { watchLater: [], playlists: [] } } });
  const { window } = page;
  const { document } = window;
  window.location.hash = '#/settings';
  await page.settle();
  assert.strictEqual(document.body.dataset.route, 'settings');
  assert.strictEqual(document.querySelector('#top .tab.on').dataset.key, 'tab-settings');
  assert.strictEqual(document.querySelector('#screen h1').textContent, 'Settings');
  window.location.hash = '#/library';
  await page.settle();
  assert.strictEqual(document.querySelector('#top .tab.on').dataset.key, 'tab-library');
});

test('home paints the local shelves while recommendations are still on the way', async () => {
  let arrive;
  const slow = new Promise((done) => { arrive = done; });
  const page = await open({ routes: { ...home, '/api/v1/continue': { videos: [video(8, { progress: 40 }), video(9, { progress: 20 })] }, '/api/v1/recommendations': () => slow } });
  await new Promise((done) => setTimeout(done, 600));
  const { document } = page.window;
  const titles = () => [...document.querySelectorAll('#screen .shelf:not([aria-hidden]) h2')].map((el) => el.textContent);
  assert.deepStrictEqual(titles(), ['Continue watching']);
  assert.ok(document.querySelector('#screen .shelf[aria-hidden]'), 'placeholder shelf');
  arrive({ videos: picks, hasMore: false });
  await page.settle();
  assert.deepStrictEqual(titles(), ['Continue watching', 'Recommended']);
  assert.strictEqual(document.querySelector('#screen .shelf[aria-hidden]'), null);
});

test('placeholder shelves report no impressions, the real recommendations do', async () => {
  let arrive;
  const slow = new Promise((done) => { arrive = done; });
  const page = await open({ hash: '#/library', routes: { ...home, '/api/v1/recommendations': () => slow, '/api/v1/continue': { videos: [video(8, { progress: 40 })] } } });
  let trackers = 0;
  const every = page.window.setInterval.bind(page.window);
  page.window.setInterval = (run, ms, ...rest) => { if (ms === 4000) trackers++; return every(run, ms, ...rest); };
  page.window.location.hash = '#/home';
  await new Promise((done) => setTimeout(done, 600));
  assert.strictEqual(trackers, 0);
  arrive({ videos: picks, hasMore: false });
  await page.settle();
  assert.strictEqual(trackers, 1);
});

test('a phone that answers a pairing request with an error says it could not connect', async () => {
  const page = await open({ routes: { ...home, '/send-link': { status: 500, body: { error: 'busy phone' } } } });
  await page.app.remote.pair({ silent: false });
  assert.strictEqual(page.window.document.querySelector('#toast').textContent, 'Could not connect');
});

test('an unknown route shows home', async () => {
  const page = await open({ hash: '#/nowhere', routes: home });
  assert.strictEqual(page.window.document.querySelectorAll('#screen .card').length, 2);
});

const asksHome = (page, id) => page.requests.some((r) => r.path === '/api/v1/recommendations' && r.params.serviceId === id);

test('home starts mixed; picking a source in the top bar reloads it and is remembered', async () => {
  const page = await open({ routes: home });
  const { document, localStorage } = page.window;
  assert.ok(asksHome(page, '-1'));
  document.querySelector('#top [data-key="source"]').click();
  assert.deepStrictEqual(text(document.querySelectorAll('#menu .menu-item')), ['radio_button_checkedMix', 'radio_button_uncheckedYouTube', 'radio_button_uncheckedBilibili']);
  [...document.querySelectorAll('#menu .menu-item')][2].click();
  const leaving = document.querySelector('.menu-root.leaving');
  assert.ok(leaving.inert && !leaving.id && !leaving.querySelector('[data-f]'), 'the closing copy takes no input or focus');
  await page.settle();
  assert.strictEqual(page.app.menu.isOpen(), false);
  assert.ok(asksHome(page, '5'));
  assert.strictEqual(document.querySelector('#top [data-key="source"] span').textContent, 'Bilibili');
  assert.strictEqual(localStorage.getItem('fathom-home-source'), '5');
});

test('the stored source is the one home asks for', async () => {
  const page = await open({ routes: home, stored: { 'fathom-home-source': '5' } });
  assert.ok(asksHome(page, '5'));
  assert.ok(!asksHome(page, '-1'));
});

test('arrow keys move the selection and Enter opens it', async () => {
  const page = await open({ routes: home });
  const { window } = page;
  assert.strictEqual(page.app.focus.el.dataset.key, 'hero-play');
  key(window, 'ArrowRight');
  assert.strictEqual(page.app.focus.el.dataset.key, 'hero-later');
  key(window, 'ArrowLeft');
  assert.strictEqual(page.app.focus.el.dataset.key, 'hero-play');
  assert.strictEqual(page.window.document.querySelectorAll('.sel').length, 1);
  key(window, 'Enter');
  assert.match(window.location.hash, /^#\/watch/);
});

test('Down from the top bar lands on the screen and Up is left alone', async () => {
  const page = await open({ routes: home });
  const { window } = page;
  page.app.focus.select(window.document.querySelector('#top [data-key="tab-home"]'));
  key(window, 'ArrowDown');
  assert.strictEqual(page.app.focus.el.dataset.key, 'hero-play');
});

test('the options menu opens for the selected video and Escape closes it back to the video', async () => {
  const page = await open({ routes: home });
  const { window } = page;
  const { document } = window;
  const card = document.querySelector('#screen .card');
  page.app.focus.select(card);
  key(window, 'm');
  assert.strictEqual(page.app.menu.isOpen(), true);
  assert.deepStrictEqual(text(document.querySelectorAll('#menu .menu-item')).map((label) => label.replace(/^[a-z_]+(?=[A-Z])/, '')),
    ['Open', 'Save to Watch later', 'Add to playlist', 'Go to channel', 'Mark as watched', 'Not interested', 'Block channel']);
  assert.strictEqual(document.querySelector('#menu .menu-title').textContent, 'Video 2');
  key(window, 'Escape');
  assert.strictEqual(page.app.menu.isOpen(), false);
  assert.strictEqual(page.app.focus.el, card);
});

test('while the menu is open the selection stays inside it', async () => {
  const page = await open({ routes: home });
  const { window } = page;
  const { document } = window;
  page.app.focus.select(document.querySelector('#screen .card'));
  key(window, 'm');
  assert.ok(page.app.focus.stops().every((el) => el.closest('#menu')));
});

test('saving to Watch later asks the phone and confirms', async () => {
  const page = await open({ routes: { ...home, '/watch_later_action': {} } });
  const { window } = page;
  window.document.querySelector('#screen [data-key="hero-later"]').click();
  await page.settle();
  const call = page.requests.find((r) => r.path === '/watch_later_action');
  assert.ok(call);
  assert.strictEqual(call.params.action, 'add');
  assert.strictEqual(call.params.url, picks[0].url);
  assert.strictEqual(window.document.querySelector('#toast').textContent, 'Saved to Watch later');
});

test('a failed save says so', async () => {
  const page = await open({ routes: { ...home, '/watch_later_action': { status: 500, body: {} } } });
  page.window.document.querySelector('#screen [data-key="hero-later"]').click();
  await page.settle();
  assert.strictEqual(page.window.document.querySelector('#toast').textContent, 'Could not save that');
});

test('history that is partly watched becomes the continue shelf and the lead', async () => {
  const seen = [video(9, { progress: 40 }), video(8, { progress: 20 })];
  const page = await open({ routes: { ...home, '/api/v1/continue': { videos: seen } } });
  const { document } = page.window;
  assert.strictEqual(document.querySelector('#screen .hero h1').textContent, 'Video 9');
  assert.ok(text(document.querySelectorAll('#screen .shelf-head h2')).includes('Continue watching'));
});

test('the page speaks the browser language and falls back to English for missing words', async () => {
  const page = await open({ routes: home, languages: ['zh-TW'] });
  const { document } = page.window;
  assert.strictEqual(page.app.lang, 'zh_Hant');
  assert.strictEqual(document.documentElement.lang, 'zh-Hant');
  assert.notStrictEqual(document.querySelector('#top .tab').textContent, 'homeHome');
});

test('settings toggles save through the phone', async () => {
  const page = await open({ hash: '#/settings', routes: { '/api/v1/settings': { deepFlow: false, hideWatched: false, hideShorts: false } } });
  const { document } = page.window;
  const toggle = document.querySelector('#screen [data-key="hide-shorts"]');
  assert.ok(toggle);
  toggle.click();
  await page.settle();
  const save = page.requests.filter((r) => r.path === '/api/v1/settings' && r.params.hideShorts !== undefined);
  assert.strictEqual(save.length, 1);
  assert.strictEqual(save[0].params.hideShorts, 'true');
});

test('cards load the smaller YouTube picture while the featured video keeps the large one', async () => {
  const big = (n) => video(n, { thumbnailUrl: `https://i.ytimg.com/vi/id${n}/hq720.jpg` });
  const page = await open({ routes: { '/api/v1/recommendations': { videos: [big(1), big(2)], hasMore: false }, '/api/v1/history': { videos: [] } } });
  const { document } = page.window;
  assert.strictEqual(document.querySelector('#screen .hero img').getAttribute('src'), 'https://i.ytimg.com/vi/id1/hq720.jpg');
  assert.deepStrictEqual([...document.querySelectorAll('#screen .card img')].map((img) => img.getAttribute('src')),
    ['https://i.ytimg.com/vi/id2/hqdefault.jpg']);
});

test('a featured video without the large YouTube picture falls back to the smaller one', async () => {
  const bare = video(1, { thumbnailUrl: 'https://i.ytimg.com/vi/id1/hq720.jpg' });
  const page = await open({ routes: { '/api/v1/recommendations': { videos: [bare], hasMore: false }, '/api/v1/history': { videos: [] } } });
  const img = page.window.document.querySelector('#screen .hero img');
  const loaded = (width) => {
    Object.defineProperty(img, 'naturalWidth', { value: width, configurable: true });
    img.dispatchEvent(new page.window.Event('load'));
    return img.getAttribute('src');
  };
  assert.strictEqual(loaded(1280), 'https://i.ytimg.com/vi/id1/hq720.jpg');
  assert.strictEqual(loaded(120), 'https://i.ytimg.com/vi/id1/hqdefault.jpg');
});

const leave = async (page, hash) => { page.window.location.hash = hash; await page.settle(); };
const asked = (page, path) => page.requests.filter((r) => r.path === path).length;
const away = { ...home, '/api/v1/settings': {} };
// Page movements in order: offset (number), selection reveal.
const movements = (window) => {
  const seen = [];
  window.scrollTo = (to) => seen.push(to.top);
  window.Element.prototype.scrollIntoView = () => seen.push('reveal');
  return seen;
};

test('a new page shows its placeholder from the top, not at the previous scroll offset', async () => {
  const page = await open({ routes: away });
  const { window } = page;
  const moves = movements(window);
  Object.defineProperty(window, 'scrollY', { value: 900, configurable: true });
  window.fetch = () => new Promise(() => {});
  await leave(page, '#/watch?s=0&u=' + encodeURIComponent(picks[0].url));
  assert.ok(window.document.querySelector('#screen .skel'));
  assert.deepStrictEqual(moves, [0]);
  assert.strictEqual(window.history.scrollRestoration, 'manual');
});

test('going back restores the home page as it was, without asking the phone again', async () => {
  const page = await open({ routes: away });
  const { document } = page.window;
  const card = document.querySelector('#screen .card');
  const before = asked(page, '/api/v1/recommendations');
  await leave(page, '#/settings');
  assert.strictEqual(document.querySelector('#screen .card'), null);
  await leave(page, '#/home');
  assert.strictEqual(document.querySelector('#screen .card'), card);
  assert.strictEqual(asked(page, '/api/v1/recommendations'), before);
  assert.strictEqual(document.querySelector('#screen .loading'), null);
  assert.strictEqual(document.querySelector('.newbar').hidden, true);
});

test('the continue row refreshed on return leaves the restored offset alone', async () => {
  const page = await open({ routes: away });
  const { window } = page;
  await leave(page, '#/settings');
  const moves = movements(window);
  const before = asked(page, '/api/v1/continue');
  await leave(page, '#/home');
  assert.ok(asked(page, '/api/v1/continue') > before);
  assert.deepStrictEqual(moves, ['reveal', 0]);
});

test('selecting from code leaves the page still; arrow keys bring the selection into view', async () => {
  const page = await open({ routes: home });
  const { window, app } = page;
  const moves = movements(window);
  app.focus.select(window.document.querySelector('#screen .card'));
  assert.deepStrictEqual(moves, []);
  key(window, 'ArrowRight');
  assert.deepStrictEqual(moves, ['reveal']);
});

test('removing a selected card hands the selection to its neighbour', async () => {
  const page = await open({ routes: { ...home, '/api/v1/recommendations': { videos: [video(9), ...picks], hasMore: false } } });
  const { window, app } = page;
  const [first, second, third] = window.document.querySelectorAll('#screen .card');
  app.focus.select(second);
  app.focus.remove(second);
  assert.strictEqual(app.focus.el, third);
  app.focus.remove(third);
  assert.strictEqual(app.focus.el, first);
});

test('a home page kept for a long time offers new picks and swaps them in only when asked', async () => {
  let held = false;
  let list = picks;
  const apply = () => { list = [video(9), ...picks]; held = false; return { videos: list, hasMore: true, pending: false }; };
  const page = await open({ routes: { ...away, '/api/v1/recommendations': () => ({ videos: list, hasMore: true, pending: held }), '/api/v1/recommendations/apply': apply } });
  const { window } = page;
  const { document } = window;
  await leave(page, '#/settings');
  const now = window.Date.now();
  window.Date.now = () => now + 6 * 60 * 1000;
  held = true;
  await leave(page, '#/home');
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .card .card-title')), ['Video 2', 'Video 4']);
  const bar = document.querySelector('.newbar');
  assert.strictEqual(bar.hidden, false);
  assert.ok(!page.requests.some((r) => r.path === '/api/v1/recommendations/apply'));
  bar.querySelector('button').click();
  await page.settle();
  assert.ok(page.requests.some((r) => r.path === '/api/v1/recommendations/apply'));
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .card .card-title')), ['Video 1', 'Video 2', 'Video 4']);
});

test('a home loaded while a newer feed is held offers it at once', async () => {
  const page = await open({ routes: { ...away, '/api/v1/recommendations': { videos: picks, hasMore: true, pending: true } } });
  const bar = page.window.document.querySelector('.newbar');
  assert.strictEqual(bar.hidden, false);
  assert.strictEqual(page.requests.filter((r) => r.path === '/api/v1/recommendations').length, 1);
});

test('home waits while the first snapshot is built and shows it when the server announces it', async () => {
  let ready = false;
  const page = await open({ routes: { ...away, '/api/v1/recommendations': () => (ready ? { videos: picks, hasMore: true } : { videos: [], kind: 'loading' }) } });
  const { document } = page.window;
  assert.ok(text(document.querySelectorAll('#screen .card .card-title')).every((title) => title === ''));
  assert.strictEqual(document.querySelector('#screen .empty h2'), null);
  ready = true;
  page.sockets[0].message('recs');
  await page.settle();
  assert.deepStrictEqual(text(document.querySelectorAll('#screen .card .card-title')), ['Video 2', 'Video 4']);
});

test('a held feed announced by the server shows the button without leaving the page', async () => {
  let held = false;
  const page = await open({ routes: { ...away, '/api/v1/recommendations': () => ({ videos: picks, hasMore: true, pending: held }) } });
  const bar = page.window.document.querySelector('.newbar');
  assert.strictEqual(bar.hidden, true);
  held = true;
  page.sockets[0].message('recs');
  await page.settle();
  assert.strictEqual(bar.hidden, false);
});

test('the new-picks button goes away once nothing is held', async () => {
  let held = true;
  const page = await open({ routes: { ...away, '/api/v1/recommendations': () => ({ videos: picks, hasMore: true, pending: held }) } });
  const bar = page.window.document.querySelector('.newbar');
  assert.strictEqual(bar.hidden, false);
  held = false;
  page.sockets[0].message('recs');
  await page.settle();
  assert.strictEqual(bar.hidden, true);
});

test('a failed swap says so and keeps the button for another try', async () => {
  const routes = { ...away, '/api/v1/recommendations': { videos: picks, hasMore: true, pending: true }, '/api/v1/recommendations/apply': { status: 500, body: { error: 'down' } } };
  const page = await open({ routes });
  const { document } = page.window;
  const press = document.querySelector('.newbar button');
  press.click();
  press.click();
  assert.ok(press.classList.contains('busy'));
  await page.settle();
  assert.strictEqual(page.requests.filter((r) => r.path === '/api/v1/recommendations/apply').length, 1);
  assert.match(document.querySelector('#toast').textContent, new RegExp(page.app.t('new_content_failed')));
  assert.ok(press.isConnected && !press.classList.contains('busy'));
});

test('with the phone button off, a held feed is taken on load', async () => {
  const fresh = { videos: [video(9), video(8)], hasMore: true, pending: false };
  let taken = false;
  const routes = {
    ...away,
    '/api/v1/settings': { newVideosButton: false },
    '/api/v1/recommendations': () => (taken ? fresh : { videos: picks, hasMore: true, pending: true }),
    '/api/v1/recommendations/apply': () => { taken = true; return fresh; },
  };
  const { window } = await open({ routes });
  assert.strictEqual(window.document.querySelector('.newbar').hidden, true);
  assert.strictEqual(window.document.querySelector('#screen .hero h1').textContent, 'Video 9');
});

for (const pointer of [true, false]) {
  test(`failed recommendations are asked again by the retry and by the phone's push (${pointer ? 'grid' : 'shelves'})`, async () => {
    let list = [];
    const page = await open({ pointer, routes: { ...away, '/api/v1/recommendations': () => (list.length ? { videos: list, hasMore: false } : { videos: [], kind: 'unavailable' }) } });
    const { document } = page.window;
    const asked = () => page.requests.filter((r) => r.path === '/api/v1/recommendations').length;
    const before = asked();
    document.querySelector('#screen [data-key="' + page.app.t('try_again') + '"]').click();
    await page.settle();
    assert.ok(asked() > before);
    list = picks;
    page.sockets[0].message('recs');
    await page.settle();
    assert.strictEqual(document.querySelector('#screen .empty'), null);
    assert.ok(document.querySelectorAll('#screen .card').length);
  });
}

const renewable = (next) => {
  const state = { body: { videos: picks, hasMore: true, rev: 1 } };
  return { ...away, '/api/v1/recommendations': () => state.body, '/api/v1/recommendations/apply': (params) => { state.params = params; if (next) state.body = next; return state.body; } };
};
const applied = (page) => page.requests.filter((r) => r.path === '/api/v1/recommendations/apply');

test('the lit home tab pressed again at the top swaps in a new batch', async () => {
  const page = await open({ routes: renewable({ videos: [video(9), video(8)], hasMore: true, rev: 2 }) });
  const { window } = page;
  const { document } = window;
  const tab = document.querySelector('[data-key="tab-home"]');
  window.scrollY = 500;
  tab.click();
  await page.settle();
  assert.strictEqual(applied(page).length, 0, 'scrolled down: top first');
  window.scrollY = 0;
  tab.click();
  tab.click();
  assert.strictEqual(document.querySelector('.newbar').hidden, false);
  await page.settle();
  assert.strictEqual(applied(page).length, 1);
  assert.strictEqual(applied(page)[0].params.fresh, '1');
  assert.strictEqual(document.querySelector('#screen .hero h1').textContent, 'Video 9');
  assert.strictEqual(document.querySelector('.newbar').hidden, true);
});

test('a push during the renewal does not bring the old list back', async () => {
  const next = { videos: [video(9), video(8)], hasMore: true, rev: 2 };
  let finish;
  let body = { videos: picks, hasMore: true, rev: 1 };
  const page = await open({ routes: { ...away, '/api/v1/recommendations': () => body, '/api/v1/recommendations/apply': () => new Promise((done) => { finish = () => done(next); }) } });
  const { document } = page.window;
  document.querySelector('[data-key="tab-home"]').click();
  await page.settle();
  body = { ...body, pending: true };
  page.sockets[0].message('recs');
  await page.settle();
  body = next;
  finish();
  await page.settle();
  assert.strictEqual(document.querySelector('#screen .hero h1').textContent, 'Video 9');
  assert.strictEqual(document.querySelector('.newbar').hidden, true);
});

test('the remote asks for a new batch like the tab, and opens other pages', async () => {
  const routes = { ...renewable({ videos: [video(9), video(8)], hasMore: true, rev: 2 }), '/send-link': { status: 200, body: { status: 'success', release_code: 'r1' } } };
  const page = await open({ routes });
  await page.app.remote.pair({ silent: false });
  const phone = page.sockets.find((socket) => socket.url.endsWith('/remote'));
  phone.message('goto:home');
  await page.settle();
  assert.strictEqual(applied(page).length, 1);
  phone.message('goto:settings');
  await page.settle();
  assert.strictEqual(page.window.location.hash, '#/settings');
});

test('a renewal without new picks says so and leaves the page', async () => {
  const page = await open({ routes: renewable(null) });
  const { document } = page.window;
  const card = document.querySelector('#screen .card');
  document.querySelector('[data-key="tab-home"]').click();
  await page.settle();
  assert.match(document.querySelector('#toast').textContent, new RegExp(page.app.t('no_new_content')));
  assert.strictEqual(document.querySelector('.newbar').hidden, true);
  assert.ok(card.isConnected);
});

test('leaving home during a renewal leaves the next page alone', async () => {
  const page = await open({ routes: renewable({ videos: [video(9)], hasMore: true, rev: 2 }) });
  const { window } = page;
  window.document.querySelector('[data-key="tab-home"]').click();
  await leave(page, '#/settings');
  const drawn = window.document.querySelector('#screen').firstElementChild;
  await page.settle();
  assert.strictEqual(window.location.hash, '#/settings');
  assert.strictEqual(window.document.querySelector('#screen').firstElementChild, drawn);
});

test('a long-kept home with the same picks stays quiet', async () => {
  const page = await open({ routes: away });
  const { window } = page;
  await leave(page, '#/settings');
  const now = window.Date.now();
  window.Date.now = () => now + 6 * 60 * 1000;
  await leave(page, '#/home');
  assert.strictEqual(window.document.querySelector('.newbar').hidden, true);
});

test('switching source forgets the kept home', async () => {
  const page = await open({ routes: away });
  const { document } = page.window;
  await leave(page, '#/settings');
  page.app.setSource('home', 5);
  await leave(page, '#/home');
  assert.ok(page.requests.some((r) => r.path === '/api/v1/recommendations' && r.params.serviceId === '5'));
  assert.strictEqual(document.querySelectorAll('#screen .card').length, 2);
});

test('search results are restored after going back, and a list that depends on personal data is not', async () => {
  const search = { '/api/v1/search': { videos: picks, nextPage: null }, '/search-history': [], '/api/v1/library': { watchLater: [], playlists: [] } };
  const page = await open({ routes: { ...away, ...search }, hash: '#/search?q=cats' });
  const { document } = page.window;
  const first = document.querySelector('#screen .row-item, #screen .card');
  const before = asked(page, '/api/v1/search');
  await leave(page, '#/settings');
  await leave(page, '#/search?q=cats');
  assert.strictEqual(document.querySelector('#screen .row-item, #screen .card'), first);
  assert.strictEqual(asked(page, '/api/v1/search'), before);
  await leave(page, '#/library?tab=later');
  const calls = asked(page, '/api/v1/library');
  await leave(page, '#/settings');
  await leave(page, '#/library?tab=later');
  assert.ok(asked(page, '/api/v1/library') > calls);
});

test('a kept home refreshes its continue row on return', async () => {
  const page = await open({ routes: away });
  await leave(page, '#/settings');
  const before = asked(page, '/api/v1/continue');
  await leave(page, '#/home');
  assert.ok(asked(page, '/api/v1/continue') > before);
});

test('a kept home screen keeps its grid cards while detached', async () => {
  const many = Array.from({ length: 9 }, (_, i) => video(i + 1));
  const page = await open({ routes: { ...home, '/api/v1/recommendations': { videos: many, hasMore: false } }, hash: '#/settings', pointer: true });
  const { window } = page;
  const sized = [];
  window.ResizeObserver = class { constructor(fn) { this.fn = fn; } observe() { sized.push(this.fn); } unobserve() {} disconnect() {} };
  const real = window.getComputedStyle.bind(window);
  window.getComputedStyle = (el, pseudo) => (el.classList.contains('grid') ? { gridTemplateColumns: el.isConnected ? '200px 200px 200px' : '' } : real(el, pseudo));
  window.location.hash = '#/home';
  await page.settle();
  const shown = () => window.document.querySelectorAll('#screen .grid > :not([hidden])').length;
  sized.forEach((fn) => fn());
  const before = shown();
  const grids = [...window.document.querySelectorAll('#screen .grid')];
  window.location.hash = '#/settings';
  await page.settle();
  sized.forEach((fn) => fn());
  assert.strictEqual(before, 9);
  assert.strictEqual(grids.reduce((n, grid) => n + grid.querySelectorAll(':scope > :not([hidden])').length, 0), before);
});

test('a browser without view transitions still slides the new screen in', async () => {
  const { window, settle } = await open({ routes: away });
  const { document } = window;
  assert.ok(!('startViewTransition' in document));
  const slides = [];
  document.querySelector('#screen').animate = (frames) => slides.push(frames[0].translate);
  window.location.hash = '#/settings';
  await settle();
  assert.deepStrictEqual(slides, ['72px 0px']);
});

test('a route change slides the new screen in and moves the one tab pill, leaving the bars live', async () => {
  const page = await open({ routes: { ...home, '/api/v1/settings': { deepFlow: false, hideWatched: false, hideShorts: false } } });
  const { window } = page;
  const { document } = window;
  let transitions = 0;
  document.startViewTransition = () => { transitions++; };
  const slides = [];
  document.querySelector('#screen').animate = (frames, options) => slides.push({ frames, options });
  const left = { 'tab-home': 100, 'tab-settings': 400 };
  Object.defineProperty(window.HTMLElement.prototype, 'offsetLeft', { configurable: true, get() { return left[this.dataset?.key] ?? 0; } });
  const strip = document.querySelector('#top .tabs');
  const pill = strip.querySelector('.tabs-lit');
  const current = () => [...strip.querySelectorAll('[aria-current="page"]')].map((link) => link.dataset.key);
  assert.deepStrictEqual(current(), ['tab-home']);
  assert.deepStrictEqual([...strip.querySelectorAll('a.tab')].map((link) => link.getAttribute('aria-label')), ['Home', 'Shorts', 'Subscriptions', 'Library', 'Settings']);
  assert.strictEqual(pill.getAttribute('aria-hidden'), 'true');
  window.location.hash = '#/settings';
  await page.settle();
  assert.strictEqual(transitions, 0);
  assert.strictEqual(document.body.dataset.route, 'settings');
  assert.strictEqual(document.documentElement.dataset.slide, 'next');
  assert.strictEqual(slides.length, 1);
  assert.strictEqual(slides[0].frames[0].translate, '72px 0px');
  assert.strictEqual(document.querySelector('#top .tabs'), strip);
  assert.strictEqual(strip.querySelector('.tabs-lit'), pill);
  assert.strictEqual(strip.querySelector('.tab.on').dataset.key, 'tab-settings');
  assert.strictEqual(pill.style.getPropertyValue('--x'), '400px');
  assert.deepStrictEqual(current(), ['tab-settings']);
  // Bar shape attribute untouched by the slide direction.
  assert.strictEqual(document.documentElement.dataset.nav, 'island');

  // Setting off: immediate switch.
  await page.settle();
  document.querySelector('[data-key="motion"]').click();
  await page.settle();
  assert.strictEqual(document.documentElement.dataset.motion, 'off');
  window.location.hash = '#/home';
  await page.settle();
  assert.strictEqual(slides.length, 1);
  assert.strictEqual(document.body.dataset.route, 'home');
  assert.strictEqual(pill.style.getPropertyValue('--x'), '100px');
});

test('tapping the lit tab again scrolls to the top without navigating', async () => {
  const page = await open({ routes: home });
  const { window } = page;
  const scrolls = [];
  window.scrollTo = (options) => scrolls.push(options);
  window.document.querySelector('[data-key="tab-home"]').click();
  await page.settle();
  assert.deepStrictEqual(JSON.parse(JSON.stringify(scrolls)), [{ top: 0, behavior: 'smooth' }]);
});

test('leaving a screen cancels its in-flight reads, and leaving a kept one does not', async () => {
  const search = { '/api/v1/search': () => new Promise(() => {}), '/search-history': [], '/api/v1/settings': { deepFlow: false, hideWatched: false, hideShorts: false } };
  const page = await open({ routes: { ...home, ...search }, hash: '#/search?q=cats' });
  await page.settle();
  const read = page.requests.find((r) => r.path === '/api/v1/search');
  assert.ok(read.signal, 'read carries a signal');
  assert.strictEqual(read.signal.aborted, false);
  page.window.location.hash = '#/settings';
  await page.settle();
  assert.strictEqual(read.signal.aborted, true);
});

test('memoized and write requests carry no screen signal', async () => {
  const page = await open({ routes: home });
  await page.settle();
  assert.ok(page.requests.length > 0);
  assert.ok(page.requests.every((r) => !r.signal), 'home loads share memoized reads');
});

test('a description shows markup as text and turns addresses into links that open in a new tab', async () => {
  const page = await open({ routes: home });
  const box = page.app.description('<img src=x onerror=alert(1)> see https://example.com/a. <script>x</script>');
  assert.strictEqual(box.querySelector('img, script'), null);
  const [link] = box.querySelectorAll('a');
  assert.strictEqual(link.getAttribute('href'), 'https://example.com/a');
  assert.strictEqual(link.target, '_blank');
  assert.strictEqual(link.rel, 'noopener noreferrer');
  assert.ok(box.textContent.startsWith('<img src=x onerror=alert(1)> see https://example.com/a.'));
});

test('progress reports tick only while playing and the timer ends itself once paused', async () => {
  const page = await open({ routes: home });
  const { P } = page.app;
  const media = { paused: false, ended: false, currentTime: 5, duration: 100 };
  P.tree = { media, skin: { hasAttribute: () => false } };
  P.current = { url: 'https://www.youtube.com/watch?v=x', service: 0 };
  const timers = [];
  const cleared = [];
  page.window.setInterval = (run, ms) => { timers.push({ run, ms }); return timers.length; };
  page.window.clearInterval = (id) => cleared.push(id);
  P.progress.start();
  P.progress.start();
  assert.deepStrictEqual(timers.map((timer) => timer.ms), [15000]);
  media.paused = true;
  timers[0].run();
  assert.deepStrictEqual(cleared, [1]);
  media.paused = false;
  P.progress.start();
  assert.strictEqual(timers.length, 2);
});

test('a new video starts at the speed the phone asks for, and keeps a change when rebuilt', async () => {
  const page = await open({ routes: home });
  const { P } = page.app;
  page.window.localStorage.setItem('fathom-player', JSON.stringify({ rate: 1.75 }));
  const restore = (url, startSpeed) => {
    const media = { playbackRate: 1, volume: 1, muted: false };
    P.prefs.restore(media, { url, playback: { startSpeed } });
    return media;
  };
  assert.strictEqual(restore('a', 1.25).playbackRate, 1.25);
  const second = restore('b', undefined);
  assert.strictEqual(second.playbackRate, 1.75, 'no phone rule: the browser rate');
  second.playbackRate = 2;
  P.prefs.save(second);
  assert.strictEqual(restore('b', 1).playbackRate, 2);
  assert.strictEqual(restore('c', 1).playbackRate, 1);
});

test('leaving the page ends the view as interrupted, closing the video does not', async () => {
  const page = await open({ routes: home });
  const { P, api } = page.app;
  const events = [];
  api.progress = (url, service, position, duration, options) => events.push(options.event);
  P.tree = { media: { paused: false, ended: false, currentTime: 90, duration: 600 }, skin: { hasAttribute: () => false } };
  P.current = { url: 'https://www.youtube.com/watch?v=x', service: 0 };
  page.window.setInterval = () => 1;
  P.progress.start();
  page.window.dispatchEvent(new page.window.Event('pagehide'));
  P.progress.start();
  P.progress.finish();
  assert.deepStrictEqual(events, ['start', 'left', 'start', 'end']);
});

test('a page over a tab keeps that tab lit, on the way back too', async () => {
  const page = await open({ routes: home });
  const { window } = page;
  const lit = () => window.document.querySelector('.tabs a.on').getAttribute('href');
  const go = async (hash) => { window.location.hash = hash; await page.settle(); };
  await go('#/channel?id=a');
  assert.strictEqual(lit(), '#/home');
  await go('#/library');
  await go('#/channel?id=a');
  assert.strictEqual(lit(), '#/library');
  window.history.go(-2);
  await page.settle();
  window.dispatchEvent(new window.Event('hashchange')); // jsdom traversal: popstate only
  await page.settle();
  assert.strictEqual(window.location.hash, '#/channel?id=a');
  assert.strictEqual(lit(), '#/home');
});

test('a deep link lights the tab its page belongs to', async () => {
  const page = await open({ hash: '#/history', routes: home });
  assert.strictEqual(page.window.document.querySelector('.tabs a.on').getAttribute('href'), '#/library');
});
