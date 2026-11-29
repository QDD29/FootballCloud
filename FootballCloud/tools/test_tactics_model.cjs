const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/tactics-model.js'), 'utf8');

function load() {
  const sandbox = { window: {}, console };
  vm.createContext(sandbox);
  vm.runInContext(source, sandbox);
  return sandbox.window.fcTacticsModel;
}

const model = load();

function attributes(overrides = {}) {
  const base = { overallrating: 75, potential: 80, acceleration: 70, sprintspeed: 70, agility: 70, balance: 70, reactions: 70, composure: 70,
    finishing: 65, shotpower: 70, longshots: 60, volleys: 55, shortpassing: 70, longpassing: 68, vision: 68, crossing: 65,
    ballcontrol: 70, dribbling: 68, interceptions: 65, defensiveawareness: 65, standingtackle: 65, slidingtackle: 62,
    stamina: 72, strength: 70, jumping: 68, aggression: 65, gkdiving: 20, gkhandling: 20, gkkicking: 20, gkreflexes: 20, gkpositioning: 20 };
  return { ...base, ...overrides };
}

function player(id, position, overrides = {}, extra = {}) {
  return { id, name: id, primaryPosition: position, secondaryPositions: [], attributes: attributes(overrides), ...extra };
}

// 4-2-3-1 形状的标准阵容
const balanced = [
  player('GK1', 'GK', { gkdiving: 82, gkhandling: 80, gkkicking: 74, gkreflexes: 81, gkpositioning: 79, overallrating: 80 }),
  player('LB1', 'LB'), player('CB1', 'CB'), player('CB2', 'CB'), player('RB1', 'RB'),
  player('DM1', 'CDM'), player('DM2', 'CDM'),
  player('LW1', 'LW'), player('AM1', 'CAM'), player('RW1', 'RW'),
  player('ST1', 'ST'),
  player('ST2', 'ST'), player('CB3', 'CB'), player('CM1', 'CM'), player('CM2', 'CM'),
  player('WF1', 'RW'), player('FB1', 'LB'), player('GK2', 'GK'), player('DM3', 'CDM'), player('AM2', 'CAM')
];

{
  const result = model.evaluate(balanced);
  assert.equal(result.systems.length, 5, '五套体系都要参与评分');
  assert.equal(result.counts.squad, 20);
  assert.equal(result.counts.rated, 20);
  for (const system of result.systems) {
    assert.equal(system.slots.length, 11, `${system.id} 必须有 11 个位置`);
    assert.ok(system.score >= 1 && system.score <= 100, `${system.id} 分数越界`);
    assert.ok(system.quality >= 1 && system.quality <= 99);
    const ids = system.slots.filter(slot => slot.player).map(slot => slot.player.id);
    assert.equal(new Set(ids).size, ids.length, `${system.id} 不能把同一名球员放进两个位置`);
    assert.ok(system.slots.every(slot => slot.fit >= 0 && slot.fit <= 99));
  }
  const sorted = result.systems.map(system => system.score);
  assert.deepEqual(sorted, sorted.slice().sort((a, b) => b - a), '体系按分数降序');
  assert.equal(result.best, result.systems[0].id);
}

{
  // 位置全对时，4-2-3-1 的门将与四后卫应当落在正确的人身上
  const system = model.evaluate(balanced).systems.find(item => item.id === '4-2-3-1');
  const keeper = system.slots.find(slot => slot.key === 'gk');
  assert.equal(keeper.player.id, 'GK1', '门将位置给综合最好的门将');
  assert.ok(keeper.familiarity === 1);
  const backFour = system.slots.filter(slot => ['lb', 'lcb', 'rcb', 'rb'].includes(slot.key));
  assert.equal(backFour.filter(slot => slot.familiarity === 1).length, 4, '四后卫都是首选位置');
  assert.equal(system.notes.some(note => /没有可用球员/.test(note.text)), false);
}

