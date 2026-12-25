// Run with: node tests/single-build.test.js
// There is one build of the app and it has no music player: no flavors, no music libraries or permissions, the page's
// three music scripts are empty stand-ins, the workflow publishes one APK and the updater picks it.
const assert = require('assert');
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const ROOT = path.join(__dirname, '..');
const read = (p) => fs.readFileSync(path.join(ROOT, p), 'utf8');
const exists = (p) => fs.existsSync(path.join(ROOT, p));
let n = 0;
function check(name, fn) { fn(); n++; console.log('ok - ' + name); }

const gradle = read('app/build.gradle');
const manifest = read('app/src/main/AndroidManifest.xml');
const workflow = read('.github/workflows/build-apk.yml');
const index = read('app/src/main/assets/index.html');

check('one build: no flavors, no music folders, no music libraries', () => {
  assert.ok(!/productFlavors|flavorDimensions|fullImplementation|HAS_AUDIO/.test(gradle));
  assert.ok(!/media3|youtubedl/.test(gradle));
  assert.ok(!exists('app/src/full') && !exists('app/src/noaudio'));
});

check('the manifest asks for nothing the music player needed', () => {
  assert.ok(!/PlaybackService|FOREGROUND_SERVICE|POST_NOTIFICATIONS/.test(manifest));
  assert.ok(manifest.includes('android.permission.INTERNET') && manifest.includes('REQUEST_INSTALL_PACKAGES'));
});

check('the page loads empty stand-ins for the music scripts, and they run', () => {
  for (const f of ['audio-player.js', 'spotify-ui.js', 'song-download.js']) {
    assert.ok(index.includes('<script src="' + f + '"></script>'), f);
    const src = read('app/src/main/assets/' + f);
    assert.ok(src.length < 3000, f + ' is a stand-in');
    new vm.Script(src, { filename: f });
  }
});

check('the workflow builds once and publishes one APK', () => {
  assert.ok(workflow.includes('./gradlew assembleRelease assembleDebug'));
  assert.ok(workflow.includes('app/build/outputs/apk/release/app-release.apk'));
  assert.ok(!/noaudio|apk\/full/.test(workflow));
  assert.strictEqual((workflow.match(/actions\/upload-artifact/g) || []).length, 1);
  assert.ok(workflow.includes("if: env.SIGNED_WITH_REAL_KEY == 'true'"));
});

check('the updater takes the Release APK and skips the old "noaudio" copies', () => {
  const updater = read('app/src/main/java/com/scell/novelreader/redesign/AppUpdater.kt');
  assert.ok(updater.includes('!assetName.contains("noaudio", ignoreCase = true)'));
  assert.ok(!updater.includes('HAS_AUDIO'));
});

console.log(n + ' checks passed');
