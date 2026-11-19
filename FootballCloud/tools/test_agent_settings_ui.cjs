const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/agent.js'), 'utf8');
const start = source.indexOf(' async function showSettings()'), end = source.indexOf(" root.addEventListener('keydown'", start);
assert.ok(start >= 0 && end > start);
class Element {
 constructor(tag, text) { this.tag = tag; this.textContent = text || ''; this.children = []; this.value = ''; this.handlers = {}; this.hidden = false; }
 append(...nodes) { this.children.push(...nodes); }
 replaceChildren(...nodes) { this.children = nodes; }
 add(option) { this.children.push(option); }
 addEventListener(event, handler) { this.handlers[event] = handler; }
 reportValidity() { return true; }
}
(async () => {
 const nodes = [], buttons = [], requests = [], state = {}, settingsPane = new Element('form');
 const saved = { configured: true, provider: 'DEEPSEEK', modelName: 'saved-model', baseUrl: 'https://api.deepseek.com', version: 3, maxSteps: 24, webEnabled: true,
  providers: [{ id: 'DEEPSEEK', name: 'DeepSeek', baseUrl: 'https://api.deepseek.com', suggestedModel: 'deepseek-flash', webSearch: true }, { id: 'COMPATIBLE', name: '自定义', baseUrl: '', customUrl: true }] };
 const sandbox = { state, settingsPane, workspace: new Element(), taskPane: new Element(), scope: new Element(), messages: new Element(), composer: new Element(), render() {},
  app: { getSession: () => ({ user: { id: 'user' } }) },
  Option: function(label, value) { this.label = label; this.value = value; },
  el: (tag, text) => { const node = new Element(tag, text); nodes.push(node); return node; },
  button: (text, fn) => { const node = new Element('button', text); node.run = fn; buttons.push(node); return node; },
  attempt: async fn => fn(),
  api: async (route, method = 'GET', body) => { requests.push({ route, method, body }); return route === '/settings/models' ? {items:[{id:'available-model',label:'Available'}]} : route === '/settings/test' ? { connected: true, reply: '连接成功' } : method === 'PUT' ? { ...saved, version: 4 } : saved; }
 };
 const guardStart=source.indexOf(' function passwordRequired()'),guardEnd=source.indexOf('\n function passwordError()',guardStart);assert.ok(guardStart>=0&&guardEnd>guardStart);
 vm.createContext(sandbox); vm.runInContext(source.slice(guardStart,guardEnd)+source.slice(start, end), sandbox); await sandbox.showSettings();
 const labels = settingsPane.children.filter(n => n.tag === 'label');
 const field = title => labels.find(n => n.textContent === title).children[0];
 field('API Key').value='catalog-fixture';await buttons.find(b=>b.textContent==='获取可用模型').run();assert.equal(requests.at(-1).route,'/settings/models');assert.equal(requests.at(-1).body.apiKey,'catalog-fixture');assert.equal(requests.at(-1).body.modelName,undefined,'model discovery does not require a model');const choices=field('供应商模型列表');choices.value='available-model';choices.handlers.change();assert.equal(field('模型名称').value,'available-model');field('API Key').handlers.input();assert.equal(choices.disabled,true,'changed key invalidates previous catalog');
 field('模型名称').value = 'current-draft-model'; field('API Key').value = 'new-draft-fixture-key';
 await buttons.find(b => b.textContent === '测试当前配置').run();
 const test = requests.at(-1); assert.equal(test.route, '/settings/test'); assert.equal(test.body.apiKey, 'new-draft-fixture-key'); assert.equal(test.body.modelName, 'current-draft-model');
 assert.equal(requests.filter(r => r.method === 'PUT').length, 0, 'Testing must not overwrite saved settings');
 assert.equal(field('API Key').value, 'new-draft-fixture-key', 'Draft key remains available for explicit save');
 settingsPane.onsubmit({ preventDefault() {} }); await new Promise(resolve => setImmediate(resolve));
 const update = requests.find(r => r.method === 'PUT'); assert.equal(update.body.apiKey, 'new-draft-fixture-key'); assert.equal(update.body.expectedVersion, 3); assert.equal(field('API Key').value, '');
 await buttons.find(b => b.textContent === '测试当前配置').run(); assert.equal(requests.at(-1).body.apiKey, '', 'Blank key means use saved key at the same endpoint');
 console.log('PASS: connection test uses current model/key, does not save implicitly, explicit save clears key input');
})().catch(error => { console.error(error); process.exitCode = 1; });
