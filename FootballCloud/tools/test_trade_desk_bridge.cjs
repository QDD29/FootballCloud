const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/simulation.js'), 'utf8');
function section(start, end) {
  const a = source.indexOf(start), b = source.indexOf(end, a);
  assert.ok(a >= 0 && b > a, `Missing source section: ${start}`);
  return source.slice(a, b);
}
// Execute the production functions, replacing only their DOM/network boundary.
const production = section('  const contractLabels =', '  function clubName(')
  + section('  function formNumber(', '  const profileRangeFilters =')
  + section('  function tradeLimit(', '  function tradeUI(')
  + section('  function tradeOperationContext(', '  function showLoginState(')
  + section('  function refreshOfferButton(', '  function syncTradeDesk(')
  + section('  function selectOfferPlayer(', '  function offersContext(')
  + section('  function inputLocalTime(', '  document.querySelectorAll(\'[data-sim-tab]\')');

function node(value = '') {
  return { value, disabled: false, readOnly: false, attributes: {},
    setAttribute(key, value) { this.attributes[key] = value; },
    removeAttribute(key) { delete this.attributes[key]; } };
}
function select() {
  const element = node(); element.options = []; let selected = '';
  Object.defineProperty(element, 'value', {
    get: () => selected,
    set(value) { selected = element.options.some(option => option.value === value) ? value : ''; }
  });
  element.add = option => { element.options.push(option); if (!selected) selected = option.value; };
  element.replaceChildren = (...options) => { element.options = [...options]; selected = options[0]?.value || ''; };
  element.closest = () => ({ querySelector: () => ({ textContent: '' }) });
  return element;
}
function fixture() {
  const button = node(), writes = [], pending = [], statuses = [], renders = [], saved = [], tabs = [];
  let loads = 0, resets = 0;
  const fields = Object.fromEntries(Object.entries({ type: 'PERMANENT', fee: '125.50', upfrontAmount: '100.00',
    installments: '25.50', expiresAt: '2030-01-02T12:00', loanEndAt: '' }).map(([key, value]) => [key, node(value)]));
  const form = { elements: fields, inert: false, attributes: {}, tradeExtrasHost: {},
    querySelector: () => button, scrollIntoView() {}, setAttribute: node().setAttribute, removeAttribute: node().removeAttribute };
  const els = { offerForm: form, offerPlayer: select(), targetClub: select(), actingClub: node('buyer'),
    offerStatus: {}, loanEnd: {}, offerBox: node('all'), offerStatusFilter: node('') };
  const player = { id: 'player', name: 'Canonical Player', owningClub: 'seller', availability: 'AVAILABLE' };
  els.offerPlayer.add({ value: player.id }); els.targetClub.add({ value: 'buyer' });
  const state = { user: { id: 'user' }, scenario: { id: 'scene' }, serial: 1, draftGeneration: 1,
    offerSaveSerial: 0, savingOffer: false, editingOffer: null, candidates: [],
    selectedSave: { id: 'save', saveManaged: true, contextId: 'scene', actingClub: 'buyer' }, context: { lineupId: 'save' }, saveLoading: false,
    clubs: [{ id: 'buyer', name: 'Buyer', canManage: true }, { id: 'seller', name: 'Seller' }],
    playerCandidates: new Map([[player.id, player]]), playerNames: new Map(), rules: { maxInstallments: 4 } };
  const extras = { exchangeAssets: [{ playerId: 'exchange', annualSalary: '50.00', contractYears: 3, squadRole: 'STARTER' }],
    clauses: [{ type: 'SELL_ON', percentage: '10' }], cashPayerClub: 'buyer', useReleaseClause: false };
  const context = { state, els, console, Date, Math, Number, Map, Set, JSON,
    selectedClubId: () => state.selectedSave && state.selectedSave.saveManaged === true ? state.selectedSave.actingClub : '',
    app: { failureMessage: error => error.message },
    showStatus: (target, text, error) => statuses.push({ text, error }),
    playerName: id => id, clubName: id => id, display: (value, fallback = '') => value ?? fallback,
    readTradeExtras: () => extras, randomKey: () => 'edit-key',
    renderTradeWorkbench: offer => renders.push(offer),
    loadOffers: async () => { loads++; }, resetDraftExtras: () => { resets++; },
    showSimTab: tab => tabs.push(tab), $: () => ({ scrollIntoView() {} }),
    Option: function(text, value) { return { textContent: text, value }; },
    FormData: class { constructor(form) { this.values = Object.fromEntries(Object.entries(form.elements).map(([key, value]) => [key, value.value])); } get(key) { return this.values[key]; } },
    api: (url, options) => { writes.push({ url, options, body: JSON.parse(options.body) }); return new Promise((resolve, reject) => pending.push({ resolve, reject })); }
  };
  vm.createContext(context); vm.runInContext(production, context);
  state.desk = { onSaved: offer => saved.push(offer), choose: player => saved.push({ chosen: player }), edit: offer => saved.push({ edited: offer }) };
  return { context, state, els, player, button, writes, pending, statuses, renders, saved, tabs, extras,
    get loads() { return loads; }, get resets() { return resets; },
    submit: () => context.createOffer({ preventDefault() {} }) };
}
function resolvedOffer(t) {
  return { id: 'saved-offer', playerId: t.player.id, scenarioId: 'scene', fromClub: 'seller', toClub: 'buyer', status: 'DRAFT', version: 1 };
}
function newDraft(t) {
  t.state.draftGeneration++; t.state.offerSaveSerial++; t.state.savingOffer = false;
  t.state.editingOffer = { id: 'new-draft', playerId: 'new-player', fromClub: 'seller', version: 7 };
  t.els.offerPlayer.add({ value: 'new-player' }); t.els.offerPlayer.value = 'new-player';
  t.els.offerForm.elements.fee.value = '999'; t.els.offerForm.inert = false;
}

