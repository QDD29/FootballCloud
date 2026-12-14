const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const assets = path.join(__dirname, '../football-portal/src/main/webapp/assets');
const window = {};
vm.runInNewContext(fs.readFileSync(path.join(assets, 'tactics-model.js'), 'utf8'), { window });
const model = window.fcTacticsModel;
const attrs = Object.fromEntries(Object.values(model.GROUPS).flatMap(group => group.codes.map(code => [code, 78])));
const players = 'GK CB CB LB RB CDM CM CM CAM LW RW ST ST GK'.split(' ').map((position, i) =>
  ({ id: 'id-' + i, primaryPosition: position, attributes: attrs }));
const empty = model.evaluate([{ id: 'unknown', attributes: { finishing: null } }]);
assert.equal(empty.counts.rated, 0);
assert.equal(empty.best, null);
const result = model.evaluate(players);
assert.equal(result.systems.length, 5);
assert.equal(result.best, result.systems[0].id);
for (const system of result.systems) {
  assert.equal(system.slots.length, 11);
  const ids = system.slots.filter(slot => slot.player).map(slot => slot.player.id);
  assert.equal(new Set(ids).size, ids.length);
  assert.ok(system.score > 0 && system.score <= 100);
}
const chart = require(path.join(assets, 'ability-chart.js'));
const inputs = { axes: ['a','b','c'].map(code => ({code})), focusRange:true,
  series:[{values:{a:77,b:76,c:79}},{values:{a:78,b:77,c:80}}] };
const previous = chart.model(inputs);
const focused = chart.model({...inputs, trainingScale:true});
assert.ok(focused.max-focused.min < previous.max-previous.min);
assert.deepEqual(focused.series, previous.series);
for (const low of [0, 12, 57, 94, 98]) {
  const m = chart.model({...inputs,trainingScale:true,series:[{values:{a:low,b:low+2,c:null}}]});
  assert.ok(m.min>=0 && m.max<=100 && m.min<=low && m.max>=low+2);
  assert.equal(m.series[0].closed,false);
}
console.log('PASS: five formation scores, unique assignments, missing values and focused training range');
