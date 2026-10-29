'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/training.js'), 'utf8');
class Node {
  constructor(tag = 'div') { this.tagName = tag; this.children = []; this.listeners = {}; this.value = ''; this.disabled = false; this.hidden = false; this.textContent = ''; this.classList = { toggle() {} }; }
  append(...nodes) { this.children.push(...nodes); if (this.tagName === 'select' && !this.value && nodes.length) this.value = nodes[0].value; }
  replaceChildren(...nodes) { this.children = nodes; if (this.tagName === 'select') this.value = nodes[0]?.value || ''; }
  addEventListener(name, fn) { this.listeners[name] = fn; }
  scrollIntoView() {}
  querySelector(selector) { if (!this.nodes.has(selector)) this.nodes.set(selector, new Node(selector.endsWith('player') || selector.endsWith('direction') || selector.endsWith('tier') ? 'select' : 'div')); return this.nodes.get(selector); }
}
function fixture() {
  const handlers = {}, calls = [], host = new Node(), now = Date.now(), user = { id: 'alice' }; let timerCount = 0;
  const app = { getSession: () => ({ user }), failureMessage: e => e.message, request: async (url, options) => {
    calls.push({ url, options });
    if (url.endsWith('/players')) return { data: [{ id: 'p1', name: '球员一' }] };
    if (url.includes('/preview?')) return { data: { playerId: 'p1', direction: 'SHOOTING', tier: 'SHORT', previewHash: 'hash1', finishesAt: now + 86400000, attributes: { finishing: { baselineKnown: false, plannedGain: 1 } } } };
    if (url.includes('/recommendations')) return { data: { source: 'UNAVAILABLE', recommendations: [], matches: [] } };
    if (url.includes('/complete')) return { data: {} };
    if (options?.method === 'POST') return { data: { id: 'training-1' } };
    return { data: [] };
  } };
  const window = { fcApp: app, addEventListener: (name, fn) => { handlers[name] = fn; }, crypto: { randomUUID: () => 'key-1' } };
  const document = { querySelector: () => host, createElement: tag => new Node(tag) };
  const context = { window, document, setInterval: () => ++timerCount, clearInterval() {}, Date, URLSearchParams, console };
  host.nodes = new Map();
  const originalAppend = host.append.bind(host);
  host.append = (...nodes) => { nodes.forEach(node => { node.nodes = new Map(); }); originalAppend(...nodes); };
  vm.runInNewContext(source, context);
  const panel = host.children[0], el = name => panel.querySelector('#training-' + name);
  return { handlers, calls, app, panel, el, user, timerCount: () => timerCount, open: () => handlers['fc:open-training']({ detail: { saveId: 'save-a', name: '存档 A' } }) };
}
(async () => {
  const t = fixture(); t.el('direction').value = 'SHOOTING'; t.el('tier').value = 'SHORT'; await t.open();
  assert.equal(t.panel.hidden, false);
  assert.ok(t.calls.some(c => c.url.includes('/me/lineup-saves/save-a/training/preview?')), JSON.stringify({calls:t.calls,status:t.el('status').textContent,player:t.el('player').value}));
  assert.match(t.el('preview').children[0].children[1].textContent, /原始值未知/);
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
  assert.equal(t.el('start').disabled, true);
  const late = fixture(); late.el('direction').value = 'SHOOTING'; late.el('tier').value = 'SHORT';
  let release; late.app.request = url => url.endsWith('/players') ? new Promise(resolve => { release = resolve; }) : Promise.reject(new Error('stale request must not continue'));
  const opening = late.open(); late.user.id = 'bob'; late.handlers['fc:session']({ detail: { user: late.user } });
  release({ data: [{ id: 'p1', name: '迟到球员' }] }); await opening;
  assert.equal(late.panel.hidden, true); assert.equal(late.timerCount(), 0);
  console.log('Training UI controls, unknown baseline, single flight and session isolation: PASS');
})().catch(error => { console.error(error); process.exitCode = 1; });