(async () => {
  // The market result page is not the source of truth for a selected asset.
  let t = fixture(); t.context.refreshOfferButton(); assert.equal(t.button.disabled, false);
  t.state.savingOffer = true; t.context.refreshOfferButton(); assert.equal(t.button.disabled, true);
  t.state.savingOffer = false; t.state.clubs[0].canManage = false;
  t.context.refreshOfferButton(); assert.equal(t.button.disabled, true);
  for (const mutate of [t => { t.state.selectedSave.saveManaged = false; }, t => { t.state.context.lineupId = 'different'; }, t => { t.state.saveLoading = true; }, t => { t.state.scenarioLoading = true; }]) {
    const blocked = fixture(); mutate(blocked); blocked.context.refreshOfferButton(); assert.equal(blocked.button.disabled, true); await blocked.submit(); assert.equal(blocked.writes.length, 0);
  }
  t = fixture(); t.state.playerCandidates.clear(); t.context.refreshOfferButton(); assert.equal(t.button.disabled, true);

  // Reopening a persisted draft must enable Save even when its main asset is off-page.
  const persisted = { ...resolvedOffer(t), fee: '15000000.00', type: 'PERMANENT', expiresAt: '2030-02-01T00:00:00Z',
    terms: { upfrontAmount: '15000000.00', installments: [], exchangeAssets: [] } };
  t.context.editOffer(persisted);
  assert.equal(t.button.disabled, false); assert.equal(t.state.editingOffer, persisted);
  assert.equal(t.els.offerPlayer.value, persisted.playerId); assert.equal(t.els.offerPlayer.disabled, true);
  assert.equal(t.els.offerForm.elements.fee.value, persisted.fee);
  assert.equal(t.saved.at(-1).edited, persisted); assert.equal(t.tabs.at(-1), 'desk');

  // A picker result outside the current market page is cached and selectable.
  t = fixture(); const outside = { ...t.player, id: 'outside-page', name: 'Outside Page' };
  t.context.selectOfferPlayer(outside, { fromDesk: true });
  assert.equal(t.state.playerCandidates.get(outside.id), outside);
  assert.equal(t.state.playerNames.get(outside.id), outside.name);
  assert.equal(t.els.offerPlayer.value, outside.id);
  assert.equal(t.els.offerPlayer.options.filter(option => option.value === outside.id).length, 1);
  t.context.selectOfferPlayer(outside, { fromDesk: true });
  assert.equal(t.els.offerPlayer.options.filter(option => option.value === outside.id).length, 1);
  assert.equal(t.els.targetClub.value, 'buyer'); assert.equal(t.els.targetClub.disabled, true);
  assert.equal(t.button.disabled, false); assert.equal(t.resets, 2);
  t.context.selectOfferPlayer(outside); assert.equal(t.saved.at(-1).chosen, outside);

  // A save is single-flight, takes its payload from the canonical form, and
  // promotes exactly the server response to the workbench and desk.
  t = fixture(); const saving = t.submit(); await t.submit();
  assert.equal(t.writes.length, 1); assert.equal(t.state.savingOffer, true);
  assert.equal(t.els.offerForm.inert, true); assert.equal(t.button.disabled, true);
  const request = t.writes[0], body = request.body;
  assert.equal(request.url, '/scenarios/scene/offers'); assert.equal(request.options.method, 'POST');
  assert.deepEqual(body, { playerId: 'player', fromClub: 'seller', toClub: 'buyer', actingClub: 'buyer',
    type: 'PERMANENT', fee: '125.50', upfrontAmount: '100.00', installments: [{ amount: '25.50' }],
    ...t.extras, currency: 'GBP', expiresAt: new Date('2030-01-02T12:00').toISOString() });
  t.els.offerForm.elements.fee.value = '800'; assert.equal(body.fee, '125.50');
  const response = resolvedOffer(t); t.pending[0].resolve({ data: response }); await saving;
  assert.equal(t.renders.length, 1); assert.equal(t.renders[0], response);
  assert.equal(t.saved.length, 1); assert.equal(t.saved[0], response); assert.equal(t.loads, 1);
  assert.equal(t.state.savingOffer, false); assert.equal(t.els.offerForm.inert, false);
  assert.equal(t.els.offerForm.attributes['aria-busy'], undefined);

  // Editing preserves version-based concurrency and the existing offer endpoint.
  t = fixture(); t.state.editingOffer = { id: 'edit/offer', playerId: 'edited-player', fromClub: 'seller', version: 11 };
  const editing = t.submit(); assert.equal(t.writes[0].url, '/offers/edit%2Foffer');
  assert.equal(t.writes[0].options.method, 'PUT'); assert.equal(t.writes[0].body.expectedVersion, 11);
  assert.equal(t.writes[0].body.idempotencyKey, 'edit-key'); assert.equal(t.writes[0].body.playerId, 'edited-player');
  t.pending[0].resolve({ data: resolvedOffer(t) }); await editing; assert.equal(t.renders.length, 1);

  // Late success AND error from every navigation boundary must stay silent and
  // leave the new save/draft intact. These are real deferred API promises.
  const transitions = {
    scenario: t => { t.state.scenario = { id: 'new-scene' }; },
    club: t => { t.els.actingClub.value = 'other-club'; t.state.selectedSave.actingClub = 'other-club'; },
    lineup: t => { t.state.selectedSave = { ...t.state.selectedSave, id: 'other-save' }; t.state.context = { lineupId: 'other-save' }; },
    binding: t => { t.state.context = { lineupId: 'other-save' }; },
    loading: t => { t.state.saveLoading = true; },
    draft: newDraft,
    edit: t => { t.state.editingOffer = { id: 'different-edit', version: 6 }; },
    generation: t => { t.state.serial++; }
  };
  for (const [name, transition] of Object.entries(transitions)) for (const failure of [false, true]) {
    t = fixture(); const inflight = t.submit(), messages = t.statuses.length;
    transition(t); const snapshot = { scenario: t.state.scenario, club: t.els.actingClub.value,
      editing: t.state.editingOffer, player: t.els.offerPlayer.value, fee: t.els.offerForm.elements.fee.value };
    if (failure) t.pending[0].reject(new Error('STALE_NETWORK_ERROR'));
    else t.pending[0].resolve({ data: resolvedOffer(t) });
    await inflight;
    assert.equal(t.statuses.length, messages, `${name}: stale feedback`);
    assert.equal(t.renders.length, 0, `${name}: stale workbench`);
    assert.equal(t.saved.length, 0, `${name}: stale desk`);
    assert.equal(t.loads, 0, `${name}: stale refresh`);
    assert.equal(t.state.scenario, snapshot.scenario); assert.equal(t.els.actingClub.value, snapshot.club);
    assert.equal(t.state.editingOffer, snapshot.editing); assert.equal(t.els.offerPlayer.value, snapshot.player);
    assert.equal(t.els.offerForm.elements.fee.value, snapshot.fee);
  }

  // Saving in the same owned context may finish after returning to the hub,
  // but its completion must not pull the user back into negotiations.
  t=fixture();let viewVersion=1,shouldNavigate;
  t.state.workspace={version:()=>viewVersion,isCurrent:value=>value===viewVersion};
  t.state.desk.onSaved=(_offer,navigate)=>{shouldNavigate=navigate;};
  const returningHome=t.submit();viewVersion++;
  t.pending[0].resolve({data:resolvedOffer(t)});await returningHome;
  assert.equal(shouldNavigate,false,'persisted draft completes without a stale navigation');

  // An old save's finally must not unlock a newer in-flight save.
  t = fixture(); const old = t.submit(); newDraft(t);
  t.els.offerForm.elements.fee.value = '125.50';
  const fresh = t.submit(); assert.equal(t.writes.length, 2);
  t.pending[0].resolve({ data: resolvedOffer(t) }); await old;
  assert.equal(t.state.savingOffer, true); assert.equal(t.els.offerForm.inert, true); assert.equal(t.button.disabled, true);
  t.pending[1].reject(new Error('CURRENT_NETWORK_ERROR')); await fresh;
  assert.equal(t.statuses.at(-1).text, 'CURRENT_NETWORK_ERROR');
  assert.equal(t.state.editingOffer.id, 'new-draft'); assert.equal(t.state.savingOffer, false);
  assert.equal(t.els.offerForm.inert, false); assert.equal(t.button.disabled, false);

  // A simulation save enters the valid app route before its verified context binding.
  const personal = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/personal.js'), 'utf8');
  assert.match(personal, /app\.navigate\('simulation',\s*'market'\);\s*window\.dispatchEvent\(new CustomEvent\('fc:open-trade-lineup'/);
  console.log('PASS: trade desk canonical bridge, single-flight saves, 16 stale response cases, managed save binding, versions and lineup route');
})().catch(error => { console.error(error); process.exitCode = 1; });
