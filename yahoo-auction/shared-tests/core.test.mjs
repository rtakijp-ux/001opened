// node --test shared-tests/  — 共通コア（yano-core.js）の判定を Android 側テストと同じ見本 HTML で確かめる。
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const dir = path.dirname(fileURLToPath(import.meta.url));
const require = createRequire(import.meta.url);
const core = require(path.join(dir, '../shared/yano-core.js'));
const rules = JSON.parse(readFileSync(path.join(dir, '../shared/yano-rules.json'), 'utf8'));
const expected = JSON.parse(readFileSync(path.join(dir, 'fixtures/expected.json'), 'utf8'));

for (const [file, exp] of Object.entries(expected)) {
  test(`judge ${file}`, () => {
    const html = readFileSync(path.join(dir, 'fixtures', file), 'utf8');
    const r = core.judgeHtml(html, rules);
    assert.equal(r.result, exp.result);
    if (exp.source) assert.equal(r.source, exp.source);
    if (exp.reason) assert.equal(r.reason, exp.reason);
    if (exp.reasonContains) assert.ok(r.reason.includes(exp.reasonContains), r.reason);
    if (exp.endTime) {
      const t = new Date(core.findEndTime(core.stripTags(html), rules, new Date(2026, 11, 4).getTime()));
      assert.deepEqual([t.getMonth() + 1, t.getDate(), t.getHours(), t.getMinutes()], exp.endTime);
    }
  });
}

test('stripTags joins text split by tags', () => {
  assert.equal(core.stripTags('<dt class="a">自動延長</dt><dd><span>なし</span></dd>'), '自動延長 なし');
});

test('android and extension copies of the core are identical', () => {
  const a = readFileSync(path.join(dir, '../shared/yano-core.js'), 'utf8');
  const b = readFileSync(path.join(dir, '../chrome-extension/yano-core.js'), 'utf8');
  const c = readFileSync(path.join(dir, '../shared/yano-rules.json'), 'utf8');
  const d = readFileSync(path.join(dir, '../chrome-extension/yano-rules.json'), 'utf8');
  assert.equal(b, a, 'chrome-extension/yano-core.js is out of date: run tools/sync-shared.sh');
  assert.equal(d, c, 'chrome-extension/yano-rules.json is out of date: run tools/sync-shared.sh');
});
