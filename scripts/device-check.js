#!/usr/bin/env node
// Smoke check of the phone web server over adb; the part tests cannot cover (real database, real engine).
//
//   node scripts/device-check.js                 debug package on the only attached device
//   node scripts/device-check.js --package <id>  other package
//
// Prerequisite: app installed (adb install -r keeps the database: upgrade path) and the in-app web server on.
// Exit: 0 pass, 1 check failed, 3 no device or server.

const { spawnSync } = require('child_process');

const args = process.argv.slice(2);
const PACKAGE = args.includes('--package') ? args[args.indexOf('--package') + 1] : 'io.github.chiehx0220.fathom.debug';
const PORT = 18080;
const BASE = `http://127.0.0.1:${PORT}`;
const ENDPOINTS = ['recommendations', 'history', 'feed', 'library', 'playlists', 'liked', 'state', 'settings', 'profiles', 'blocked'];
const LOG_FAULTS = /FATAL EXCEPTION|SQLiteException|no such table|Room cannot verify|Migration didn't properly handle/;

const adb = (...argv) => spawnSync('adb', argv, { encoding: 'utf8' });
const results = [];
const check = (name, ok, detail = '') => {
  results.push(ok);
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${name}${detail ? ` (${detail})` : ''}`);
};

const devices = adb('devices').stdout.split('\n').slice(1).filter((l) => l.endsWith('\tdevice'));
if (devices.length !== 1) {
  console.error(devices.length ? 'More than one device: set ANDROID_SERIAL' : 'No device attached');
  process.exit(3);
}
adb('forward', `tcp:${PORT}`, 'tcp:8080');

const pid = adb('shell', 'pidof', PACKAGE).stdout.trim();
check('app process alive', pid !== '', pid);

const get = async (path) => {
  const started = Date.now();
  const res = await fetch(`${BASE}${path}`, { signal: AbortSignal.timeout(30000) });
  const body = await res.text();
  return { status: res.status, bytes: body.length, ms: Date.now() - started, body };
};

(async () => {
  try {
    const root = await get('/');
    check('web client served', root.status === 200 && root.bytes > 0, `${root.ms} ms`);
  } catch {
    console.error('Web server unreachable: enable it in the app, then rerun');
    process.exit(3);
  }
  for (const name of ENDPOINTS) {
    try {
      const r = await get(`/api/v1/${name}`);
      check(`GET /api/v1/${name}`, r.status === 200, `${r.bytes} B, ${r.ms} ms`);
      if (name === 'recommendations') {
        const feed = JSON.parse(r.body);
        check('recommendations ready or loading', Array.isArray(feed.videos) && (feed.videos.length > 0 || feed.kind === 'loading'), `${feed.videos?.length} videos, kind ${feed.kind ?? 'ready'}, rev ${feed.rev}`);
      }
    } catch (error) {
      check(`GET /api/v1/${name}`, false, error.message);
    }
  }
  const log = pid ? adb('logcat', '-d', `--pid=${pid}`).stdout : '';
  const faults = log.split('\n').filter((line) => LOG_FAULTS.test(line));
  check('no database or crash faults in the process log', faults.length === 0, faults[0]?.slice(0, 160));
  process.exit(results.every(Boolean) ? 0 : 1);
})();
