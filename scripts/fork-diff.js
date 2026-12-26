#!/usr/bin/env node
// Fork surface against the last upstream commit contained in this branch.
//
//   node scripts/fork-diff.js                  print FORK-DIFF.md
//   node scripts/fork-diff.js --write          write it
//   node scripts/fork-diff.js --check-doc      fail when the file is out of date
//   node scripts/fork-diff.js --check          fail when upstream edits exceed the budget
//   node scripts/fork-diff.js --update-budget  record the current numbers (only ever downwards)

const { execSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const ROOT = path.join(__dirname, '..');
const DOC = path.join(ROOT, 'FORK-DIFF.md');
const BUDGET_FILE = path.join(__dirname, 'fork-diff-budget.json');
const UPSTREAM = 'refs/remotes/upstream/main';
// Merge-conflict surface measured by the budget.
const BUDGET_SCOPE = 'app/src/main build.gradle.kts app/build.gradle.kts gradle';
const DOC_SCOPE = 'app/src/main app/src/test build.gradle.kts gradle app/build.gradle.kts';
const PACKAGE = 'app/src/main/java/io/github/aedev/flow/';

const git = (command) => execSync(`git ${command}`, { encoding: 'utf8', maxBuffer: 1 << 28, stdio: ['ignore', 'pipe', 'ignore'] });
const lines = (text) => text.split('\n').filter(Boolean);
// Merge base: upstream moving ahead is not a change of ours.
const BASE = git(`merge-base HEAD ${UPSTREAM}`).trim();

// ---- Budget ----

function measure() {
  const upstream = new Set(lines(git(`ls-tree -r --name-only ${BASE}`)));
  const files = new Set();
  let changed = 0;
  let hunks = 0;
  let file = null;
  for (const line of git(`diff ${BASE} -U0 --no-renames -- ${BUDGET_SCOPE}`).split('\n')) {
    if (line.startsWith('diff --git')) file = line.split(' b/')[1];
    else if (!upstream.has(file)) continue;
    else if (line.startsWith('@@')) {
      hunks++;
      files.add(file);
    } else if (/^[+-]/.test(line) && !/^(\+\+\+|---)/.test(line)) changed++;
  }
  return { files: files.size, lines: changed, hunks };
}

function budget(update) {
  const now = measure();
  const limit = fs.existsSync(BUDGET_FILE) ? JSON.parse(fs.readFileSync(BUDGET_FILE, 'utf8')) : null;
  if (update || !limit) {
    fs.writeFileSync(BUDGET_FILE, `${JSON.stringify(now, null, 2)}\n`);
    console.log(`Budget written: ${now.files} upstream files, ${now.hunks} hunks, ${now.lines} lines.`);
    return 0;
  }
  const keys = Object.keys(now);
  for (const key of keys) console.log(`${key.padEnd(6)} ${String(now[key]).padStart(5)} / budget ${limit[key]}`);
  const over = keys.filter((key) => now[key] > limit[key]);
  if (over.length) {
    console.error(`Over budget: ${over.join(', ')}. Move the new code into a new file and leave only a call in the upstream file.`);
    return 1;
  }
  if (keys.some((key) => now[key] < limit[key])) console.log('Under budget: run `node scripts/fork-diff.js --update-budget` to lock it in.');
  return 0;
}

// ---- Document ----

const HOOKS = 'Hooks in upstream files (serviceId plumbing, Bilibili branches, misc fork fixes)';
// Section order; first matching pattern wins, else hooks.
const AREAS = [
  [HOOKS, null],
  ['FlowNeuro (Chinese text handling)', /data\/recommendation\//],
  ['Bilibili (native client, mappers, player/paging glue)', /\/bilibili\/|Bilibili/],
  ['Local server (fork-only feature)', /io\/github\/aedev\/flow\/localserver\//],
  ['Build', /build\.gradle|libs\.versions|settings\.gradle/],
  ['Resources / strings', /\.xml$/],
  ['Tests', /^app\/src\/test\//],
];
// Matching priority differs from section order.
const MATCH_ORDER = [2, 3, 1, 6, 5, 4].map((index) => AREAS[index]);
const areaOf = (file) => (MATCH_ORDER.find(([, pattern]) => pattern.test(file)) || AREAS[0])[0];

const existedUpstream = (file) => {
  try {
    git(`cat-file -e ${BASE}:${file}`);
    return true;
  } catch {
    return false;
  }
};

// From HEAD, not the working tree: CI sees only what is committed.
const changedFiles = () =>
  lines(git(`diff ${BASE} HEAD --numstat --no-renames -- ${DOC_SCOPE}`).trim()).map((line) => {
    const [added, removed, file] = line.split('\t');
    return { added: Number(added) || 0, removed: Number(removed) || 0, file, isNew: !existedUpstream(file) };
  });

// Hand-written copies of upstream behavior, tagged `@mirrors <upstream symbol>: note`.
function mirrorTags() {
  let found = [];
  try {
    found = lines(git('grep -n -I -e @mirrors HEAD -- app/src/main'));
  } catch {
    return [];
  }
  return found
    .flatMap((line) => {
      const match = /^HEAD:([^:]+):(\d+):(.*)$/.exec(line);
      const tag = match && /@mirrors\s+([^:]+):\s*(.*?)\s*(\*\/)?\s*$/.exec(match[3]);
      // Upstream files carry no fork tags.
      if (!tag || existedUpstream(match[1])) return [];
      return [{ file: match[1].replace(PACKAGE, ''), line: Number(match[2]), symbol: tag[1].trim(), note: tag[2].trim() }];
    })
    .sort((a, b) => (a.file === b.file ? a.line - b.line : a.file < b.file ? -1 : 1));
}

const HEADER = `# Where this fork differs from upstream

Generated from the diff to the last upstream commit this branch contains. Regenerate it after a merge with:

\`\`\`
node scripts/fork-diff.js --write
\`\`\`

The rows that matter for a merge are **modified upstream files** (upstream has the file, we changed lines
in it). **New files** never conflict; they are ours alone.

## Merging upstream

1. \`node scripts/sync-upstream.js\` fetches, merges and runs the post-merge steps in order (\`--continue\` after a
   resolved conflict, \`--full\` adds ktlint, compile and unit tests). Merge often - small merges conflict less
   than one big one. The upstream address is \`scripts/fork.json\`, read by the script and by CI.
2. \`git config rerere.enabled true\` is set in this clone: a conflict resolved once is resolved the same
   way next time.
3. After a merge, compile (\`gradlew.bat compileGithubNightlyKotlin\`). The likely breakage is in the
   "Hooks in upstream files" group below, not in the Bilibili or local server files.
4. Rules that keep the surface small: new code goes in a new file and upstream files only get a call to it;
   no reformatting or import reordering of upstream files. The formatter only checks files changed since its
   ratchet commit, so an upstream file it has never seen would be reformatted by our edit: list it in
   \`scripts/spotless-keep-format.txt\` and keep upstream's text.
5. \`node scripts/fork-diff.js --check\` compares the size of that surface with \`scripts/fork-diff-budget.json\`
   and fails when it grew; \`--update-budget\` lowers the budget after a cleanup. \`--check-doc\` fails when this
   file is out of date.
6. Compilation does not catch drift in "Hand-written copies of upstream behavior" below.
   \`node scripts/check-mirrors.js\` fails when a mirrored upstream file changed; compare the copy, then
   run it with \`--reviewed\`.

`;

function mirrorSection(tags) {
  if (!tags.length) return '';
  const rows = tags.map((tag) => `| ${tag.file} | \`${tag.symbol}\` | ${tag.note.replace(/\|/g, '\\|')} |\n`);
  return `## Hand-written copies of upstream behavior

Fork code that reproduces an upstream flow instead of calling it, tagged \`@mirrors <upstream symbol>: note\` in the source.
An upstream change to the symbol leaves this code compiling and silently different.

| Fork code | Mirrors | Note |
|---|---|---|
${rows.join('')}
`;
}

function areaSection(area, rows) {
  if (!rows.length) return '';
  const churn = (list) => list.reduce((sum, row) => sum + row.added + row.removed, 0);
  const modified = rows.filter((row) => !row.isNew).sort((a, b) => b.added + b.removed - (a.added + a.removed));
  const added = rows.filter((row) => row.isNew);
  let text = `## ${area}\n\n- Modified upstream files: **${modified.length}** (${churn(modified)} changed lines). New files: **${added.length}**.\n\n`;
  if (!modified.length) return text;
  const shown = area === HOOKS ? 60 : 30;
  text += '| Modified upstream file | + | - |\n|---|---:|---:|\n';
  for (const row of modified.slice(0, shown)) {
    text += `| ${row.file.replace(PACKAGE, '').replace('app/src/main/java/', '')} | ${row.added} | ${row.removed} |\n`;
  }
  if (modified.length > shown) text += `| ... ${modified.length - shown} more, each small | | |\n`;
  return `${text}\n`;
}

function document() {
  const rows = changedFiles();
  const sections = AREAS.map(([area]) => areaSection(area, rows.filter((row) => areaOf(row.file) === area)));
  return HEADER + mirrorSection(mirrorTags()) + sections.join('');
}

// ---- Command line ----

function main(flag) {
  if (flag === '--check' || flag === '--update-budget') return budget(flag === '--update-budget');
  const text = document();
  if (flag === '--write') {
    fs.writeFileSync(DOC, text);
    console.log('FORK-DIFF.md written.');
  } else if (flag === '--check-doc') {
    if (fs.existsSync(DOC) && fs.readFileSync(DOC, 'utf8') === text) console.log('FORK-DIFF.md is up to date.');
    else {
      console.error('FORK-DIFF.md is out of date: run node scripts/fork-diff.js --write');
      return 1;
    }
  } else process.stdout.write(text);
  return 0;
}

process.chdir(ROOT);
process.exitCode = main(process.argv[2]);
