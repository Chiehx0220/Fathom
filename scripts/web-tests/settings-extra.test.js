const { test, afterEach } = require('node:test');
const assert = require('node:assert');
const { open, closeAll, video } = require('./dom-harness');

afterEach(closeAll);

const home = { '/api/v1/recommendations': { videos: [video(1)], hasMore: false }, '/api/v1/history': { videos: [] } };
const text = (nodes) => [...nodes].map((node) => node.textContent);
const opened = async (options = routes()) => {
  const page = await open({ routes: options.routes, hash: '#/settings' });
  const { document } = page.window;
  const get = (key) => document.querySelector(`[data-key="${key}"]`);
  const action = (id) => get('sb-' + id).dataset.action;
  return { ...page, document, get, action, state: options.state };
};
const CATEGORIES = ['sponsor', 'intro', 'outro', 'selfpromo', 'interaction', 'music_offtopic'];

const routes = () => {
  const state = { sb: { enabled: false, categories: CATEGORIES.map((id) => ({ id, action: 'SKIP' })), actions: ['SKIP', 'SKIP_BUTTON', 'IGNORE', 'DISABLED'] }, wellbeing: { breakEnabled: false, breakMinutes: 30, breakOptions: [15, 30, 60] } };
  return {
    state,
    routes: {
      ...home,
      '/api/v1/settings': (params) => {
        if (params.sponsorBlock) state.sb.enabled = params.sponsorBlock === 'true';
        for (const category of state.sb.categories) if (params['sb_' + category.id]) category.action = params['sb_' + category.id];
        if (params.breakEnabled) state.wellbeing.breakEnabled = params.breakEnabled === 'true';
        if (params.breakMinutes) state.wellbeing.breakMinutes = Number(params.breakMinutes);
        return {
          hideWatched: false, hideShorts: false, deepFlow: false, deepFlowEndsAt: 0,
          sponsorBlock: state.sb.enabled,
          ...Object.fromEntries(state.sb.categories.map((c) => ['sb_' + c.id, c.action])),
          breakEnabled: state.wellbeing.breakEnabled, breakMinutes: String(state.wellbeing.breakMinutes),
        };
      },
      '/api/v1/blocked': { channels: [{ id: 'https://www.youtube.com/channel/UC1', name: 'Noisy' }, { id: 'https://www.youtube.com/@quiet', name: '' }] },
      '/block_channel': {},
    },
  };
};

test('settings lists SponsorBlock, wellbeing and blocked channels from the phone', async () => {
  const page = await open({ routes: routes().routes, hash: '#/settings' });
  const headings = text(page.window.document.querySelectorAll('#screen h3'));
  assert.ok(['SponsorBlock', 'Wellbeing', 'Blocked channels'].every((h) => headings.includes(h)), headings.join('|'));
});

test('a SponsorBlock category action is picked from its menu, saved and shown', async () => {
  const { get, action, state, settle } = await opened();
  get('sb-intro').click();
  assert.ok(get('sb-intro-SKIP').classList.contains('on'));
  get('sb-intro-IGNORE').click();
  await settle();
  assert.strictEqual(state.sb.categories.find((c) => c.id === 'intro').action, 'IGNORE');
  assert.ok(get('sb-intro').textContent.includes('Mark only'));
  assert.strictEqual(action('sponsor'), 'SKIP');
});

test('a break interval is picked in one press, and off keeps the interval', async () => {
  const { get, state, settle } = await opened();
  assert.ok(get('break-0').classList.contains('on'));
  get('break-60').click();
  await settle();
  assert.strictEqual(state.wellbeing.breakEnabled, true);
  assert.strictEqual(state.wellbeing.breakMinutes, 60);
  assert.ok(get('break-60').classList.contains('on'));
  get('break-0').click();
  await settle();
  assert.strictEqual(state.wellbeing.breakEnabled, false);
  assert.strictEqual(state.wellbeing.breakMinutes, 60);
});

test('a blocked channel is named, falls back to its handle, and unblocks', async () => {
  const page = await open({ routes: routes().routes, hash: '#/settings' });
  const { document } = page.window;
  const rows = text(document.querySelectorAll('[data-key^="unblock:"]')).length;
  assert.strictEqual(rows, 2);
  const names = text(document.querySelectorAll('.setting b'));
  assert.ok(names.includes('Noisy'));
  assert.ok(names.includes('@quiet'));
  document.querySelector('[data-key="unblock:https://www.youtube.com/channel/UC1"]').click();
  await page.settle();
  assert.ok(page.requests.some((r) => r.path === '/block_channel' && r.params.action === 'unblock'));
  assert.strictEqual(document.querySelectorAll('[data-key^="unblock:"]').length, 1);
});

