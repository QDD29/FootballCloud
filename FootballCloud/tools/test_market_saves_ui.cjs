const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/simulation.js'), 'utf8');
function section(start, end) {
  const a = source.indexOf(start), b = source.indexOf(end, a);
  assert.ok(a >= 0 && b > a, start); return source.slice(a, b);
}
const production = section('  function selectionStorageKey()', '  async function refreshSelectedOffer(')
  + section('  function cancelTradeEntry()', '  function showLoginState(')
  + section('  function selectedClubId()', '  function renderClubs(')
  + section('  async function loadTradeContext()', '  function showPlayerDetail(')
  + section('  async function settleObligation(', '  function tradePayload(')
  + section('  function renderSavePicker()', '  async function loadScenarioNames(');
function node() {
  return { value: '', options: [], hidden: false, disabled: false, textContent: '',
    replaceChildren(...children) { this.options = children; this.value = children[0]?.value || ''; },
    add(option) { this.options.push(option); }, reset() {}, setAttribute() {}, removeAttribute() {} };
}
function fixture() {
  const nodes = new Map(), calls = [], pending = [], messages = [], storage = new Map(), tabs = [], events = [];
  const $ = selector => { if (!nodes.has(selector)) nodes.set(selector, node()); return nodes.get(selector); };
  const saves = [
    { id: 'a', name: 'Save A', saveManaged: true, contextId: 'scene-a', actingClub: 'club-a' },
    { id: 'b', name: 'Save B', saveManaged: true, contextId: 'scene-b', actingClub: 'club-b' },
    { id: 'legacy', name: 'Old plan', saveManaged: false, contextId: 'scene-a', actingClub: 'club-a' },
  ];
  const state = { user: { id: 'owner' }, saves: [], selectedSave: null, saveLoading: false, serial: 0, tradeSerial: 0,
    tradeEntrySerial: 0, membershipSerial: 0, playerCandidates: new Map(), playerNames: new Map(), clubNames: new Map(),
    commandKeys: new Map(), clubNames: new Map(), selectedOffer: null };
  const els = Object.fromEntries(['marketRows', 'offerRows', 'transfers', 'shortlistPlayer', 'shortlistContent', 'offerPlayer',
    'targetClub', 'shortlistClub', 'clockTime', 'marketKeyword', 'marketClub', 'offerForm', 'membershipHistory', 'clockPreview', 'clockStatus'].map(key => [key, node()]));
  let hold, canManage = true, lineups = saves;
  const sandbox = { state, els, $, console, Number, String, JSON, Map, Set, URLSearchParams,
    CustomEvent: function(type, options) { this.type = type; this.detail = options.detail; },
    window: { dispatchEvent: event => events.push(event), localStorage: { getItem: key => storage.get(key), setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) } },
    Option: function(text, value) { this.textContent = text; this.value = value; },
    query: values => new URLSearchParams(values).toString(), array: value => Array.isArray(value) ? value : [],
    app: { failureMessage: error => error.message, confirm: async () => true },
    money: value => String(value), playerName: value => value, commandKey: () => ({ signature: 'command', idempotencyKey: 'key' }),
    showStatus: (target, text, error) => messages.push({ text, error }),
    api: (path, options) => {
      const call = { path, options, body: options?.body && JSON.parse(options.body) }; calls.push(call);
      const respond = () => {
        if (path === '/me/lineup-saves') return { data: lineups };
        const scene = path.includes('scene-b') ? 'b' : 'a';
        if (/\/clubs$/.test(path)) return { data: [{ id: `club-${scene}`, name: scene, canManage }] };
        if (/\/rules$/.test(path)) return { data: { defaults: {} } };
        if (/\/clock$/.test(path)) return { data: { simulationClock: '2030-01-01' } };
        if (/\/context\?/.test(path)) return { data: { lineupId: 'previous', version: 2 } };
        if (/\/context$/.test(path)) return { data: { lineupId: call.body.lineupId, version: 3 } };
        if (/\/finance\?/.test(path)) return { data: { initialized: true, cashBalance: 500 } };
        if (/\/roster\?/.test(path)) return { data: [], meta: { total: 0 } };
        return { data: { id: `scene-${scene}` } };
      };
      if (hold && hold(call)) { hold = null; return new Promise((resolve, reject) => pending.push({ finish: () => resolve(respond()), reject })); }
      return Promise.resolve(respond());
    },
    renderTradeWorkbench: offer => { state.selectedOffer = offer; },
    renderClubs() {}, renderScenarioSummary() {}, renderTradeFinance() {}, renderTradeRoster() {}, syncTradeDesk() {},
    refreshOfferButton() {}, invalidateDirectories() {}, resetDraftExtras() {}, renderHistoryFinance() {},
    loadScenarioNames: async () => {}, loadMarketDefinitions: async () => {}, loadMarket: async () => {},
    loadOffers: async () => {}, loadTransfers: async () => {}, loadShortlist: async () => {}, loadObligations: async () => {},
    currentScenarioPath: () => `/scenarios/${state.scenario.id}`, showSimTab: tab => tabs.push(tab) };
  vm.createContext(sandbox); vm.runInContext(production, sandbox);
  return { sandbox, state, calls, pending, messages, storage, tabs, saves, events,
    hold: predicate => { hold = predicate; }, canManage: value => { canManage = value; }, lineups: value => { lineups = value; } };
}
(async () => {
  {
    const h=fixture(), opened=[];
    const ctx=h.sandbox;
    ctx.document={documentElement:{dataset:{workspaceView:'simulation'}}};
    ctx.state.workspace={show(){},current:()=>'hub',version:()=>1,isCurrent:t=>t===1,setSaveName(){}};
    ctx.showPlayerDetail=p=>opened.push(p.id);
    const original=ctx.api;
    let rows=[{id:'sim-42'}], matches=0;
    ctx.api=async (path,opts)=>{
      if (!path.includes('/market?')) return original(path,opts);
      matches++;
      assert.ok(path.startsWith('/scenarios/scene-b/market?'));
      const params=new URLSearchParams(path.split('?')[1]);
      assert.equal(params.get('targetSource'),'REAL');
      assert.equal(params.get('targetPlayerId'),'REAL:PL:42');
      assert.equal(opts,undefined);
      return {data:rows,meta:{total:rows.length}};
    };
    const entry={lineupId:'b',recommendation:{sourceType:'REAL',playerId:'REAL:PL:42'}};
    assert.equal(await ctx.openTradeLineup(entry),true);
    assert.deepEqual(opened,['sim-42']);
    rows=[];
    assert.equal(await ctx.openTradeLineup(entry),false);
    rows=[{id:'first'},{id:'second'}];
    assert.equal(await ctx.openTradeLineup(entry),false);
    assert.equal(matches,3);
    assert.deepEqual(opened,['sim-42']);
    ctx.api=async()=>{ctx.state.serial++;return {data:[{id:'stale'}]};};
    assert.equal(await ctx.locateRecommendation(entry.recommendation),false);
    assert.deepEqual(opened,['sim-42']);
  }
  {
    const h = fixture(); assert.equal(await h.sandbox.loadLineupSaves(), false);
    assert.equal(h.state.selectedSave, null); assert.deepEqual(h.calls.map(call => call.path), ['/me/lineup-saves']);
    assert.match(h.messages.at(-1).text, /选择一份阵容存档/);
  }
  for (const id of ['legacy', 'missing']) {
    const h = fixture(); assert.equal(await h.sandbox.loadLineupSaves(id), false);
    assert.equal(h.calls.some(call => call.options), false);
    assert.equal(h.state.scenario, null); assert.match(h.messages.at(-1).text, id === 'legacy' ? /我的空间/ : /不可访问/);
  }
  {
    const h = fixture(); const opened = await h.sandbox.openTradeLineup({ lineupId: 'b', scenarioId: 'spoofed', clubId: 'spoofed' }); assert.equal(opened, true);
    const binding = h.calls.find(call => call.options);
    assert.equal(binding.path, '/scenarios/scene-b/context'); assert.equal(binding.body.lineupId, 'b');
    assert.equal(binding.body.actingClub, 'club-b'); assert.equal(binding.body.expectedVersion, 2);
    assert.equal(h.state.context.lineupId, 'b'); assert.equal(h.state.saveLoading, false); assert.equal(h.tabs.at(-1), 'market');
    assert.equal(h.events.at(-1).type, 'fc:agent-context'); assert.equal(h.events.at(-1).detail.lineupId, 'b');
    assert.deepEqual(JSON.parse(h.storage.get('fc-trade-save-v2:owner')), { lineupId: 'b' });
    const op = h.sandbox.tradeOperationContext(null); assert.equal(op.lineupId, 'b'); assert.equal(op.isContextCurrent(), true);
    h.state.selectedSave = { ...h.state.selectedSave, id: 'same-scene-other-plan' };
    assert.equal(op.isContextCurrent(), false); assert.equal(h.sandbox.tradeOperationContext(null), null);
  }
  {
    const h = fixture(); h.canManage(false); assert.equal(await h.sandbox.loadLineupSaves('a'), false);
    assert.equal(h.calls.some(call => call.options), false); assert.match(h.messages.at(-1).text, /操作权限|无法读取/);
  }
  for (const phase of ['saves', 'scenario', 'binding']) {
    const h = fixture(); h.hold(call => phase === 'saves' ? call.path === '/me/lineup-saves' : phase === 'scenario' ? call.path === '/scenarios/scene-a' : Boolean(call.options));
    const older = h.sandbox.openTradeLineup({ lineupId: 'a' }); await new Promise(setImmediate); assert.equal(h.pending.length, 1, phase);
    assert.equal(h.state.saveLoading, true); assert.equal(h.sandbox.tradeOperationContext(null), null);
    assert.equal(await h.sandbox.openTradeLineup({ lineupId: 'b' }), true);
    const count = h.messages.length; h.pending[0].finish(); assert.equal(await older, false);
    assert.equal(h.state.selectedSave.id, 'b'); assert.equal(h.state.scenario.id, 'scene-b'); assert.equal(h.state.context.lineupId, 'b');
    assert.equal(h.messages.length, count, `${phase}: old response must not overwrite status`);
  }
  {
    const h = fixture(); h.hold(call => call.path === '/me/lineup-saves'); const older = h.sandbox.loadLineupSaves('a');
    await new Promise(setImmediate); h.state.user = { id: 'other' }; h.pending[0].finish();
    assert.equal(await older, false); assert.equal(h.calls.some(call => call.options), false);
  }
  {
    const h = fixture(); h.storage.set('fc-trade-save-v2:owner', JSON.stringify({ lineupId: 'b', cashBalance: 999, actingClub: 'spoof' }));
    h.state.savedSelection = h.sandbox.readTradeSelection(); assert.equal(await h.sandbox.loadLineupSaves(), true);
    assert.equal(h.state.selectedSave.id, 'b'); assert.equal(h.state.finance.cashBalance, 500);
    h.state.user = { id: 'other' }; assert.equal(h.sandbox.readTradeSelection(), null);
  }
  for (const action of ['settleObligation', 'returnLoan']) {
    const h = fixture(); assert.equal(await h.sandbox.loadLineupSaves('a'), true);
    let confirm; h.sandbox.app.confirm = () => new Promise(resolve => { confirm = resolve; });
    const before = h.calls.filter(call => call.options).length;
    const older = h.sandbox[action]({ id: 'old-item', version: 1, status: 'ACTIVE', amount: 5 }, node());
    await new Promise(setImmediate); assert.equal(typeof confirm, 'function');
    assert.equal(await h.sandbox.loadLineupSaves('b'), true); confirm(true); await older;
    assert.equal(h.calls.filter(call => call.options).length, before + 1, `${action}: only the new save binding may be posted`);
    assert.equal(h.calls.some(call => call.path.includes('old-item')), false, `${action}: never post an old item to the new save`);
  }
  assert.ok(!source.includes('trade-budget-form')); assert.ok(!source.includes('场景设置与管理'));
  assert.ok(!source.includes("api('/scenarios')")); assert.ok(!source.includes('function saveInitialBudget'));
  console.log('PASS: managed save selection, server-verified deep entry, no legacy auto-entry, owner-isolated ID persistence, exact lineup binding and save/user/response races');
})().catch(error => { console.error(error); process.exitCode = 1; });
