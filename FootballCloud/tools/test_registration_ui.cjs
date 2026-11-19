const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/registration.js'), 'utf8');
function fixture(handler) {
  class Node {
    constructor() { this.value = ''; this.hidden = false; this.disabled = false; this.textContent = ''; this.events = {}; this.attributes = {}; this.classList = { toggle() {} }; this.fields = {}; }
    addEventListener(type, fn) { this.events[type] = fn; }
    setAttribute(name, value) { this.attributes[name] = value; }
    querySelector(selector) { return this.fields[selector]; }
    reset() { Object.values(this.fields).forEach(n => { n.value = ''; }); }
    focus() { this.focused = true; }
  }
  const ids = {}, calls = [], events = {};
  for (const id of ['registration-form','login-form','registration-status','login-status','registration-open','registration-back','auth-title','auth-description']) ids[id] = new Node();
  for (const form of ['registration-form','login-form']) for (const name of ['username','password','confirmPassword']) ids[form].fields[`input[name="${name}"]`] = new Node();
  ids['registration-form'].fields['button[type="submit"]'] = new Node(); ids['registration-form'].hidden = true;
  const context = { document: { getElementById: id => ids[id] }, window: { fcApp: { request: async (url, options = {}) => { calls.push({url,options}); return handler ? handler(url, options) : { meta: {csrfToken:'anonymous-token'}, data: {registered:true} }; } }, addEventListener: (name, fn) => { events[name] = fn; } }, FormData: class { constructor(form) { this.form = form; } get(name) { return this.form.fields[`input[name="${name}"]`].value; } } };
  vm.runInNewContext(source, context);
  const field = (name, form = 'registration-form') => ids[form].fields[`input[name="${name}"]`];
  const fill = (password = 'fixture-password', confirmation = password) => { field('username').value = 'Example_User'; field('password').value = password; field('confirmPassword').value = confirmation; };
  return { ids, calls, events, field, fill, open: () => ids['registration-open'].events.click(), submit: () => ids['registration-form'].events.submit({preventDefault(){}}) };
}
module.exports = { fixture };
if (require.main === module) (async () => {
  let t = fixture(); t.open(); assert.equal(t.ids['login-form'].hidden, true); assert.equal(t.ids['registration-form'].hidden, false);
  t.fill('short'); await t.submit(); assert.equal(t.calls.length, 0);
  t.fill('fixture-password', 'different-password'); await t.submit(); assert.equal(t.calls.length, 0);
  t.fill(' fixture-password'); await t.submit(); assert.equal(t.calls.length, 0);
  t.fill(); t.field('username').value = 'bad name'; await t.submit(); assert.equal(t.calls.length, 0);
  t.fill(); await t.submit(); assert.deepEqual(t.calls.map(c=>c.url), ['/registration','/registration']);
  assert.equal(t.calls[1].options.headers['X-CSRF-Token'], 'anonymous-token'); assert.equal(t.calls[1].options.method, 'POST');
  assert.deepEqual(Object.keys(JSON.parse(t.calls[1].options.body)).sort(), ['confirmPassword','password','username']);
  assert.equal(t.ids['registration-form'].hidden, true); assert.equal(t.ids['login-form'].hidden, false); assert.equal(t.field('username','login-form').value, 'Example_User');
  assert.equal(t.field('password').value, ''); assert.equal(t.field('password','login-form').value, ''); assert.match(t.ids['login-status'].textContent, /注册成功/);
  t = fixture((url, options) => { if (options.method) throw new Error('该用户名已被使用'); return {meta:{csrfToken:'token'}}; }); t.open(); t.fill(); await t.submit();
  assert.equal(t.ids['registration-form'].hidden,false); assert.match(t.ids['registration-status'].textContent,/已被使用/); assert.equal(t.field('password').value,''); assert.equal(t.field('username').value,'Example_User');
  t = fixture(() => ({meta:{}})); t.open(); t.fill(); await t.submit(); assert.equal(t.calls.length,1); assert.match(t.ids['registration-status'].textContent,/刷新/);
  let release; t = fixture(() => new Promise(resolve=>{release=resolve;})); t.open(); t.fill(); const pending=t.submit(); await t.submit(); assert.equal(t.calls.length,1);
  t.ids['registration-back'].events.click(); assert.equal(t.ids['registration-form'].hidden,false);
  t.events['fc:session']({detail:{user:{id:'signed-in-elsewhere'}}}); release({meta:{csrfToken:'token'}}); await pending; assert.equal(t.calls.length,1,'a late bootstrap must not submit under a different login');
  assert.equal(t.ids['registration-form'].hidden,true); assert.equal(t.field('password').value,'');
  console.log('registration UI: validation, safe payload, CSRF, duplicate/retry, double submit and session races passed');
})().catch(error => { console.error(error); process.exitCode = 1; });
