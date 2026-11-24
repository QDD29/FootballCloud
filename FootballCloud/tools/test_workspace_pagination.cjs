const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const personal = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/personal.js'), 'utf8');
const simulation = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/simulation.js'), 'utf8');
const shell = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/coach-shell.js'), 'utf8');
class Element {
  constructor(tag = 'div') { this.tagName = tag; this.children = []; this.listeners = {}; this.value = ''; this.textContent = ''; this.disabled = false; this.style = {}; this.classList = { toggle() {} }; this.parentNode = { append() {}, style: {} }; }
  append(...nodes) { this.children.push(...nodes); }
  prepend(...nodes) { this.children.unshift(...nodes); }
  after(node) { this.afterNode = node; }
  replaceChildren(...nodes) { this.children = [...nodes]; this.value = ''; }
  setAttribute(name, value) { this[name] = value; }
  addEventListener(name, listener) { this.listeners[name] = listener; }
  add(option) { this.children.push(option); }
  get options() { return this.children; }
  get selectedOptions() { return this.children.filter(option => option.selected); }
  querySelector() { return new Element('button'); }
  querySelectorAll() { return []; }
  closest() { return this; }
}
const tick = () => new Promise(resolve => setImmediate(resolve));
function slice(source, start, end) { const a = source.indexOf(start), b = source.indexOf(end, a); assert.ok(a >= 0 && b > a, `missing source section ${start}`); return source.slice(a, b); }
function base() {
  const pending = [], nodes = new Map(), statuses = [];
  const context = {
    window: {},
    document: { createElement: tag => { const node = new Element(tag); nodes.set(nodes.size, node); return node; } },
    Option: function(text, value) { const node = new Element('option'); node.textContent = text; node.value = value; return node; },
    app: { failureMessage: error => error.message },
    query: values => { const q = new URLSearchParams(); Object.entries(values).forEach(([k,v]) => { if(v !== undefined && v !== null && v !== '') q.set(k,v); }); return q.toString(); },
    list: data => Array.isArray(data) ? data : data?.items || [], array: data => Array.isArray(data) ? data : data?.items || [],
    showStatus: (element, text, error = false) => { element.textContent = text; statuses.push({ text, error }); },
    api: url => new Promise((resolve,reject) => pending.push({ url, resolve, reject })),
    display: value => value ?? '未提供', media: () => new Element(), cell: value => { const node = new Element('td'); node.textContent = value; return node; },
    refreshOfferButton() {}, originalPlayerId: player => player.id, clubName: id => id || '俱乐部', playerName: id => id,
    availabilityLabels: {}, typeLabels: {}, statusLabels: {}, selectOfferPlayer() {}, initializePlayer() {}, loadMembershipHistory() {}, actOnOffer() {},
    money: value => String(value), showPlayerDetail() {}, contractLabels: {},
    canQuotePlayer: player => player.availability === 'AVAILABLE' && Boolean(player.owningClub),
    explicitFreeAgent: player => player.contractStatus === 'FREE_AGENT' && player.availability === 'FREE_AGENT'
  };
  vm.createContext(context);
  vm.runInContext(slice(shell, '  function renderPages(', '  function openModal('), context);
  context.window.fcCoachShell = { renderPages: context.renderPages };
  return { context, pending, nodes, statuses };
}
function personalSetup() {
  const t = base(), { context } = t;
  context.els = Object.fromEntries(['context','playerPage','playerPrev','playerNext','playerSearch','snapshot','scenario','club','season','slots','playerCount'].map(key => [key,new Element()]));
  context.els.context.value = 'GAME'; context.els.snapshot.value = 'snapshot';
  context.state = { playerRequestSerial: 0, playerPage: 1, playerPageSize: 30, playerTotal: 0, playerNames: new Map(), playerMediaRefs: new Map(), draftRelease: null, release: {}, players: [], editingLineup: null };
  context.app.getRelease = () => ({}); context.app.request = context.api;
  context.renderSlots = () => {}; context.setStatus = (text,error = false) => t.statuses.push({text,error});
  vm.createContext(context);
  vm.runInContext(slice(personal, '  const playerPages =', '  function display(') + slice(personal, '  async function loadPlayers(', '  function renderSlots('), context);
  return t;
}
function simulationSetup() {
  const t = base(), { context } = t, selectors = new Map();
  context.marketDrawer=null;context.marketFiltersApplying=false;
  context.$ = selector => { if(!selectors.has(selector)) selectors.set(selector,new Element()); return selectors.get(selector); };
  context.els = Object.fromEntries(['marketRows','marketStatus','offerRows','offersStatus','marketKeyword','marketLeague','marketClub','marketOrigin','marketAttribute','initClub','offerPlayer','marketCount','shortlistPlayer','shortlistForm','offerBox','offerStatusFilter'].map(key => [key,new Element()]));
  context.els.offerBox.value = 'outbox';
  context.state = { scenario: { id:'s1' }, serial:1, marketSerial:0, offersSerial:0, marketKey:'',offersKey:'',marketPage:1,offersPage:1,marketTotal:0,offersTotal:0,marketPageSize:30,offersPageSize:20,clubs:[],playerNames:new Map(),playerCandidates:new Map(),leagueNames:new Map(),candidates:[],offers:[], user:null };
  context.selectedClubId = () => 'club-a';
  context.state.attributeRanges=[];
  vm.createContext(context);
  vm.runInContext(slice(simulation, '  function formNumber(', '  function tradeLimit(') + slice(simulation, '  function createDirectoryPager(', '  function display(') + slice(simulation, '  function marketOptions(', '  async function loadMarketDefinitions(') + slice(simulation, '  async function loadMarket(', '  function cell(') + slice(simulation, '  function offersContext(', '  async function actOnOffer('), context);
  return t;
}
function marketResponse(total = 150, name = 'Current') { return { data:[{id:name,name,availability:'AVAILABLE',owningClub:'owner'}],meta:{total} }; }
function offersResponse(total = 65, id = 'current') { return { data:[{id,playerId:'p',allowedActions:[]}],meta:{total} }; }
(async () => {
  // Page buttons load the destination without submitting the surrounding save form.
  {
    const t = personalSetup(), first = t.context.loadPlayers();
    t.pending[0].resolve({data:{items:[{gamePlayerId:'a',name:'A'}],total:95}}); await first;
    const pager = [...t.nodes.values()].find(node => node.className === 'coach-pages');
    const fourth = pager.children.find(node => node.textContent === '4');
    assert.equal(fourth.type, 'button'); fourth.listeners.click();
    assert.equal(new URL(t.pending[1].url,'http://local').searchParams.get('page'),'4');
    t.pending[1].resolve({data:{items:[{gamePlayerId:'b',name:'B'}],total:95}});
    await tick(); assert.equal(t.context.state.playerPage,4);
    assert.equal(pager.children.find(node => node.textContent === '4').disabled,true);
    assert.equal(pager.children.find(node => node.textContent === '4')['aria-current'],'page');
    for (const invalid of [0,-1,1.5,1000001,NaN]) {
      const before=t.pending.length; await t.context.loadPlayers(invalid);
      assert.equal(t.pending.length,before); assert.equal(t.statuses.at(-1).error,true);
    }
    const beyond=t.context.loadPlayers(5);
    t.pending[2].resolve({data:{items:[],total:95}}); await tick();
    assert.equal(new URL(t.pending[3].url,'http://local').searchParams.get('page'),'4');
    t.pending[3].resolve({data:{items:[{gamePlayerId:'last',name:'Last'}],total:95}});
    await beyond; assert.equal(t.context.state.playerPage,4);
    assert.equal([...t.nodes.values()].some(node => node.tagName === 'form'),false);
  }
  // The latest lineup request owns data and disabled controls.
  {
    const t=personalSetup(), old=t.context.loadPlayers(1), latest=t.context.loadPlayers(2);
    t.pending[1].resolve({data:{items:[{gamePlayerId:'new',name:'New'}],total:90}});await latest;
    t.pending[0].reject(new Error('stale'));await old;assert.equal(t.context.state.players[0].gamePlayerId,'new');assert.equal(t.context.state.playerPage,2);assert.equal(t.statuses.some(item=>item.text==='stale'),false);
  }
  // True market pagination preserves every filter, while Event callbacks reset to page one.
  // Opening a selected trade lineup rejects stale responses and preserves an unsaved draft on cancel.
  {
    const t=personalSetup(),c=t.context;
    c.state.user={id:'owner'};c.state.slotValues=new Map();c.state.seasons=[];
    c.app.confirm=async()=>false;c.state.draftTouched=true;
    vm.runInContext(slice(personal,'  async function openLineup(', '  function cancelLineupEdit('),c);
    await c.openLineup({id:'cancelled'});assert.equal(t.pending.length,0);
    c.state.draftTouched=false;c.state.playerNames=new Map();
    c.loadStructure=async()=>{};c.cacheLineupNames=async()=>{};c.loadPlayers=async()=>{};c.updateLineupContext=()=>{};
    c.ensureOption=(select,value)=>{select.value=value;};c.loadScenarioClubs=async()=>{};
    c.els.workspace=new Element();c.els.cancelEdit=new Element();c.els.saveButton=new Element();
    const fields=new Map();c.els.form={elements:{namedItem:key=>{if(!fields.has(key))fields.set(key,new Element());return fields.get(key);}},scrollIntoView(){}};
    const stale=c.openLineup({id:'old'}),latest=c.openLineup({id:'selected'});
    t.pending[1].resolve({data:{id:'selected',name:'Selected lineup',contextType:'SIMULATION',contextId:'scene',actingClub:'club',formation:'4-3-3',slots:[]}});await latest;
    t.pending[0].reject(new Error('stale lineup response'));await stale;
    assert.equal(c.state.editingLineup.id,'selected');assert.equal(c.els.scenario.value,'scene');assert.equal(c.els.club.value,'club');
    assert.equal(t.statuses.some(item=>item.text==='stale lineup response'),false);
  }
  {
    const blocked=simulationSetup();blocked.context.marketDrawer={dialog:{open:true}};await blocked.context.loadMarket();assert.equal(blocked.pending.length,0);
    const t=simulationSetup();t.context.els.marketKeyword.value='Haaland';t.context.els.marketClub.value='club-filter';t.context.$('#market-overall-min').value='80';
    const first=t.context.loadMarket();t.pending[0].resolve(marketResponse());await first;
    const third=t.context.loadMarket(3);const query=new URL(t.pending[1].url,'http://local').searchParams;assert.equal(query.get('page'),'3');assert.equal(query.get('pageSize'),'30');assert.equal(query.get('keyword'),'Haaland');assert.equal(query.get('clubId'),'club-filter');assert.equal(query.get('overallMin'),'80');
    t.pending[1].resolve(marketResponse());await third;assert.equal(t.context.state.marketPage,3);assert.equal(t.context.state.marketTotal,150);
    t.context.els.marketKeyword.value='Salah';const changed=t.context.loadMarket({type:'click'});assert.equal(new URL(t.pending[2].url,'http://local').searchParams.get('page'),'1');t.pending[2].resolve(marketResponse());await changed;
    const before=t.pending.length; await t.context.loadMarket(0); assert.equal(t.pending.length,before); assert.equal(t.statuses.at(-1).error,true);
    const pages=[...t.nodes.values()].filter(node => node.className === 'coach-pages');
    assert.ok(pages[0].children.some(node => node.textContent === '5'));
    assert.ok(pages[0].children.filter(node => node.tagName === 'button').every(node => node.type === 'button'));
  }
  // A filtered empty/shrunk last page returns to its current last valid page.
  {
    const t=simulationSetup(), first=t.context.loadMarket();t.pending[0].resolve(marketResponse(150));await first;
    const fifth=t.context.loadMarket(5);t.pending[1].resolve(marketResponse(31));await tick();assert.equal(new URL(t.pending[2].url,'http://local').searchParams.get('page'),'2');t.pending[2].resolve(marketResponse(31));await fifth;assert.equal(t.context.state.marketPage,2);
  }
  // Paging the market keeps an already selected draft/shortlist player available.
  {
    const t=simulationSetup(), first=t.context.loadMarket();t.pending[0].resolve(marketResponse(150,'Selected'));await first;
    t.context.els.offerPlayer.value='Selected';t.context.els.shortlistPlayer.value='Selected';
    const second=t.context.loadMarket(2);t.pending[1].resolve(marketResponse(150,'Another page'));await second;
    assert.equal(t.context.els.offerPlayer.value,'Selected');assert.equal(t.context.els.shortlistPlayer.value,'Selected');assert.equal(t.context.state.playerCandidates.get('Selected').name,'Selected');
  }
  // Market responses/errors from old conditions or a prior scenario cannot overwrite newer data.
  for(const failure of [false,true]) {
    const t=simulationSetup(), old=t.context.loadMarket();t.context.els.marketKeyword.value='new';const latest=t.context.loadMarket();t.pending[1].resolve(marketResponse(150,'New'));await latest;
    if(failure)t.pending[0].reject(new Error('old error'));else t.pending[0].resolve(marketResponse(150,'Old'));await old;assert.equal(t.context.state.candidates[0].name,'New');assert.equal(t.statuses.some(item=>item.text==='old error'),false);
    const stale=t.context.loadMarket();t.context.state.serial++;t.context.state.scenario={id:'s2'};t.pending[2].resolve(marketResponse(150,'Wrong scenario'));await stale;assert.equal(t.context.state.candidates[0].name,'New');
  }
  // Offer pages preserve representative club/direction/status, with stale response protection.
  {
    const t=simulationSetup(), first=t.context.loadOffers();t.pending[0].resolve(offersResponse());await first;
    const third=t.context.loadOffers(3);let q=new URL(t.pending[1].url,'http://local').searchParams;assert.equal(q.get('page'),'3');assert.equal(q.get('actingClub'),'club-a');assert.equal(q.get('box'),'outbox');assert.equal(q.get('pageSize'),'20');t.pending[1].resolve(offersResponse());await third;
    t.context.els.offerBox.value='inbox';t.context.els.offerStatusFilter.value='ACCEPTED';const changed=t.context.loadOffers({type:'change'});q=new URL(t.pending[2].url,'http://local').searchParams;assert.equal(q.get('page'),'1');assert.equal(q.get('box'),'inbox');assert.equal(q.get('status'),'ACCEPTED');t.pending[2].resolve(offersResponse());await changed;
    const old=t.context.loadOffers(2), latest=t.context.loadOffers(3);t.pending[4].resolve(offersResponse(65,'new'));await latest;t.pending[3].reject(new Error('stale offers'));await old;assert.equal(t.context.state.offers[0].id,'new');assert.equal(t.context.state.offersPage,3);assert.equal(t.statuses.some(item=>item.text==='stale offers'),false);
  }
  console.log('PASS: lineup safe jumps, paging races, market/offer global pagination, filter/context retention, Event callbacks, invalid pages and shrinking totals');
})().catch(error=>{console.error(error);process.exitCode=1;});
