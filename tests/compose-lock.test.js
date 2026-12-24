// Run with: node tests/compose-lock.test.js
// The Compose Moonlit Lock's logic (data/NightLock.kt, MoonPhase.kt, MoonPuzzles.kt, GlassGeometry.kt) must give the same
// answers as the page (assets/moon-lock.js, moon-puzzles.js, reader.js) for the same inputs, including the same random
// puzzles and the same cracked glass for the same seed. Needs `kotlinc` (PATH or $KOTLINC) and a JDK; skipped without them.
const assert = require('assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const vm = require('vm');
const { execFileSync, spawnSync } = require('child_process');

const kotlinc = process.env.KOTLINC || 'kotlinc';
if (spawnSync(kotlinc, ['-version']).error || spawnSync('java', ['-version']).error) {
  console.log('(kotlinc or java not available: Moonlit Lock logic checks skipped)');
  process.exit(0);
}

const root = path.join(__dirname, '..');
const assets = path.join(root, 'app/src/main/assets');
const readerJs = fs.readFileSync(path.join(assets, 'reader.js'), 'utf8');
const lockSrc = fs.readFileSync(path.join(assets, 'moon-lock.js'), 'utf8');

global.document = { getElementById: () => null, documentElement: {} };
global.window = {};
global.localStorage = { removeItem() {} };
const lock = require(path.join(assets, 'moon-lock.js'));
const puzzles = require(path.join(assets, 'moon-puzzles.js'));

function extractFrom(src, name) {
  const start = src.indexOf('function ' + name + '(');
  assert.ok(start >= 0, 'no function ' + name);
  let i = src.indexOf('{', start), depth = 0;
  for (; i < src.length; i++) { if (src[i] === '{') depth++; else if (src[i] === '}' && --depth === 0) break; }
  return src.slice(start, i + 1);
}
const rngFor = vm.runInNewContext(extractFrom(lockSrc, 'rngFor') + '\nrngFor');
const night = vm.runInNewContext(
  "const NIGHT_LOCK_START = '00:00', NIGHT_LOCK_END = '06:00';\n" +
  ['hhmmToMinutes', 'nightLockMinutesLeft', 'formatClockTime12'].map((n) => extractFrom(readerJs, n)).join('\n') +
  '\n({ nightLockMinutesLeft, formatClockTime12 })');

const f6 = (d) => d.toFixed(6);
const lines = [], want = [];
const add = (l, w) => { lines.push(l); want.push(w); };

// ---- the night window
[[0, 0], [0, 1], [3, 30], [5, 59], [6, 0], [6, 1], [12, 0], [23, 59], [23, 0]].forEach(([h, m]) => add('window ' + h + ' ' + m, String(night.nightLockMinutesLeft(new Date(2026, 0, 1, h, m)))));
['00:00', '06:00', '12:00', '12:30', '13:05', '23:59', '9:07'].forEach((t) => add('fmt ' + t, night.formatClockTime12(t)));
[1, 59, 60, 61, 372, 360, 1440].forEach((left) => {
  const h = Math.floor(left / 60), m = left % 60;
  add('opens ' + left, 'Opens again at ' + night.formatClockTime12('06:00') + ' (in ' + (h ? h + 'h ' : '') + m + 'm)');
});

// ---- cheat days (holiday, Sunday, every other Saturday)
[[2026, 8, 26], [2026, 8, 27], [2026, 12, 25], [2026, 12, 20], [2026, 12, 19], [2026, 12, 12], [2026, 12, 26], [2027, 1, 2], [2027, 1, 9], [2027, 1, 26], [2026, 12, 22], [2027, 2, 14]].forEach(([y, mo, d]) => {
  const date = new Date(y, mo - 1, d);
  add('cheat ' + y + ' ' + mo + ' ' + d + ' ' + date.getDay(), lock.isCheatDay(date) + ',' + lock.localKey(date));
});

// ---- tapping the moon
[[0, 60], [1, 60], [59, 60], [60, 60], [20, 20], [19, 20], [99, 100], [7, 50]].forEach(([c, t]) => {
  const r = lock.advanceTap({ count: c, target: t });
  add('tap ' + c + ' ' + t, [r.count, r.target, f6(r.progress), r.phaseIndex, r.done].join(','));
});
[0, 1, 50, 4294967295, 4294967296 - 51, 123456789].forEach((r32) => add('target ' + r32, String(50 + (r32 % 51))));

// ---- the secret star
add('spots', lock.STAR_SPOTS.map((s) => s[0] + ',' + s[1]).join(';'));
[[0, 100, 40], [5, 0, 0], [12, 399, 799]].forEach(([i, x, y]) => {
  const rect = { left: 10, top: 20, width: 400, height: 800 };
  const star = lock.STAR_SPOTS[i];
  const px = rect.left + rect.width * star[0] / 100, py = rect.top + rect.height * star[1] / 100;
  [[px, py], [px + 33, py], [px + 35, py], [px, py - 34.5], [x, y]].forEach(([tx, ty]) =>
    add(['star', i, rect.left, rect.top, rect.width, rect.height, tx, ty].join(' '), String(lock.isStarHit(star, rect, tx, ty))));
});

// ---- the real moon
[Date.UTC(2026, 11, 22, 12), Date.UTC(2000, 0, 6, 18), Date.UTC(2026, 0, 3, 0), Date.UTC(2026, 11, 4, 8), Date.UTC(2026, 11, 20, 3), 0, 1.7e12].forEach((t) => {
  const i = lock.moonPhaseInfo(new Date(t));
  add('phase ' + t, [f6(i.fraction), f6(i.illumination), i.index, i.name, i.waxing].join(','));
});
for (let k = 0; k < 8; k++) add('path ' + k + ' 60 60 50', lock.phasePath(k, 60, 60, 50));
[0, 0.005, 0.1, 0.25, 0.4, 0.499, 0.5, 0.501, 0.6, 0.75, 0.9, 0.995, 1].forEach((f) => add('pathat ' + f + ' 60 60 50', lock.moonPhasePath(f, 60, 60, 50)));
for (let k = 0; k < 8; k++) add('litpath ' + k, puzzles.moonLitPath(k));

// ---- the puzzles, from the same seeds
const slideMoves = [[], [1, 3, 4, 5, 7, 8, 0, 2], [0, 1, 2, 3, 4, 5, 6, 7, 8, 0, 1, 2, 3, 4, 5, 6, 7, 8]];
[1, 2, 3, 42, 777, 123456].forEach((seed, n) => {
  const moves = slideMoves[n % slideMoves.length];
  const s = puzzles.PUZZLES[0].make(rngFor(seed));
  const start = s.tiles.join('');
  let legal = 0;
  moves.forEach((m) => { if (puzzles.slideMove(s, m)) legal++; });
  const dist = puzzles.slideDistance({ tiles: s.tiles.slice(), moves: 0 });
  add(['slide', seed].concat(moves).join(' '), [start, dist, s.tiles.join(''), s.moves, legal, puzzles.slideSolved(s), s.moves + ' slides'].join('|').replace(/^([^|]*)\|(\d+)\|/, (m0, a) => a + '|' + puzzles.slideDistance({ tiles: s.tiles.slice(), moves: 0 }) + '|'));
});
[1, 2, 3, 42, 777, 123456].forEach((seed, n) => {
  const moves = [[], [1, 2, 3, 4, 5, 6], [6, 5, 4, 3, 2, 1, 0, 9]][n % 3];
  const s = puzzles.PUZZLES[1].make(rngFor(seed));
  const start = s.pile.join(''), min = puzzles.flipMinMoves(s);
  moves.forEach((m) => puzzles.flipApply(s, m));
  add(['flip', seed].concat(moves).join(' '), [start, min, s.pile.join(''), s.moves, puzzles.flipSolved(s), s.moves + ' flips'].join('|'));
});
[[5, null], [5, 'slide'], [5, 'flip'], [99, 'flip'], [100, 'slide'], [6, null]].forEach(([seed, avoid]) =>
  add('pick ' + seed + ' ' + (avoid || '-'), puzzles.pickType(rngFor(seed), avoid)));

// ---- the cracked glass, from the same seeds
[[390, 800, 1], [390, 800, 12345], [411, 913, 987654321], [360, 640, 7], [800, 1280, 2147483647]].forEach(([w, h, seed]) => {
  const g = lock.generateGlass(w, h, seed);
  const ps = [0, 0.12, 0.33, 0.5, 0.77, 0.9, 1];
  const mid = g.segs[Math.floor(g.segs.length / 2)], fm = g.facets[Math.floor(g.facets.length / 2)];
  let sb = 'webs=' + g.webs.map((x) => [f6(x.cx), f6(x.cy), f6(x.rmax), f6(x.delay), x.side, x.stagger].join(',')).join(';');
  sb += '|segs=' + g.segs.length + '|facets=' + g.facets.length;
  sb += '|segsum=' + f6(g.segs.reduce((a, s) => a + s.a.x + s.a.y + s.b.x + s.b.y + s.cp.x + s.cp.y + s.start + s.end + s.seed, 0));
  sb += '|facetsum=' + f6(g.facets.reduce((a, f) => a + Array.from(f.points).reduce((x, y) => x + y, 0) + f.cx + f.cy + f.at + f.level + f.seed + f.tilt + f.pushX + f.pushY, 0));
  const s0 = g.segs[0], f0 = g.facets[0];
  sb += '|seg0=' + [f6(s0.cp.x), f6(s0.cp.y), f6(s0.start), f6(s0.end)].join(',') + '|facet0=' + [f6(f0.at), f0.level, f6(f0.tilt)].join(',');
  ps.forEach((p) => {
    sb += '|p' + p + '=' + [lock.visibleSegmentCount(g, p), lock.visibleFacetCount(g, p), f6(lock.renderProgress(p)), f6(lock.fillOpacity(p)),
      f6(lock.strokeScale(p)), f6(lock.shakeAmplitude(p)), f6(lock.crackFraction(mid, p)), f6(lock.facetOpacity(fm, p, true)), f6(lock.facetOpacity(fm, p, false)),
      g.webs.map((x) => { const e = lock.impactFlash(x, p); return [f6(e.progress), f6(e.radius), f6(e.opacity)].join(':'); }).join('/')].join(',');
  });
  add(['glass', w, h, seed].concat(ps).join(' '), sb);
});


// ---- the reading timer: the page's own functions with stand-in elements
const clockJs = vm.runInNewContext(['pad2', 'formatClock', 'secondsToDialValues'].map((n) => extractFrom(readerJs, n)).join('\n') + '\n({ formatClock, secondsToDialValues })');
[0, 1, 999, 1000, 59000, 61000, 3599001, 3600000, 3723000, 86399000, -5].forEach((ms) => add('clock ' + ms, clockJs.formatClock(ms)));
[0, 59, 60, 3600, 3661, 90000, 5400].forEach((sec) => { const v = clockJs.secondsToDialValues(sec); add('hms ' + sec, [v.hours, v.minutes, v.seconds].join(',')); });
[[0, -80], [80, 0], [0, 80], [-80, 0], [1, -80], [-1, -80], [50, 50], [-30, -70], [7, 33]].forEach(([dx, dy]) => {
  [12, 24, 60].forEach((max) => {
    const fn = vm.runInNewContext(extractFrom(readerJs, 'pointerToValue') + '\npointerToValue',
      { DIAL_CX: 110, DIAL_CY: 110, dialMax: () => max, dialSvg: { getBoundingClientRect: () => ({ left: 0, top: 0, width: 220, height: 220 }) }, Math });
    add('pointer ' + dx + ' ' + dy + ' ' + max, String(fn(110 + dx, 110 + dy)));
  });
});
[['off', '-', 0, false, 0], ['off', '-', 0, false, 900], ['duration', '-', 0, false, 0], ['duration', '-', 0, false, 1800], ['duration', '-', 125000, true, 1800],
  ['duration', '-', 3725000, false, 5400], ['time', '22:30', 0, false, 0], ['time', '-', 0, false, 0], ['time', '00:05', 0, false, 60]].forEach(([mode, time, remaining, running, dial]) => {
  const button = { textContent: '', title: '', classList: { toggle() {} } };
  const status = { textContent: '', innerHTML: '', classList: { toggle: (n, on) => { status.armed = on; } } };
  const start = { textContent: '', classList: { toggle() {} } };
  const hhmm = time === '-' ? '' : time;
  vm.runInNewContext(['pad2', 'formatClock', 'hhmmToMinutes', 'formatClockTime12', 'updateSessionTimerButton'].map((n) => extractFrom(readerJs, n)).join('\n') + '\nupdateSessionTimerButton();', {
    getSessionMode: () => mode, getSessionTimeOfDay: () => hhmm, sessionRunning: running, sessionRemainingMs: remaining,
    dialTotalSeconds: () => dial, sessionTimerBtn: button, sessionStartBtn: start, sessionStatusEl: status,
  });
  const text = (status.innerHTML || status.textContent).replace(/<\/?strong>/g, '');
  add(['session', mode, time, remaining, running ? 1 : 0, dial].join(' '), [status.armed, start.textContent, text].join('|'));
});


// ---- the faceted shattered glass: shatter-glass.js's own builder
const shatterSrc = fs.readFileSync(path.join(assets, 'shatter-glass.js'), 'utf8');
const build = vm.runInNewContext('const VW = 360, VH = 800, REACH = 400, REACH_CRACK = 640, FADE = 0.14;\n' +
  ['mulberry32', 'clamp', 'triangulate', 'buildGeometry'].map((n) => extractFrom(shatterSrc, n)).join('\n') + '\nbuildGeometry');
[1, 7, 12345, 987654321, 2147483646, 555].forEach((seed) => {
  const g = build(seed, { density: 1, impacts: 4, maxFacets: 650, stagger: true });
  const mid = g.facets[Math.floor(g.facets.length / 2)];
  add('shatter ' + seed, 'points=' + g.points + '|shards=' + g.facets.length + '|cracks=' + g.cracks.length +
    '|imp=' + g.impacts.map((i) => [f6(i.x), f6(i.y), f6(i.power), f6(i.delay)].join(',')).join(';') +
    '|shardsum=' + f6(g.facets.reduce((a, f) => a + (f.x0 + f.y0 + f.x1 + f.y1 + f.x2 + f.y2 + f.area + f.t0 + f.gx0 + f.gy1 + f.L0 + f.a0 + f.hl + f.ha), 0)) +
    '|cracksum=' + f6(g.cracks.reduce((a, c) => a + (c.x0 + c.y0 + c.x1 + c.y1 + c.t0 + c.a + c.w), 0)) +
    '|mid=' + [f6(mid.x0), f6(mid.y0), f6(mid.t0), mid.hl].join(','));
});

// ---- run the Kotlin
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'compose-lock-'));
const jar = path.join(tmp, 'lock.jar');
const k = (f) => path.join(root, 'app/src/main/java/com/scell/novelreader/redesign/data', f);
execFileSync(kotlinc, [k('NightLock.kt'), k('MoonPhase.kt'), k('MoonPuzzles.kt'), k('GlassGeometry.kt'), k('SessionTimer.kt'), k('ShatterGeometry.kt'), path.join(__dirname, 'jvm/LockLogicDump.kt'), '-include-runtime', '-d', jar], { stdio: ['ignore', 'ignore', 'ignore'] });
const input = path.join(tmp, 'in.txt');
fs.writeFileSync(input, lines.join('\n') + '\n');
const got = execFileSync('java', ['-Dfile.encoding=UTF-8', '-Dstdout.encoding=UTF-8', '-cp', jar, 'com.scell.novelreader.redesign.LockLogicDumpKt', input], { encoding: 'utf8' }).split('\n').slice(0, lines.length);
assert.strictEqual(got.length, want.length);

