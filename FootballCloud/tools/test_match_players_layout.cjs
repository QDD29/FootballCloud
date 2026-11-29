// 比赛详情里的逐场记录：两队分栏、队内再分首发与替补，不再跨队分页。
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/real.js'), 'utf8');
function section(start, end) {
  const a = source.indexOf(start), b = source.indexOf(end, a);
  assert.ok(a >= 0 && b > a, `Missing source section: ${start}`);
  return source.slice(a, b);
}
const production = section('  function node(', '  const previewRawFields')
  + section('  function detailSection(', '  function metricText(')
  + section('  // 逐场记录按两支球队分栏', '  function showDetail(');

class Element {
  constructor(tag = 'div') { this.tagName = String(tag).toUpperCase(); this.children = []; this.listeners = {}; this.className = ''; this._text = ''; this.title = ''; }
  get classList() {
    const self = this;
    const parts = () => self.className.split(/\s+/).filter(Boolean);
    return {
      add(...names) { self.className = [...new Set([...parts(), ...names])].join(' '); },
      remove(...names) { self.className = parts().filter(name => !names.includes(name)).join(' '); },
      contains(name) { return parts().includes(name); }
    };
  }
  append(...children) { children.forEach(child => { if (child) { child.parentElement = this; this.children.push(child); } }); }
  get textContent() { return this._text + this.children.map(child => child.textContent || '').join(''); }
  set textContent(value) { this._text = String(value); this.children = []; }
  addEventListener(name, handler) { (this.listeners[name] ||= []).push(handler); }
  findAll(predicate, found = []) { this.children.forEach(child => { if (predicate(child)) found.push(child); child.findAll(predicate, found); }); return found; }
  byTag(tag) { return this.findAll(child => child.tagName === String(tag).toUpperCase()); }
  byClass(name) { return this.findAll(child => child.classList.contains(name)); }
}

function build() {
  const opened = [];
  const context = {
    console,
    document: { createElement: tag => new Element(tag) },
    display: (value, fallback = '') => value === null || value === undefined || value === '' ? fallback : String(value),
    teamName: id => ({ home: '主队联', away: '客队城' })[id] || id,
    playerName: id => `球员${id}`,
    media: () => new Element('img'),
    showPlayer: id => opened.push(id),
    metricText: (value, unit = '') => value === null || value === undefined ? '-' : `${Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })}${unit}`
  };
  vm.createContext(context);
  vm.runInContext(production, context);
  return { context, opened };
}

function records(team, prefix, count, starterCount) {
  return Array.from({ length: count }, (_, index) => ({
    playerId: `${prefix}${index + 1}`, matchTeamId: team,
    starts: index < starterCount ? 1 : 0,
    minutes: index < starterCount ? 90 - index : (index < count - 3 ? 20 : 0),
    goals: index === 0 ? 2 : 0, fplAssists: index === 3 ? 1 : 0, yellowCards: index === 5 ? 1 : 0, redCards: 0
  }));
}

(() => {
  const { context, opened } = build();
  const players = [...records('home', 'h', 36, 11), ...records('away', 'a', 36, 11)];
  const section = context.matchPlayers(players, 'season', 'home', 'away', 'pub');

  assert.match(section.byTag('h4')[0].textContent, /球员逐场记录 · 72 条/);
  const sides = section.byClass('real-match-side');
  assert.equal(sides.length, 2, '两队各占一栏');
  assert.match(sides[0].textContent, /主队联/);
  assert.match(sides[1].textContent, /客队城/);
  assert.equal(section.byClass('real-local-pager').length, 0, '不再出现翻页器');

  sides.forEach(side => {
    const starterList = side.children.find(child => child.classList.contains('real-match-squad'));
    assert.equal(starterList.byClass('real-match-player').length, 11, '首发 11 人直接列出');
    assert.match(side.textContent, /首发 11/);
    const bench = side.byClass('real-match-bench')[0];
    assert.ok(bench, '替补单独折叠');
    assert.match(bench.children[0].textContent, /替补 25 人/);
    assert.match(bench.children[0].textContent, /含未出场 3 人/);
    assert.equal(bench.byClass('real-match-player').length, 25);
    assert.equal(side.byClass('is-unused').length, 3, '未出场球员要做标记');
  });

  // 事件与分钟口径：首发行显示分钟，未出场行写未出场。
  const first = sides[0].byClass('real-match-player')[0];
  assert.match(first.textContent, /90′/);
  assert.match(first.textContent, /进球 2/);
  const unused = sides[0].byClass('is-unused')[0];
  assert.match(unused.textContent, /未出场/);
  first.listeners.click[0]();
  assert.deepEqual(opened, ['h1'], '点行打开该球员资料');
})();

// --- 没有首发标记时退回按出场时间取前 11，并在口径里说明 ---
(() => {
  const { context, opened } = build();
  const players = records('home', 'x', 16, 11).map(item => ({ ...item, starts: null }));
  const section = context.matchPlayers(players, 'season', 'home', 'away', 'pub');
  const side = section.byClass('real-match-side')[0];
  const starterList = side.children.find(child => child.classList.contains('real-match-squad'));
  assert.equal(starterList.byClass('real-match-player').length, 11, '推断首发仍是 11 人');
  assert.match(section.textContent, /来源没有首发标记/);
  side.byClass('real-match-player')[0].listeners.click[0]();
  assert.equal(opened.length, 1, '点球员仍然能打开资料');
  assert.equal(section.byClass('real-match-side').length, 1, '只有有记录的一方出栏');
})();

// --- 归属待核对的行单独成栏，不混进主客队 ---
(() => {
  const { context } = build();
  const section = context.matchPlayers([
    { playerId: 'p1', matchTeamId: 'home', starts: 1, minutes: 90 },
    { playerId: 'p2', matchTeamId: null, starts: 1, minutes: 90 }
  ], 'season', 'home', 'away', 'pub');
  const sides = section.byClass('real-match-side');
  assert.equal(sides.length, 2);
  assert.match(sides[1].textContent, /归属待核对/);
  assert.equal(context.matchPlayers([], 'season', 'home', 'away', 'pub').textContent.includes('没有逐场球员记录'), true, '空数据要有说明');
})();

console.log('match players layout: ok');
