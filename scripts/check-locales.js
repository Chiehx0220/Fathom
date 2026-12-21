#!/usr/bin/env node
// Locale parity: upstream language -> Fathom Android file + web dictionary.
//
//   node scripts/check-locales.js           missing file: exit 1
//   node scripts/check-locales.js --write   create empty files
//
// Upstream: app/src/main/res/values-*/strings.xml
// Android:  app/src/fathom/res/values-*/fathom_strings.xml
// Web:      app/src/main/assets/web/app/strings/<code>.json

const fs = require('fs');
const path = require('path');

const ROOT = path.join(__dirname, '..');
const UPSTREAM = path.join(ROOT, 'app/src/main/res');
const ANDROID = path.join(ROOT, 'app/src/fathom/res');
const WEB = path.join(ROOT, 'app/src/main/assets/web/app/strings');
const EMPTY_XML = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n</resources>\n';

// values-pt-rBR -> pt_BR, values-b+yue+Hant -> yue_Hant, values-in -> id, values-zh-rTW -> zh_Hant.
const webCode = (qualifier) => {
  if (qualifier === 'in') return 'id';
  if (qualifier === 'zh-rTW') return 'zh_Hant';
  if (qualifier === 'zh-rCN') return 'zh_Hans';
  return qualifier.replace(/^b\+/, '').replace(/\+/g, '_').replace('-r', '_');
};

const qualifiers = fs.readdirSync(UPSTREAM)
  .filter((dir) => dir.startsWith('values-') && fs.existsSync(path.join(UPSTREAM, dir, 'strings.xml')))
  .map((dir) => dir.slice('values-'.length))
  .sort();

const missing = [];
for (const qualifier of qualifiers) {
  const android = path.join(ANDROID, `values-${qualifier}`, 'fathom_strings.xml');
  const web = path.join(WEB, `${webCode(qualifier)}.json`);
  if (!fs.existsSync(android)) missing.push([android, EMPTY_XML]);
  if (!fs.existsSync(web)) missing.push([web, '{}\n']);
}

if (process.argv.includes('--write')) {
  for (const [file, content] of missing) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, content);
  }
  console.log(`${qualifiers.length} languages, ${missing.length} files created.`);
} else if (missing.length) {
  console.error(`Missing language files, run node scripts/check-locales.js --write:\n  ${missing.map(([file]) => path.relative(ROOT, file)).join('\n  ')}`);
  process.exit(1);
} else {
  console.log(`${qualifiers.length} languages, every one has an Android and a web file.`);
}
