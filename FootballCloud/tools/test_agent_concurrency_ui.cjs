const assert = require('node:assert/strict');
const { fixture, data, deferred } = require('./test_agent_recovery_ui.cjs');
const flush = () => new Promise(resolve => setImmediate(resolve));
const saveB = () => ({ ...data('PAUSED'), id: 'agent-b', lineupId: 'save-b' });
(async () => {
 {
  const f = fixture(); f.t.state.run = data('WAITING_CONFIRMATION'); f.t.historySelect.value = 'agent-old'; const old = deferred();
  f.setRoute(c => c.path === '/agent/runs/agent-old' ? old.promise : Promise.resolve(c.path.includes('?lineupId=save-b') ? [{ id: 'agent-b', status: 'PAUSED' }] : saveB()));
  f.t.historySelect.handlers.change(); await flush(); f.t.saveSelect.value = 'save-b'; f.t.saveSelect.handlers.change(); await flush(); await flush(); old.resolve(data('WAITING_CONFIRMATION')); await flush();
  assert.equal(f.t.state.selected, 'save-b'); assert.equal(f.t.state.run.id, 'agent-b', 'late history response must not put another save in the current view');
 }
 {
  const f = fixture(); f.t.state.run = data('PAUSED'); const read = deferred(); f.setRoute(c => c.method === 'GET' ? read.promise : Promise.resolve(saveB()));
  const continuing = f.t.continueRun(); f.t.state.selected = 'save-b'; f.t.state.run = saveB(); f.t.state.generation++; read.resolve(data('PAUSED')); await continuing;
  assert.equal(f.calls.filter(c => c.method === 'POST').length, 0, 'continuation for A must never resume B after a save switch');
 }
 {
  const f = fixture(); f.t.state.run = data('WAITING_CONFIRMATION'); const pending = deferred(); f.setRoute(() => pending.promise);
  const first = f.t.approve('same-card', 'confirm'); const second = f.t.approve('same-card', 'confirm'); assert.equal(f.calls.length, 1, 'repeated confirm is one local request'); pending.resolve(data('COMPLETED')); await Promise.all([first, second]); assert.equal(f.t.state.run.status, 'COMPLETED');
 }
 {
  const f = fixture(); f.t.state.run = data('RUNNING'); const pause = deferred();
  f.setRoute(c => c.path.endsWith('/pause') ? pause.promise : Promise.resolve(c.path.includes('?lineupId=save-b') ? [{ id: 'agent-b', status: 'PAUSED' }] : saveB()));
  f.t.saveSelect.value = 'save-b'; f.t.saveSelect.handlers.change(); await flush();
  assert.equal(f.t.state.run, null, 'old confirmation and input scope clear immediately while pausing old work'); assert.equal(f.t.state.selected, 'save-b'); pause.resolve(data('PAUSED')); await flush(); await flush(); assert.equal(f.t.state.run.lineupId, 'save-b');
 }
 {
  const channels = []; class Channel { constructor() { channels.push(this); } postMessage(message) { for (const peer of channels) if (peer !== this && peer.onmessage) peer.onmessage({ data: message }); } }
  const a = fixture({ window: { BroadcastChannel: Channel } }), b = fixture({ window: { BroadcastChannel: Channel } });
  a.t.state.run = data('WAITING_CONFIRMATION'); b.t.state.run = data('WAITING_CONFIRMATION'); a.setRoute(async () => data('COMPLETED')); b.setRoute(async () => data('COMPLETED'));
  await a.t.approve('shared', 'confirm'); await flush(); await flush(); assert.equal(b.t.state.run.status, 'COMPLETED', 'another tab must learn the committed server state'); assert.equal(b.calls.filter(c => c.method === 'POST').length, 0);
 }
 {
  const f = fixture(); f.t.state.run = data('RUNNING'); const pause = deferred(); f.setRoute(c => c.path.endsWith('/pause') ? pause.promise : Promise.resolve(saveB()));
  const creating = f.t.createRun(); f.t.state.generation++; f.t.state.selected = 'save-b'; f.t.state.run = saveB(); pause.resolve(data('PAUSED')); await creating;
  assert.equal(f.calls.filter(c => c.path === '/agent/runs').length, 0, 'create requested in A cannot create a conversation in B');
 }
 {
  const f = fixture(); f.t.state.run = null; f.t.input.value = '仅操作A'; const create = deferred(); f.setRoute(() => create.promise);
  f.t.composer.handlers.submit({ preventDefault() {} }); await flush(); f.t.state.selected = 'save-b'; f.t.state.run = saveB(); f.t.state.generation++; create.resolve({ ...data('WAITING_INPUT'), id: 'agent-created' }); await flush();
  assert.equal(f.calls.filter(c => c.path.endsWith('/messages')).length, 0, 'an auto-created message must never be sent to the new context');
 }
 {
  const f = fixture(); f.t.state.run = { ...data('WAITING_CONFIRMATION'), lineupId: 'wrong-save' }; f.setRoute(async () => data('COMPLETED')); await assert.rejects(f.t.approve('wrong', 'confirm')); assert.equal(f.calls.length, 0);
 }
 {
  const f = fixture(); f.t.state.run = data('WAITING_CONFIRMATION'); f.t.state.run.approval = { id: 'card-seen' }; f.t.input.value = '确认成交'; f.setRoute(async () => data('COMPLETED'));
  f.t.composer.handlers.submit({ preventDefault() {} }); await flush(); assert.equal(f.calls.find(c => c.path.endsWith('/messages')).body.approvalId, 'card-seen', 'text confirmation binds the displayed card');
 }
 {
  const f = fixture(); f.t.state.run = data('RUNNING'); const pause = deferred(); f.setRoute(c => c.method === 'POST' ? pause.promise : Promise.resolve(data('PAUSED')));
  const old = f.t.control('pause'); f.t.state.generation++; pause.resolve(data('PAUSED')); await old; await flush(); await flush();
  assert.equal(f.t.state.run.status, 'PAUSED', 'returning to the same conversation must reconcile a late pause result');
 }
 {
  const channels = []; class Channel { constructor() { channels.push(this); } postMessage(message) { for (const peer of channels) if (peer !== this && peer.onmessage) peer.onmessage({ data: message }); } }
  const a = fixture({ window: { BroadcastChannel: Channel } }), b = fixture({ window: { BroadcastChannel: Channel } }); a.t.state.run = data('WAITING_INPUT'); b.t.state.run = data('WAITING_INPUT');
  channels[0].postMessage({owner:'another-user',lineupId:'save',runId:'agent-r'}); channels[0].postMessage({owner:'u',lineupId:'another-save',runId:'agent-r'}); await flush(); assert.equal(b.calls.length, 0, 'other users and saves do not trigger refreshes');
 }
 console.log('PASS: save/history races, captured continuation, repeated confirm single flight and cross-tab authoritative sync');
})().catch(error => { console.error(error); process.exitCode = 1; });
