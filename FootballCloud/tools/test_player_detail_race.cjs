const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/app.js'), 'utf8');
const functions = source.slice(source.indexOf('  function resetPlayerDetail()'), source.indexOf('  function comparedPlayer('));
function element(hidden = false) {
  return { hidden, inert: false, textContent: '', attributes: {}, onclick: null,
    setAttribute(k, v) { this.attributes[k] = v; }, removeAttribute(k) { delete this.attributes[k]; },
    classList: { remove() {} }, scrollIntoView() {} };
}
function setup(previous = true) {
  const pending = [], rendered = [], nodes = new Map();
  const context = {
    state: { snapshotId: 'a', requestSerial: 0, selectedId: 'old', currentPlayer: previous ? { gamePlayerId: 'old', name: 'Previous' } : null },
    els: { detailContent: element(!previous), detailLoading: element(true), detailEmpty: element(!previous) },
    $: selector => { if (!nodes.has(selector)) nodes.set(selector, element(true)); return nodes.get(selector); },
    identifier: p => p.gamePlayerId, playerName: p => p.name,
    buildQuery: p => new URLSearchParams(p).toString(), renderPlayerRows() {}, failureMessage: e => e.message,
    api(url) { return new Promise((resolve, reject) => pending.push({ url, resolve, reject })); },
    renderDetail(player) { rendered.push(player.gamePlayerId); context.state.currentPlayer = player; context.els.detailContent.hidden = false; context.els.detailLoading.hidden = true; }
  };
  vm.createContext(context); vm.runInContext(functions, context);
  return { context, pending, rendered, nodes };
}
const player = id => ({ gamePlayerId: id, name: id });
(async () => {
  // Keep old content inert while a new request owns the detail panel.
  {
    const t = setup(), old = t.context.loadAttributes(player('one'));
    assert.equal(t.context.els.detailContent.hidden, false);
    assert.equal(t.context.els.detailContent.inert, true);
    const latest = t.context.loadAttributes(player('two'));
    t.pending[0].resolve({}); await old;
    assert.equal(t.rendered.length, 0); assert.equal(t.context.els.detailContent.inert, true);
    t.pending[1].resolve({}); await latest;
    assert.deepEqual(t.rendered, ['two']); assert.equal(t.context.els.detailContent.inert, false);
  }
  // Reset/filter/snapshot changes discard stale successes and stale failures.
  for (const fail of [false, true]) {
    const t = setup(), job = t.context.loadAttributes(player('one'));
    t.context.resetPlayerDetail();
    if (fail) t.pending[0].reject(new Error('old failure')); else t.pending[0].resolve({});
    await job; assert.equal(t.rendered.length, 0);
    assert.equal(t.context.els.detailContent.hidden, true); assert.equal(t.context.els.detailLoading.hidden, true);
    assert.equal(t.context.$('#detail-feedback').hidden, true);
  }
  // Failed replacement restores previous selection; retry can succeed.
  {
    const t = setup(), job = t.context.loadAttributes(player('one'));
    t.pending[0].reject(new Error('offline')); await job;
    assert.equal(t.context.state.selectedId, 'old'); assert.equal(t.context.els.detailContent.hidden, false);
    assert.equal(t.context.els.detailContent.inert, false);
    assert.match(t.context.$('#detail-feedback-text').textContent, /Previous/);
    const retry = t.context.$('#detail-retry').onclick();
    t.pending[1].resolve({}); await retry; assert.deepEqual(t.rendered, ['one']);
  }
  // First-load failure is retryable without pretending old content exists.
  {
    const t = setup(false), job = t.context.loadAttributes(player('one'));
    t.pending[0].reject(new Error('offline')); await job;
    assert.equal(t.context.els.detailEmpty.hidden, false);
    assert.equal(t.context.$('#detail-feedback').hidden, false);
    assert.equal(t.context.state.selectedId, '');
  }
  console.log('PASS: detail continuity, stale success/error, reset, current failure and retry');
})().catch(error => { console.error(error); process.exitCode = 1; });
