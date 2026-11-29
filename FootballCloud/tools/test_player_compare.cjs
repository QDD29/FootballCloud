// 报价规则说明与队内同位置对照：只跑纯计算部分，DOM 渲染由浏览器负责。
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/simulation.js'), 'utf8');
function section(start, end) {
  const a = source.indexOf(start), b = source.indexOf(end, a);
  assert.ok(a >= 0 && b > a, `Missing source section: ${start}`);
  return source.slice(a, b);
}
const production = section('  function explicitFreeAgent(', '  function playerName(')
  + section('  function selectedClubId()', '  function renderClubs(')
  + section('  const SQUAD_GROUPS = [', '  function structureCell(')
  + section('  function quoteBlockReason(', '  function showPlayerDetail(');

function fixture() {
  const state = { user: { id: 'user' }, scenario: { id: 'scene' }, saveLoading: false, scenarioLoading: false,
    selectedSave: { id: 'save', saveManaged: true, actingClub: 'club-a', teamName: '我的球队', slots: [] },
    clubNames: new Map([['club-b', '对手联队']]), roster: [] };
  const context = { state, console, Number, String, Set, Map, Array,
    array: value => Array.isArray(value) ? value : [],
    document: { createElement: () => ({}) } };
  vm.createContext(context); vm.runInContext(production, context);
  return { context, state };
}

const cases = (() => {
  const t = fixture();
  const {
    quoteBlockReason, squadPeers
  } = t.context;
  return { t, quoteBlockReason, squadPeers };
})();

// --- 报价规则：每一种挡住按钮的情况都要给出具体缺口 ---
{
  const { t, quoteBlockReason } = cases;
  const mappable = { id: 'p1', owningClub: 'club-b', availability: 'AVAILABLE', positions: ['CB'] };
  t.state.user = null;
  assert.equal(quoteBlockReason(mappable), '登录后才能起草报价。', '未登录要说明登录');
  t.state.user = { id: 'user' }; t.state.scenario = null;
  assert.equal(quoteBlockReason(mappable), '先在「我的工作台」选择一份模拟场景。', '无场景要指向工作台');
  t.state.scenario = { id: 'scene' }; t.state.selectedSave = null;
  assert.equal(quoteBlockReason(mappable), '先在交易台选择一份已启用的阵容方案。', '无方案要指向交易台');
  t.state.selectedSave = { id: 'save', saveManaged: true, actingClub: 'club-a', slots: [] };
  assert.equal(quoteBlockReason({ id: 'p2', owningClub: 'club-a', availability: 'AVAILABLE' }), '他已经在你的球队里，不需要报价。');
  assert.equal(quoteBlockReason({ id: 'p3', contractStatus: 'FREE_AGENT', owningClub: null, availability: 'FREE_AGENT' }), '', '自由球员可以直接报价');
  assert.equal(quoteBlockReason({ id: 'p4', owningClub: null, availability: 'UNKNOWN' }), '他还没有归属球队，等归属核对后再报价。');
  assert.equal(quoteBlockReason({ id: 'p5', owningClub: 'club-b', availability: 'UNAVAILABLE' }), '对手联队没有把他挂牌，不能直接报价。');
  assert.equal(quoteBlockReason(mappable), '', '挂牌球员应当可以报价');
  assert.equal(quoteBlockReason(null), '这名球员在场景里没有身份，暂时不能报价。');
}

// --- 队内同位置：排名、首发对比、边界 ---
{
  const { t, squadPeers } = cases;
  t.state.roster = [
    { id: 'starter', name: '首发中卫', position: 'CB', simulatedAttributes: { overallrating: 84 }, squadRole: 'STARTER' },
    { id: 'backup', name: '替补中卫', position: 'CB', simulatedAttributes: { overallrating: 78 }, squadRole: 'ROTATION' },
    { id: 'third', name: '第三中卫', position: 'CB', simulatedAttributes: { overallrating: 72 } },
    { id: 'striker', name: '前锋', position: 'ST', simulatedAttributes: { overallrating: 88 } }
  ];
  t.state.selectedSave.slots = [
    { slot: 'lcb', playerId: 'starter', starter: true },
    { slot: 'rst', playerId: 'striker', starter: true },
    { slot: 'bench1', playerId: 'backup', starter: false }
  ];
  const peers = squadPeers({ id: 'backup', name: '替补中卫', position: 'CB', overall: 78 });
  assert.ok(peers, '同位置人数足够时应给出对照');
  assert.equal(peers.label, '后卫');
  assert.equal(peers.total, 3, '只统计同位置且有能力值的球员');
  assert.equal(peers.rank, 2, '84 在前后，78 排第二');
  assert.equal(peers.starter.id, 'starter');
  assert.ok(peers.selfRow, '队内球员要能认出自己');
  assert.equal(peers.own, 78);

  const outsider = squadPeers({ id: 'market', name: '市场球员', primaryPosition: 'CB', gameAttributes: { overallrating: 90 } });
  assert.equal(outsider.rank, 1, '比队内所有人都强时排第一');
  assert.equal(outsider.selfRow, null, '外部球员不属于队内名单');
  assert.equal(outsider.starter.id, 'starter', '外部球员仍要和队内首发比较');

  assert.equal(squadPeers({ id: 'unknown', position: 'XX' }), null, '位置不明不做对照');
  assert.equal(squadPeers({ id: 'noattr', position: 'CB' }), null, '没有能力值不做对照');
  t.state.roster = t.state.roster.filter(row => row.id === 'starter');
  assert.equal(squadPeers({ id: 'other', position: 'CB', overall: 70 }), null, '同位置不足两人不做对照');
  t.state.selectedSave = null;
  assert.equal(squadPeers({ id: 'other', position: 'CB', overall: 70 }), null, '没有方案不做对照');
}

console.log('player compare: ok');
