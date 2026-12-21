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
execFileSync(kotlinc, [k('data/ChapterParsing.kt'), k('data/SettingsFile.kt'), k('data/NovelRepository.kt'), k('data/SmartScroll.kt'), k('data/Bookmarks.kt'), k('data/JobText.kt'), k('data/DeletePreview.kt'), k('data/LegacyImport.kt'), k('data/UpdatePlan.kt'), k('ui/theme/PaletteMath.kt'), k('ui/theme/ColorMath.kt'),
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


// ---------------------------------------------------------------------------------------------------------------
// Stage 2 logic: smart scroll, colour wheel maths, bookmarks, progress-window text, update bar.
const readerSrc = readerJs;
const wheelSrc = fs.readFileSync(path.join(root, 'app/src/main/assets/color-wheel.js'), 'utf8');
const updateSrc = fs.readFileSync(path.join(root, 'app/src/main/assets/app-update.js'), 'utf8');
function extractFrom(src, name) {
  const start = src.indexOf('function ' + name + '(');
  assert.ok(start >= 0, 'no function ' + name);
  let i = src.indexOf('{', start), depth = 0;
  for (; i < src.length; i++) { if (src[i] === '{') depth++; else if (src[i] === '}' && --depth === 0) break; }
  return src.slice(start, i + 1);
}

// -- smart scroll: the page's own function, run against made-up paragraph rectangles
function smartScrollJs(down, paneTop, paneBottom, spans) {
  const ctx = {
    topbarEl: { classList: { contains: () => false }, style: {}, getBoundingClientRect() {} },
    chapterTextEl: { querySelectorAll: () => spans.map(([t, b]) => ({ getBoundingClientRect: () => ({ top: t, bottom: b }) })) },
    readerScrollEl: { getBoundingClientRect: () => ({ top: paneTop, bottom: paneBottom, height: paneBottom - paneTop }) },
  };
  const fn = vm.runInNewContext(extractFrom(readerSrc, 'computeSmartScrollPx') + '\ncomputeSmartScrollPx', ctx);
  const r = fn(down);
  return r === null ? 'null' : r.toFixed(3);
}
const smartCases = [
  [true, 0, 800, [[-50, 20], [30, 200], [230, 500], [530, 780], [810, 1100]]],     // nothing cut at the bottom edge but one starts below
  [true, 0, 800, [[10, 300], [330, 640], [670, 950], [980, 1200]]],                // third paragraph straddles the bottom
  [true, 57, 800, [[60, 400], [430, 790], [820, 900]]],                            // already aligned within the tolerance
  [false, 0, 800, [[-300, 120], [150, 450], [480, 700]]],                          // first paragraph straddles the top
  [false, 0, 800, [[-900, 1000]]],                                                  // one paragraph taller than the screen
  [true, 0, 800, [[500, 1700]]],                                                    // tall paragraph at the bottom
  [false, 0, 800, []],                                                              // no paragraphs
  [false, 0, 800, [[-2, 100], [130, 300]]],                                         // 2px above the top: inside the tolerance
  [true, 0, 640, [[0, 200], [220, 610], [630, 700], [720, 1000]]],
];
const smartLines = [], smartWant = [];
smartCases.forEach(([down, pt, pb, spans]) => {
  smartLines.push(['smart', down ? 1 : 0, pt, pb].concat(spans.map(([t, b]) => t + ':' + b)).join(' '));
  smartWant.push(smartScrollJs(down, pt, pb, spans));
});

// -- colour wheel
const wheelJs = vm.runInNewContext(
  ['hsvToRgb', 'rgbToHsv'].map((n) => extractFrom(wheelSrc, n)).join('\n') +
  '\nconst toHex = rgb => "#" + rgb.map(n => n.toString(16).padStart(2, "0")).join("");' +
  '\n({ hsvToRgb, rgbToHsv, toHex })');
const hsvLines = [], hsvWant = [];
['#0b0d12', '#cfc9bb', '#ff0000', '#00ff00', '#0000ff', '#808080', '#f6f1e7', '#2b2723', '#123456', '#ffffff', '#000000', '#e94560'].forEach((h) => {
  hsvLines.push('hsv ' + hex(h));
  const n = parseInt(h.slice(1), 16);
  const c = wheelJs.rgbToHsv((n >> 16) & 255, (n >> 8) & 255, n & 255);
  hsvWant.push(c.h.toFixed(6) + ',' + c.s.toFixed(6) + ',' + c.v.toFixed(6) + ',' + wheelJs.toHex(wheelJs.hsvToRgb(c.h, c.s, c.v)));
});
[[0, 1, 1], [59.9, 0.5, 0.8], [60, 1, 1], [119, 0.25, 0.5], [180, 1, 0.3], [239.99, 0.7, 0.7], [300, 0.9, 0.1], [359, 0.4, 1], [200.5, 0.123, 0.456]].forEach(([h, s, v]) => {
  hsvLines.push('wheel ' + h + ' ' + s + ' ' + v);
  hsvWant.push(wheelJs.toHex(wheelJs.hsvToRgb(h, s, v)));
});

// -- bookmarks: the page's own functions with a fake localStorage
function bookmarksJs(ops, sample) {
  const store = {};
  const ctx = { libraryKey: 'n', localStorage: { getItem: (k) => (k in store ? store[k] : null), setItem: (k, v) => { store[k] = String(v); } }, JSON };
  const fns = vm.runInNewContext(
    "function bookmarksStorageKey() { return 'novelReader_bookmarks_' + libraryKey; }\n" +
    ['getBookmarks', 'saveBookmarks', 'toggleChapterBookmark', 'toggleParagraphBookmark', 'removeBookmark'].map((n) => extractFrom(readerSrc, n)).join('\n') +
    '\n({ getBookmarks, toggleChapterBookmark, toggleParagraphBookmark, removeBookmark })', ctx);
  ops.forEach((o) => {
    if (o[0] === 'chapter') fns.toggleChapterBookmark(o[1], o[2]);
    else if (o[0] === 'para') fns.toggleParagraphBookmark(o[1], o[2], Number(o[3]), o[4]);
    else if (o[0] === 'remove') fns.removeBookmark({ filename: o[1], chapterTitle: o[2], type: o[3], paragraphIndex: o[4] === '' ? undefined : Number(o[4]) });
  });
  const list = fns.getBookmarks();
  const json = JSON.stringify(list);
  const label = list.map((b) => (b.type === 'chapter' ? b.chapterTitle : b.chapterTitle + ' \u00b7 ' + b.snippet)).join('\u0001');
  const snip = sample.slice(0, 60) + (sample.length > 60 ? '\u2026' : '');
  return hex(json) + ' ' + hex(json) + ' ' + hex(label) + ' ' + hex(snip);
}
const longPara = 'Sunny studied him for a short while, then smiled. "I guess it\'s time for me to die, then." He took a deep breath.';
const bmSets = [
  [['chapter', 'c1.txt', 'Chapter 1'], ['para', 'c1.txt', 'Chapter 1', '3', longPara.slice(0, 60) + '\u2026'], ['chapter', 'c2.txt', 'Chapter "2"']],
  [['chapter', 'c1.txt', 'Chapter 1'], ['chapter', 'c1.txt', 'Chapter 1']],
  [['para', 'a.txt', 'A', '0', 'x'], ['para', 'a.txt', 'A', '0', 'x'], ['para', 'a.txt', 'A', '1', 'y\u00e9\u2026']],
  [['chapter', 'c1.txt', 'T'], ['para', 'c1.txt', 'T', '2', 'z'], ['remove', 'c1.txt', 'T', 'paragraph', '2'], ['remove', 'zzz.txt', 'T', 'chapter', '']],
  [['chapter', 'c1.txt', 'back\\slash \u00b7 and \u65e5\u672c'], ['para', 'c1.txt', 'back\\slash', '7', 'line1\nline2 \ud83d\ude00']],
];
const bmLines = [], bmWant = [];
bmSets.forEach((ops, n) => {
  const sample = n === 0 ? longPara : 'short one';
  bmLines.push('bm ' + hex(ops.map((o) => o.map(hex).join(',')).join(';')) + ' ' + hex(sample));
  bmWant.push(bookmarksJs(ops, sample));
});

// -- the progress window text
const jobJs = vm.runInNewContext(['chaptersWord', 'elapsedText', 'describeJob'].map((n) => extractFrom(readerSrc, n)).join('\n') + '\ndescribeJob');
const jobCases = [
  ['fetch', 'starting', 0, 0, '', ''], ['fetch', 'waiting', 0, 0, 'Allow Termux', ''], ['fetch', 'running', 0, 0, '', ''],
  ['fetch', 'running', 0, 5000, '', ''], ['fetch', 'running', 1, 61000, '', 'Chapter 7'], ['fetch', 'running', 12, 125000, '', 'Chapter 19 - X'],
  ['fetch', 'done', 0, 0, 'Nothing new.', ''], ['fetch', 'done', 3, 0, 'Saved.', 'Chapter 9'], ['fetch', 'done', 1, 0, '', 'Chapter 2'],
  ['fetch', 'failed', 0, 0, 'Termux is not installed', ''], ['delete', 'running', 0, 3000, '', ''], ['delete', 'running', 4, 3000, '', ''],
  ['delete', 'done', 0, 0, '', ''], ['delete', 'done', 5, 0, 'Deleted.', ''], ['delete', 'failed', 0, 0, 'x', ''],
];
const jobLines = [], jobWant = [];
jobCases.forEach(([kind, status, count, ms, msg, latest]) => {
  jobLines.push(['job', hex(kind), hex(status), count, ms, hex(msg), hex(latest)].join(' '));
  const d = jobJs({ kind, status, count, message: msg, latest }, ms);
  jobWant.push(hex([d.title, d.phase, d.status, d.latest, d.message, d.button].map(hex).join('\u0001')));
});

// -- the update bar
const updateJs = require(path.join(root, 'app/src/main/assets/app-update.js')).plan;
const upCases = [];
['checking', 'uptodate', 'available', 'downloading', 'ready', 'needpermission', 'installing', 'failed', 'idle'].forEach((status) => {
  [0, 1].forEach((manual) => {
    upCases.push([status, 'check', 'v1.16.07', 'v1.17.00', 42.5, '', manual]);
    upCases.push([status, 'download', '', 'v1.17.00', 100.4, 'It broke', manual]);
    upCases.push([status, 'install', 'v1.1.0', '', -5, 'Allow it', manual]);
  });
});
const upLines = [], upWant = [];
upCases.forEach(([status, step, current, version, percent, message, manual]) => {
  upLines.push(['update', hex(status), hex(step), hex(current), hex(version), percent, hex(message), manual].join(' '));
  const b = updateJs({ status, step, current, version, percent, message, manual: !!manual });
  upWant.push(hex([b.show, b.text, b.progress, b.action ? b.action.label : null, b.action ? b.action.call : null, b.dot, b.autoHide].map(String).join('|')));
});


// -- the delete dialog's preview: the page's own updateDeletePreview with stand-in elements
function deleteJs(input, titles) {
  const warn = { on: false };
  const ctx = {
    chapters: titles.map((title) => ({ title })),
    deleteInput: { value: input },
    deleteConfirm: { disabled: true, textContent: '' },
    deletePreview: { textContent: '', classList: { remove: () => { warn.on = false; }, add: () => { warn.on = true; } } },
  };
  vm.runInNewContext(['chaptersWord', 'extractChapterNumber', 'parseChapterNumberInput', 'updateDeletePreview'].map((n) => extractFrom(readerSrc, n)).join('\n') + '\nupdateDeletePreview();', ctx);
  return hex([!ctx.deleteConfirm.disabled, ctx.deleteConfirm.textContent, ctx.deletePreview.textContent, warn.on].join('|'));
}
const delTitles = ['Chapter 1: A', 'Chapter 2: B', 'Chapter 3: C', 'Prologue', 'Chapter 10: Ten'];
const delLines = [], delWant = [];
[['', delTitles], ['abc', delTitles], ['  ', delTitles], ['0', delTitles], ['2', delTitles], ['10', delTitles], ['1000000', delTitles], ['007', delTitles], ['3', ['Prologue', 'Epilogue']], ['5', []], ['99', ['Chapter 1', 'Chapter 2']], [' 2 ', delTitles]].forEach(([input, titles]) => {
  delLines.push(['del', hex(input)].concat(titles.map(hex)).join(' '));
  delWant.push(deleteJs(input, titles));
});

// -- importing what the WebView app saved (keys as reader.js writes them)
const legacyDump = {
  'novelReader_scrollProgress_Shadow Slave_Chapter 0412.txt': '0.4271',
  'novelReader_scrollProgress_Shadow Slave_Chapter 0413.txt': '0',
  'novelReader_scrollProgress_My_Novel_2_c_1.txt': '0.9',
  'novelReader_scrollProgress_My_Novel_c_1.txt': '0.25',
  'novelReader_scrollProgress_Gone_x.txt': '0.5',
  'novelReader_scrollProgress_Shadow Slave_bad.txt': 'nope',
  'novelReader_bookmarks_Shadow Slave': JSON.stringify([{ filename: 'a.txt', chapterTitle: 'A', type: 'chapter' }, { filename: 'b.txt', chapterTitle: 'B', type: 'paragraph', paragraphIndex: 4, snippet: 'hello' }, { type: 'bogus' }]),
  'novelReader_bookmarks_Unknown': JSON.stringify([{ filename: 'a.txt', chapterTitle: 'A', type: 'chapter' }]),
  'novelReader_deleted_Shadow Slave': JSON.stringify(['dup.txt', 'dup2.txt']),
  'novelReader_appearance': JSON.stringify({ fontSize: 20, recentBg: ['#112233', '#ABCDEF', 'red'], recentText: ['#eeeeee'] }),
  'novelReader_lastChapter_Shadow Slave': 'Chapter 0412.txt',
};
const legacyNovels = ['Shadow Slave', 'My_Novel', 'My_Novel_2'];
const legacyGot = unhex(run(['legacy ' + hex(JSON.stringify(legacyDump)) + ' ' + legacyNovels.map(hex).join(' ')])[0]).split('\u0001').sort();
const legacyWant = [
  'p:Shadow Slave|Chapter 0412.txt|0.4271', 'p:My_Novel_2|c_1.txt|0.9', 'p:My_Novel|c_1.txt|0.25',
  'b:Shadow Slave|A/B \u00b7 hello', 'd:Shadow Slave|dup.txt/dup2.txt', 'rb:#112233,#ABCDEF', 'rt:#eeeeee',
].sort();
assert.deepStrictEqual(legacyGot, legacyWant);
assert.strictEqual(unhex(run(['legacy ' + hex('not json') + ' ' + hex('x')])[0]), 'rb:\u0001rt:');
console.log('ok - progress, bookmarks, hidden chapters and recent colours are read from the WebView app\'s saved data (names with "_" included)');

const all2 = smartLines.concat(hsvLines, bmLines, jobLines, upLines, delLines);
const want2 = smartWant.concat(hsvWant, bmWant, jobWant, upWant, delWant);
const got2 = run(all2);
assert.strictEqual(got2.length, want2.length);
got2.forEach((g, i) => {
  if (g !== want2[i]) {
    const dec = (s) => s.split(' ').map((h) => (/^[0-9a-f]+$/.test(h) && h.length % 2 === 0 && h.length > 2 ? JSON.stringify(unhex(h)) : h)).join('  ');
    assert.fail('stage 2 input ' + i + ' (' + all2[i].split(' ')[0] + ')\n  kotlin: ' + dec(g) + '\n  js:     ' + dec(want2[i]));
  }
});
console.log('ok - smart scroll, colour wheel maths, bookmarks, progress-window text and the update bar match the page (' + all2.length + ' inputs)');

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
