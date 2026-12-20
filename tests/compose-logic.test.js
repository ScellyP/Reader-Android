// Run with: node tests/compose-logic.test.js
// The Compose reader's pure logic (data/ChapterParsing.kt, data/SettingsFile.kt, ui/theme/PaletteMath.kt) must give
// the same answers as the page (assets/reader.js) for the same inputs. Needs `kotlinc` (PATH or $KOTLINC) and a JDK;
// skipped when they are missing, like tests/kotlin-jvm.test.js.
const assert = require('assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const vm = require('vm');
const { execFileSync, spawnSync } = require('child_process');

const kotlinc = process.env.KOTLINC || 'kotlinc';
if (spawnSync(kotlinc, ['-version']).error || spawnSync('java', ['-version']).error) {
  console.log('(kotlinc or java not available: Compose logic checks skipped)');
  process.exit(0);
}

const root = path.join(__dirname, '..');
const readerJs = fs.readFileSync(path.join(root, 'app/src/main/assets/reader.js'), 'utf8');

// Pulls `function name(...) { ... }` out of reader.js (it is one big closure, not a module).
function extract(name) {
  const start = readerJs.indexOf('function ' + name + '(');
  assert.ok(start >= 0, 'reader.js has no function ' + name);
  let i = readerJs.indexOf('{', start), depth = 0;
  for (; i < readerJs.length; i++) {
    if (readerJs[i] === '{') depth++;
    else if (readerJs[i] === '}' && --depth === 0) break;
  }
  return readerJs.slice(start, i + 1);
}
const js = vm.runInNewContext(
  ['parseChapterFile', 'naturalCompare', 'extractChapterNumber', 'compareChapters', 'isNoiseParagraph',
    'hexToRgb', 'rgbToHex', 'mixHex', 'luminance']
    .map(extract).join('\n') +
  '\n({ parseChapterFile, compareChapters, isNoiseParagraph, mixHex, luminance })');

const hex = (s) => Buffer.from(s, 'utf8').toString('hex');
const unhex = (h) => Buffer.from(h, 'hex').toString('utf8');

const files = [
  ['Chapter 1.txt', 'Chapter 1: Start\n=====\n\nHello there.\n\nNext Chapter\n\nSecond paragraph.\n'],
  ['c2.txt', 'Chapter 2 : A Wolf, a Dog\r\n==========\r\n\r\n\r\nFirst.\r\n\r\n\r\nChapter 2 : A Wolf, a Dog\r\n\r\nLast.'],
  ['no-title.TXT', 'Just a body with no separator\n\nSecond one'],
  ['empty.txt', '   \n\n  '],
  ['bom.txt', '\uFEFFTitle with BOM\n===\n\nBody text.'],
  ['sep-only.txt', '=====\n'],
  ['prev.txt', 'T\n=\n\nPrev\n\nTable of Contents\n\n   \n\nReal text here.'],
  ['unicode.txt', 'Chapitre 3 – Ünïcode\n====\n\n音楽 text\n\n😀'],
];
const orderSets = [
  [['Chapter 10', 'a.txt'], ['Chapter 2', 'b.txt'], ['Chapter 2.5: x', 'c.txt'], ['Prologue', 'p.txt'], ['Level 99 Chapter 7', 'd.txt']],
  [['No number', 'chapter10.txt'], ['No number', 'chapter2.txt'], ['No number', 'Chapter1.txt'], ['Chapter 3', 'z.txt'], ['Chapter 3', 'y.txt']],
  [['Chapter 1 : A', 'x.txt'], ['Chapter 01 : B', 'a.txt'], ['Chapter 1: C', 'm.txt'], ['Épilogue', 'e.txt'], ['Chapter # 5', 'n.txt']],
];
const colours = [['#0b0d12', '#cfc9bb'], ['#ffffff', '#222222'], ['#1a1a2e', '#e94560'], ['#fff', '#000'], ['#f4ecd8', '#5b4636'], ['nope', '#abc']];
const settings = [
  'appearance.fontSize = 22\nappearance.lineHeight = 1.9\nappearance.letterSpacing = -0.25\nappearance.flipDuration = 900\nappearance.tapScrollLines = 12\n' +
  'appearance.readBg = "#112233"\nappearance.readText = "#eeeeee"\nappearance.smartScroll = true\nappearance.volumeScroll = false\ncurrentNovel = "Shadow Slave"\nlastChapter.Shadow Slave = "Chapter 0412.txt"\n',
  '# comment\nappearance.fontSize = 99\nappearance.lineHeight = "x"\nappearance.readBg = "red"\ncurrentNovel = "../evil"\naudio.volume = 0.5\nlastChapter.Shadow Slave = "a/b.txt"\n',
  '',
];

const lines = [];
const want = [];
files.forEach(([name, raw]) => {
  lines.push('parse ' + hex(name) + ' ' + hex(raw));
  const ch = js.parseChapterFile(name, raw);
  const paras = ch.text.split(/\n\s*\n/).map((s) => s.trim()).filter((s) => s && !js.isNoiseParagraph(s, ch.title));
  want.push(hex(ch.title) + ' ' + hex(ch.text) + ' ' + hex(paras.join('\u0001')));
});
orderSets.forEach((set) => {
  lines.push('order ' + set.map(([t, f]) => hex(t) + '|' + hex(f)).join(' '));
  const chs = set.map(([title, filename]) => ({ title, filename }));
  want.push(chs.map((c, i) => [c, i]).sort((a, b) => js.compareChapters(a[0], b[0]) || a[1] - b[1]).map((x) => x[1]).join(','));
});
colours.forEach(([bg, text]) => {
  lines.push('palette ' + hex(bg) + ' ' + hex(text));
  const mix = (a, b, t) => js.mixHex(a, b, t);
  const light = js.luminance(bg) > 0.4;
  want.push([mix(bg, text, 0.07), mix(bg, text, 0.12), mix(bg, text, 0.17), mix(bg, text, 0.27),
    mix(text, bg, 0.28), mix(text, bg, 0.48), mix(text, light ? '#000000' : '#ffffff', 0.15)].join(',') + ',' + light);
});

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'compose-logic-'));
const jar = path.join(tmp, 'logic.jar');
const k = (f) => path.join(root, 'app/src/main/java/com/scell/novelreader/redesign', f);
execFileSync(kotlinc, [k('data/ChapterParsing.kt'), k('data/SettingsFile.kt'), k('data/NovelRepository.kt'), k('ui/theme/PaletteMath.kt'),
  path.join(__dirname, 'jvm/ReaderLogicDump.kt'), '-include-runtime', '-d', jar], { stdio: ['ignore', 'ignore', 'ignore'] });
