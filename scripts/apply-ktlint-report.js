// Applies the diff hunks of a `ktlintCheck` report; each must match its file exactly once.
const fs = require('fs');
const path = require('path');

const ROOT = path.join(__dirname, '..');
const hunks = [];
let file = null;
let hunk = null;
for (const line of fs.readFileSync(process.argv[2], 'utf8').split('\n')) {
    const header = line.match(/^ {6}(app\/\S+\.kts?)$/);
    if (header) { file = header[1]; hunk = null; continue; }
    if (!file) continue;
    if (line.startsWith('          @@ ')) { hunk = { file, lines: [] }; hunks.push(hunk); continue; }
    // Report indent 10; `·` stands for a space.
    if (hunk && line.startsWith('          ') && ' -+'.includes(line[10] || '\n')) hunk.lines.push(line.slice(10).replace(/·/g, ' '));
    else hunk = null;
}

let applied = 0;
for (const { file: name, lines } of hunks.reverse()) {
    const side = (skip) => lines.filter((l) => l[0] !== skip).map((l) => l.slice(1)).join('\n');
    const [before, after] = [side('+'), side('-')];
    const target = path.join(ROOT, name);
    const source = fs.readFileSync(target, 'utf8');
    if (before === after || source.split(before).length !== 2) continue;
    fs.writeFileSync(target, source.replace(before, () => after));
    applied++;
}
console.log(`ktlint report: ${applied}/${hunks.length} hunks applied`);
