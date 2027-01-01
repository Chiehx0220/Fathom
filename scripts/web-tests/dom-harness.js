// jsdom page: real shell (index.html) + modules bundled by esbuild; `open(options)` → { window, app, requests, settle }; `closeAll()` after each test.

const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');
const { ROOT, bundle: bundleOf } = require('./harness');

const WEB = path.join(ROOT, 'app/src/main/assets/web');
const read = (file) => fs.readFileSync(path.join(WEB, file), 'utf8');

const strings = () =>
  '{' +
  fs.readdirSync(path.join(WEB, 'app/strings')).filter((name) => name.endsWith('.json')).sort()
    .map((name) => `"${name.replace(/\.json$/, '')}":${read('app/strings/' + name).trim()}`).join(',') +
  '}';

const shell = (services, offered) =>
  read('app/index.html')
    .replace(/\{\{version\}\}/g, 'test')
    .replace(/\{\{appName\}\}/g, 'Fathom')
    .replace('{{deviceColors}}', '')
    .replace('{{services}}', JSON.stringify(services))
    .replace('{{offered}}', JSON.stringify(offered))
    .replace('{{strings}}', strings());

const bundle = () => bundleOf(['main.js']);

// routes: { '/api/v1/home': body | (params) => body | { status, body } }; unknown paths answer 404.
const respond = (routes, requests) => async (input, init) => {
  const url = new URL(String(input), 'http://localhost');
  const params = Object.fromEntries(url.searchParams);
  requests.push({ path: url.pathname, params, signal: init && init.signal });
  let answer = routes[url.pathname];
  if (typeof answer === 'function') answer = answer(params);
  const aborted = init && init.signal && new Promise((_, reject) => init.signal.addEventListener('abort', () => reject(Object.assign(new Error('aborted'), { name: 'AbortError' }))));
  if (aborted) answer = await Promise.race([aborted, answer]);
  const failed = answer && answer.status;
  const status = failed ? answer.status : answer === undefined ? 404 : 200;
  const body = failed ? answer.body : answer;
  return { ok: status < 400, status, json: async () => body || {}, blob: async () => ({ body }) };
};

// jsdom has no layout: every element gets a box; `[data-f]` controls run left to right in document order.
const layout = (window) => {
  window.Element.prototype.getBoundingClientRect = function () {
    const stops = Array.from(this.ownerDocument.querySelectorAll('[data-f]'));
    const index = stops.indexOf(this);
    const left = index < 0 ? 0 : index * 200;
    return { left, right: left + 180, top: 100, bottom: 160, width: 180, height: 60, x: left, y: 100 };
  };
};

const opened = [];
const closeAll = () => { while (opened.length) opened.pop().close(); };

const open = async ({
  routes = {},
  hash = '#/home',
  services = [[0, 'YouTube'], [5, 'Bilibili']],
  offered = services.map(([id]) => id),
  stored = {},
  languages = ['en'],
  pointer = false,
} = {}) => {
  const requests = [];
  const sockets = [];
  const dom = new JSDOM(shell(services, offered), {
    url: 'http://localhost/' + hash,
    runScripts: 'dangerously',
    pretendToBeVisual: true,
    beforeParse(window) {
      Object.defineProperty(window.navigator, 'languages', { value: languages });
      Object.defineProperty(window.navigator, 'language', { value: languages[0] });
      for (const [key, value] of Object.entries(stored)) window.localStorage.setItem(key, value);
      window.fetch = respond(routes, requests);
      window.matchMedia = (query) => ({ matches: pointer && query.includes('hover: hover'), media: query, addEventListener() {}, removeEventListener() {} });
      // Fake sockets; `message(topic)` pushes.
      window.WebSocket = class {
        constructor(url) { this.url = url; sockets.push(this); setTimeout(() => this.onopen && this.onopen({}), 0); }
        message(data) { this.onmessage({ data }); }
        close() { if (this.onclose) this.onclose({ reason: '' }); }
        send() {}
      };
      window.URL.createObjectURL = () => 'blob:mark';
      window.scrollTo = () => {};
      window.Element.prototype.scrollIntoView = () => {};
      window.Element.prototype.scrollBy = () => {};
      // No Web Animations in jsdom; calls are counted for assertions.
      window.animations = [];
      window.Element.prototype.animate = function animate(keyframes, options) { window.animations.push({ element: this, keyframes, options }); return { cancel() {} }; };
      for (const name of ['IntersectionObserver', 'ResizeObserver']) {
        window[name] = class { observe() {} unobserve() {} disconnect() {} };
      }
      layout(window);
    },
  });
  const { window } = dom;
  window.eval(bundle());
  // Pending fetches and the renders they unlock.
  const settle = async (rounds = 12) => { for (let i = 0; i < rounds; i++) await new Promise((resolve) => setTimeout(resolve, 2)); };
  opened.push(window);
  await settle();
  return { window, app: window.app, requests, sockets, settle };
};

const video = (n, extra = {}) => ({
  url: `https://www.youtube.com/watch?v=id${n}`,
  title: `Video ${n}`,
  channelName: `Channel ${n}`,
  channelId: `UC${n}`,
  serviceId: 0,
  duration: 60 * n,
  viewCount: 1000 * n,
  thumbnailUrl: '',
  ...extra,
});

module.exports = { open, closeAll, video };
