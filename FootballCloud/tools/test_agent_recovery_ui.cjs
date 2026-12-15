const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const formatMoney = require('../football-portal/src/main/webapp/assets/money.js');
const source = fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/agent.js'), 'utf8');
class Element {
 constructor(tag, text = '') { this.tag = tag; this.textContent = text; this.children = []; this.handlers = {}; this.value = ''; this.hidden = false; this.selectedOptions = []; this.scrollHeight = this.scrollTop = this.clientHeight = 0; }
 append(...nodes) { this.children.push(...nodes); }
 replaceChildren(...nodes) { this.children = nodes; }
 add(option) { this.children.push(option); this.selectedOptions = [option]; }
 setAttribute() {} addEventListener(name, handler) { this.handlers[name] = handler; } focus() {}
 querySelectorAll(tag) { return this.children.flatMap(n => [ ...(n.tag === tag ? [n] : []), ...(n.querySelectorAll ? n.querySelectorAll(tag) : []) ]); }
}
const data = status => ({ id: 'agent-r', lineupId: 'save', title: 'test', status, stepsThisTurn: 0, messages: [{ role: 'user', sequence: 1, text: '预算300万，年薪20万' }], steps: [], evidence: [], requirements: { latestUserSequence: 1, summary: '原条件', unresolved: [], maxCashCommitment: '3000000', maxAnnualSalary: '200000', minIncome: '0' }, approval: null });
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b; }); return { promise, resolve, reject }; };
function fixture(options = {}) {
 const calls = [], events = [], buttons = [], listeners = {}; let route = async () => { throw Error('unconfigured route'); }; let n = 0;
 const context = { console, URLSearchParams, crypto: { randomUUID: () => 'stable-' + ++n }, Option: function(text, value) { this.textContent = text; this.value = value; }, CustomEvent: function(type, value) { this.type = type; this.detail = value.detail; },
  document: { createElement: tag => { const el = new Element(tag); if (tag === 'button') buttons.push(el); return el; }, createTextNode: text => new Element('text', text), body: new Element('body') },
  window: { ...(options.window || {}), addEventListener(name, fn) { (listeners[name] ||= []).push(fn); }, dispatchEvent: event => events.push(event), fcApp: { getSession: () => options.session || ({ user: { id: 'u' } }), failureMessage: error => error.message, request: async (path, options = {}) => { const call = { path, method: options.method || 'GET', body: options.body ? JSON.parse(options.body) : undefined }; calls.push(call); return { data: await route(call) }; }, navigate(...args) { events.push({type:'navigate',args}); } } }
 };
 context.window.fcApp.formatMoney = formatMoney;
 vm.createContext(context); vm.runInContext(source.replace(/\}\)\(\);\s*$/, 'window.testAgent = { openPlayer, launcher, state, root, workspace, messages, tradePanel, input, composer, saveSelect, historySelect, settingsPane, showSettings, open, render, pump, control, continueRun, recover, approve, createRun, api, fail, chooseCandidate, answerDirection, submitMessage, recruitmentCard, followup, taskPane, loadTasks, taskDetail, prepareTask, startPurchase, switchTasks, changeScope }; })();'), context);
 const t = context.window.testAgent; t.state.selected = 'save'; t.state.settings = { configured: true }; t.root.hidden = false;
 return { t, calls, events, buttons, emit: (name,event) => (listeners[name] || []).forEach(fn => fn(event)), setRoute: fn => { route = fn; } };
}
module.exports = { fixture, data, deferred };
if (require.main === module) (async () => {
 {
  const f=fixture();
  f.emit('fc:navigate',{detail:{view:'simulation'}});
  const run={...data('READY'),lineupId:'chosen',recruitment:{playerId:'player-42',playerName:'A',phase:'NEEDS_TERMS'}};
  f.setRoute(async c=>{
   if(c.path==='/agent/settings')return {configured:true};
   if(c.path==='/me/lineup-saves')return [{id:'save',saveManaged:true},{id:'chosen',saveManaged:true}];
   if(c.path==='/agent/runs')return run;
   if(c.path==='/agent/runs?lineupId=chosen')return [data('PAUSED'),run];
   if(c.path==='/agent/runs/agent-r')return run;
   if(c.path==='/agent/runs/agent-r/step')return {...run,status:'WAITING_INPUT'};
   throw Error('unexpected endpoint '+c.path);
  });
  await f.t.openPlayer('chosen','player-42');
  assert.equal(f.t.state.run.status,'WAITING_INPUT');
  assert.equal(f.t.state.selected,'chosen');
  assert.equal(f.t.state.run.recruitment.playerId,'player-42');
  assert.equal(f.calls.find(c=>c.path==='/agent/runs').body.marketPlayerId,'player-42');
  assert.equal(f.calls.filter(c=>c.method==='POST').length,2);
 }
 {
  const f=fixture();
  f.emit('fc:navigate',{detail:{view:'simulation'}});
  f.setRoute(async c=>c.path==='/agent/settings'?{configured:true}:[{id:'other',saveManaged:true}]);
  await f.t.openPlayer('missing','player-42');
  assert.equal(f.calls.some(c=>c.method==='POST'),false);
  assert.equal(f.t.state.selected,'');
 }

 {
  const f = fixture(); f.t.state.run = data('WAITING_CONFIRMATION'); f.setRoute(async c => { if (c.method === 'POST') throw Object.assign(Error('incomplete response'), { status: 200 }); return data('COMPLETED'); });
  await assert.rejects(f.t.approve('approval', 'confirm')); assert.equal(f.t.state.needsSync, true);
  await f.t.recover(); assert.equal(f.t.state.run.status, 'COMPLETED'); assert.equal(f.t.state.needsSync, false);
  assert.equal(f.calls.filter(c => c.method === 'POST').length, 1, 'recovery only reads; never retries settlement'); assert.ok(f.events.some(e => e.type === 'fc:agent-trade-updated'));
 }
 {
  const f = fixture(); f.t.state.run = data('PAUSED'); const old = deferred(); f.setRoute(c => c.path.endsWith('/resume') ? old.promise : Promise.resolve(data('MANUAL')));
  const pending = f.t.control('resume'); f.t.state.generation++; f.t.state.run = { ...data('COMPLETED'), id: 'agent-other' }; old.resolve(data('READY')); await pending;
  assert.equal(f.t.state.run.id, 'agent-other', 'late response must not replace another conversation');
 }
 {
  const f = fixture(); f.t.state.run = data('READY'); const call = deferred(); f.setRoute(c => c.path.endsWith('/step') ? call.promise : Promise.resolve(data('PAUSED')));
  const work = f.t.pump(); await new Promise(resolve => setImmediate(resolve)); await f.t.control('pause'); call.reject(Error('old request disconnected')); await work;
  assert.equal(f.t.state.run.status, 'PAUSED'); assert.equal(f.t.state.needsSync, false, 'a cancelled request must not poison the new state');
 }
 {
  const f = fixture(); f.t.state.run = data('PAUSED'); f.setRoute(async () => data('COMPLETED')); await f.t.continueRun();
  assert.equal(f.calls.length, 1); assert.equal(f.calls[0].method, 'GET', 'continue reads server truth before resuming');
 }
 {
  const f = fixture(); f.t.state.run = data('WAITING_INPUT'); f.t.input.value = '买入指定球员，预算300万'; let posted;
  f.setRoute(async c => { if (c.method === 'POST') { posted = c.body; throw Error('lost message response'); } return { ...data('READY'), messages: [{ role: 'user', text: posted.text, clientMessageId: posted.clientId, sequence: 2 }] }; });
  await f.t.composer.handlers.submit({ preventDefault() {} }); assert.ok(f.t.state.pendingMessage); await f.t.recover();
  assert.equal(f.t.state.pendingMessage, null); assert.equal(f.t.input.value, ''); assert.equal(f.calls.filter(c => c.method === 'POST').length, 1);
 }
 {
  const f = fixture(); let sent;
  f.setRoute(async c => { if (c.method === 'POST') { sent = c.body; throw Error('lost create response'); } return { ...data('WAITING_INPUT'), id: 'agent-' + sent.clientId }; });
  await assert.rejects(f.t.createRun()); await f.t.recover(); assert.equal(f.t.state.run.id, 'agent-' + sent.clientId); assert.equal(f.calls.filter(c => c.method === 'POST').length, 1); assert.equal(f.t.historySelect.value, f.t.state.run.id);
 }
 {
  const f = fixture(); f.t.state.run = data('WAITING_INPUT'); f.t.input.value = '保留原来的分期条件'; const ids = [];
  f.setRoute(async c => { if (c.method === 'POST') { ids.push(c.body.clientId); throw Error('request not delivered'); } return data('WAITING_INPUT'); });
  await f.t.composer.handlers.submit({ preventDefault() {} }); await new Promise(resolve => setImmediate(resolve)); await f.t.recover();
  assert.ok(f.t.state.pendingMessage); assert.equal(f.t.input.value, '保留原来的分期条件');
  await f.t.composer.handlers.submit({ preventDefault() {} }); await new Promise(resolve => setImmediate(resolve)); assert.equal(ids.length, 2); assert.equal(ids[0], ids[1], 'retry of an unacknowledged message uses the same ID');
 }
 {
  const f = fixture(); f.t.state.run = data('WAITING_CONFIRMATION'); f.t.state.needsSync = true; f.setRoute(async () => { throw Error('still offline'); });
  await assert.rejects(f.t.recover()); assert.equal(f.t.state.needsSync, true); await assert.rejects(f.t.approve('old', 'confirm')); assert.equal(f.calls.filter(c => c.method === 'POST').length, 0);
 }
 {
  const f = fixture(); f.t.state.run = data('WAITING_CONFIRMATION'); const lost = deferred(); f.setRoute(() => lost.promise);
  const action = f.t.approve('old-approval', 'confirm'); f.t.state.generation++; f.t.state.selected = 'another-save'; f.t.state.run = { ...data('WAITING_INPUT'), id: 'agent-other' }; lost.resolve(data('COMPLETED')); await action;
  assert.equal(f.t.state.run.id, 'agent-other'); assert.equal(f.events.length, 0, 'late settlement response must not refresh another save');
 }
 console.log('PASS: read-only recovery, unknown outcomes, retained message/create IDs, authoritative continue, pause fences and stale responses');
})().catch(error => { console.error(error); process.exitCode = 1; });
