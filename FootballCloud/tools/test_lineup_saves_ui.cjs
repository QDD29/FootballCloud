'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const formatMoney = require('../football-portal/src/main/webapp/assets/money.js');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/personal.js'), 'utf8');
function section(start, end) { const a = source.indexOf(start), b = source.indexOf(end, a); assert.ok(a >= 0 && b > a, start); return source.slice(a, b); }
class Element {
  constructor(tag = 'div') { this.tagName = tag; this.children = []; this.dataset = {}; this.value = ''; this.textContent = ''; this.listeners = {}; this.disabled = false; this.style = {}; }
  append(...nodes) { this.children.push(...nodes); }
  replaceChildren(...nodes) { this.children = nodes; }
  add(option) { this.children.push(option); }
  get selectedOptions() { return this.children.filter(option => option.value === this.value); }
  addEventListener(name, fn) { this.listeners[name] = fn; }
  setAttribute(name, value) { this[name] = value; }
  closest() { return this; }
  querySelectorAll(selector) { return this.children.flatMap(child => [child, ...(child.querySelectorAll ? child.querySelectorAll(selector) : [])]).filter(child => selector === 'button' && child.tagName === 'button' || selector === 'select' && child.tagName === 'select' || selector === 'select[data-starter="true"]' && child.tagName === 'select' && child.dataset.starter === 'true'); }
}
const tick = () => new Promise(resolve => setImmediate(resolve));
function setup() {
  const requests = [], statuses = [], pending = [];
  const fields = new Map(Object.entries({ name: '赛季一', teamName: '我的球队', initialBudget: '80000000', formation: '4-2-3-1', note: '说明' }));
  const starters = Array.from({ length: 11 }, (_, i) => ({ value: `GAME:FC26:PLAYER:${i}`, dataset: { slot: `S${i + 1}`, starter: 'true' } }));
  const c = {
    document: { createElement: tag => new Element(tag) }, Map, Set, URLSearchParams,
    Option: function(text, value) { this.textContent = text; this.value = value; },
    window: { crypto: { randomUUID: (() => { let n = 0; return () => `key-${++n}`; })() } },
    FormData: function() { this.get = key => fields.get(key); },
    app: { formatMoney, getRelease: () => ({ catalogPublicationId: 'catalog' }), failureMessage: e => e.message, confirm: async () => true, prompt: async (_, initial) => initial, request: async (url, opts) => { requests.push({ url, opts }); return { data: [] }; } },
    state: { workspace: { reset(){ c.homeCount=(c.homeCount||0)+1; } }, user: { id: 'u1' }, commandKeys: new Map(), busyItems: new Set(), mutationSerial: 0, openLineupSerial: 1, lineups: [], lineupListSerial: 0, slotValues: new Map(), playerNames: new Map(), players: [], release: {} },
    els: { context: { value: 'GAME' }, snapshot: { value: 'snapshot' }, scenario: { value: 'scene' }, club: { value: 'club' }, teamName: { value: '我的球队' }, initialBudget: { value: '80000000' }, slots: { querySelectorAll: () => starters }, bench: { querySelectorAll: () => [] }, form: new Element('form'), saveButton: new Element('button'), lineups: new Element() },
    setStatus: (text, error = false) => statuses.push({ text, error }),
    resetLineupForm: () => { c.state.editingLineup = null; c.state.openLineupSerial++; c.resetCount = (c.resetCount || 0) + 1; },
    loadLineups: async () => { c.listCount = (c.listCount || 0) + 1; }, loadStructure: async () => {},
    list: data => Array.isArray(data) ? data : data?.items || [], openLineup() {},
    saveManaged: () => false, display: text => text, media: () => new Element('img'), lineupMediaId: id => id,
    navigateEvents: [], CustomEvent: function(name, options) { this.name = name; this.detail = options.detail; }
  };
  c.window.dispatchEvent = event => c.navigateEvents.push(event); c.app.navigate = (...args) => c.navigateEvents.push(args);
  vm.createContext(c);
  vm.runInContext(section('  function money(', '  function renderBudget(') + section('  function slotCaption(', '  function renderSlots(') + section('  async function runItemCommand(', '  async function loadStructure(') + section('  async function createLineup(', '  function onSession('), c);
  return { c, requests, statuses, pending, fields, starters, submit: () => c.createLineup({ preventDefault() {} }) };
}
(async () => {
  // New saves contain a fixed creation budget and source IDs, without exposing workspaces or scenes.
  {
    const t = setup(); await t.submit(); const request = t.requests[0], body = JSON.parse(request.opts.body);
    assert.equal(request.url, '/me/lineup-saves'); assert.equal(request.opts.method, 'POST');
    assert.equal(body.sourceType, 'GAME'); assert.equal(body.contextId, 'snapshot'); assert.equal(body.teamName, '我的球队'); assert.equal(body.initialBudget, '80000000');
    assert.equal(body.slots.length, 11); assert.equal(body.slots[0].playerId, 'GAME:FC26:PLAYER:0'); assert.equal(body.workspaceId, undefined); assert.equal(body.actingClub, undefined); assert.ok(body.idempotencyKey);
    assert.equal(t.c.resetCount, 1); assert.equal(t.c.homeCount,1,'successful creation returns home'); assert.equal(t.c.els.form.inert, false);
  }
  { const t=setup();const slots=t.starters.map(c=>({slot:c.dataset.slot,playerId:c.value,starter:true}));t.c.state.picker={getSlots:()=>slots};await t.submit();assert.equal(JSON.parse(t.requests[0].opts.body).slots[0].playerId,'GAME:FC26:PLAYER:0'); }
  // Double submits are single flight; failures retain the draft and reuse the creation key on retry.
  {
    const t = setup(); let reject; t.c.app.request = (url, opts) => { t.requests.push({ url, opts }); return new Promise((_, fail) => { reject = fail; }); };
    const first = t.submit(); await t.submit(); assert.equal(t.requests.length, 1); assert.equal(t.c.els.form.inert, true);
    reject(new Error('network interrupted')); await first; assert.equal(t.c.resetCount, undefined); assert.equal(t.c.homeCount,undefined,'failed creation keeps editor'); assert.equal(t.c.els.form.inert, false);
    const key = JSON.parse(t.requests[0].opts.body).idempotencyKey;
    t.c.app.request = async (url, opts) => { t.requests.push({ url, opts }); return { data: {} }; }; await t.submit();
    assert.equal(JSON.parse(t.requests[1].opts.body).idempotencyKey, key);
  }
  // A changed payload must get a fresh idempotency key; malformed money and duplicate players never send.
  {
    const t = setup(); t.c.app.request = async (url, opts) => { t.requests.push({ url, opts }); throw new Error('retry'); };
    await t.submit(); t.fields.set('name', '另一版'); await t.submit();
    assert.notEqual(JSON.parse(t.requests[0].opts.body).idempotencyKey, JSON.parse(t.requests[1].opts.body).idempotencyKey);
    for (const invalid of ['-1', '1e8', '100.001', '', 'Infinity']) { const count = t.requests.length; t.c.els.initialBudget.value = invalid; await t.submit(); assert.equal(t.requests.length, count); }
    t.c.els.initialBudget.value = '0'; t.starters[1].value = t.starters[0].value; const count = t.requests.length; await t.submit(); assert.equal(t.requests.length, count);
    assert.match(t.statuses.at(-1).text, /首发 1.*首发 2/);
  }
  // A repeated player is rejected as soon as a second slot changes, including an optional bench slot.
  {
    const t = setup();
    t.c.els.slots = new Element(); t.c.els.bench = new Element();
    t.c.state.players = [{ id: 'p1', name: '测试球员' }]; t.c.state.playerNames.set('p1', '测试球员');
    vm.runInContext(section('  function renderSlots(', '  function updateLineupContext('), t.c);
    t.c.renderSlots();
    const first = t.c.els.slots.querySelectorAll('select')[0], bench = t.c.els.bench.querySelectorAll('select')[0];
    first.value = 'p1'; first.listeners.change(); bench.value = 'p1'; bench.listeners.change();
    assert.equal(bench.value, ''); assert.equal(t.c.state.slotValues.has('B1'), false);
    assert.match(t.statuses.at(-1).text, /测试球员.*首发 1.*替补 1/);
  }
  // Save updates cannot rewrite the initial budget, source snapshot, scene, or represented club.
  {
    const t = setup(); t.c.state.editingLineup = { id: 'save', saveManaged: true, version: 7, contextType: 'SIMULATION' }; t.c.els.context.value = 'SIMULATION'; await t.submit();
    const request = t.requests[0], body = JSON.parse(request.opts.body); assert.equal(request.url, '/me/lineup-saves/save'); assert.equal(request.opts.method, 'PUT'); assert.equal(body.expectedVersion, 7);
    for (const key of ['initialBudget', 'contextId', 'contextType', 'sourceType', 'actingClub', 'workspaceId']) assert.equal(body[key], undefined, key);
  }
  // Existing REAL plans keep their original publication and hidden workspace when edited.
  {
    const t = setup(); t.starters.pop();
    t.c.state.editingLineup = { id: 'save', saveManaged: true, version: 7, contextType: 'SIMULATION' };
    t.c.els.context.value = 'SIMULATION'; await t.submit();
    assert.equal(JSON.parse(t.requests[0].opts.body).slots.length, 10);
    assert.equal(t.requests[0].url, '/me/lineup-saves/save');
  }
  {
    const t = setup(); t.c.state.editingLineup = { id: 'legacy', version: 2, contextType: 'REAL', contextId: 'saved-publication', workspaceId: 'original' }; t.c.els.context.value = 'REAL'; await t.submit();
    const request = t.requests[0], body = JSON.parse(request.opts.body); assert.equal(request.url, '/me/lineups/legacy'); assert.equal(body.contextId, 'saved-publication'); assert.equal(body.workspaceId, 'original');
  }
  // A response from a former user/draft cannot erase a newer draft or unlock another in-flight operation.
  for (const stale of ['user', 'draft', 'mutation']) {
    const t = setup(); let resolve; t.c.app.request = () => new Promise(done => { resolve = done; }); const p = t.submit();
    if (stale === 'user') t.c.state.user = { id: 'u2' }; else if (stale === 'draft') t.c.state.openLineupSerial++; else t.c.state.mutationSerial++;
    resolve({ data: {} }); await p; assert.equal(t.c.resetCount, undefined); assert.equal(t.c.listCount, undefined);
    if (stale !== 'draft') assert.equal(t.c.els.form.inert, true);
  }
  // Managed copies preserve all progress on the server and never ask the user to reset budget.
  {
    const t = setup(), prompts = []; t.c.app.prompt = async (text, initial) => { prompts.push(text); return initial; };
    await t.c.copySave({ id: 'save', name: '原档', saveManaged: true, version: 8 }, () => true);
    const request = t.requests[0], body = JSON.parse(request.opts.body); assert.equal(request.url, '/me/lineup-saves/save/copy'); assert.equal(body.expectedVersion, 8); assert.equal(body.initialBudget, undefined); assert.ok(body.idempotencyKey); assert.equal(prompts.length, 1);
  }
  // Converting a source plan creates a new independent save and never updates/deletes the old plan.
  {
    const t = setup(); await t.c.copySave({ id: 'old', name: '来源', contextType: 'GAME', contextId: 'old-snapshot', slots: [], formation: '4-2-3-1' }, () => true);
    assert.equal(t.requests.length, 1); assert.equal(t.requests[0].url, '/me/lineup-saves'); const body = JSON.parse(t.requests[0].opts.body); assert.equal(body.contextId, 'old-snapshot'); assert.equal(body.sourceType, 'GAME'); assert.ok(body.initialBudget);
  }
  // A list rerender during a copy must not leave the replacement source card disabled.
  {
    const t = setup(), item = { id: 'save', saveManaged: true }; t.c.state.lineups = [item];
    const oldButton = new Element('button');
    await t.c.runItemCommand(item, oldButton, async () => {
      const row = new Element(); row.dataset.lineupId = 'save';
      const replacement = new Element('button'); replacement.disabled = true; row.append(replacement);
      t.c.els.lineups.replaceChildren(row);
    });
    assert.equal(t.c.els.lineups.children[0].children[0].disabled, false);
    assert.equal(t.c.state.busyItems.size, 0);
  }
  // Activation uses the new server-returned plan and scene, with an optimistic version and stable key.
  {
    const t = setup(); t.c.app.request = async (url, opts) => { t.requests.push({ url, opts }); return { data: { id: 'new', contextId: 'new-scene', actingClub: 'new-club' } }; };
    const result = await t.c.activateSave({ id: 'old', name: '旧档', version: 4 }, () => true); assert.equal(result.id, 'new'); assert.equal(result.contextId, 'new-scene'); const body = JSON.parse(t.requests[0].opts.body); assert.equal(body.expectedVersion, 4); assert.equal(body.initialBudget, '100000000'); assert.ok(body.idempotencyKey);
  }
  // Both list endpoints are consumed, all legacy types survive, archives and activated originals are hidden.
  {
    const t = setup(); vm.runInContext(section('  async function loadLineups(', '  async function runItemCommand('), t.c);
    t.c.app.request = async url => ({ data: url.endsWith('lineup-saves') ? [{ id: 'managed', name: '独立', saveManaged: true, contextType: 'SIMULATION', version: 1, slots: [], activatedFromLineupId: 'activated' }] : [{ id: 'real', contextType: 'REAL', slots: [] }, { id: 'game', contextType: 'GAME', slots: [] }, { id: 'managed', contextType: 'SIMULATION', slots: [] }, { id: 'activated', contextType: 'SIMULATION', slots: [] }, { id: 'archived', archived: true, slots: [] }] });
    await t.c.loadLineups(); assert.deepEqual(Array.from(t.c.state.lineups, item => item.id), ['managed', 'real', 'game']); assert.equal(t.c.els.lineups.children.length, 3);
  }
  // List responses for a logged-out or switched account cannot replace the visible list.
  {
    const t = setup(); vm.runInContext(section('  async function loadLineups(', '  async function runItemCommand('), t.c); const pending = [];
    t.c.app.request = () => new Promise(resolve => pending.push(resolve)); const old = t.c.loadLineups(); t.c.state.user = { id: 'new-user' }; const next = t.c.loadLineups();
    pending[2]({ data: [] }); pending[3]({ data: [{ id: 'new', contextType: 'REAL', slots: [] }] }); await next; pending[0]({ data: [{ id: 'old', slots: [] }] }); pending[1]({ data: [] }); await old;
    assert.equal(t.c.state.lineups[0].id, 'new');
  }
  assert.doesNotMatch(source, /workspace-member-form|member-workspace|lineup-workspace|\/workspaces\//);
  console.log('PASS: lineup save creation, fixed budgets, full-progress copies, legacy preservation/activation, list merging, optimistic versions, idempotent retries, single-flight and stale-session/draft guards');
})().catch(error => { console.error(error); process.exitCode = 1; });