test('a section the phone does not report is left out and the page still renders', async () => {
  const { routes: r } = routes();
  const answer = r['/api/v1/settings'];
  r['/api/v1/settings'] = (params) => { const { breakEnabled, breakMinutes, ...rest } = answer(params); return rest; };
  const page = await open({ routes: r, hash: '#/settings' });
  const headings = text(page.window.document.querySelectorAll('#screen h3'));
  assert.ok(headings.includes('SponsorBlock'));
  assert.ok(!headings.includes('Wellbeing'));
});

const segments = async (list, time) => {
  const page = await open({ routes: home });
  const P = page.app.playerCore;
  const media = { currentTime: time };
  P.media = () => media;
  P.current = { segments: list };
  return { P, media, document: page.window.document };
};
const seg = (a) => ({ s: 4, e: 10, c: 'sponsor', l: 'sponsor', a });

test('a segment set to skip jumps past itself', async () => {
  const { P, media } = await segments([seg('skip')], 5);
  P.segments.watch();
  assert.strictEqual(media.currentTime, 10);
});

test('a segment set to skip once is skipped the first time only', async () => {
  const { P, media } = await segments([seg('once')], 5);
  P.segments.watch();
  assert.strictEqual(media.currentTime, 10);
  media.currentTime = 5;
  P.segments.watch();
  assert.strictEqual(media.currentTime, 5);
});

test('button segments show the skip button, mark-only and old servers behave as before', async () => {
  const button = await segments([seg('button')], 5);
  button.P.segments.watch();
  assert.strictEqual(button.document.querySelector('#skip-btn').hidden, false);
  const show = await segments([seg('show')], 5);
  show.P.segments.watch();
  assert.strictEqual(show.document.querySelector('#skip-btn').hidden, true);
  assert.strictEqual(show.media.currentTime, 5);
  const plain = await segments([{ s: 4, e: 10, c: 'sponsor', l: 'sponsor' }], 5);
  plain.P.segments.watch();
  assert.strictEqual(plain.document.querySelector('#skip-btn').hidden, false);
});

test('the skip button fills and counts down with the segment', async () => {
  const { P, media, document } = await segments([seg('button')], 5.5);
  P.segments.watch();
  const btn = document.querySelector('#skip-btn');
  assert.strictEqual(btn.querySelector('.skip-fill').style.width, '25%');
  assert.strictEqual(btn.querySelector('small').textContent, '0:05');
  media.currentTime = 8.5;
  P.segments.watch();
  assert.strictEqual(btn.querySelector('.skip-fill').style.width, '75%');
});

test('a skip preset sets every category at once and can be undone', async () => {
  const { get, action, document, state, settle } = await opened();
  assert.ok(get('sb-preset-all').classList.contains('on'));
  get('sb-preset-sponsor').click();
  await settle();
  assert.deepStrictEqual(state.sb.categories.map((c) => c.action), ['SKIP', 'IGNORE', 'IGNORE', 'IGNORE', 'IGNORE', 'IGNORE']);
  assert.ok(get('sb-preset-sponsor').classList.contains('on'));
  document.querySelector('.toast-undo').click();
  await settle();
  assert.ok(state.sb.categories.every((c) => c.action === 'SKIP'));
  assert.strictEqual(action('intro'), 'SKIP');
});

test('a preset the phone refuses shows what it kept', async () => {
  const options = routes();
  const answer = options.routes['/api/v1/settings'];
  let refuse = false;
  options.routes['/api/v1/settings'] = (params) => (refuse && params.sb_sponsor ? { status: 500, body: {} } : answer(params));
  const refused = await opened(options);
  refuse = true;
  refused.get('sb-preset-manual').click();
  await refused.settle();
  assert.strictEqual(refused.action('sponsor'), 'SKIP');
  assert.strictEqual(refused.action('outro'), 'SKIP');
  assert.ok(refused.get('sb-preset-all').classList.contains('on'));
  assert.strictEqual(refused.document.querySelector('#toast').textContent, 'Could not save that');
});

