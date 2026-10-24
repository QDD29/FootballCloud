const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/app.js'), 'utf8');
const collect = source.slice(source.indexOf('  function collectGameRanges()'), source.indexOf('  function addGameRange()'));
function row(code, min, max) { return { querySelector(s) { return { value: s === 'select' ? code : s.includes('min') ? min : max }; } }; }
const ranges = { document: { querySelectorAll: () => [] } };
vm.createContext(ranges); vm.runInContext(collect, ranges);
function values(rows) { ranges.document.querySelectorAll = () => rows; return JSON.parse(JSON.stringify(ranges.collectGameRanges())); }
assert.deepEqual(values([row('', '', '')]), []);
assert.deepEqual(values([row('acceleration', '70', '90'), row('stamina', '', '85')]), [{code:'acceleration',min:70,max:90},{code:'stamina',min:0,max:85}]);
for (const input of [[row('stamina','90','70')], [row('','20','')], [row('stamina','','')], [row('stamina','0','101')], [row('stamina','NaN','90')], [row('stamina','60','90'),row('stamina','70','80')]]) assert.throws(() => values(input));
const preview = source.slice(source.indexOf('  let previewSerial = 0;'), source.indexOf('  function initializeGameTools()'));
const pending = [], nodes = new Map();
const dialog = { open: false, showModal() { this.open = true; } };
let renders = 0;
const content = { replaceChildren() { renders++; } };
const context = { state:{snapshotId:'s'}, document:{activeElement:{}},
 $: s => s === '#game-preview' ? dialog : s === '#game-preview-content' ? content : {},
 node: () => ({}), playerName:p=>p.name, identifier:p=>p.gamePlayerId,
 buildQuery:o=>new URLSearchParams(o).toString(), failureMessage:e=>e.message,
 api: () => new Promise((resolve,reject)=>pending.push({resolve,reject})) };
vm.createContext(context);vm.runInContext(preview,context);
(async () => {
 const old = context.previewAbility({gamePlayerId:'a',name:'A'});
 const latest = context.previewAbility({gamePlayerId:'b',name:'B'});
 pending[0].resolve({data:{}});await old;
 assert.equal(renders,2,'stale preview must not replace newer loading state');
 pending[1].reject(new Error('offline'));await latest;
 assert.equal(renders,3,'current error is visible with retry');
 const closed=context.previewAbility({gamePlayerId:'c',name:'C'});dialog.open=false;
 pending[2].resolve({data:{}});await closed;
 assert.equal(renders,4,'closed preview must not render late response');
 console.log('PASS: combined range bounds, missing/duplicate/invalid conditions, stale preview and close races');
})().catch(e=>{console.error(e);process.exitCode=1;});
