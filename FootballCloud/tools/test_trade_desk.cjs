'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/trade-desk.js'), 'utf8');

// Minimal DOM adapter exercises the shipped controller and bridge, without inventing a second trade model.
class Element {
  constructor(tag) { this.tagName = tag.toLowerCase(); this.children = []; this.parentNode = null; this.dataset = {}; this.attributes = {}; this.listeners = {}; this.className = ''; this._text = ''; this._value = ''; this.hidden = false; this.open = false; this.disabled = false; }
  get textContent() { return this._text + this.children.map(child => child.textContent).join(''); }
  set textContent(text) { this._text = String(text); this.children.forEach(child => { child.parentNode = null; }); this.children = []; }
  get value() { return this.tagName === 'select' && !this._value ? this.children.find(child => child.tagName === 'option')?.value || '' : this._value; }
  set value(value) { this._value = String(value); }
  get classList() { return { toggle: (name, force) => { const values = new Set(this.className.split(/\s+/).filter(Boolean)); if (force === undefined ? !values.has(name) : force) values.add(name); else values.delete(name); this.className = [...values].join(' '); }, contains: name => this.className.split(/\s+/).includes(name) }; }
  append(...nodes) { nodes.forEach(child => { child.remove(); child.parentNode = this; this.children.push(child); }); }
  prepend(child) { child.remove(); child.parentNode = this; this.children.unshift(child); }
  after(...nodes) { const parent = this.parentNode; let at = parent.children.indexOf(this) + 1; nodes.forEach(child => { child.remove(); child.parentNode = parent; parent.children.splice(at++, 0, child); }); }
  remove() { if (this.parentNode) { this.parentNode.children.splice(this.parentNode.children.indexOf(this), 1); this.parentNode = null; } }
  replaceChildren(...nodes) { this.children.forEach(child => { child.parentNode = null; }); this.children = []; this._text = ''; this.append(...nodes); }
  setAttribute(name, value) { this.attributes[name] = String(value); if (name === 'id') this.id = value; }
  removeAttribute(name) { delete this.attributes[name]; if (name.startsWith('data-')) delete this.dataset[name.slice(5).replace(/-([a-z])/g, (_, letter) => letter.toUpperCase())]; }
  addEventListener(name, fn, capture = false) { (this.listeners[name] ||= []).push({ fn, capture: capture === true }); }
  async fire(name, event = {}) {
    event.target ||= this; event.type = name; event.preventDefault ||= () => { event.defaultPrevented = true; };
    event.stopImmediatePropagation ||= () => { event.stopped = true; };
    const listeners = this.listeners[name] || [];
    for (const entry of [...listeners.filter(item => item.capture), ...listeners.filter(item => !item.capture)]) { await entry.fn(event); if (event.stopped) break; }
    return event;
  }
  dispatchEvent(event) { this.dispatched = this.fire(event.type, event); return true; }
  show() { this.open = true; this.modal = false; }
  showModal() { this.open = true; this.modal = true; }
  close() { this.open = false; }
  focus() { this.focused = true; }
  matches(selector) {
    const pieces = selector.trim().split(/\s+/); let el = this;
    if (!simple(el, pieces.pop())) return false;
    while (pieces.length) { const match = pieces.pop(); el = el.parentNode; while (el && !simple(el, match)) el = el.parentNode; if (!el) return false; }
    return true;
  }
  closest(selector) { let el = this; while (el) { if (el.matches(selector)) return el; el = el.parentNode; } return null; }
  querySelectorAll(selector) { const choices = selector.split(','); return this.children.flatMap(child => [child, ...child.descendants()]).filter(el => choices.some(choice => el.matches(choice))); }
  descendants() { return this.children.flatMap(child => [child, ...child.descendants()]); }
  querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }
}
function simple(el, selector) {
  const tag = selector.match(/^[a-z][\w-]*/i); if (tag && el.tagName !== tag[0]) return false;
  const id = selector.match(/#([\w-]+)/); if (id && el.id !== id[1]) return false;
  if ([...selector.matchAll(/\.([\w-]+)/g)].some(match => !el.className.split(/\s+/).includes(match[1]))) return false;
  return [...selector.matchAll(/\[([\w-]+)(?:="([^"]*)")?\]/g)].every(([, name, value]) => {
    let actual = name.startsWith('data-') ? el.dataset[name.slice(5).replace(/-([a-z])/g, (_, letter) => letter.toUpperCase())] : name === 'type' ? el.type : el.attributes[name];
    return value === undefined ? actual !== undefined : actual === value;
  });
}
function el(tag, className = '', id) { const item = new Element(tag); item.className = className; if (id) item.id = id; return item; }
function field(input) { const label = el('label', 'filter-field'); label.append(input); return label; }
const window = {}, document = {body: null, createElement: tag => el(tag)};
vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/market-workspace.js'), 'utf8'), {window});
vm.runInNewContext(source, { window, document, console, Event: class { constructor(type, options) { this.type = type; Object.assign(this, options); } } });
function fixture() {
  document.body = el('body');
  const host = el('div'), tabs = el('nav'), marketPanel = el('section', 'market-panel'), shortlistPanel = el('section', 'shortlist-panel'), composePanel = el('section', 'offer-compose-panel'), form = el('form');
  document.body.append(host);
  const tab = el('button'); tab.dataset.simTab = 'market'; tabs.append(tab);
  marketPanel.dataset.simSection = composePanel.dataset.simSection = shortlistPanel.dataset.simSection = 'market';
  const clubSelect = el('select', '', 'market-club'), keyword = el('input', '', 'market-keyword'); marketPanel.append(clubSelect, keyword);
  const offerPlayer = el('select', '', 'offer-player'), target = el('select', '', 'offer-target-club'), type = el('select'); type.value = 'PERMANENT';
  const fee = el('input'); fee.value = '100';
  const submit = el('button'); submit.type = 'submit';
  const extras = el('div', 'trade-extras'), extraSummary = el('summary'), rows = el('div'); rows.dataset.extra = 'assets';
  extras.append(extraSummary, rows); form.elements = { type, fee }; form.append(field(offerPlayer), field(target), type, fee, extras, submit);
  composePanel.append(el('h2'), form); host.append(tabs, marketPanel, shortlistPanel, composePanel);
  let c = { userId: 'user', scenarioId: 'scene', actingClub: 'my', clubs: [{ id: 'my', name: '我队' }, { id: 'their', name: '他队' }, { id: 'third', name: '第三队' }], rules: { maxExchangePlayers: 2 } };
  const players = new Map(), calls = { prepare: [], target: [], sync: [], search: [], tabs: [], confirm: [] };
  let confirm = async () => true, sync = null, search = null;
  const adapter = {
    host, tabs, marketPanel, shortlistPanel, composePanel, form, getContext: () => c,
    getPlayer: id => players.get(id), playerName: id => players.get(id)?.name || id, clubName: id => id === 'SIMULATION:FREE_AGENT' ? '模拟自由球员' : c.clubs.find(item => item.id === id)?.name || id,
    media: () => el('span', 'entity-thumb'), isFree: player => player.contractStatus === 'FREE_AGENT' && !player.owningClub && player.availability === 'FREE_AGENT',
    canQuote: player => player.availability === 'AVAILABLE' && !!player.owningClub || player.contractStatus === 'FREE_AGENT' && !player.owningClub && player.availability === 'FREE_AGENT',
    prepare: player => { calls.prepare.push(player.id); form.elements.type.value = 'PERMANENT'; return true; },
    configureTarget: club => calls.target.push(club), setCashPayer: () => {},
    syncExchange: async values => { calls.sync.push(Array.from(values, player => player.id)); if (sync) await sync(values); rows.replaceChildren(...values.map(player => { const row = el('div'), select = el('select'); select.dataset.extra = 'player'; select.value = player.id; row.append(field(select)); return row; })); },
    search: async club => { calls.search.push(club); if (search) await search(club); },
    getDirectory: () => ({ players: [...players.values()], page: 1, pageSize: 25, total: players.size }),
    showTab: tab => calls.tabs.push(tab), confirm: async message => { calls.confirm.push(message); return confirm(message); }, status: () => {}, showDetail: () => {}
  };
  const desk = window.fcTradeDesk.create(adapter);
  const player = (id, owningClub, extra = {}) => { const p = { id, name: `球员 ${id}`, owningClub, playingClub: owningClub, availability: 'AVAILABLE', gameAttributes: { overallrating: 80 }, simulatedValuation: '5000000', ...extra }; players.set(id, p); return p; };
  const click = async text => { const found = host.descendants().find(item => item.tagName === 'button' && item.textContent === text); assert.ok(found, `button ${text}`); await found.fire('click'); return found; };
  const plus = own => host.querySelector(own ? '.trade-desk-own' : '.trade-desk-other').querySelector('.trade-desk-plus');
  const opponent = async value => { const select = host.querySelector('.trade-desk-opponent'); select.value = value; await select.fire('change'); };
  return { desk, host, form, calls, adapter, player, click, plus, opponent, c, setContext: next => { c = { ...c, ...next }; desk.update(); }, setConfirm: fn => { confirm = fn; }, setSync: fn => { sync = fn; }, setSearch: fn => { search = fn; } };
}

(async () => {
  const entry=fixture();await entry.desk.enter();
  assert.equal(entry.host.querySelector('.trade-desk-picker').modal,false,'first entry is an inline player directory');
  entry.desk.leave('hub');assert.equal(entry.host.querySelector('.trade-desk-picker').open,false);
  const item=entry.player('retained-draft','their');await entry.desk.choose(item);entry.form.elements.fee.value='987';
  entry.desk.leave('hub');await entry.desk.enter();assert.equal(entry.calls.tabs.at(-1),'desk');assert.equal(entry.form.elements.fee.value,'987','returning to the home keeps unsaved fields');
  const late=fixture();let navigation=1,finish;late.adapter.navigationToken=()=>navigation;late.setSync(()=>new Promise(resolve=>finish=resolve));
  const selecting=late.desk.choose(late.player('late-player','their'));await new Promise(setImmediate);navigation++;late.desk.leave('hub');finish();await selecting;
  assert.notEqual(late.calls.tabs.at(-1),'desk','a delayed selection must not reopen a page after returning home');
  const shortlist=fixture();await shortlist.click('候选名单');
  const savedList=document.body.querySelector('.trade-shortlist-dialog');assert.equal(savedList.open,true);
  assert.equal(savedList.querySelector('.shortlist-panel'),shortlist.adapter.shortlistPanel,'the existing shortlist controls remain inside the clean dialog');
  shortlist.setContext({scenarioId:'another'});assert.equal(savedList.open,false,'changing saves closes old shortlist');
  const dropdown = fixture(), selectable = dropdown.player('dropdown-target', 'their');
  await dropdown.click('找球员');
  const quick = dropdown.host.querySelector('.trade-desk-player-select');
  assert.ok(quick, 'market provides a player dropdown without requiring a name');
  assert.ok(quick.children.some(option => option.value === selectable.id && option.textContent.includes('他队')));
  quick.value = selectable.id; await quick.fire('change');
  assert.equal(dropdown.calls.prepare.at(-1), selectable.id, 'dropdown enters the real quote flow');
  const pages = fixture(); pages.player('own-only', 'my'); let requestedPage;
  pages.adapter.getDirectory = () => ({ players: [], page: 1, pageSize: 25, total: 50 });
  pages.adapter.loadPage = async page => { requestedPage = page; };
  await pages.click('找球员');
  assert.equal(pages.host.querySelector('.trade-desk-player-select').disabled, true);
  await pages.click('下一页'); assert.equal(requestedPage, 2, 'empty eligible page must still allow browsing later players');
  const loading = fixture(); const loadingPlayer = loading.player('during-load', 'their'); await loading.click('找球员');
  assert.equal(typeof loading.desk.setDirectoryLoading, 'function'); loading.desk.setDirectoryLoading(true);
  const loadingSelect = loading.host.querySelector('.trade-desk-player-select'); loadingSelect.value=loadingPlayer.id; await loadingSelect.fire('change');
  assert.equal(loading.calls.prepare.length,0,'stale candidates cannot be selected while filters load');
  const f = fixture(), target = f.player('target', 'their'), a = f.player('a', 'my'), b = f.player('b', 'my'), third = f.player('third', 'my');
  assert.equal(f.host.querySelector('[data-sim-tab="desk"]').textContent, '发起交易');
  assert.equal(f.host.querySelector('.trade-desk-picker').querySelector('.market-panel'), f.adapter.marketPanel, 'one real directory is moved, not copied');
  assert.equal(f.plus(true).disabled, true); assert.equal(f.adapter.composePanel.hidden, true);
  assert.equal(f.plus(true).textContent, '添加球员', 'empty side has a named action instead of an unexplained plus');
  assert.equal(f.host.querySelector('.trade-desk-body').querySelector('.offer-compose-panel'), f.adapter.composePanel, 'same canonical form lives beside the selection zone');
  assert.equal(f.host.querySelector('.trade-desk').classList.contains('has-player'), false);
  assert.equal(await f.desk.choose(target), true); assert.deepEqual(f.calls.target, ['my']);
  assert.equal(f.host.querySelector('.trade-desk').classList.contains('has-player'), true);
  assert.equal(f.adapter.composePanel.hidden, false); assert.equal(f.host.querySelector('.trade-desk-other').querySelector('.trade-desk-asset').dataset.playerId, 'target');
  assert.equal(f.plus(false), null, 'one primary on its side, never a false 2 + 2 deal');
  await f.plus(true).fire('click'); assert.equal(f.calls.search.at(-1), 'my');
  assert.equal(await f.desk.choose(a), true); assert.deepEqual(f.calls.sync.at(-1), ['a']);
  await f.plus(true).fire('click'); assert.equal(await f.desk.choose(b), true); assert.deepEqual(f.calls.sync.at(-1), ['a', 'b']);
  assert.equal(f.plus(true), null); assert.equal(f.calls.prepare.length, 1, 'adding exchange does not reset primary/conditions');
  assert.equal(f.host.querySelector('.trade-desk-contract-name').textContent, '球员 a · 新合同');
  // Canonical type listener must not erase exchange contract inputs when loan conversion is declined.
  f.setConfirm(async () => false); f.form.elements.type.value = 'LOAN';
  await f.form.elements.type.fire('change'); assert.equal(f.form.elements.type.value, 'PERMANENT'); assert.deepEqual(f.calls.sync.at(-1), ['a', 'b']);
  f.setConfirm(async () => true); f.form.elements.type.value = 'LOAN';
  await f.form.elements.type.fire('change'); assert.equal(f.form.elements.type.value, 'LOAN'); assert.deepEqual(f.calls.sync.at(-1), []); assert.equal(f.plus(true), null);
  f.form.elements.type.value = 'PERMANENT'; await f.form.elements.type.fire('change');
  await f.click('找球员'); assert.equal(f.calls.search.at(-1), '');
  f.setConfirm(async () => false); assert.equal(await f.desk.choose(third), false); assert.equal(f.calls.prepare.length, 1);
  f.setConfirm(async () => true); assert.equal(await f.desk.choose(third), true); assert.equal(f.calls.target.at(-1), 'their');
  assert.equal(f.host.querySelector('.trade-desk-own').querySelector('.trade-desk-asset').dataset.playerId, 'third');
  await f.plus(false).fire('click'); assert.equal(f.calls.search.at(-1), 'their');
  assert.equal(await f.desk.choose(target), true); assert.deepEqual(f.calls.sync.at(-1), ['target']);
  // Existing draft hydration keeps canonical fields, locks primary/clubs, and returns to the new desk.
  const prepares = f.calls.prepare.length; f.form.elements.fee.value = '765';
  assert.equal(f.desk.edit({ id: 'draft', status: 'DRAFT', scenarioId: 'scene', playerId: 'target', fromClub: 'their', toClub: 'my', terms: { exchangeAssets: [{ playerId: 'a' }] } }), true);
  assert.equal(f.calls.prepare.length, prepares); assert.equal(f.form.elements.fee.value, '765'); assert.equal(f.host.querySelector('.trade-desk-opponent').disabled, true);
  assert.equal(f.desk.edit({ status: 'COMPLETED' }), false);
  f.desk.onSaved({ id: 'draft', playerId: 'target', scenarioId: 'scene', fromClub: 'their', toClub: 'my' }); assert.equal(f.calls.tabs.at(-1), 'offers'); assert.equal(f.adapter.composePanel.hidden, true);
  // Show an existing quote without changing the draft or silently preparing a new deal.
  const summary = el('div', '', 'trade-workbench-summary'); f.host.append(summary);
  f.desk.showOffer({ id: 'view', playerId: 'target', scenarioId: 'scene', fromClub: 'their', toClub: 'my', fee: '100', terms: { exchangeAssets: [{ playerId: 'a' }] } });
  assert.equal(f.host.querySelector('.trade-desk-offer-summary').dataset.offerId, 'view'); assert.equal(f.calls.prepare.length, prepares);
  f.desk.showOffer(null); assert.equal(f.host.querySelector('.trade-desk-offer-summary'), null);
  const freePlayer = f.player('free', null, { contractStatus: 'FREE_AGENT', availability: 'FREE_AGENT' });
  assert.equal(await f.desk.choose(freePlayer), true); assert.equal(f.calls.target.at(-1), 'my'); assert.equal(f.plus(true), null); assert.equal(f.plus(false), null);
  const unknown = f.player('unknown', null, { availability: 'PENDING_REVIEW' }); assert.equal(await f.desk.choose(unknown), false);
  // Selling own player requires a concrete other club, including when arriving through global search.
  const sell = fixture(), own = sell.player('own', 'my'); assert.equal(await sell.desk.choose(own), false);
  await sell.opponent('third'); assert.equal(await sell.desk.choose(own), true); assert.equal(sell.calls.target.at(-1), 'third');
  // Context changes while a confirmation is open must never invoke canonical preparation afterward.
  let release; sell.setConfirm(() => new Promise(resolve => { release = resolve; }));
  const next = sell.player('next', 'their'), changing = sell.desk.choose(next);
  await Promise.resolve(); sell.setContext({ scenarioId: 'other-scene' }); release(true); assert.equal(await changing, false); assert.equal(sell.calls.prepare.length, 1);
  // A later selection supersedes a pending earlier confirmation within the same context.
  const race = fixture(); await race.desk.choose(race.player('first', 'their')); const waits = [];
  race.setConfirm(() => new Promise(resolve => waits.push(resolve)));
  const first = race.desk.choose(race.player('second', 'their')); await Promise.resolve();
  const last = race.desk.choose(race.player('last', 'third')); await Promise.resolve(); waits[1](true); assert.equal(await last, true); waits[0](true); assert.equal(await first, false);
  assert.deepEqual(race.calls.prepare, ['first', 'last']);
  // Closing the picker or changing context invalidates an in-flight directory result.
  const directory = fixture(); let finishSearch; directory.setSearch(() => new Promise(resolve => { finishSearch = resolve; }));
  const pendingSearch = directory.click('找球员'); await Promise.resolve(); directory.setContext({ actingClub: 'third' }); finishSearch(); await pendingSearch;
  assert.equal(directory.host.querySelector('.trade-desk-picker').open, false); assert.equal(directory.adapter.composePanel.hidden, true);
  // Old user/scenario/club results cannot produce a false completed UI.
  f.setContext({ userId: 'another-user' }); assert.equal(f.adapter.composePanel.hidden, true);
  assert.equal(f.host.querySelector('.trade-desk').classList.contains('has-player'), false, 'context reset also resets the conditions layout');
  f.desk.onSaved({ id: 'old', playerId: 'free', scenarioId: 'scene', fromClub: 'SIMULATION:FREE_AGENT', toClub: 'my' }); assert.equal(f.adapter.composePanel.hidden, true);
  // Canonical submit remains responsible for server truth, but an empty or pending desk is blocked.
  const stopped = await f.form.fire('submit'); assert.equal(stopped.defaultPrevented, true);
  // Picker buttons call the actual choose callback, while showing selected/invalid assets accurately.
  const pick = fixture(), pickTarget = pick.player('pick-target', 'their'), pickOwn = pick.player('pick-own', 'my');
  const targetAction = el('button', 'desk-pick-player'); targetAction.dataset.playerId = pickTarget.id;
  targetAction.addEventListener('click', () => pick.desk.choose(pick.adapter.getPlayer(targetAction.dataset.playerId)));
  const ownAction = el('button', 'desk-pick-player'); ownAction.dataset.playerId = pickOwn.id;
  pick.adapter.marketPanel.append(targetAction, ownAction); await pick.click('找球员');
  assert.equal(targetAction.textContent, '添加'); assert.equal(targetAction.disabled, false); assert.equal(ownAction.disabled, true);
  await targetAction.fire('click'); assert.deepEqual(pick.calls.prepare, ['pick-target']);
  await pick.click('找球员'); assert.equal(targetAction.textContent, '已添加'); assert.equal(targetAction.disabled, true);
  // Failed exchange hydration restores the previous shelf and blocks canonical submission if recovery fails.
  const failure = fixture(); await failure.desk.choose(failure.player('primary', 'their')); await failure.plus(true).fire('click');
  failure.setSync(async () => { throw new Error('connection lost'); });
  assert.equal(await failure.desk.choose(failure.player('extra', 'my')), false);
  assert.equal(failure.host.querySelector('.trade-desk-own').querySelector('.trade-desk-asset'), null);
  assert.equal((await failure.form.fire('submit')).defaultPrevented, true);
  const loggedOut = fixture(); loggedOut.setContext({ userId: null }); assert.equal(loggedOut.plus(true).disabled, true);
  console.log('PASS trade desk: buy/sell/free, 1 + 2 assets, canonical bridge, editing, picker, context and selection races');
})().catch(error => { console.error(error); process.exitCode = 1; });
