// Loads the web app's ES modules (bundled by esbuild) into a bare vm context (no DOM library): `load(options)` returns { app, window, calls }.

const fs = require('fs');
const path = require('path');
const vm = require('vm');
const esbuild = require('esbuild');

const ROOT = path.join(__dirname, '..', '..');
const APP = path.join(ROOT, 'app/src/main/assets/web/app');
const ROUTES = path.join(ROOT, 'app/src/main/java/io/github/aedev/flow/localserver/LocalHttpRoutes.kt');
const JS = path.join(APP, 'js');

// Every module on disk; `main.js` is the entry that imports the rest in load order.
const moduleFiles = () => fs.readdirSync(JS).filter((name) => name.endsWith('.js')).sort();

// Relative imports of one module source: `from './x.js'`, `import './x.js'`.
const importsOf = (source) => [...source.matchAll(/(?:\bfrom\s+|\bimport\s+)(['"])(\.\/[A-Za-z0-9._-]+\.js)\1/g)].map((m) => m[2].slice(2));

// IIFE bundle of the given modules (entry list: imported in order); memoized per list.
const bundles = new Map();
// Entry: imports the modules in order and exposes every named export on app (test handle; production code imports directly).
const entry = (list) => {
  const files = list.flatMap((name) => (name === 'main.js' ? importsOf(fs.readFileSync(path.join(JS, name), 'utf8')) : [name]));
  return [
    "import * as screens from './screens.js';",
    ...files.map((name, i) => `import * as m${i} from './${name}';`),
    'const app = (window.app = window.app || {});',
    `Object.assign(app, screens, ${files.map((name, i) => `m${i}`).join(', ')});`,
    'if (app.P) app.playerCore = app.P;',
  ].join('\n');
};
const bundle = (files) => {
  const key = files.join();
  if (!bundles.has(key)) {
    const result = esbuild.buildSync({
      stdin: { contents: entry(files), resolveDir: JS, loader: 'js' },
      bundle: true,
      format: 'iife',
      write: false,
      logLevel: 'silent',
    });
    bundles.set(key, result.outputFiles[0].text);
  }
  return bundles.get(key);
};

const serverRoutes = () => {
  const source = fs.readFileSync(ROUTES, 'utf8');
  return new Set([...source.matchAll(/\b(?:page|api)\("(\/[^"]*)"[,)]/g)].map((m) => m[1]));
};

const element = (tag) => ({
  tag,
  nodeType: 1,
  className: '',
  dataset: {},
  attrs: {},
  children: [],
  listeners: {},
  setAttribute(name, value) { this.attrs[name] = value; },
  addEventListener(type, fn) { (this.listeners[type] ||= []).push(fn); },
  append(...kids) { this.children.push(...kids); },
});

// Scripts loaded by default: the ones that run without a page.
const DEFAULT_SCRIPTS = ['util.js', 'store.js', 'api.js'];

const load = ({
  scripts = DEFAULT_SCRIPTS,
  languages = ['en'],
  strings = { en: {} },
  config,
  stored = {},
  fetch,
} = {}) => {
  const calls = [];
  const storage = { ...stored };
  const listeners = {};
  const sandbox = {
    FATHOM_STRINGS: strings,
    AbortSignal,
    FATHOM_CONFIG: config,
    navigator: { languages, language: languages[0] },
    document: {
      documentElement: { lang: '' },
      createElement: element,
      createTextNode: (text) => ({ nodeType: 3, text: String(text) }),
      querySelector: () => null,
      addEventListener: () => {},
    },
    localStorage: {
      getItem: (key) => (key in storage ? storage[key] : null),
      setItem: (key, value) => { storage[key] = String(value); },
    },
    location: { hostname: 'localhost' },
    fetch: fetch || (async (url) => { calls.push(String(url)); return { ok: true, json: async () => ({}) }; }),
    addEventListener: (type, fn) => { (listeners[type] ||= []).push(fn); },
    removeEventListener: () => {},
    dispatchEvent: (event) => { (listeners[event.type] || []).forEach((fn) => fn(event)); },
    Event: class { constructor(type) { this.type = type; } },
    Intl, URLSearchParams, Date, Promise, Object, Array, Math, JSON, String, Number, Map, Set, Error,
    setTimeout, clearTimeout, parseInt, encodeURIComponent,
  };
  sandbox.window = sandbox;
  const context = vm.createContext(sandbox);
  vm.runInContext(bundle(scripts), context, { filename: 'bundle.js' });
  return { app: sandbox.app, window: sandbox, calls, storage };
};

module.exports = { ROOT, APP, JS, moduleFiles, importsOf, bundle, serverRoutes, load };