{
  // 没有边锋、但有三个中后卫和一堆中场的阵容，应该更适配三中卫体系
  const backThree = [
    player('GK1', 'GK', { gkdiving: 80, gkhandling: 80, gkkicking: 70, gkreflexes: 80, gkpositioning: 80, overallrating: 79 }),
    player('CB1', 'CB'), player('CB2', 'CB'), player('CB3', 'CB'),
    player('LB1', 'LB'), player('RB1', 'RB'), player('DM1', 'CDM'), player('CM1', 'CM'), player('CM2', 'CM'),
    player('ST1', 'ST'), player('ST2', 'ST'),
    player('AM1', 'CAM'), player('GK2', 'GK'), player('CB4', 'CB'),
    player('CM3', 'CM'), player('CM4', 'CM'), player('ST3', 'ST'), player('LB2', 'LB'), player('RB2', 'RB'), player('DM2', 'CDM')
  ];
  const result = model.evaluate(backThree);
  const three = result.systems.find(system => system.id === '3-5-2');
  const four = result.systems.find(system => system.id === '4-2-3-1');
  assert.ok(three.slots.every(slot => slot.familiarity === 1), '三中卫体系里所有人都在首选位置');
  assert.ok(four.slots.some(slot => slot.familiarity < 0.9), '没有边锋时，四后卫体系必须有人客串边路');
  assert.ok(three.quality >= four.quality, `三中卫体系的首发质量不应低于四后卫：${three.quality} vs ${four.quality}`);
  assert.equal(three.slots.filter(slot => slot.family === 'CB' && slot.familiarity === 1).length, 3, '三中卫各归其位');
}

{
  // 位置错配要打折：把中后卫放到边后卫上
  const centreBack = player('CBX', 'CB');
  const fb = { family: 'FB', side: 'L' };
  const cb = { family: 'CB', side: 'C' };
  assert.equal(model.familiarity(centreBack, cb), 1);
  const asFullBack = model.familiarity(centreBack, fb);
  assert.ok(asFullBack > 0.5 && asFullBack < 1, `中后卫客串边后卫要打折，实际 ${asFullBack}`);
  const striker = player('STX', 'ST');
  assert.ok(model.familiarity(striker, { family: 'GK', side: 'C' }) < 0.2, '非门将守门几乎不适格');
}

{
  // 缺属性的人不参与评分，但要如实报告
  const partial = [player('GK1', 'GK', { gkdiving: 80, gkhandling: 80, gkkicking: 70, gkreflexes: 80, gkpositioning: 80 }), { id: 'EMPTY', name: 'EMPTY', primaryPosition: 'ST', secondaryPositions: [], attributes: {} }];
  const result = model.evaluate(partial);
  assert.equal(result.counts.rated, 1, '没有属性的人不计入评分');
  assert.equal(result.counts.unrated, 1);
  assert.ok(result.systems.every(system => system.notes.some(note => /没有可用球员/.test(note.text))), '缺人要写进结论');
}

{
  // 现实表现只修正适格分，不改变位置判断
  const squad = [
    player('ST1', 'ST', { finishing: 80, shotpower: 80, overallrating: 78 }, { real: { appearances: 30, timePlayed: 2600, goals: 18, assists: 5 } }),
    player('ST2', 'ST', { finishing: 80, shotpower: 80, overallrating: 78 }, { real: { appearances: 4, timePlayed: 260, goals: 0, assists: 0 } }),
    player('GK1', 'GK', { gkdiving: 80, gkhandling: 80, gkkicking: 70, gkreflexes: 80, gkpositioning: 80 }, { real: { appearances: 28, timePlayed: 2520, goals: 0, assists: 0 } })
  ];
  const result = model.evaluate(squad);
  const system = result.systems.find(item => item.id === '4-4-2');
  const starters = system.slots.filter(slot => slot.family === 'ST' && slot.player);
  const hot = starters.find(slot => slot.player.id === 'ST1');
  const cold = starters.find(slot => slot.player.id === 'ST2');
  assert.ok(hot && cold, '两名前锋都要进入首发');
  assert.ok(hot.fit > cold.fit, `有产出且出场稳定的人适格分应更高：${hot.fit} vs ${cold.fit}`);
  assert.ok(hot.form && hot.form.per90 > cold.form.per90);
}

{
  // 空阵容不能抛异常
  const empty = model.evaluate([]);
  assert.equal(empty.best, null);
  assert.ok(empty.systems.every(system => system.score >= 1 && system.slots.every(slot => slot.player === null)));
}

console.log('tactics model ok');
