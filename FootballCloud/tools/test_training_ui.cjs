'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/training.js'), 'utf8');
class Node {
  constructor(tag = 'div') { this.nodes = new Map(); this.tagName = tag; this.children = []; this.listeners = {}; this.dataset={}; this.value = ''; this.disabled = false; this.hidden = false; this.textContent = ''; this.classList = { toggle() {} }; }
  append(...nodes) { nodes.filter(n=>n && typeof n==='object').forEach(n=>{n.remove();n.parent=this;}); this.children.push(...nodes); if (this.tagName === 'select' && !this.value && nodes.length) this.value = nodes[0].value; }
  remove() { if (this.parent) this.parent.children=this.parent.children.filter(n=>n!==this); }
  createTHead() { const head=new Node('thead');this.append(head);return head; }
  createTBody() { const body=new Node('tbody');this.append(body);return body; }
  insertRow() { const row=new Node('tr');this.append(row);return row; }
  replaceChildren(...nodes) { this.children = nodes; if (this.tagName === 'select') this.value = nodes[0]?.value || ''; }
  addEventListener(name, fn) { this.listeners[name] = fn; }
  setAttribute(name, value) { (this.attributes ||= {})[name] = String(value); }
  dispatchEvent(event) { return this.listeners[event.type]?.(event); }
  showModal() { this.open = true; }
  close() { this.open = false; this.listeners.close?.(); }
  focus() {}
  scrollIntoView() { this.scrollCalls=(this.scrollCalls||0)+1; }
  querySelector(selector) { if (!this.nodes.has(selector)) this.nodes.set(selector, new Node(selector.endsWith('player') || selector.endsWith('direction') || selector.endsWith('tier') ? 'select' : 'div')); return this.nodes.get(selector); }
}
function fixture(config={}) {
  const handlers = {}, calls = [], host = new Node(), clock=config.clock||{now:Date.now()}, user = { id: 'alice' }; let timerCount = 0;
  const app = { navigate(view) { handlers['fc:navigate']?.({ detail: { view } }); }, confirm: async () => true, getSession: () => ({ user }), failureMessage: e => e.message, request: async (url, options) => {
    calls.push({ url, options });
    if (url.endsWith('/players')) return { data: [{ id: 'p1', name: '球员一',subjectRef:'GAME:FC26:PLAYER:123' }] };
    if (url.includes('/preview?')&&config.previewFailure)throw Error('preview unavailable');
    if (url.includes('/training?')) return {data:config.history||[]};
    if (url.includes('/preview?')) return { data: { playerId: 'p1', direction: 'SHOOTING', tier: 'SHORT', previewHash: 'hash1', finishesAt: clock.now + 86400000, attributes: { finishing: { baselineKnown: false, plannedGain: 1 } } } };
    if (url.includes('/recommendations')) return { data: { source: 'UNAVAILABLE', recommendations: [], matches: [] } };
    if (url.includes('/complete')) return { data: {} };
    if (options?.method === 'POST') return { data: { id: 'training-1' } };
    return { data: [] };
  } };
  const portraits=[],charts=[];class TrainingDate extends Date{constructor(...args){super(...(args.length?args:[clock.now]));}static now(){return clock.now;}};
  const window = {fcAbilityChart:{render(host,input){charts.push(input);}},fcMedia:{image(kind,id){portraits.push(id);return new Node('img');}}, fcTrainingCommand:require('../football-portal/src/main/webapp/assets/training-command.js'), fcApp: app, addEventListener: (name, fn) => { handlers[name] = fn; }, crypto: { randomUUID: () => 'key-1' } };
  const document = { body:new Node('body'), querySelector: () => host, createElement: tag => new Node(tag) };
  const context = { window, document, Event: class { constructor(type) { this.type=type; } }, setInterval: () => ++timerCount, clearInterval() {}, Date:TrainingDate, URL, URLSearchParams, console };
  vm.runInNewContext(fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/selection-controls.js'), 'utf8'), context);
  host.nodes = new Map();
  const originalAppend = host.append.bind(host);
  host.append = (...nodes) => { nodes.forEach(node => { node.nodes = new Map(); }); originalAppend(...nodes); };
  vm.runInNewContext(fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/chat-markdown.js'), 'utf8'), context);
  vm.runInNewContext(fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/coach-report.js'), 'utf8'), context);
  vm.runInNewContext(source, context);
  const panel = host.children[0], el = name => panel.querySelector('#training-' + name);
  return { handlers, calls, portraits,charts,clock,app, panel, el, body:document.body, window, user, timerCount: () => timerCount, open: () => handlers['fc:open-training']({ detail: { saveId: 'save-a', name: '存档 A' } }) };
}
module.exports = { fixture };
if (require.main === module) (async () => {
  const t = fixture(); t.el('direction').value = 'SHOOTING'; t.el('tier').value = 'SHORT'; await t.open();
  assert.equal(t.panel.hidden, false);
  assert.equal(t.el('target-name').textContent,'球员一','target identity is separate from the change button');
  assert.ok(t.portraits.includes('GAME:FC26:PLAYER:123'));assert.equal(t.portraits.includes('p1'),false,'simulation IDs never become portrait identities');
  t.el('baselines-open').listeners.click();assert.equal(t.el('baselines-dialog').open,true);
  t.el('baselines-close').listeners.click();assert.equal(t.el('baselines-dialog').open,false);
  t.el('recommendations-open').listeners.click();assert.equal(t.el('recommendations-dialog').open,true);
  t.el('ability-tab').listeners.click();assert.equal(t.panel.dataset.trainingTab,'ability');assert.equal(t.panel.querySelector('.training-ability-pane').scrollCalls,1,'mobile navigation scrolls to content instead of hiding it');
  t.el('setup-tab').listeners.click();assert.equal(t.panel.dataset.trainingTab,'setup');
  assert.equal(t.el('direction-buttons').children.length, 5, 'training directions are directly selectable buttons');
  t.el('direction-buttons').children[1].listeners.click(); await new Promise(resolve => setImmediate(resolve));
  assert.ok(t.calls.some(c=>c.url.includes('direction=PASSING')));
  assert.equal(t.el('tier-buttons').children.length, 3);
  assert.ok(t.calls.some(c => c.url.includes('/me/lineup-saves/save-a/training/preview?')), JSON.stringify({calls:t.calls,status:t.el('status').textContent,player:t.el('player').value}));
  assert.match(t.el('preview').children[0].children[1].textContent, /— · 预计提升/);
  for (const tier of ['SHORT', 'MEDIUM', 'LONG']) {
    t.el('tier').value = tier;
    t.el('tier').listeners.change(); await new Promise(resolve => setImmediate(resolve));
    assert.ok(t.calls.some(c => c.url.includes('tier=' + tier)));
  }
  t.el('tier').value = 'SHORT'; t.el('tier').listeners.change(); await new Promise(resolve => setImmediate(resolve));
  const first = t.el('start').listeners.click(), second = t.el('start').listeners.click();
  await Promise.all([first, second]);
  assert.equal(t.calls.filter(c => c.options?.method === 'POST').length, 1);
  assert.equal(JSON.parse(t.calls.find(c => c.options?.method === 'POST').options.body).previewHash, 'hash1');
  t.user.id = 'bob'; t.handlers['fc:session']({ detail: { user: t.user } });
  assert.equal(t.panel.hidden, true);
  assert.equal(t.el('recommendations-dialog').open,false,'session switch dismisses old player information');
  assert.equal(t.el('start').disabled, true);
  const cancelled = fixture(); await cancelled.open(); cancelled.app.confirm = async () => false; await cancelled.el('start').listeners.click(); assert.equal(cancelled.calls.filter(c => c.options?.method === 'POST').length, 0);
  const unavailable = fixture(), original = unavailable.app.request;
  const reading=fixture();await reading.open();reading.el('abilities').textContent='旧球员能力';reading.app.request=()=>new Promise(()=>{});reading.el('player').listeners.change();assert.equal(reading.el('abilities').children[0].attributes['aria-label'],'载入球员能力');assert.equal(reading.el('baselines').children[0].attributes['aria-label'],'载入能力基线');reading.el('close').listeners.click();
  unavailable.app.request = url => url.includes('/training?') ? Promise.reject(new Error('history unavailable')) : original(url);
  await unavailable.open(); assert.equal(unavailable.el('start').disabled, true);
  const evidence = fixture(), evidenceRequest = evidence.app.request;
  evidence.app.request = url => url.includes('/recommendations') ? Promise.resolve({ data: { source: 'REAL_FIXED_PUBLICATION', recommendations: [{ direction: 'PASSING', reasonCode: 'ZERO_FPL_ASSISTS', knownCount: 3, total: 0 }], matches: [] } }) : evidenceRequest(url);
  await evidence.open(); assert.match(evidence.el('recommendations').children[0].children[1].textContent, /赛季助攻合计 0/);
  const completed = fixture(), completedRequest = completed.app.request;
  const countdown = fixture(), countdownRequest = countdown.app.request;
  countdown.app.request = url => url.includes('/training?') ? Promise.resolve({ data: [{ id:'active',status:'ACTIVE',direction:'PASSING',tier:'MEDIUM',finishesAt:Date.now()+3*86400000-1000 }] }) : countdownRequest(url);
  await countdown.open(); assert.match(countdown.el('history').children[0].children[0].children[1].textContent,/剩余 3 天 0 小时 0 分钟/,'rounded minutes carry into hours and days');
  assert.equal(countdown.el('target-state').textContent,'训练中');assert.equal(countdown.el('start').disabled,true);
  completed.app.request = url => url.includes('/training?') ? Promise.resolve({ data: [{ id: 'done', status: 'COMPLETED', direction: 'SHOOTING', tier: 'SHORT', finishesAt: Date.now(), actual: { finishing: { baselineKnown: true, gain: 1, value: 85 } } }] }) : completedRequest(url);
  await completed.open(); assert.match(completed.el('history').children[0].children.find(row=>row.children[0]?.textContent==='射门精度').children[1].textContent, /实际 \+1.*85/);
  const race = fixture(); await race.open(); const raceRequest = race.app.request, posts = [];
  race.app.request = (url, options) => options?.method === 'POST' ? new Promise(resolve => posts.push(resolve)) : raceRequest(url, options);
  const oldStart = race.el('start').listeners.click(); await new Promise(resolve => setImmediate(resolve));
  await race.open(); const newStart = race.el('start').listeners.click(); await new Promise(resolve => setImmediate(resolve));
  posts[0]({ data: {} }); await oldStart; assert.equal(race.el('player').disabled, true); assert.equal(race.el('start').disabled, true);
  posts[1]({ data: {} }); await newStart; assert.equal(race.el('player').disabled, false);
  race.el('close').listeners.click(); assert.equal(race.panel.hidden, true);
  const lost=fixture(),lostRequest=lost.app.request;let dropped=false;lost.app.request=async(url,options)=>{const r=await lostRequest(url,options);if(options?.method==='POST'&&!dropped){dropped=true;throw Error('response lost');}return r;};await lost.open();await lost.el('start').listeners.click();assert.equal(lost.el('start').disabled,true);assert.equal(lost.el('retry').hidden,false);await lost.el('retry').listeners.click();const writes=lost.calls.filter(c=>c.options?.method==='POST');assert.equal(writes.length,2);assert.equal(writes[0].url,writes[1].url);assert.equal(writes[0].options.body,writes[1].options.body);
  const late = fixture(); late.el('direction').value = 'SHOOTING'; late.el('tier').value = 'SHORT';
  let release; late.app.request = url => url.endsWith('/players') ? new Promise(resolve => { release = resolve; }) : Promise.reject(new Error('stale request must not continue'));
  const opening = late.open(); late.user.id = 'bob'; late.handlers['fc:session']({ detail: { user: late.user } });
  release({ data: [{ id: 'p1', name: '迟到球员' }] }); await opening;
  assert.equal(late.panel.hidden, true); assert.equal(late.timerCount(), 0);
  console.log('Training UI controls, unknown baseline, single flight and session isolation: PASS');
})().catch(error => { console.error(error); process.exitCode = 1; });
