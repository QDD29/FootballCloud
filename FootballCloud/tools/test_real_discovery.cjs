const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/real.js'), 'utf8');

// Run the actual controller with a small DOM surface. Requests remain deferred so
// races and the query sent by a real control can be asserted independently.
class Element {
  constructor(tag = 'div') { this.tagName = tag.toUpperCase(); this.children = []; this.listeners = {}; this.dataset = {}; this.attributes = {}; this.className = ''; this.hidden = false; this._text = ''; this._value = undefined; }
  get classList() { const self = this; return { add(...names) { self.className = [...new Set([...self.className.split(/\s+/).filter(Boolean), ...names])].join(' '); }, remove(...names) { self.className = self.className.split(/\s+/).filter(name => !names.includes(name)).join(' '); }, toggle(name, on) { const active = on === undefined ? !self.className.split(/\s+/).includes(name) : on; if (active) this.add(name); else this.remove(name); }, contains(name) { return self.className.split(/\s+/).includes(name); } }; }
  append(...children) { children.forEach(child => { child.parentElement = this; this.children.push(child); }); }
  add(child) { this.append(child); }
  replaceChildren(...children) { this.children = []; this._text = ''; this.append(...children); }
  before(child) { if (this.parentElement) { const siblings = this.parentElement.children; child.parentElement = this.parentElement; siblings.splice(siblings.indexOf(this), 0, child); } }
  after(child) { if (this.parentElement) { const siblings = this.parentElement.children; child.parentElement = this.parentElement; siblings.splice(siblings.indexOf(this) + 1, 0, child); } }
  get textContent() { return this._text + this.children.map(child => child.textContent || '').join(''); }
  set textContent(value) { this._text = String(value); this.children = []; }
  get options() { return this.children; }
  get value() { return this._value === undefined ? this.tagName === 'SELECT' && this.children[0] ? this.children[0].value : '' : this._value; }
  set value(value) { this._value = String(value); }
  get selectedOptions() { return this.children.filter(child => child.value === this.value); }
  setAttribute(name, value) { this.attributes[name] = String(value); }
  removeAttribute(name) { delete this.attributes[name]; }
  addEventListener(name, handler) { (this.listeners[name] ||= []).push(handler); }
  emit(name, options = {}) { return Promise.all((this.listeners[name] || []).map(handler => handler({ preventDefault() {}, target: this, currentTarget: this, ...options }))); }
  matches(selector) { return selector.startsWith('#') ? this.id === selector.slice(1) : selector.startsWith('.') ? this.classList.contains(selector.slice(1)) : this.tagName.toLowerCase() === selector; }
  querySelectorAll(selector) { const matches = []; const visit = root => root.children.forEach(child => { if (child.matches(selector)) matches.push(child); visit(child); }); visit(this); return matches; }
  querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }
  closest(selector) { for (let item = this; item; item = item.parentElement) if (item.matches(selector)) return item; return null; }
  setCustomValidity(value) { this.validityMessage = value; }
  reportValidity() { return !this.validityMessage; }
  scrollIntoView() {} focus() {}
}
class Option extends Element { constructor(label, value) { super('option'); this.textContent = label; this.value = value; } }
function setup() {
  const root = new Element(), nodes = {}, pending = [], events = {};
  const ids = [...source.matchAll(/\$\('#([^']+)'\)/g)].map(match => match[1]);
  for (const id of new Set(ids)) {
    if (['real-metric', 'real-player-sort', 'real-player-order'].includes(id)) continue;
    const el = new Element(['real-competition', 'real-season', 'real-stage', 'real-team-filter', 'real-ranking-type'].includes(id) ? 'select' : ['real-keyword', 'real-date', 'real-gameweek'].includes(id) ? 'input' : 'div'); el.id = id; nodes[id] = el; root.append(el);
  }
  const filters = new Element(); filters.className = 'real-filters'; root.append(filters);
  for (const id of ['real-keyword', 'real-team-filter', 'real-date', 'real-gameweek']) { const label = new Element('label'); label.append(nodes[id]); filters.append(label); }
  const footer = new Element(); footer.className = 'directory-footer'; footer.append(nodes['real-page-label']); root.append(footer);
  for (const id of ['real-competition', 'real-season', 'real-stage']) nodes[id].add(new Option(id === 'real-season' ? '2025/26' : id, id));
  const document = { createElement: tag => new Element(tag), querySelector: selector => root.querySelector(selector), addEventListener() {} };
  const app = { getRelease: () => ({ releaseId: 'release-a' }), request(url) { return new Promise((resolve, reject) => pending.push({ url, resolve, reject })); }, positionLabel: value => value || '前锋', failureMessage: error => error.message, navigate() {} };
  const window = { fcApp: app, addEventListener(name, callback) { events[name] = callback; }, scrollTo() {} };
  const context = { window, document, HTMLElement: Element, Option, URLSearchParams, location: { hash: '#players' }, setTimeout, clearTimeout, Map, Set, Intl, console };
  vm.createContext(context);
  vm.runInContext(fs.readFileSync(path.join(__dirname,'../football-portal/src/main/webapp/assets/coach-formatter.js'),'utf8'),context);
  vm.runInContext(source.replace('  const initialTabs =', '  window.testReal = { state, els, loadCurrentTab, setTab, pageJump, playerMatchHistory, showTeam, showPlayer, changeStructure, scoreText, matchStatus, matchTimeline };\n  const initialTabs ='), context);
  return { ...window.testReal, pending, nodes, root, events };
}
const tick = () => new Promise(resolve => setImmediate(resolve));
const response = (data, total = Array.isArray(data) ? data.length : 1, page = 1) => ({ data, meta: { total, page } });
const settle = async (t, index, data) => { t.pending[index].resolve(data); await tick(); };
(async () => {
  {
    const t = setup();
    const draw = {finished:false, homeGoals:0, awayGoals:0, rawFields:{finished_provisional:true}};
    assert.equal(t.scoreText(draw),'0 : 0');
    assert.equal(t.matchStatus(draw),'暂定完场');
    assert.equal(t.scoreText({...draw, rawFields:{started:true}}),'- : -');
    assert.equal(t.scoreText({...draw, awayGoals:null}),'- : -');
    assert.equal(t.scoreText({...draw, finished:true,rawFields:{}}),'0 : 0');
    const tab = t.matchTimeline({...draw,id:'REAL:PL:MATCH:123', homeTeamId:'A', awayTeamId:'B',homeGoals:1},'real-version');
    assert.equal(t.pending.length,0);
    const job = tab.load();
    assert.match(t.pending[0].url,/timeline.*realPublicationId=real-version/);
    await settle(t,0,response({matchId:'REAL:PL:MATCH:123',events:[{type:'own goal',teamId:'B',minute:'90+4'}]}));
    await job;
    assert.match(tab.element.textContent,/90\+4′/);
    assert.match(tab.element.textContent,/1 : 0/);
  }
  // Match searches must reach the server with q, combine filters, and retain
  // the requested page rather than filtering only the currently visible page.
  {
    const t = setup(); t.setTab('matches', false); t.els.keyword.value = 'Haaland'; t.els.teamFilter.value = 'CITY'; t.state.page = 2;
    const job = t.loadCurrentTab(); const query = new URL(t.pending[0].url, 'http://local').searchParams;
    assert.equal(query.get('q'), 'Haaland'); assert.equal(query.get('teamId'), 'CITY'); assert.equal(query.get('page'), '2');
    await settle(t, 0, response([], 35, 2)); await job; assert.equal(t.els.pageJump.querySelectorAll('button').at(-1).textContent, '2');
  }
  // Sorting goes to the full-directory API; stale responses cannot replace a
  // newer search or change its pagination.
  {
    const t = setup(); t.els.sort.value = 'goals'; t.els.order.value = 'desc'; t.els.keyword.value = 'old';
    const old = t.loadCurrentTab(); t.els.keyword.value = 'new'; const current = t.loadCurrentTab();
    assert.match(t.pending[1].url, /q=new/); assert.match(t.pending[1].url, /sort=goals/); assert.match(t.pending[1].url, /order=desc/);
    const fullName = 'Current Very Long Player Name With Multiple Parts';
    await settle(t, 1, response([{ id: 'current', name: fullName, statistics: { goals: 27 } }], 1)); await current;
    await settle(t, 0, response([{ id: 'old', name: 'Old' }], 600)); await old;
    assert.match(t.els.content.textContent, /Current/); assert.doesNotMatch(t.els.content.textContent, /Old/); assert.equal(t.state.total, 1);
    assert.equal(t.els.content.querySelector('strong').title, fullName);
  }
  // Invalid page inputs are rejected locally; valid Enter/form submission
  // navigates directly to the requested page including the last partial page.
  {
    const t = setup(); const pages = [], jump = t.pageJump('页码', page => pages.push(page)); jump.update(1, 41, 20);
    const buttons=jump.querySelectorAll('button');
    assert.deepEqual(buttons.map(b=>b.textContent),['1','2','3']);
    assert.equal(buttons[0].disabled,true);
    assert.equal(buttons[0].attributes['aria-current'],'page');
    await buttons[2].emit('click'); assert.deepEqual(pages,[3]);
  }
  // A searched leaderboard keeps global rank and lets the user locate that
  // player in the full ranking, even when the original rank is off-page.
  {
    const t = setup(); t.setTab('leaderboards', false); t.els.keyword.value = 'target'; t.state.playerDirectoryPromise = Promise.resolve(); t.state.playerNames.set('p31', 'Target');
    const job = t.loadCurrentTab(); await settle(t, 0, response({ entries: [{ playerId: 'p31', rank: 31, ordinal: 31, targetPage: 2, value: 8 }], totalRanked: 100 }, 1)); await job;
    assert.match(t.els.content.textContent, /31/); const locate = t.els.content.querySelector('.real-ranking-locate'); assert(locate); await locate.emit('click');
    assert.equal(t.state.page, 2); assert.equal(t.els.keyword.value, ''); assert.doesNotMatch(t.pending[1].url, /[?&]q=/);
    await settle(t, 1, response({ entries: [{ playerId: 'p31', rank: 31, value: 8 }], totalRanked: 100 }, 100, 2));
    assert(t.els.content.querySelector('.real-ranking-highlight'));
  }
  // Explicit search automatically locates a unique player without an extra click.
  {
    const t = setup(); t.setTab('leaderboards', false); t.els.keyword.value = 'target'; t.state.playerDirectoryPromise = Promise.resolve(); t.state.playerNames.set('p50', 'Target'); t.state.rankingAutoLocate = true;
    const job = t.loadCurrentTab(); await settle(t, 0, response({ entries: [{ playerId: 'p50', rank: 50, ordinal: 50, targetPage: 3, value: 2953 }], totalRanked: 100 }, 1)); await job;
    assert.equal(t.state.page, 3); assert.equal(t.els.keyword.value, ''); assert.doesNotMatch(t.pending[1].url, /[?&]q=/);
    await settle(t, 1, response({ entries: [{ playerId: 'p50', rank: 50, value: 2953 }], totalRanked: 100 }, 100, 3));
    assert(t.els.content.querySelector('.real-ranking-highlight'));
  }
  // Player history uses slices, and toggling the record set resets pagination.
  {
    const t = setup(); const matches = Array.from({ length: 24 }, (_, i) => ({ matchId: `m${i}`, minutes: i < 22 ? 90 : 0, gameweek: i + 1, kickoffUtc: `2026-01-${String(i + 1).padStart(2, '0')}T12:00:00Z` }));
    const panel = t.playerMatchHistory(matches); const jump = panel.querySelector('.real-page-jump'); await jump.querySelectorAll('button').find(b=>b.textContent==='3').emit('click');
    assert.equal(panel.querySelector('.real-performance-list').children.length, 2);
    await panel.querySelector('.real-glass-button').emit('click'); assert.equal(jump.querySelectorAll('button').find(b=>b.attributes['aria-current']==='page').textContent, '1'); assert.equal(panel.querySelector('.real-performance-list').children.length, 10);
  }
  // Season switching is guarded separately from list requests: a slow previous
  // season must never replace a more recently selected season's stages/names.
  {
    const t = setup(); t.els.season.value = 'old-season'; const old = t.changeStructure(false); t.els.season.value = 'new-season'; const current = t.changeStructure(false);
    await settle(t, 1, response([{ id: 'new-stage', name: 'New stage' }]));
    await settle(t, 2, response([{ id: 'new-team', name: 'New team' }]));
    await settle(t, 3, response([])); await current;
    await settle(t, 0, response([{ id: 'old-stage', name: 'Old stage' }])); await old;
    assert.equal(t.els.stage.options[0].value, 'new-stage'); assert.equal(t.state.teamNames.get('new-team'), 'New team'); assert.equal(t.pending.length, 4);
  }
  // Rich team data preserves zero versus unknown and paged detail responses
  // become inert after the user changes the selected record.
  {
    const t = setup(); const job = t.showTeam('CITY', 'real-season');
    await settle(t, 0, response({ id: 'CITY', name: 'City', statistics: { standings: { rank: 2, points: 78, played: 38, wins: 23, draws: 9, losses: 6, goalsFor: 75, goalsAgainst: 35, goalDifference: 40 }, teamMetrics: { expectedGoals: { value: null, aggregation: 'SUM', knownRows: 0, totalRows: 38 }, saves: { value: 0, aggregation: 'SUM', knownRows: 38, totalRows: 38 } } } }));
    await settle(t, 1, response([{ player: { id: 'first', name: 'First roster player' } }], 25));
    await settle(t, 2, response({ entries: [] })); await settle(t, 3, response([], 0)); await settle(t, 4, response({ entries: [] })); await job;
    assert.match(t.els.detail.textContent, /23/); const expectedGoals = t.els.detail.querySelector('.real-team-technical').children[0]; assert.equal(expectedGoals.querySelector('strong').textContent, '-'); assert.match(expectedGoals.title, /0\/38/); assert.match(t.els.detail.querySelector('.real-stat-sources').textContent, /\(xG\)：已知记录合计 · 0\/38/);
    const roster = t.els.detail.querySelector('.real-roster-grid'), section = roster.parentElement, jump = section.querySelector('.real-page-jump');
    const changing = jump.querySelectorAll('button').find(b=>b.textContent==='3').emit('click'); assert.match(t.pending[5].url, /page=3/);
    t.state.detailSerial += 1; await settle(t, 5, response([{ player: { id: 'stale', name: 'Stale roster player' } }], 25, 3)); await changing;
    assert.match(roster.textContent, /First roster player/); assert.doesNotMatch(roster.textContent, /Stale/);
  }
  // Another season's archived metrics never fill this season's missing data.
  {
    const t = setup(); const job = t.showPlayer('p', 'real-season');
    await settle(t, 0, response({ id: 'p', name: 'Player', memberships: [] }));
    await settle(t, 1, response({ fplDerived: { goals: 0, expectedGoals: null, expectedGoalsKnownRows: 0, observedRows: 38 }, plSeasonObservations: [{ seasonId: 'another-season', plGoalAssists: 99 }] })); await job;
    assert.match(t.els.detail.textContent, /暂无数据/); assert.match(t.els.detail.textContent, /没有本赛季归档记录/); assert.doesNotMatch(t.els.detail.textContent, /99/);
  }
  // Sync publications are opaque IDs: live-* must request and render actual statistics too.
  for(const publication of ['live-official-sync','real-offline-import']) {
    const t=setup();const job=t.showPlayer('p','real-season',publication);
    assert.equal(t.pending.length,2,'player and statistics must both be read');
    assert.match(t.pending[1].url,/statistics/);assert.ok(t.pending[1].url.includes('realPublicationId='+publication));
    await settle(t,0,response({id:'p',name:'Player',memberships:[]}));
    await settle(t,1,response({fplDerived:{goals:9,minutes:799,appearancesMinutesPositive:9,starts:9,expectedGoals:6.56,observedRows:9},plSeasonObservations:[]}));await job;
    assert.match(t.els.detail.textContent,/799/);assert.match(t.els.detail.textContent,/6.56/);
  }
  console.log('PASS: real cross-directory search, full-result sorting, stale requests, page jumps, leaderboard global-rank location, detail pagination, season races');
})().catch(error => { console.error(error); process.exitCode = 1; });