const input = path.join(tmp, 'in.txt');
const run = (ls) => { fs.writeFileSync(input, ls.join('\n') + '\n'); return execFileSync('java', ['-Dfile.encoding=UTF-8', '-cp', jar, 'com.scell.novelreader.redesign.ReaderLogicDumpKt', input], { encoding: 'utf8' }).trim().split('\n'); };

const got = run(lines);
assert.strictEqual(got.length, want.length);
got.forEach((g, i) => {
  if (g !== want[i]) {
    const show = (s) => s.split(' ').map((h) => (/^[0-9a-f]*$/.test(h) && h.length % 2 === 0 ? JSON.stringify(unhex(h)) : h)).join('  ');
    assert.fail('input ' + i + ' (' + lines[i].split(' ')[0] + ')\n  kotlin: ' + show(g) + '\n  js:     ' + show(want[i]));
  }
});
console.log('ok - Kotlin chapter parsing, ordering, noise filter and theme maths match reader.js (' + lines.length + ' inputs)');

// settings.txt: values are validated like settings-file.js (out-of-range or wrongly typed values fall back to the default)
const s = run(settings.map((t) => 'settings ' + hex(t)));
assert.strictEqual(s[0], '22,1.9,-0.25,900,12,#112233,#eeeeee,true,false|Shadow Slave|Chapter 0412.txt');
assert.strictEqual(s[1], '19,1.7,2.3,1250,27,#0b0d12,#cfc9bb,false,true|-|-');
assert.strictEqual(s[2], '19,1.7,2.3,1250,27,#0b0d12,#cfc9bb,false,true|-|-');
console.log('ok - settings.txt values are read with the same limits as settings-file.js');

// a rewrite keeps lines it does not own (music settings) and escapes odd novel names
const original = settings[1] + 'audio.shuffle = true\n';
const rt = unhex(run(['roundtrip ' + hex(original)])[0]);
assert.ok(/audio\.volume = 0\.5/.test(rt) && /audio\.shuffle = true/.test(rt), 'unknown settings must survive a rewrite');
assert.ok(/lastChapter\.A%3DB = "Chapter 1\.txt"/.test(rt), 'novel names are escaped like escName');
console.log('ok - rewriting settings.txt keeps the music settings and escapes novel names');

// the Novel folder: every folder is a novel except Audio and dot-folders; next_chapter.txt is not a chapter; deleted chapters are skipped
const root2 = path.join(tmp, 'Novel');
const w = (rel, text) => { fs.mkdirSync(path.dirname(path.join(root2, rel)), { recursive: true }); fs.writeFileSync(path.join(root2, rel), text); };
w('Audio/song.mp3', 'x'); w('.trash/c1.txt', 't\n=\n\nbody'); w('settings.txt', '');
w('beta novel/c10.txt', 'Chapter 10: Ten\n===\n\nx'); w('beta novel/c2.txt', 'Chapter 2: Two\n===\n\nx');
w('beta novel/c5.txt', 'Chapter 5: Five (deleted)\n===\n\nx'); w('beta novel/next_chapter.txt', 'Chapter 99');
w('beta novel/cover.jpg', 'img'); w('Alpha/a.txt', 'Chapter 1: One\n===\n\nx');
const repoOut = run(['repo ' + hex(root2)]);
const expected = [['Alpha', 'beta novel'].join('\u0001'), ['Chapter 1: One'].join('\u0001'), ['Chapter 2: Two', 'Chapter 10: Ten'].join('\u0001')];
assert.deepStrictEqual(repoOut.map(unhex), expected);
console.log('ok - the Novel folder is read like MainActivity does (Audio and dot-folders skipped, next_chapter.txt ignored, chapters in order)');

fs.rmSync(tmp, { recursive: true, force: true });