// SVG path text is compared by its numbers (JavaScript and Kotlin print the same value slightly differently, e.g. 50 and 50.0)
const normPath = (s) => s.replace(/-?\d+(?:\.\d+)?(?:e-?\d+)?/gi, (x) => String(Math.round(parseFloat(x) * 1e5) / 1e5));
let checked = 0;
got.forEach((g, i) => {
  const cmd = lines[i].split(' ')[0];
  const isPath = cmd === 'path' || cmd === 'pathat' || cmd === 'litpath' || cmd === 'spots';
  // (the two big checksums are sums of ~10,000 numbers, so only their first ~9 digits are meaningful)
  const sums = (x) => x.replace(/(segsum|facetsum|shardsum|cracksum)=(-?[\d.]+)/g, (m, n, v) => n + '=' + Math.round(parseFloat(v) * 100) / 100);
  const a = isPath ? normPath(g) : sums(g), b = isPath ? normPath(want[i]) : sums(want[i]);
  if (a !== b) assert.fail('input ' + i + ': ' + lines[i].slice(0, 90) + '\n  kotlin: ' + a.slice(0, 600) + '\n  js:     ' + b.slice(0, 600));
  checked++;
});
console.log('ok - night window, cheat days, taps, secret star, moon phase, puzzles, cracked and faceted glass, and the reading timer match the page (' + checked + ' inputs)');

fs.rmSync(tmp, { recursive: true, force: true });