test('a preset is written in one request', async () => {
  const { get, requests, settle } = await opened();
  get('sb-preset-sponsor').click();
  await settle();
  const writes = requests.filter((r) => r.path === '/api/v1/settings' && r.params.sb_intro);
  assert.strictEqual(writes.length, 1);
  assert.strictEqual(writes[0].params.sb_sponsor, undefined);
  assert.strictEqual(writes[0].params.sb_intro, 'IGNORE');
});

test('a switch change can be undone from the toast', async () => {
  const { get, document, state, settle } = await opened();
  get('sponsorblock').click();
  await settle();
  assert.strictEqual(state.sb.enabled, true);
  assert.strictEqual(document.querySelector('#toast').firstChild.textContent, 'On: Skip segments automatically');
  document.querySelector('.toast-undo').click();
  await settle();
  assert.strictEqual(state.sb.enabled, false);
  assert.ok(!get('sponsorblock').classList.contains('on'));
});

test('changes made on the phone show on the open settings page', async () => {
  const { get, action, state, settle, sockets } = await opened();
  const on = (key) => get(key).classList.contains('on');
  assert.strictEqual(on('sponsorblock'), false);
  state.sb.enabled = true;
  state.sb.categories.find((c) => c.id === 'intro').action = 'DISABLED';
  state.wellbeing.breakEnabled = true;
  state.wellbeing.breakMinutes = 60;
  sockets[0].message('settings');
  await settle();
  assert.strictEqual(on('sponsorblock'), true);
  assert.strictEqual(action('intro'), 'DISABLED');
  assert.ok(get('sb-intro').textContent.includes('Off'));
  assert.ok(on('break-60'));
});

test('a refresh does not rebuild unchanged rows', async () => {
  const { routes: r } = routes();
  const page = await open({ routes: r, hash: '#/settings' });
  const { document } = page.window;
  const before = document.querySelector('[data-key="sb-intro"] em');
  page.sockets[0].message('settings');
  await page.settle();
  assert.strictEqual(document.querySelector('[data-key="sb-intro"] em'), before);
});

test('the blocked list follows the phone', async () => {
  const { routes: r } = routes();
  let channels = [{ id: 'https://www.youtube.com/channel/UC1', name: 'Noisy' }];
  r['/api/v1/blocked'] = () => ({ channels });
  const page = await open({ routes: r, hash: '#/settings' });
  const { document } = page.window;
  assert.strictEqual(document.querySelectorAll('[data-key^="unblock:"]').length, 1);
  channels = [...channels, { id: 'https://www.youtube.com/channel/UC2', name: 'Loud' }];
  document.dispatchEvent(new page.window.Event('visibilitychange'));
  await page.settle();
  assert.strictEqual(document.querySelectorAll('[data-key^="unblock:"]').length, 2);
  channels = [];
  document.dispatchEvent(new page.window.Event('visibilitychange'));
  await page.settle();
  assert.strictEqual(document.querySelectorAll('[data-key^="unblock:"]').length, 0);
});

test('settings sorts its cards into sub-tabs and shows one panel at a time', async () => {
  const { document, get } = await opened();
  const tabs = [...document.querySelectorAll('.set-head .pill')];
  assert.deepStrictEqual(tabs.map((tab) => tab.dataset.key), ['panel-appearance', 'panel-content', 'panel-services', 'panel-focus', 'panel-device']);
  const shown = () => [...document.querySelectorAll('.set-panel')].map((panel) => !panel.hidden);
  assert.deepStrictEqual(shown(), [true, false, false, false, false]);
  get('panel-services').click();
  assert.deepStrictEqual(shown(), [false, false, true, false, false]);
  assert.strictEqual(document.querySelector('.set-head .pill[aria-current]').dataset.key, 'panel-services');
});

test('a search finds settings across tabs, and clearing it returns to the tab', async () => {
  const { document, get, window } = await opened();
  get('panel-content').click();
  const input = document.querySelector('.set-search input');
  const find = (query) => { input.value = query; input.dispatchEvent(new window.Event('input')); };
  const panels = () => [...document.querySelectorAll('.set-panel')].filter((panel) => !panel.hidden).map((panel) => panel.dataset.panel);
  find('shorts');
  assert.deepStrictEqual(panels(), ['content']);
  assert.ok(get('hide-watched').closest('.setting').hidden);
  assert.ok(!get('hide-shorts').closest('.setting').hidden);
  find('break');
  assert.deepStrictEqual(panels(), ['focus']);
  find('zzzz');
  assert.deepStrictEqual(panels(), []);
  assert.strictEqual(document.querySelector('.set-none').hidden, false);
  find('');
  assert.deepStrictEqual(panels(), ['content']);
  assert.ok(!get('hide-watched').closest('.setting').hidden);
  assert.strictEqual(document.querySelector('.set-none').hidden, true);
});

