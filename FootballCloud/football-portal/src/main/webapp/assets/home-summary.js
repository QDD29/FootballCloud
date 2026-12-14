// 用途：首页「射手榜 + 本赛季规模」。数据全部来自当前活动发布，异步填充，不阻塞首屏。
(() => {
  'use strict';
  const app = window.fcApp;
  if (!app) return;
  const listHost = document.getElementById('home-scorer-list');
  const seasonHost = document.getElementById('home-scorer-season');
  const factHost = document.getElementById('home-fact-grid');
  if (!listHost || !factHost) return;

  const COMPETITION = 'REAL:PL:COMP:PL';
  let started = false, revision = 0;

  const rows = data => (Array.isArray(data) ? data : data && Array.isArray(data.items) ? data.items : []);
  const count = response => {
    const meta = response && response.meta;
    if (meta && Number.isFinite(Number(meta.total))) return Number(meta.total);
    const data = response && response.data;
    if (data && Number.isFinite(Number(data.total))) return Number(data.total);
    return rows(data).length;
  };
  const text = value => (value === undefined || value === null || value === '' ? '—' : String(value));

  function make(tagName, className, content) {
    const element = document.createElement(tagName);
    if (className) element.className = className;
    if (content !== undefined) element.textContent = content;
    return element;
  }

  function hint(message) {
    listHost.replaceChildren(make('li', 'home-insight-hint', message));
  }

  function renderFacts(season, totals) {
    const cards = [
      ['比赛', totals.matches, '场'],
      ['球队', totals.teams, '支'],
      ['球员', totals.players, '名']
    ];
    factHost.replaceChildren();
    cards.forEach(([label, value, unit]) => {
      const cell = make('div', 'home-fact');
      const term = make('dt', '', label);
      const value_ = make('dd', 'home-fact-value');
      value_.append(make('strong', '', Number.isFinite(value) ? value.toLocaleString('zh-CN') : '—'), make('small', '', unit));
      cell.append(term, value_);
      factHost.append(cell);
    });
    const note = make('dd', 'home-fact-note', season ? `${season} 赛季 · 数据随活动发布更新` : '数据随活动发布更新');
    factHost.append(note);
  }

  function renderScorers(entries, names, teamNames, seasonName) {
    if (!entries.length) {
      hint('当前发布没有可用的射手数据。');
      return;
    }
    const top = Math.max(1, ...entries.map(entry => Number(entry.value) || 0));
    listHost.replaceChildren();
    entries.forEach((entry, index) => {
      const player = names[index] || {};
      const row = make('li', 'home-scorer');
      row.append(make('span', 'home-scorer-rank', String(entry.rank || index + 1)));
      if (window.fcMedia) {
        row.append(window.fcMedia.image('player', entry.playerId, player.name || '', 'home-scorer-portrait'));
      } else {
        row.append(make('span', 'home-scorer-portrait'));
      }
      const copy = make('div', 'home-scorer-copy');
      copy.append(make('strong', 'home-scorer-name', text(player.name)));
      const bar = make('span', 'home-scorer-bar');
      const fill = make('span', 'home-scorer-bar-fill');
      fill.style.width = `${Math.round((Number(entry.value) || 0) / top * 100)}%`;
      bar.append(fill);
      copy.append(bar);
      const clubId = ((player.memberships || [])[0] || {}).teamId;
      const club = teamNames.get(clubId) || (player.teamNames || [])[0];
      row.append(copy, make('span', 'home-scorer-team', text(club)), make('strong', 'home-scorer-value', `${entry.value} 球`));
      listHost.append(row);
    });
    if (seasonHost) seasonHost.textContent = seasonName || '';
  }

  async function load() {
    if (started) return;
    started = true;
    const ticket = ++revision;
    try {
      const response = await app.request(`/seasons?competitionId=${encodeURIComponent(COMPETITION)}&page=1&pageSize=5`);
      if (ticket !== revision) return;
      const season = rows(response.data)[0];
      if (!season) { hint('活动发布里还没有赛季数据。'); return; }
      const seasonId = encodeURIComponent(season.id);
      const boardRequest = app.request(`/leaderboards?seasonId=${seasonId}&metricDefinitionId=FPL_GOALS&page=1&pageSize=5`);
      const factsRequests = [
        app.request(`/matches?seasonId=${seasonId}&page=1&pageSize=1`),
        app.request(`/teams?seasonId=${seasonId}&page=1&pageSize=100`),
        app.request(`/players?seasonId=${seasonId}&page=1&pageSize=1`)
      ];
      const [board, facts] = await Promise.all([boardRequest, Promise.all(factsRequests.map(request => request.catch(() => null)))]);
      if (ticket !== revision) return;
      const entries = (board.data && board.data.entries) || [];
      const names = await Promise.all(entries.map(entry =>
        app.request(`/players/${encodeURIComponent(entry.playerId)}?seasonId=${seasonId}`)
          .then(result => result.data || {}).catch(() => ({}))
      ));
      if (ticket !== revision) return;
      const teamNames = new Map(rows(facts[1] && facts[1].data).map(team => [team.id, team.name]));
      renderScorers(entries, names, teamNames, season.name);
      renderFacts(season.name, {
        matches: facts[0] ? count(facts[0]) : '—',
        teams: facts[1] ? count(facts[1]) : '—',
        players: facts[2] ? count(facts[2]) : '—'
      });
    } catch (error) {
      if (ticket !== revision) return;
      hint('暂时读不到活动发布数据，请稍后重试。');
      if (seasonHost) seasonHost.textContent = '';
    }
  }

  window.addEventListener('fc:release', () => { started = false; load(); });
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', load, { once: true });
  else load();
})();
