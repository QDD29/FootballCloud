const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/app.js'), 'utf8');
const invalidation = source.slice(source.indexOf('  let comparisonSerial = 0;'), source.indexOf('  function renderCompareSelection()'));
const comparison = source.slice(source.indexOf('  async function comparePlayers()'), source.indexOf('  async function loadUser()'));
function setup() {
  const pending = [], rendered = [], errors = [], warnings = [];
  let scrolls = 0;
  const context = {
    state: { snapshotId: 'snapshot-a', compared: ['1', '2'] },
    els: {
      compareButton: { disabled: false, firstChild: { textContent: '' } },
      compareResult: { replaceChildren() { rendered.length = 0; errors.length = 0; }, append(value) { errors.push(value); }, scrollIntoView() { scrolls++; } }
    },
    api(url, options) { return new Promise((resolve, reject) => pending.push({ url, options, resolve, reject })); },
    buildQuery: value => new URLSearchParams(value).toString(),
    asArray: value => Array.isArray(value) ? value : [], RADAR_FIELDS: [{ code: 'acceleration' }],
    renderComparison: value => rendered.push(value), updateWarnings: value => warnings.push(value),
    failureMessage: error => error.message, document: { createElement: () => ({}) }
  };
  vm.createContext(context);
  vm.runInContext(invalidation + comparison, context);
  return { context, pending, rendered, errors, warnings, scrolls: () => scrolls };
}
const tick = () => new Promise(resolve => setImmediate(resolve));
(async () => {
  // Selection changes while the dictionary is loading: no comparison POST.
  {
    const t = setup(), job = t.context.comparePlayers();
    t.context.state.compared = ['2', '3']; t.context.invalidateComparison();
    t.pending[0].resolve({ data: [] }); await job;
    assert.equal(t.pending.length, 1); assert.equal(t.rendered.length, 0);
    assert.equal(t.context.els.compareButton.disabled, false);
  }
  // A later selection wins even when the earlier request finishes last.
  {
    const t = setup(), old = t.context.comparePlayers();
    t.pending[0].resolve({ data: [] }); await tick();
    assert.deepEqual(JSON.parse(t.pending[1].options.body).gamePlayerIds, ['1', '2']);
    t.context.state.compared = ['2', '3']; t.context.invalidateComparison();
    const latest = t.context.comparePlayers();
    t.pending[1].resolve({ data: { stale: true }, warnings: ['stale'] }); await old;
    assert.equal(t.context.els.compareButton.disabled, true);
    assert.equal(t.rendered.length, 0); assert.equal(t.warnings.length, 0);
    t.pending[2].resolve({ data: [] }); await tick();
    t.pending[3].resolve({ data: { current: true }, warnings: [] }); await latest;
    assert.equal(t.rendered[0].current, true); assert.equal(t.scrolls(), 1);
    assert.equal(t.context.els.compareButton.disabled, false);
  }
  // Switching away and back must not revive old success OR error responses.
  for (const reject of [false, true]) {
    const t = setup(), job = t.context.comparePlayers();
    t.pending[0].resolve({ data: [] }); await tick();
    t.context.state.snapshotId = 'snapshot-b'; t.context.invalidateComparison();
    t.context.state.snapshotId = 'snapshot-a'; t.context.invalidateComparison();
    if (reject) t.pending[1].reject(new Error('obsolete failure'));
    else t.pending[1].resolve({ data: { stale: true } });
    await job;
    assert.equal(t.rendered.length, 0); assert.equal(t.errors.length, 0); assert.equal(t.scrolls(), 0);
  }
  // Current errors remain visible and the button recovers.
  {
    const t = setup(), job = t.context.comparePlayers();
    t.pending[0].reject(new Error('network unavailable')); await job;
    assert.equal(t.errors[0].textContent, 'network unavailable');
    assert.equal(t.context.els.compareButton.disabled, false);
  }
  assert.match(source, /function renderCompareSelection\(\)\s*\{\s*invalidateComparison\(\);/);
  console.log('PASS: comparison races, snapshot round-trip, stale errors, current success/error and button ownership');
})().catch(error => { console.error(error); process.exitCode = 1; });
