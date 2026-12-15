const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const assets = path.join(__dirname,'../football-portal/src/main/webapp/assets');
const title = {nodeType:3, data:'足球云'};
const body = {nodeType:3, data:'球员分析'};
const selector = {addEventListener(_,callback) { this.change = callback; }};
const storage = new Map();
const sandbox = {
  window:{dispatchEvent(){}},
  document:{getElementById:()=>selector,documentElement:{},querySelector:()=>title,body},
  localStorage:{getItem:k=>storage.get(k),setItem:(k,v)=>storage.set(k,v)},
  CustomEvent:class {}, MutationObserver:class { observe(){} disconnect(){} }
};
for(const file of ['locales.js','language.js']) {
  vm.runInNewContext(fs.readFileSync(path.join(assets,file),'utf8'),sandbox);
}
const change = lang => {selector.value = lang;selector.change();};
const translate = sandbox.window.fcLanguage.translate;
assert.equal(body.data,'球员分析');
change('en');
assert.equal(storage.get('fc-language'),'en');
assert.equal(title.data,'Football Cloud');
assert.equal(body.data,'Player analysis');
assert.equal(translate('第 15 轮'),'Gameweek 15');
assert.equal(translate('FC 26 能力'),'FC 26 ratings');
assert.equal(translate('交易 Agent'),'Transfer Assistant');
assert.equal(translate('助教Agent'),'Assistant Coach');
assert.equal(translate('训练助理'),'Assistant Coach');
assert.equal(translate('交给交易 Agent'),'Hand over to Transfer Assistant');
assert.equal(translate('0 : 0'),'0 : 0');
assert.equal(translate('Erling Haaland'),'Erling Haaland');
body.data='球员比较';
change('zh-TW');
assert.equal(body.data,'球員比較');
assert.equal(title.data,'足球雲');
change('zh-CN');
assert.equal(body.data,'球员比较');
assert.equal(title.data,'足球云');
console.log('PASS portal language preference, switching, dynamic labels and original values');
