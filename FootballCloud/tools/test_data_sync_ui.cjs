'use strict';
const assert = require('node:assert/strict'), fs = require('node:fs'), vm = require('node:vm'), path = require('node:path');
class Node {
  constructor() { this.children = []; this.nodes = new Map(); this.listeners = {}; this.hidden = false; this.disabled = false; this.checked = false; this.value = ''; this.classList = { toggle() {} }; this.elements = new Proxy({}, { get: (object, key) => object[key] ||= new Node() }); }
  querySelector(selector) { if (!this.nodes.has(selector)) this.nodes.set(selector, new Node()); return this.nodes.get(selector); }
  append(...children) { this.children.push(...children); } prepend(...children) { this.children.unshift(...children); }
  insertBefore(child) { this.children.unshift(child); } replaceChildren(...children) { this.children = children; }
  addEventListener(name, fn) { this.listeners[name] = fn; } setAttribute() {} showModal() { this.open = true; } close() { this.open = false; }
}
function fixture() {
  const nodes = new Map(), handlers = {}, calls = [], user = { id: 'admin', role: 'ADMIN' }, body = new Node();
  const document = { body, createElement: () => new Node(), querySelector(selector) { if (!nodes.has(selector)) nodes.set(selector, new Node()); return nodes.get(selector); } }; document.querySelector('#admin-view').hidden = true;
  const snapshot = { enabled: true, autoPublish: true, times: '04:00', timeZone: 'Asia/Shanghai', reviewMinutes: 10, version: 7, activeVersion: 4, source: '英超官方 FPL', runs: [{ id: 'run', status: 'READY', version: 3 }], overrideCount: 0 };
  const app = { getSession: () => ({ user }), confirm: async () => true, failureMessage: e => e.message, refreshRelease: async () => {}, request: async (url, options) => { calls.push({ url, options }); return { data: snapshot }; } };
  const window = { fcApp: app, addEventListener: (name, fn) => { handlers[name] = fn; } };
  let source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/data-sync.js'), 'utf8'); source = source.replace(/\}\)\(\);\s*$/, 'window.syncTest={refreshAdmin,refreshPublic,action};})();');
  vm.runInNewContext(source, { window, document, Date, URLSearchParams, JSON, FormData: class {} });
  return { app, window, user, snapshot, handlers, calls, admin: document.querySelector('#admin-view').children[0], dialog: body.children[0] };
}
(async () => {
  const f = fixture(); await f.window.syncTest.refreshAdmin();
  assert.equal(f.admin.querySelector('#sync-settings').elements.times.value, '04:00');
  assert.equal(f.admin.querySelector('#sync-runs').children.length, 1);
  await f.window.syncTest.action(f.snapshot.runs[0], 'publish');
  const write = f.calls.find(c => c.url.endsWith('/publish')); assert.ok(write);
  assert.deepEqual(JSON.parse(write.options.body), { expectedVersion: 3, activeVersion: 4 });
  const regular = fixture(); regular.user.role = 'USER'; await regular.window.syncTest.refreshAdmin(); assert.equal(regular.calls.length, 0);
  regular.dialog.showModal(); await regular.window.syncTest.refreshPublic(); assert.equal(regular.calls[0].url, '/data-status'); assert.ok(regular.dialog.children[1].children.length > 0);
  const late = fixture(); let release; late.app.request = () => new Promise(resolve => { release = resolve; }); const pending = late.window.syncTest.refreshAdmin();
  late.user.role = 'USER'; late.handlers['fc:session'](); release({ data: late.snapshot }); await pending;
  assert.equal(late.admin.querySelector('#sync-runs').children.length, 0, 'late administrator result cannot repopulate signed-out view');
  console.log('PASS data freshness for all users, administrator versioned actions and stale-session isolation');
})().catch(error => { console.error(error); process.exitCode = 1; });