test('with automatic skipping off the categories stay adjustable and the note says so', async () => {
  const { document, get } = await opened();
  const card = get('sponsorblock').closest('.set-card');
  assert.ok(card.textContent.includes('Automatic skipping is off'));
  get('sponsorblock').click();
  assert.ok(card.textContent.includes('Pick a category'));
  assert.strictEqual(document.querySelectorAll('.sb-chip').length, 6);
});

test('the theme preview follows layout and profile, and a hovered palette is not saved', async () => {
  const { document, get, app, window, settle } = await opened();
  const preview = document.querySelector('.pv');
  get('layout-grid').click();
  assert.strictEqual(preview.dataset.layout, 'grid');
  get('layout-tv').click();
  assert.strictEqual(preview.dataset.layout, 'tv');
  const hover = (type) => { const event = new window.Event(type); event.pointerType = 'mouse'; get('palette-ember').dispatchEvent(event); };
  hover('pointerenter');
  assert.strictEqual(document.documentElement.dataset.palette, 'ember');
  assert.strictEqual(app.theme.palette(), 'fathom');
  hover('pointerleave');
  assert.strictEqual(document.documentElement.dataset.palette, 'fathom');
  get('palette-moss').click();
  assert.strictEqual(window.localStorage.getItem('fathom-palette'), 'moss');
  document.querySelector('.toast-undo').click();
  await settle();
  assert.strictEqual(document.documentElement.dataset.palette, 'fathom');
  assert.ok(get('palette-fathom').classList.contains('on'));
});

test('top bar shape and glass are kept in this browser and can be undone', async () => {
  const { document, get, window, settle, requests } = await opened();
  const root = document.documentElement;
  assert.strictEqual(root.dataset.nav, 'island');
  assert.strictEqual(root.dataset.glass, 'on');
  get('nav-bar').click();
  assert.strictEqual(root.dataset.nav, 'bar');
  assert.strictEqual(window.localStorage.getItem('fathom-nav'), 'bar');
  document.querySelector('.toast-undo').click();
  assert.strictEqual(root.dataset.nav, 'island');
  get('glass').click();
  await settle();
  assert.strictEqual(root.dataset.glass, 'off');
  assert.strictEqual(window.localStorage.getItem('fathom-glass'), 'off');
  assert.ok(!requests.some((r) => r.params.glass !== undefined || r.params.nav !== undefined));
});

test('the watched threshold is chosen on the phone and mirrored back', async () => {
  const values = { hideWatched: false, continueWatching: true, pauseHistory: false, watchedThreshold: 'ALMOST_FINISHED', deepFlow: false, deepFlowEndsAt: 0 };
  const page = await open({ hash: '#/settings', routes: { ...home, '/api/v1/settings': () => values } });
  const get = (key) => page.window.document.querySelector(`[data-key="${key}"]`);
  assert.ok(get('threshold-ALMOST_FINISHED').classList.contains('on'));
  get('threshold-PERCENT_95').click();
  await page.settle();
  assert.ok(get('threshold-PERCENT_95').classList.contains('on'));
  assert.ok(page.requests.some((r) => r.path === '/api/v1/settings' && String(new URLSearchParams(r.params).get('watchedThreshold')) === 'PERCENT_95'));
});

test('the autoplay delay is shared with the phone setting', async () => {
  const values = { hideWatched: false, continueWatching: true, pauseHistory: false, watchedThreshold: 'PERCENT_90', autoplayDelay: '0', deepFlow: false, deepFlowEndsAt: 0 };
  const page = await open({ hash: '#/settings', routes: { ...home, '/api/v1/settings': () => values } });
  const get = (key) => page.window.document.querySelector(`[data-key="${key}"]`);
  assert.ok(get('autoplay-delay-0').classList.contains('on'));
  get('autoplay-delay-5').click();
  await page.settle();
  assert.ok(get('autoplay-delay-5').classList.contains('on'));
  assert.ok(page.requests.some((r) => r.path === '/api/v1/settings' && String(new URLSearchParams(r.params).get('autoplayDelay')) === '5'));
});
