// 用途：加载英超比赛、球队和球员数据，维护检索及详情。
(() => {
  'use strict';
  const app = window.fcApp, coach = window.fcCoachFormatter;
  const matchMetric = name => ("fpl_" + name).toUpperCase();
  if (!app) return;
  const $ = (selector, root = document) => root.querySelector(selector);
  const els = {
    competition: $('#real-competition'), season: $('#real-season'), stage: $('#real-stage'), keyword: $('#real-keyword'),
    status: $('#real-status'), refresh: $('#real-refresh'), apply: $('#real-apply'), teamFilter: $('#real-team-filter'), date: $('#real-date'), gameweek: $('#real-gameweek'), calendarToggle: $('#real-calendar-toggle'), rankingType: $('#real-ranking-type'), rankingField: $('#real-ranking-type-field'),
    dataStatus: $('#real-data-status'), content: $('#real-data-content'), title: $('#real-panel-title'), kicker: $('#real-panel-kicker'), count: $('#real-result-count'),
    pageLabel: $('#real-page-label'), previous: $('#real-previous'), next: $('#real-next'), detail: $('#real-record-detail')
  };
  const state = { competitions: [], seasons: [], stages: [], tab: 'home', page: 1, total: 0, pageSize: 20, loaded: false, serial: 0, detailSerial: 0, releaseId: app.getRelease() && app.getRelease().releaseId || null, releaseRevision: 0, releaseRefreshInProgress: 0,
    teamNames: new Map(), playerNames: new Map(), playerTeams: new Map(), playerDirectoryPromise: null, calendarMode: false, calendarMonth: '', calendarMatches: null, calendarKey: '', structureSerial: 0, openingRecord: false, requestedMetric: null, rankingHighlights: [] };
  let searchTimer;
  const tabTitles = { home: ['赛季概览', '英超赛季'], competitions: ['赛事目录', '赛事'], matches: ['比赛赛程', '比赛'], standings: ['积分榜', '球队排名'], teams: ['球队目录', '球队'], players: ['球员目录', '球员'], leaderboards: ['指标榜单', '球员排名'] };
  const metricOptions = [
    ['PL_GOAL_ASSISTS', '助攻 · 英超归档'], [matchMetric('goals'), '进球'], [matchMetric('assists'), '助攻 · 逐场'],
    [matchMetric('minutes'), '出场分钟'], [matchMetric('starts'), '首发'], [matchMetric('yellow_cards'), '黄牌'],
    [matchMetric('red_cards'), '红牌'], [matchMetric('saves'), '扑救'], [matchMetric('clean_sheets'), '零封']
  ];
  function display(value, fallback = '未提供') {
    if (value === null || value === undefined || value === '') return fallback;
    const labels = { AVAILABLE: '已收录', NOT_PROVIDED: '暂无数据', UNAVAILABLE: '暂不可用', PARTIAL: '部分数据', PENDING_REVIEW: '待核对', NOT_APPLICABLE: '不适用', SOURCE_GROUPING: '来源快照关联', SEASON_ASSOCIATION: '赛季归档关联', MATCH_APPEARANCE: '实际比赛出场', SEASON_ROSTER: '赛季收录名单' };
    return labels[value] || coach.text(value);
  }
  function node(tag, className, value) { const element = document.createElement(tag); if (className) element.className = className; if (value !== undefined) element.textContent = display(value, ''); return element; }
  function named(tag, className, value) { const element = node(tag, className, value); element.title = display(value, ''); return element; }
  function sourceDisclosure(title, ...content) { const details = node('details', 'real-stat-sources'); details.append(node('summary', '', title), ...content); return details; }
  const previewRawFields = {
    expectedGoals: 'expected_goals', expectedAssists: 'expected_assists', expectedGoalInvolvements: 'expected_goal_involvements',
    expectedGoalsConceded: 'expected_goals_conceded', goalsConceded: 'goals_conceded', penaltiesSaved: 'penalties_saved',
    penaltiesMissed: 'penalties_missed', totalPoints: 'total_points', bonus: 'bonus', bps: 'bps',
    clearancesBlocksInterceptions: 'clearances_blocks_interceptions', recoveries: 'recoveries', tackles: 'tackles', defensiveContribution: 'defensive_contribution'
  };
  function previewNumber(value) { return value === null || value === undefined || value === '' || !Number.isFinite(Number(value)) ? null : Number(value); }
  function playerMetricField(label, value, metric, context, missing = '暂无数据') {
    const field = detailField(label, value == null ? missing : metricText(value));
    if (!window.fcMetricPreview) return field;
    const archived = metric.startsWith('pl');
    const references = { goals: ['expectedGoals', '预期进球 (xG)'], expectedGoals: ['goals', '实际进球'], fplAssists: ['expectedAssists', '预期助攻 (xA)'], expectedAssists: ['fplAssists', '助攻 · 逐场'], goalsConceded: ['expectedGoalsConceded', '预期失球 xGC'], expectedGoalsConceded: ['goalsConceded', '失球 · 逐场'] };
    const reference = references[metric];
    const read = (row, code) => code === 'appearancesMinutesPositive' ? (previewNumber(row.minutes) === null ? null : Number(row.minutes) > 0 ? 1 : 0) : previewNumber(previewRawFields[code] ? (row.rawFields || {})[previewRawFields[code]] : row[code]);
    const rows = archived ? [] : [...(context.statistics.playerMatches || [])].sort((a, b) => String(a.kickoffUtc || '').localeCompare(String(b.kickoffUtc || '')) || Number(a.gameweek || 0) - Number(b.gameweek || 0));
    const series = rows.map((row, index) => ({ label: row.gameweek ? `第 ${row.gameweek} 轮` : `记录 ${index + 1}`, date: row.kickoffUtc || '', minutes: previewNumber(row.minutes), value: read(row, metric), reference: reference ? read(row, reference[0]) : null }));
    window.fcMetricPreview.attach(field, { domain: 'REAL', playerId: context.id, name: context.name, version: context.version, seasonId: context.seasonId,
      catalogPublicationId: context.catalogPublicationId, position: context.position, metric, label, value: previewNumber(value), source: archived ? 'PL_R4' : matchMetric('r2'), series, referenceLabel: reference && reference[1] });
    return field;
  }
  function action(label, className, handler) { const button = node('button', className, label); button.type = 'button'; button.addEventListener('click', handler); return button; }
  function pageCount(total, size) { return Math.max(1, Math.ceil(Number(total || 0) / size)); }
  function validPage(value, total, size) {
    const text = String(value).trim();
    if (!/^\d+$/.test(text)) return null;
    const page = Number(text);
    return Number.isSafeInteger(page) && page >= 1 && page <= pageCount(total, size) ? page : null;
  }
  function pageJump(label, navigate) {
    const pages = node('nav', 'real-page-jump coach-pages');
    pages.setAttribute('aria-label', label);
    pages.update = (page,total,size) => coach.pager(pages,page,pageCount(total,size),navigate);
    return pages;
  }
  function localPager(label, navigate) {
    const pager = node('div', 'real-local-pager'); const text = node('span'); let current = 1;
    const previous = action('‹ 上页', 'pager-button', () => navigate(current - 1));
    const next = action('下页 ›', 'pager-button', () => navigate(current + 1));
    const jump = pageJump(label, navigate); pager.append(text, previous, next, jump);
    pager.update = (page, total, size) => { current = page; const pages = pageCount(total, size); text.textContent = `第 ${page} / ${pages} 页 · ${total} 条`; previous.disabled = page <= 1; next.disabled = page >= pages; jump.update(page, total, size); };
    return pager;
  }
  function mountDirectoryControls() {
    const footer = els.pageLabel.closest('.directory-footer');
    const jump = pageJump('目录跳转页码', page => { state.page = page; loadCurrentTab(); });
    footer.append(jump); els.pageJump = jump;
    const sortField = node('label', 'filter-field real-player-sort'); sortField.append(node('span', '', '球员排序'));
    const sort = node('select'); sort.id = 'real-player-sort';
    [['name', '姓名'], ['team', '所属球队'], ['goals', '赛季进球'], ['fplAssists', '赛季助攻 · 逐场'], ['minutes', '上场分钟'], ['appearances', '出场次数'], ['starts', '首发'], ['yellowCards', '黄牌'], ['redCards', '红牌'], ['saves', '扑救'], ['fplCleanSheets', '零封 · 逐场']].forEach(([value, title]) => sort.add(new Option(title, value)));
    sortField.append(sort);
    const orderField = node('label', 'filter-field real-player-sort'); orderField.append(node('span', '', '排序方向'));
    const order = node('select'); order.id = 'real-player-order'; order.add(new Option('从小到大 / A → Z', 'asc')); order.add(new Option('从大到小 / Z → A', 'desc')); orderField.append(order);
    const filters = els.keyword.closest('.real-filters'); filters.append(sortField, orderField);
    const actions = node('div', 'real-filter-actions'); actions.append(els.apply, els.refresh); filters.append(actions);
    const help = node('p', 'real-search-help sr-only'); help.id = 'real-search-help'; filters.after(help); els.keyword.setAttribute('aria-describedby', help.id);
    els.sort = sort; els.order = order; els.sortFields = [sortField, orderField]; els.searchHelp = help;
    sort.addEventListener('change', () => { if (!['name', 'team'].includes(sort.value)) order.value = 'desc'; state.page = 1; loadCurrentTab(); });
    order.addEventListener('change', () => { state.page = 1; loadCurrentTab(); });
  }
  function updateDirectoryPager() {
    const paginated = !['home', 'standings', 'competitions'].includes(state.tab) && !(state.tab === 'matches' && state.calendarMode);
    const pages = pageCount(state.total, state.pageSize);
    els.pageLabel.textContent = !paginated ? state.tab === 'home' ? '赛季概览' : state.tab === 'matches' ? '月历视图' : `共 ${state.total} 条` : `第 ${state.page} / ${pages} 页`;
    els.previous.disabled = !paginated || state.page <= 1; els.next.disabled = !paginated || state.page >= pages || !state.total;
    els.pageJump.hidden = !paginated; els.pageJump.update(state.page, state.total, state.pageSize);
  }
  function media(kind, id, name, className) {
    const image = id && window.fcMedia && window.fcMedia.image(kind, id, name, className);
    if (image instanceof HTMLElement) return image;
    const fallback = node('span', `${className || ''} real-media-fallback`, (name || '?').slice(0, 1).toUpperCase());
    fallback.setAttribute('aria-label', name || `${kind} image unavailable`);
    return fallback;
  }
  function hasMedia(kind, id) { return Boolean(id && window.fcMedia && window.fcMedia.url(kind, id)); }
  function hasScore(match) {
    return (match.finished || match.provisional === true || match.rawFields?.finished_provisional === true)
      && match.homeGoals != null && match.awayGoals != null;
  }
  function matchStatus(match) {
    if (match.finished) return '完场';
    if (hasScore(match)) return '暂定完场';
    return match.rawFields?.started ? '进行中' : '待开赛';
  }
  function scoreText(match) { return hasScore(match) ? `${match.homeGoals} : ${match.awayGoals}` : '- : -'; }
  function favoriteButton(type, subjectId, version, label = '♡ 收藏') {
    return action(label, 'real-glass-button real-favorite-button', () => window.dispatchEvent(new CustomEvent('fc:add-favorite', { detail: { type, subjectId, ...(version ? { version } : {}) } })));
  }
  function seasonLabel() { return (els.season.selectedOptions[0] && els.season.selectedOptions[0].textContent || '已发布赛季').split(' · ')[0]; }
  function teamName(id) { return state.teamNames.get(id) || display(id, '—'); }
  function playerName(id) { return state.playerNames.get(id) || display(id, '—'); }
  function teamLink(id, seasonId, className, fallbackName) {
    if (!id) return node('span', 'real-team-link-empty', '—');
    const label = fallbackName || teamName(id);
    const button = action('', className || 'real-team-link', () => showTeam(id, seasonId));
    button.title = `查看 ${label} 球队`;
    button.append(media('team', id, label, 'real-team-link-crest'), named('span', 'real-team-link-name', label));
    return button;
  }
  function playerTeamCell(playerId, seasonId) {
    const td = document.createElement('td'); td.className = 'real-leader-team';
    const team = state.playerTeams.get(playerId);
    td.append(teamLink(team && team.id, seasonId, 'real-team-link real-leader-team-link', team && team.name));
    return td;
  }
  // 赛程一律按 UTC 呈现，但压成一行「08/15 周六 19:00」，避免原来「19:00」和「UTC」被挤成两行。
  function kickoff(value) { if (!value) return '时间未提供'; const date = new Date(value); if (Number.isNaN(date.getTime())) return value; const parts = new Intl.DateTimeFormat('zh-CN', { timeZone: 'UTC', month: '2-digit', day: '2-digit', weekday: 'short', hour: '2-digit', minute: '2-digit', hour12: false }).formatToParts(date); const part = type => (parts.find(item => item.type === type) || {}).value || ''; return `${part('month')}/${part('day')} ${part('weekday')} ${part('hour')}:${part('minute')}`; }
  function items(data) { if (Array.isArray(data)) return data; if (data && Array.isArray(data.items)) return data.items; return []; }
  function metaTotal(response, fallback) { return Number(response.meta && response.meta.total !== undefined ? response.meta.total : fallback); }
  function setStatus(message, error = false) { els.dataStatus.textContent = message; els.dataStatus.hidden = !message; els.dataStatus.classList.toggle('error', error); }
  function setLoading() {
    setStatus('');
    els.content.replaceChildren(node('div','coach-data-skeleton'));
    els.previous.disabled = true; els.next.disabled = true;
    if (els.pageJump) els.pageJump.inert = true;
    if (window.fcMotion) { els.content.setAttribute('aria-busy', 'true'); els.content.inert = true; }

  }
  function cell(value, className) { const td = document.createElement('td'); if (className) td.className = className; td.textContent = display(value); return td; }
  function addLinkCell(row, label, onClick) { const td = document.createElement('td'); const button = document.createElement('button'); button.className = 'data-link'; button.type = 'button'; button.textContent = display(label); button.addEventListener('click', onClick); td.append(button); row.append(td); }
  function renderTable(headers, records, fillRow, className = 'real-data-table') {
    const wrap = document.createElement('div'); wrap.className = 'table-scroll';
    const table = document.createElement('table'); table.className = `data-table ${className}`;
    const thead = document.createElement('thead'); const header = document.createElement('tr');
    headers.forEach(title => { const th = document.createElement('th'); th.scope = 'col'; th.textContent = title; header.append(th); });
    thead.append(header); table.append(thead);
    const tbody = document.createElement('tbody');
    records.forEach(record => { const row = document.createElement('tr'); fillRow(row, record); tbody.append(row); });
    if (!records.length) { const row = document.createElement('tr'); const td = document.createElement('td'); td.colSpan = headers.length; td.textContent = '当前版本没有可显示的记录。'; row.append(td); tbody.append(row); }
    table.append(tbody); wrap.append(table); els.content.replaceChildren(wrap);
  }
  function scoreStage(match, compact = false) {
    const stage = node('section', `real-score-stage${compact ? ' compact' : ''}`);
    const meta = node('div', 'real-score-meta', `第 ${display(match.sourceGameweek, '-')} 轮 · ${kickoff(match.kickoffUtc)}`);
    const home = node('div', 'real-score-club');
    home.append(media('team', match.homeTeamId, teamName(match.homeTeamId), 'real-score-crest'), named('strong', '', teamName(match.homeTeamId)));
    const center = node('div', 'real-score-center');
    center.append(node('span', 'real-score-state', matchStatus(match)), node('strong', 'real-score-number', scoreText(match)));
    const away = node('div', 'real-score-club');
    away.append(media('team', match.awayTeamId, teamName(match.awayTeamId), 'real-score-crest'), named('strong', '', teamName(match.awayTeamId)));
    const body = node('div', 'real-score-body'); body.append(home, center, away); stage.append(meta, body);
    return stage;
  }
  function fixtureLine(match) {
    const row = action('', 'real-fixture-line', event => showMatch(match.id, undefined, event.currentTarget));
    const date = node('span', 'real-fixture-date', kickoff(match.kickoffUtc));
    const teams = node('span', 'real-fixture-teams');
    const home = node('span', 'real-fixture-club');
    home.append(media('team', match.homeTeamId, teamName(match.homeTeamId), 'real-fixture-crest'), named('span', 'real-fixture-club-name', teamName(match.homeTeamId)));
    const away = node('span', 'real-fixture-club away');
    away.append(media('team', match.awayTeamId, teamName(match.awayTeamId), 'real-fixture-crest'), named('span', 'real-fixture-club-name', teamName(match.awayTeamId)));
    const finished = hasScore(match);
    if (finished) {
      if (match.homeGoals > match.awayGoals) home.classList.add('is-winner');
      else if (match.awayGoals > match.homeGoals) away.classList.add('is-winner');
      else { home.classList.add('is-draw'); away.classList.add('is-draw'); }
    }
    teams.append(home, node('strong', 'real-fixture-result' + (finished ? ' is-decided' : ''), scoreText(match)), away);
    row.title = '查看比赛详情';
    const meta = node('span','coach-fixture-meta');
    meta.append(date,node('span','coach-fixture-state',matchStatus(match)));
    row.append(meta, teams, node('span', 'real-fixture-chevron', '›'));
    return row;
  }
  function standingLine(entry) {
    const row = action('', 'real-standing-line', () => showTeam(entry.teamId, els.season.value));
    row.append(node('strong', 'real-standing-rank', entry.rank), media('team', entry.teamId, teamName(entry.teamId), 'real-standing-crest'), named('span', 'real-standing-name', teamName(entry.teamId)), node('span', 'real-standing-played', `${entry.played} 场`), node('span', 'real-standing-difference', `${entry.goalDifference > 0 ? '+' : ''}${entry.goalDifference}`), node('strong', 'real-standing-points', entry.points));
    return row;
  }
  async function loadHome(serial, filters) {
    const [matchesResponse, standingsResult, leadersResult] = await Promise.all([
      request(`/matches?${baseQuery({ ...filters, page: 1, pageSize: 12 })}`),
      request(`/standings?${baseQuery(filters)}`).then(response => ({ response })).catch(error => ({ error })),
      request(`/leaderboards?${baseQuery({ seasonId: filters.seasonId, metricDefinitionId: matchMetric('goals'), page: 1, pageSize: 2 })}`).then(response => ({ response })).catch(error => ({ error }))
    ]);
    if (serial !== state.serial) return;
    const standingsResponse = standingsResult.response;
    const leadersResponse = leadersResult.response;
    const matches = items(matchesResponse.data);
    const featured = matches.find(hasScore) || matches[0];
    const standings = standingsResponse && standingsResponse.data && standingsResponse.data.entries || [];
    const leaders = leadersResponse && leadersResponse.data && leadersResponse.data.entries || [];
    const people = await Promise.all(leaders.slice(0, 2).map(async leader => {
      try { const response = await request(`/players/${encodeURIComponent(leader.playerId)}`); return { ...response.data, leader }; }
      catch (_) { return { id: leader.playerId, name: playerName(leader.playerId), leader }; }
    }));
    if (serial !== state.serial) return;
    const grid = node('div', 'real-home-grid');
    const hero = node('div', 'real-home-hero real-glass-surface');
    const intro = node('div', 'real-home-intro');
    const context = node('div', 'real-home-context');
    const season = node('select', 'real-home-season');
    season.setAttribute('aria-label', '首页赛季');
    [...els.season.options].forEach(option => season.add(new Option(option.textContent, option.value)));
    season.value = els.season.value;
    season.addEventListener('change', () => { els.season.value = season.value; els.season.dispatchEvent(new Event('change')); });
    context.append(node('span', 'real-overline', '英超'), season);
    intro.append(media('league', els.competition.value, els.competition.selectedOptions[0] && els.competition.selectedOptions[0].textContent, 'real-league-mark'), context, node('span', 'real-home-featured-label', '焦点比赛'));
    hero.append(intro);
    if (featured) {
      hero.append(scoreStage(featured));
      hero.append(action('查看比赛详情 ↗', 'real-glass-button real-hero-cta', () => showMatch(featured.id, undefined, hero)));
    } else hero.append(node('p', 'real-empty', '此赛季尚无可展示比赛。'));
    const feature = node('div', 'real-home-feature real-glass-surface');
    const featureHead = node('div', 'real-glass-heading');
    featureHead.append(node('h3', '', '进球榜'), node('span', 'real-overline', seasonLabel()));
    feature.append(featureHead);
    const portraits = node('div', 'real-home-portraits');
    people.forEach((player, index) => {
      const card = action('', 'real-home-person', () => showPlayer(player.id || player.leader.playerId, filters.seasonId));
      const info = node('span', 'real-home-person-info');
      info.append(node('span', 'real-home-person-rank', player.leader.rank || index + 1), named('strong', '', display(player.name, player.leader.playerId)), node('small', '', app.positionLabel(player.position)), node('span', 'real-home-goals', `${player.leader.value} 球`));
      card.append(media('player', player.id || player.leader.playerId, player.name, 'real-home-person-image'), info);
      portraits.append(card);
    });
    if (leadersResult.error) portraits.append(node('p', 'real-empty', `球员榜单读取失败：${app.failureMessage(leadersResult.error)}`), action('重试球员榜单', 'real-text-action', () => loadCurrentTab()));
    else if (!people.length) portraits.append(node('p', 'real-empty', '当前没有可用球员榜单。'));
    feature.append(portraits, action('完整进球榜 →', 'real-glass-button', () => { state.requestedMetric = matchMetric('goals'); setTab('leaderboards'); }), action('探索球员 →', 'real-text-action', () => setTab('players')));
    const results = node('section', 'real-home-results real-glass-surface');
    const resultsHead = node('div', 'real-glass-heading'); resultsHead.append(node('h3', '', '赛季赛果'), action('全部赛程 →', 'real-text-action', () => setTab('matches'))); results.append(resultsHead);
    const resultRows = featured ? matches.filter(match => match.id !== featured.id).slice(0, 3) : [];
    resultRows.forEach(match => results.append(fixtureLine(match)));
    if (!resultRows.length) results.append(node('p', 'real-empty', '暂无其他赛果。'));
    const table = node('section', 'real-home-standings real-glass-surface');
    const tableHead = node('div', 'real-glass-heading'); tableHead.append(node('h3', '', '赛季积分榜'), action('完整榜单 →', 'real-text-action', () => setTab('standings'))); table.append(tableHead);
    standings.slice(0, 5).forEach(entry => table.append(standingLine(entry)));
    if (standingsResult.error) table.append(node('p', 'real-empty', `积分榜读取失败：${app.failureMessage(standingsResult.error)}`), action('重试积分榜', 'real-text-action', () => loadCurrentTab()));
    else if (!standings.length) table.append(node('p', 'real-empty', '此阶段没有可用积分榜。'));
    grid.append(hero, feature, results, table); els.content.replaceChildren(grid);
    state.total = matches.length; els.count.textContent = String(metaTotal(matchesResponse, matches.length));
    els.pageLabel.textContent = '赛季概览'; els.previous.disabled = true; els.next.disabled = true;
    const statusParts = ['赛果来自已发布赛程'];
    if (standingsResponse) statusParts.push(`积分榜按 ${display(standingsResponse.data && standingsResponse.data.ruleVersion)} 计算`);
    if (leadersResponse) statusParts.push('球员榜单采用逐场统计');
    if (standingsResult.error || leadersResult.error) statusParts.push('部分板块读取失败，请在卡片中重试');
    grid.append(sourceDisclosure('数据来源', node('p', '', `${statusParts.join('；')}。`)));
    setStatus(standingsResult.error || leadersResult.error ? '部分板块读取失败。' : '', Boolean(standingsResult.error || leadersResult.error));
    updateDirectoryPager();
  }
  function renderMatches(records) {
    const list = node('div', 'real-match-list real-glass-list d-grid');
    records.forEach(match => list.append(fixtureLine(match)));
    if (!records.length) list.append(node('p', 'real-empty', '当前筛选没有比赛。'));
    els.content.replaceChildren(list);
  }
  function renderStandings(records) {
    const panel = node('div', 'real-standings-board real-glass-surface');
    const heading = node('div', 'real-glass-heading'); heading.append(node('h3', '', `赛季积分榜 · ${seasonLabel()}`), node('span', 'real-overline', '场次 · 净胜球 · 积分')); panel.append(heading);
    records.forEach(entry => panel.append(standingLine(entry)));
    if (!records.length) panel.append(node('p', 'real-empty', '此阶段没有可用积分榜。'));
    els.content.replaceChildren(panel);
  }
  function renderTeams(records) {
    const grid = node('div', 'real-team-grid');
    records.forEach(team => {
      const card = action('', 'real-team-card real-glass-surface', () => showTeam(team.id, els.season.value));
      const name=coach.team(team.name);
      card.setAttribute('aria-label', '查看 '+name+' 球队档案');
      const front=node('span','coach-face coach-front');
      front.append(media('team',team.id,name,'real-team-card-crest'),node('strong','real-team-card-name',name));
      const back=node('span','coach-face coach-back');
      back.append(node('small','',seasonLabel()),node('strong','',name));
      if (name!==team.name) back.append(node('span','coach-secondary-name',team.name));
      back.append(node('span','coach-open','查看赛季阵容 ↗'));
      const pivot=node('span','coach-pivot'); pivot.append(front,back); card.append(pivot); grid.append(card);
    });
    if (!records.length) grid.append(node('p', 'real-empty', '当前筛选没有球队。'));
    els.content.replaceChildren(grid);
  }
  function renderPlayers(records) {
    const grid = node('div', 'real-player-grid');
    records.forEach(player => {
      const card = action('', 'real-player-card real-glass-surface', () => showPlayer(player.id, els.season.value));
      card.append(media('player', player.id, player.name, 'real-player-card-portrait'));
      const copy = node('span', 'real-player-card-copy');
      card.title = player.name;
      copy.append(named('strong', '', player.name), node('small', '', app.positionLabel(player.position)));
      const clubs = (player.teamIds || []).map(teamName).join(' / ');
      if (clubs) copy.append(named('small', 'real-player-card-teams', clubs));
      if (player.statistics) {
        const metric = { goals: ['进球', 'goals'], fplAssists: ['助攻 · 逐场', 'fplAssists'], minutes: ['分钟', 'minutes'], appearances: ['出场', 'appearancesMinutesPositive'], starts: ['首发', 'starts'], yellowCards: ['黄牌', 'yellowCards'], redCards: ['红牌', 'redCards'], saves: ['扑救', 'saves'], fplCleanSheets: ['零封 · 逐场', 'fplCleanSheets'] }[els.sort.value];
        if (metric) copy.append(node('small', 'real-player-card-value', `${metric[0]} · ${metricText(player.statistics[metric[1]])}`));
      }
      card.append(copy); grid.append(card);
    });
    if (!records.length) grid.append(node('p', 'real-empty', '当前筛选没有球员。'));
    els.content.replaceChildren(grid);
  }
  async function loadCalendarMatches(seasonStage, revision) {
    const key = JSON.stringify(seasonStage);
    if (state.calendarMatches && state.calendarKey === key) return state.calendarMatches;
    const first = await request(`/matches?${baseQuery({ ...seasonStage, page: 1, pageSize: 100 })}`);
    const result = [...items(first.data)];
    for (let page = 2; page <= Math.ceil(metaTotal(first, result.length) / 100); page += 1) {
      const response = await request(`/matches?${baseQuery({ ...seasonStage, page, pageSize: 100 })}`);
      result.push(...items(response.data));
    }
    if (revision === state.releaseRevision && key === JSON.stringify(matchFilters())) {
      state.calendarMatches = result; state.calendarKey = key;
      if (!state.calendarMonth && result.length) state.calendarMonth = result[0].kickoffUtc.slice(0, 7);
    }
    return result;
  }
  async function renderCalendar(serial) {
    const matches = await loadCalendarMatches(matchFilters(), state.releaseRevision);
    if (serial !== state.serial) return;
    const filter = matchFilters();
    const selected = matches.filter(match => (!filter.teamId || filter.teamId === match.homeTeamId || filter.teamId === match.awayTeamId) && (!filter.gameweek || Number(filter.gameweek) === Number(match.sourceGameweek)));
    const month = state.calendarMonth || new Date().toISOString().slice(0, 7);
    const first = new Date(`${month}-01T00:00:00Z`);
    const days = new Date(Date.UTC(first.getUTCFullYear(), first.getUTCMonth() + 1, 0)).getUTCDate();
    const offset = (first.getUTCDay() + 6) % 7;
    const wrap = document.createElement('div'); wrap.className = 'real-calendar';
    const nav = document.createElement('div'); nav.className = 'real-calendar-nav';
    const previous = document.createElement('button'); previous.type = 'button'; previous.className = 'quiet-button'; previous.textContent = '‹ 上月';
    const title = document.createElement('strong'); title.textContent = `${first.getUTCFullYear()} 年 ${first.getUTCMonth() + 1} 月`;
    const next = document.createElement('button'); next.type = 'button'; next.className = 'quiet-button'; next.textContent = '下月 ›';
    const move = delta => { first.setUTCMonth(first.getUTCMonth() + delta); state.calendarMonth = first.toISOString().slice(0, 7); loadCurrentTab(); };
    previous.addEventListener('click', () => move(-1)); next.addEventListener('click', () => move(1)); nav.append(previous, title, next); wrap.append(nav);
    const grid = document.createElement('div'); grid.className = 'real-calendar-grid';
    ['一', '二', '三', '四', '五', '六', '日'].forEach(day => { const head = document.createElement('span'); head.className = 'real-calendar-weekday'; head.textContent = day; grid.append(head); });
    for (let blank = 0; blank < offset; blank += 1) { const pad = document.createElement('span'); pad.className = 'real-calendar-pad'; grid.append(pad); }
    for (let day = 1; day <= days; day += 1) {
      const date = `${month}-${String(day).padStart(2, '0')}`;
      const dayMatches = selected.filter(match => match.kickoffUtc && match.kickoffUtc.slice(0, 10) === date);
      const box = document.createElement('div'); box.className = 'real-calendar-day'; if (filter.date === date) box.classList.add('selected');
      const number = document.createElement('strong'); number.textContent = String(day); box.append(number);
      dayMatches.forEach(match => {
        const button = action('', 'real-calendar-fixture', () => showMatch(match.id));
        button.append(media('team', match.homeTeamId, teamName(match.homeTeamId), 'real-calendar-crest'), node('strong', '', scoreText(match)), media('team', match.awayTeamId, teamName(match.awayTeamId), 'real-calendar-crest'));
        if (hasScore(match) && !match.finished) button.querySelector('strong').append(node('small','score-provisional','暂定'));
        button.title = `${teamName(match.homeTeamId)} ${scoreText(match)} ${teamName(match.awayTeamId)} · ${matchStatus(match)}`; box.append(button);
      });
      grid.append(box);
    }
    wrap.append(grid); els.content.replaceChildren(wrap);
    state.total = selected.filter(match => match.kickoffUtc && match.kickoffUtc.startsWith(month)).length;
    setStatus(state.total ? '' : '本月没有符合筛选的比赛。');
    title.title = '按 UTC 日期归档';
    if (els.pageLabel) els.pageLabel.textContent = '月历视图';
  }
  async function request(path) {
    const params = new URLSearchParams(path.split('?')[1] || '');
    if (params.has('releaseId') || params.has('realPublicationId') || params.has('catalogPublicationId')) return app.request(path);
    const release = app.getRelease();
    if (!release || !release.releaseId) throw new Error('数据尚未就绪，请刷新后重试。');
    return app.request(publishedQuery(path, 'releaseId', release.releaseId));
  }
  function baseQuery(values) { const params = new URLSearchParams(); Object.entries(values).forEach(([key, value]) => { if (value !== '' && value !== null && value !== undefined) params.set(key, value); }); return params.toString(); }
  function publishedQuery(path, key, version) { return version ? `${path}${path.includes('?') ? '&' : '?'}${key}=${encodeURIComponent(version)}` : path; }
  async function loadTeamNames(seasonId, revision = state.releaseRevision, selection = state.structureSerial) {
    const response = await request(`/teams?${baseQuery({ seasonId, page: 1, pageSize: 100 })}`);
    if (revision !== state.releaseRevision || selection !== state.structureSerial) return;
    const teams = items(response.data);
    state.teamNames = new Map(teams.map(team => [team.id, coach.team(team.name)]));
    if (els.teamFilter) {
      const selected = els.teamFilter.value;
      els.teamFilter.replaceChildren(new Option('全部球队', ''));
      teams.forEach(team => els.teamFilter.add(new Option(coach.team(team.name), team.id)));
      if (state.teamNames.has(selected)) els.teamFilter.value = selected;
    }
  }
  async function ensurePlayerDirectory(seasonId) {
    if (state.playerDirectoryPromise) return state.playerDirectoryPromise;
    const revision = state.releaseRevision;
    const selection = state.structureSerial;
    const loading = (async () => {
      const first = await request(`/players?${baseQuery({ seasonId, page: 1, pageSize: 100 })}`);
      const all = [...items(first.data)];
      const total = metaTotal(first, all.length);
      for (let page = 2; page <= Math.ceil(total / 100); page += 1) {
        const response = await request(`/players?${baseQuery({ seasonId, page, pageSize: 100 })}`);
        all.push(...items(response.data));
      }
      if (revision === state.releaseRevision && selection === state.structureSerial) {
        state.playerNames = new Map(all.map(player => [player.id, player.name]));
        state.playerTeams = new Map(all.filter(player => Array.isArray(player.teamIds) && player.teamIds.length).map(player => [player.id, { id: player.teamIds[0], name: (Array.isArray(player.teamNames) && player.teamNames[0]) || '' }]));
      }
    })();
    state.playerDirectoryPromise = loading;
    try { await loading; } catch (error) { if (state.playerDirectoryPromise === loading) state.playerDirectoryPromise = null; throw error; }
  }

  async function loadStructure() {
    if (!app.getRelease() || !app.getRelease().releaseId) {
      state.releaseRefreshInProgress += 1;
      try { await app.refreshRelease(); }
      catch (error) { setStatus(app.failureMessage(error), true); return; }
      finally { state.releaseRefreshInProgress -= 1; }
    }
    const serial = ++state.serial;
    const revision = state.releaseRevision;
    const selection = ++state.structureSerial;
    state.loaded = false;
    state.teamNames.clear(); state.playerNames.clear(); state.playerTeams.clear(); state.playerDirectoryPromise = null; state.calendarMatches = null; state.calendarMonth = '';
    els.status.replaceChildren(node('span','coach-data-skeleton'));
    try {
      const response = await request('/competitions?page=1&pageSize=100');
      if (serial !== state.serial || revision !== state.releaseRevision) return;
      state.competitions = items(response.data);
      els.competition.replaceChildren();
      state.competitions.forEach(item => els.competition.add(new Option(item.name, item.id)));
      if (!state.competitions.length) { els.status.textContent = '活动版本没有已发布赛事目录。'; return; }
      const preferred = state.competitions.find(item => item.id === 'REAL:PL:COMP:PL') || state.competitions[0];
      els.competition.value = preferred.id;
      await loadSeasons(preferred.id, revision, selection);
      if (serial !== state.serial || revision !== state.releaseRevision) return;
      if (els.season.value) await loadTeamNames(els.season.value, revision, selection);
      if (serial !== state.serial || revision !== state.releaseRevision) return;
      els.status.textContent = '';
      state.loaded = true;
      await loadCurrentTab();
    } catch (error) {
      if (serial !== state.serial || revision !== state.releaseRevision) return;
      els.status.textContent = app.failureMessage(error);
      setStatus(app.failureMessage(error), true);
    }
  }
  async function loadSeasons(competitionId, revision = state.releaseRevision, selection = state.structureSerial) {
    const response = await request(`/seasons?${baseQuery({ competitionId, page: 1, pageSize: 100 })}`);
    if (revision !== state.releaseRevision || selection !== state.structureSerial) return;
    state.seasons = items(response.data);
    els.season.replaceChildren();
    state.seasons.forEach(item => els.season.add(new Option(item.name, item.id)));
    if (state.seasons.length) await loadStages(state.seasons[0].id, revision, selection);
    else { els.stage.replaceChildren(new Option('无可用赛季', '')); }
  }
  async function loadStages(seasonId, revision = state.releaseRevision, selection = state.structureSerial) {
    const response = await request(`/stages?${baseQuery({ seasonId, page: 1, pageSize: 100 })}`);
    if (revision !== state.releaseRevision || selection !== state.structureSerial) return;
    state.stages = items(response.data);
    els.stage.replaceChildren();
    state.stages.forEach(item => els.stage.add(new Option(item.name === 'League' ? '联赛' : item.name, item.id)));
    if (!state.stages.length) els.stage.add(new Option('未提供阶段', ''));
  }
  function activeFilters() {
    const selectedSeason = els.season.value;
    return { seasonId: selectedSeason, stageId: els.stage.value };
  }
  function matchFilters() { return { ...activeFilters(), q: els.keyword.value.trim(), teamId: els.teamFilter && els.teamFilter.value, date: els.date && els.date.value, gameweek: els.gameweek && els.gameweek.value }; }

  function setTab(tab, load = true) {
    if (!tabTitles[tab]) return;
    clearTimeout(searchTimer);
    if (load) { app.navigate('real', tab === 'matches' ? 'schedule' : tab, tab); return; }
    state.tab = tab; state.page = 1;
    const [title] = tabTitles[tab];
    els.title.textContent = title; els.kicker.textContent = ''; els.kicker.hidden = true;
    $('#real-view').classList.toggle('real-home-mode', tab === 'home');
    $('#real-view').dataset.realMode = tab;
    $('#real-title').textContent = tab === 'home' ? '英超赛季' : title;
    els.rankingField.hidden = !['standings', 'leaderboards'].includes(tab);
    if (!els.rankingField.hidden) els.rankingType.value = tab;
    if (els.calendarToggle) els.calendarToggle.hidden = tab !== 'matches';
    const metricSelector = $('.metric-selector'); if (metricSelector) metricSelector.hidden = tab !== 'leaderboards';
    els.sortFields.forEach(field => { field.hidden = tab !== 'players'; });
    const hints = { matches: '搜索球员显示其实际出场的比赛；也支持球队名称与常用别名。可叠加球队、日期与轮次筛选。', teams: '搜索球队名称、常用别名或球员；球员结果显示本赛季有效关联的俱乐部。', players: '支持球员姓名、常用别名及所属球队；排序作用于全部匹配球员。', leaderboards: '搜索唯一球员后按回车或读取数据直接定位原名次；多个结果可分别点击“定位”。', standings: '输入球队名称或常用别名筛选积分榜。' };
    els.searchHelp.textContent = hints[tab] || ''; els.searchHelp.hidden = !hints[tab]; els.keyword.title = hints[tab] || '';
    els.keyword.placeholder = tab === 'matches' ? '球员 / 球队 / 常用别名' : tab === 'leaderboards' ? '查找球员在榜单的位置' : '球员 / 球队 / 常用别名';
    const searches = Boolean(hints[tab]); els.keyword.closest('label').hidden = !searches;
    [els.teamFilter, els.date, els.gameweek].forEach(field => { if (field) field.closest('label').hidden = tab !== 'matches'; });
    els.pageJump.hidden = ['home', 'standings', 'competitions'].includes(tab) || (tab === 'matches' && state.calendarMode);
    if (load && state.loaded) loadCurrentTab();
  }

  async function loadCurrentTab() {
    state.detailSerial += 1;
    if (!els.season.value && !['competitions'].includes(state.tab)) { setStatus('此赛事没有可用赛季。'); return; }
    const serial = ++state.serial;
    const seasonStage = activeFilters();
    const pageParams = { page: state.page, pageSize: state.pageSize };
    const keyword = els.keyword.value.trim();
    setLoading();
    $('#real-view').classList.remove('real-detail-open');
    els.detail.hidden = true;
    try {
      let response;
      if (state.tab === 'home') {
        await loadHome(serial, seasonStage);
        return;
      } else if (state.tab === 'competitions') {
        response = await request('/competitions?page=1&pageSize=100');
        if (serial !== state.serial) return;
        const records = items(response.data); state.total = records.length;
        const directory = await Promise.all(records.map(async item => {
          const entry = { ...item, season:'—', fixtures:'—', clubs:'—' };
          try {
            const selected = item.id === els.competition.value;
            const seasons = selected ? state.seasons : items((await request('/seasons?' + baseQuery({competitionId:item.id,page:1,pageSize:100}))).data);
            const season = (selected && seasons.find(s => s.id === els.season.value)) || seasons[0];
            if (!season) return entry;
            entry.season = season.name;
            const params = {seasonId:season.id, stageId:selected ? els.stage.value : ''};
            const [games, table] = await Promise.allSettled([
              request('/matches?' + baseQuery({...params,page:1,pageSize:1})),
              request('/standings?' + baseQuery(params))
            ]);
            entry.fixtures = games.status === 'fulfilled' ? metaTotal(games.value, items(games.value.data).length) : '读取失败';
            entry.clubs = table.status === 'fulfilled' ? items(table.value.data?.entries).length : '读取失败';
          } catch (_) { entry.season = '读取失败'; }
          return entry;
        }));
        if (serial !== state.serial) return;
        renderTable(['赛事', '地区', '类型', '赛季', '比赛场数', '积分榜球队数'], directory, (row, item) => {
          row.append(cell(item.name), cell(item.region), cell(item.type === 'LEAGUE' ? '联赛' : item.type),
            cell(item.season), cell(item.fixtures), cell(item.clubs));
        });
        setStatus(records.length ? '' : '暂无赛事。');
      } else if (state.tab === 'matches') {
        if (state.calendarMode) { await renderCalendar(serial); if (serial !== state.serial) return; response = null; }
        else response = await request(`/matches?${baseQuery({ ...pageParams, ...matchFilters() })}`);
        if (serial !== state.serial) return;
        if (!state.calendarMode) {
          const records = items(response.data); state.total = metaTotal(response, records.length);
          renderMatches(records);
          if (!state.calendarMonth && records.length && records[0].kickoffUtc) state.calendarMonth = records[0].kickoffUtc.slice(0, 7);
          setStatus(records.length ? '' : '此筛选没有比赛记录。');
        }
      } else if (state.tab === 'standings') {
        response = await request(`/standings?${baseQuery(seasonStage)}`);
        if (serial !== state.serial) return;
        const data = response.data || {}; let records = Array.isArray(data.entries) ? data.entries : [];
        if (keyword) {
          const matching = await request(`/teams?${baseQuery({ seasonId: seasonStage.seasonId, q: keyword, page: 1, pageSize: 100 })}`);
          if (serial !== state.serial) return;
          const ids = new Set(items(matching.data).map(team => team.id)); records = records.filter(entry => ids.has(entry.teamId));
        }
        state.total = records.length;
        renderStandings(records);
        setStatus(records.length ? '' : '暂时没有积分榜数据。');
      } else if (state.tab === 'teams') {
        response = await request(`/teams?${baseQuery({ ...pageParams, seasonId: seasonStage.seasonId, q: keyword })}`);
        if (serial !== state.serial) return;
        const records = items(response.data); state.total = metaTotal(response, records.length);
        renderTeams(records);
        setStatus(records.length ? '' : '当前筛选没有球队。');
      } else if (state.tab === 'players') {
        response = await request(`/players?${baseQuery({ ...pageParams, seasonId: seasonStage.seasonId, q: keyword, sort: els.sort.value, order: els.order.value })}`);
        if (serial !== state.serial) return;
        const records = items(response.data); state.total = metaTotal(response, records.length);
        renderPlayers(records);
        setStatus(records.length ? '' : '当前筛选没有球员。');
      } else if (state.tab === 'leaderboards') {
        response = await loadLeaderboard(seasonStage, pageParams, serial);
        if (serial !== state.serial || !response) return;
      }
      els.count.textContent = String(state.total);
      if (response && response.meta && response.meta.page != null) state.page = Number(response.meta.page);
      updateDirectoryPager();
    } catch (error) {
      if (serial !== state.serial) return;
      setStatus(app.failureMessage(error), true);
      els.content.replaceChildren(); els.count.textContent = '-';
    } finally {
      if (serial === state.serial && els.pageJump) els.pageJump.inert = false;
      if (serial === state.serial && window.fcMotion) {
        els.content.removeAttribute('aria-busy'); els.content.inert = false;
        window.fcMotion.reveal(els.content);
      }
    }
  }

  async function loadLeaderboard(filters, pageParams, serial) {
    let metric = $('#real-metric');
    if (!metric) {
      const label = document.createElement('label'); label.className = 'filter-field metric-selector';
      const span = document.createElement('span'); span.textContent = '统计口径';
      metric = document.createElement('select'); metric.id = 'real-metric';
      metricOptions.forEach(([value, name]) => metric.add(new Option(name, value)));
      label.append(span, metric); $('#real-data-content').before(label);
    }
    if (state.requestedMetric) { metric.value = state.requestedMetric; state.requestedMetric = null; }
    const keyword = els.keyword.value.trim();
    const response = await request(`/leaderboards?${baseQuery({ ...pageParams, ...filters, q: keyword, metricDefinitionId: metric.value })}`);
    if (serial !== state.serial) return null;
    const data = response.data || {}; const records = Array.isArray(data.entries) ? data.entries : [];
    if (state.rankingAutoLocate && keyword && records.length === 1 && metaTotal(response, records.length) === 1) {
      state.rankingAutoLocate = false; clearTimeout(searchTimer);
      const target = records[0]; els.keyword.value = ''; state.rankingHighlights = [target.playerId];
      state.page = Number(target.targetPage) || Math.floor((Number(target.ordinal || target.rank) - 1) / state.pageSize) + 1;
      loadCurrentTab(); return null;
    }
    await ensurePlayerDirectory(filters.seasonId).catch(() => {});
    if (serial !== state.serial) return null;
    state.total = metaTotal(response, records.length);
    renderTable(['排名', '球员', '数量', '球队'], records, (row, item) => {
      if (state.rankingHighlights.includes(item.playerId)) { row.classList.add('real-ranking-highlight'); row.setAttribute('aria-label', `已定位：${playerName(item.playerId)}，第 ${item.rank} 名`); }
      row.append(cell(item.rank));
      const nameCell = node('td', 'real-leader-player');
      const open = action('', 'data-link', () => showPlayer(item.playerId, filters.seasonId));
      open.append(media('player', item.playerId, playerName(item.playerId), 'real-leader-photo'), named('span', '', playerName(item.playerId)));
      nameCell.append(open);
      if (keyword) nameCell.append(action(`定位第 ${item.rank} 名 →`, 'real-ranking-locate real-text-action', () => {
        clearTimeout(searchTimer); els.keyword.value = ''; state.rankingHighlights = [item.playerId]; state.page = Number(item.targetPage) || Math.floor((Number(item.ordinal || item.rank) - 1) / state.pageSize) + 1; loadCurrentTab();
      }));
      row.append(nameCell, cell(item.value), playerTeamCell(item.playerId, filters.seasonId));
    }, 'real-data-table real-leaderboard-table');
    if (!keyword && state.page === 1) {
      const winners=records.filter(item=>item.rank>0 && item.rank<=3).slice(0,3);
      const podium=node('div','coach-podium');
      winners.forEach(item=>{
        const card=action('','coach-medallist',()=>showPlayer(item.playerId,filters.seasonId));
        card.dataset.rank=String(item.rank);
        card.append(node('small','', '第 '+item.rank+' 名'),media('player',item.playerId,playerName(item.playerId),'real-leader-photo'),
          node('strong','',playerName(item.playerId)),node('span','coach-rank-score',metricText(item.value)));
        podium.append(card);
      });
      if(winners.length) els.content.insertBefore(podium,els.content.firstChild);
    }
    const warnings = Array.isArray(response.warnings) ? response.warnings : [];
    setStatus([...warnings, ...(!records.length ? ['当前筛选没有榜单记录。'] : [])].filter(Boolean).join('；'));
    return response;
  }

  function detailField(label, value) {
    const box = document.createElement('div'); const span = document.createElement('span'); span.textContent = label; const strong = document.createElement('strong'); strong.textContent = display(value); box.append(span, strong); return box;
  }
  function detailSection(title) { const section = document.createElement('section'); section.className = 'real-detail-section'; const heading = document.createElement('h4'); heading.textContent = title; section.append(heading); return section; }
  function metricText(value, unit = '') { return value == null ? '-' : `${Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })}${unit}`; }
  function remoteDetailList(section, list, firstResponse, size, pagePath, fill, detailSerial, revision) {
    let serial = 0, current = 1, total = metaTotal(firstResponse, items(firstResponse.data).length);
    const status = node('p', 'real-source-note'); status.setAttribute('aria-live', 'polite');
    const pager = localPager(`${section.querySelector('h4').textContent}跳转页码`, async page => {
      if (validPage(page, total, size) === null) return;
      const ticket = ++serial; status.replaceChildren(node('span','coach-data-skeleton')); list.inert = true;
      try {
        const response = await request(pagePath(page));
        if (ticket !== serial || detailSerial !== state.detailSerial || revision !== state.releaseRevision) return;
        current = page; total = metaTotal(response, total); render(response); status.textContent = '';
      } catch (error) {
        if (ticket === serial && detailSerial === state.detailSerial && revision === state.releaseRevision) status.textContent = `读取失败：${app.failureMessage(error)}。可重新跳转或翻页重试。`;
      } finally { if (ticket === serial) list.inert = false; }
    });
    function render(response) { list.replaceChildren(); items(response.data).forEach(record => fill(list, record)); if (!list.children.length) list.append(node('p', 'real-empty', '当前没有记录。')); pager.update(current, total, size); }
    section.append(list, status, pager); render(firstResponse);
  }
  function comparison(teams, homeId, awayId, players = [], match = {}) {
    const section = detailSection('双方技术统计'); section.classList.add('real-stat-compare');
    const home = teams.find(item => item.teamId === homeId), away = teams.find(item => item.teamId === awayId);
    const valid = item => item && item.quality === 'AVAILABLE' && item.sourceDefinition === 'PL_R3' && item.value != null && item.value !== '' && Number.isFinite(Number(item.value));
    const homePossession = home && home.metrics && home.metrics.possessionPercentage;
    const awayPossession = away && away.metrics && away.metrics.possessionPercentage;
    if (valid(homePossession) && valid(awayPossession) && Number(homePossession.value) >= 0 && Number(homePossession.value) <= 100) {
      const possession = node('div', 'real-possession-summary');
      const left = node('div', 'real-possession-value'); left.append(node('strong', '', metricText(homePossession.value, '%')), node('span', '', teamName(homeId)));
      const ring = node('div', 'real-possession-ring'); ring.style.setProperty('--home-possession', `${Number(homePossession.value)}%`); ring.append(node('span', '', '控球率'));
      const right = node('div', 'real-possession-value'); right.append(node('strong', '', metricText(awayPossession.value, '%')), node('span', '', teamName(awayId)));
      possession.append(left, ring, right); section.append(possession);
    }
    const heading = document.createElement('div'); heading.className = 'real-stat-row real-stat-head';
    [teamName(homeId), '指标', teamName(awayId)].forEach(label => { const span = document.createElement('strong'); span.textContent = label; heading.append(span); }); section.append(heading);
    const metrics = [['possessionPercentage', '控球率', '%'], ['totalScoringAtt', '射门', ''], ['ontargetScoringAtt', '射正', ''], ['expectedGoals', '预期进球 xG', ''], ['totalPass', '传球', ''], ['accuratePass', '成功传球', ''], ['totalTackle', '抢断', ''], ['totalYelCard', '黄牌', ''], ['totalRedCard', '红牌', ''], ['saves', '扑救', '']];
    // 黄牌、红牌越少越好；其余指标越高越好。
    const lowerBetter = new Set(['totalYelCard', 'totalRedCard']);
    // 颜色只表达“这一项谁占优”：绿=占优，红=落后，黄=双方接近。差值在较大值的 8% 以内按均势处理。
    const toneOf = (code, lv, rv) => {
      if (lv === null && rv === null) return 'even';
      if (lv === null || rv === null) return 'even';
      const high = Math.max(lv, rv), gap = Math.abs(lv - rv);
      if (high === 0 || gap / high <= 0.08) return 'even';
      const leftBetter = lowerBetter.has(code) ? lv < rv : lv > rv;
      return leftBetter ? 'left' : 'right';
    };
    // When a live release contains only FPL match records, show a separate source-labelled comparison.
    const hasTeamStats = metrics.some(([code]) => valid(home?.metrics?.[code]) || valid(away?.metrics?.[code]));
    const rows = hasTeamStats ? metrics.map(([code, label, unit]) => {
      const left = home?.metrics?.[code], right = away?.metrics?.[code];
      return [code, label, unit, valid(left) ? Number(left.value) : null, valid(right) ? Number(right.value) : null];
    }) : [];
    if (!hasTeamStats && hasScore(match)) {
      const sum = (team, key) => {
        const records = players.filter(item => item.matchTeamId === team);
        if (!records.length || records.some(item => !Number.isFinite(item[key]))) return null;
        return records.reduce((total, item) => total + item[key], 0);
      };
      rows.push(['score','进球','',match.homeGoals ?? null,match.awayGoals ?? null]);
      for (const [code,label,key] of [['assists','助攻','fplAssists'],['saves','扑救','saves'],
          ['totalYelCard','黄牌','yellowCards'],['totalRedCard','红牌','redCards']]) {
        rows.push([code,label,'',sum(homeId,key),sum(awayId,key)]);
      }
      section.append(node('p','real-source-note','FPL 比分与两队球员逐场数据汇总'));
    }
    if (!rows.some(row => row[3] !== null || row[4] !== null)) {
      section.append(node('p','real-source-note',hasScore(match) ? '本场暂无技术统计。' : '比赛结束后展示双方统计。'));
      return section;
    }
    rows.forEach(([code,label,unit,lv,rv]) => {
      if (lv === null && rv === null) return;
      const row = document.createElement('div'); row.className = 'real-stat-row';
      const tone = toneOf(code, lv, rv);
      if (tone !== 'even') row.classList.add(tone === 'left' ? 'is-left-ahead' : 'is-right-ahead');
      const l = document.createElement('span'); l.textContent = metricText(lv, unit);
      const middle = document.createElement('div'); const title = document.createElement('span'); title.textContent = label;
      const bars = document.createElement('div'); bars.className = 'real-stat-bars';
      const denominator = code === 'possessionPercentage' ? 100 : Math.max(lv || 0, rv || 0, 1);
      [lv, rv].forEach((value, index) => {
        const bar = document.createElement('span');
        const side = index ? 'away' : 'home';
        const state = tone === 'even' ? 'is-even' : ((tone === 'left') === (side === 'home') ? 'is-better' : 'is-worse');
        bar.className = `real-stat-bar ${side} ${state}`;
        bar.style.width = `${value === null ? 0 : Math.max(0, Math.min(50, value / denominator * 50))}%`;
        bars.append(bar);
      });
      middle.append(title, bars); const r = document.createElement('span'); r.textContent = metricText(rv, unit); row.append(l, middle, r); section.append(row);
    });
    const legend = node('div', 'real-stat-legend');
    legend.append(node('span', 'real-stat-legend-item is-better', '占优'), node('span', 'real-stat-legend-item is-even', '接近'), node('span', 'real-stat-legend-item is-worse', '落后'));
    section.append(legend);
    section.append(sourceDisclosure('统计口径', node('p', '', '条形按双方较大值缩放，控球率按 100% 缩放。颜色只表示该项双方对比：绿为占优、红为落后、黄为双方差值在 8% 以内；黄牌、红牌按越少越好判断。')));
    return section;
  }
  // 逐场记录按两支球队分栏，各栏再分首发与替补，不再用跨队排序分页。
  function pagedMatchPlayers(players, seasonId, homeId, awayId, publicationVersion) {
    const section = detailSection(`球员逐场记录 · ${players.length} 条`); const list = document.createElement('div'); list.className = 'real-player-list';
    const order = id => id === homeId ? 0 : id === awayId ? 1 : 2;
    const ordered = [...players].sort((a, b) => order(a.matchTeamId) - order(b.matchTeamId) || (b.minutes || 0) - (a.minutes || 0));
    let page = 1; const size = 15;
    const pager = localPager('比赛球员记录跳转页码', value => { page = value; render(); });
    function render() {
      list.replaceChildren();
      ordered.slice((page - 1) * size, page * size).forEach(item => {
      const row = document.createElement('button'); row.type = 'button'; row.className = 'real-player-row';
      const name = named('strong', '', playerName(item.playerId));
      const team = named('span', '', item.matchTeamId ? teamName(item.matchTeamId) : '比赛球队归属待核对');
      const stats = document.createElement('span'); stats.textContent = `${metricText(item.minutes, '′')} · 进球 ${metricText(item.goals)} · 逐场助攻 ${metricText(item.fplAssists)}${item.yellowCards ? ' · 黄牌 ' + item.yellowCards : ''}${item.redCards ? ' · 红牌 ' + item.redCards : ''}`;
      row.append(media('player', item.playerId, playerName(item.playerId), 'real-match-player-photo'), name, team, stats); row.addEventListener('click', () => showPlayer(item.playerId, seasonId, publicationVersion)); list.append(row);
      });
      if (!players.length) list.append(node('p', 'detail-note', '此比赛没有逐场球员记录。'));
      pager.update(page, ordered.length, size);
    }
    render(); section.append(list, pager, sourceDisclosure('记录口径', node('p', '', '逐场记录包含未出场球员。'))); return section;
  }
  function matchPlayers(...args) {
    const root = node('div','match-player-views');
    const lineup = groupedMatchPlayers(...args);
    const list = pagedMatchPlayers(...args);
    list.hidden = true;
    const toggle = action('分页列表','quiet-button', () => {
      list.hidden = !list.hidden;
      lineup.hidden = !list.hidden;
      toggle.textContent = list.hidden ? '分页列表' : '双方阵容';
    });
    root.append(toggle,lineup,list);
    return root;
  }
  function groupedMatchPlayers(players, seasonId, homeId, awayId, publicationVersion) {
    const section = detailSection(`球员逐场记录 · ${players.length} 条`);
    const hasStarts = players.some(item => item.starts !== null && item.starts !== undefined && item.starts !== '');
    const minutes = item => { const value = Number(item.minutes); return Number.isFinite(value) ? value : -1; };
    const byMinutes = (a, b) => minutes(b) - minutes(a) || playerName(a.playerId).localeCompare(playerName(b.playerId), 'zh-CN');
    const isStarter = item => hasStarts ? Number(item.starts) >= 1 : false;
    const sides = [{ id: homeId, venue: '主场' }, { id: awayId, venue: '客场' }, { id: null, venue: '' }].map(side => {
      const rows = players.filter(item => (item.matchTeamId || null) === side.id).sort(byMinutes);
      const starters = hasStarts ? rows.filter(isStarter) : rows.slice(0, 11);
      const bench = hasStarts ? rows.filter(item => !isStarter(item)) : rows.slice(11);
      return { ...side, rows, starters, bench, label: side.id ? teamName(side.id) : '归属待核对' };
    }).filter(side => side.rows.length);
    function row(item) {
      const button = document.createElement('button'); button.type = 'button'; button.className = 'real-match-player';
      const copy = node('span', 'real-match-player-copy');
      copy.append(named('strong', '', playerName(item.playerId)));
      const played = minutes(item) > 0;
      const pieces = [played ? metricText(item.minutes, '′') : '未出场'];
      if (Number(item.goals) > 0) pieces.push(`进球 ${item.goals}`);
      if (Number(item.fplAssists) > 0) pieces.push(`助攻 ${item.fplAssists}`);
      if (Number(item.yellowCards) > 0) pieces.push(`黄牌 ${item.yellowCards}`);
      if (Number(item.redCards) > 0) pieces.push(`红牌 ${item.redCards}`);
      if (!played) button.classList.add('is-unused');
      copy.append(node('span', 'real-match-player-meta', pieces.join(' · ')));
      button.append(media('player', item.playerId, playerName(item.playerId), 'real-match-player-photo'), copy);
      button.addEventListener('click', () => showPlayer(item.playerId, seasonId, publicationVersion));
      return button;
    }
    const grid = node('div', 'real-match-lineups');
    sides.forEach(side => {
      const column = node('section', 'real-match-side');
      const head = node('div', 'real-match-side-head');
      head.append(named('strong', '', side.label), node('span', '', `${side.rows.length} 人 · ${side.venue}`.trim()));
      const starterHeading = node('p', 'real-match-group-title', `首发 ${side.starters.length}`);
      const starterList = node('div', 'real-match-squad');
      side.starters.forEach(item => starterList.append(row(item)));
      if (!side.starters.length) starterList.append(node('p', 'detail-note', '来源没有提供首发名单。'));
      column.append(head, starterHeading, starterList);
      if (side.bench.length) {
        const bench = document.createElement('details'); bench.className = 'real-match-bench';
        const unused = side.bench.filter(item => minutes(item) <= 0).length;
        bench.append(node('summary', '', `替补 ${side.bench.length} 人${unused ? `（含未出场 ${unused} 人）` : ''}`));
        const list = node('div', 'real-match-squad'); side.bench.forEach(item => list.append(row(item))); bench.append(list);
        column.append(bench);
      }
      grid.append(column);
    });
    section.append(grid);
    if (!players.length) section.append(node('p', 'detail-note', '此比赛没有逐场球员记录。'));
    section.append(sourceDisclosure('记录口径', node('p', '', hasStarts
      ? '首发按来源的首发标记划分，替补包含未出场球员。'
      : '来源没有首发标记，首发按出场时间前 11 名推断，其余列为替补。')));
    return section;
  }
  function showDetail(title, fields, note, favorite, extra) {
    els.detail.replaceChildren();
    const heading = document.createElement('div'); heading.className = 'panel-heading';
    const inner = document.createElement('div'); const h3 = document.createElement('h3'); h3.textContent = title; inner.append(h3); heading.append(inner);
    const controls = document.createElement('div'); controls.className = 'detail-controls';
    if (favorite) { const save = document.createElement('button'); save.type = 'button'; save.className = 'quiet-button'; save.textContent = '♡ 收藏'; save.addEventListener('click', () => window.dispatchEvent(new CustomEvent('fc:add-favorite', { detail: favorite }))); controls.append(save); }
    const close = document.createElement('button'); close.type = 'button'; close.className = 'quiet-button'; close.textContent = '关闭'; close.addEventListener('click', () => { state.detailSerial += 1; els.detail.hidden = true; $('#real-view').classList.remove('real-detail-open'); }); controls.append(close); heading.append(controls);
    const grid = document.createElement('div'); grid.className = 'detail-grid'; fields.forEach(([label, value]) => grid.append(detailField(label, value)));
    const p = document.createElement('p'); p.className = 'detail-note'; p.textContent = note;
    els.detail.append(heading, grid, p); if (extra) (Array.isArray(extra) ? extra : [extra]).forEach(section => els.detail.append(section)); els.detail.hidden = false;
    els.detail.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  }
  let detailCache = new Map();
  function cachedDetail(key, factory) {
    if (!detailCache.has(key)) {
      detailCache.set(key, factory().catch(error => { detailCache.delete(key); throw error; }));
    }
    return detailCache.get(key);
  }
  function clearDetailCache() { detailCache = new Map(); }
  function teamSkeleton(id) {
    const name = state.teamNames.get(id) || '球队';
    els.detail.classList.add('real-glass-detail'); els.detail.dataset.detailKind = 'team';
    els.detail.replaceChildren();
    const toolbar = node('div', 'real-detail-toolbar');
    toolbar.append(action('← 返回列表', 'real-text-action', () => {
      state.detailSerial += 1;
      els.detail.hidden = true; $('#real-view').classList.remove('real-detail-open');
    }));
    const hero = node('div', 'real-team-hero real-glass-surface real-team-skeleton');
    const identity = node('div', 'real-team-identity');
    identity.append(media('team', id, name, 'real-team-hero-crest'));
    const copy = node('div', 'real-team-hero-copy');
    copy.append(node('span', 'real-overline', seasonLabel()), node('h2', '', name));
    identity.append(copy); hero.append(identity);
    const lines = node('div', 'real-skeleton-lines');
    lines.append(node('span', ''), node('span', ''), node('span', ''));
    hero.append(lines);
    const body = node('div', 'real-skeleton-body');
    body.append(node('div', 'real-skeleton-block'), node('div', 'real-skeleton-block'));
    els.detail.append(toolbar, hero, body);
    els.detail.hidden = false; $('#real-view').classList.add('real-detail-open');
    els.detail.scrollIntoView({ behavior: window.fcMotion ? 'instant' : 'smooth', block: 'start' });
  }
  function mountGlassDetail(kind, hero, sections, note, favorite, initialTab, motionOrigin) {    els.detail.replaceChildren(); els.detail.classList.add('real-glass-detail'); els.detail.dataset.detailKind = kind;
    const toolbar = node('div', 'real-detail-toolbar');
    toolbar.append(action('← 返回列表', 'real-text-action', () => {
      state.detailSerial += 1;
      const close = () => { els.detail.hidden = true; $('#real-view').classList.remove('real-detail-open'); };
      if (window.fcMotion?.closeMatch(els.detail, close)) return;
      close(); window.scrollTo({top:0,behavior:window.fcMotion?.reduced() ? 'instant' : 'smooth'});
    }));
    if (favorite) toolbar.append(favoriteButton(favorite.type, favorite.subjectId, favorite.version, '♡ 收藏'));
    els.detail.append(toolbar, hero);
    if (sections.length > 1) {
      const tabs = node('nav', 'real-detail-tabs'); tabs.setAttribute('aria-label', '详情视图'); tabs.setAttribute('role', 'tablist');
      const panels = node('div', 'real-detail-panels');
      const select = index => {
        [...tabs.querySelectorAll('button')].forEach((button, i) => { button.classList.toggle('active', i === index); button.setAttribute('aria-selected', String(i === index)); button.tabIndex = i === index ? 0 : -1; });
        sections[index].load?.();
        [...panels.children].forEach((panel, i) => { const entering = panel.hidden && i === index; panel.hidden = i !== index; if (entering) window.fcMotion?.reveal(panel); });
      };
      sections.forEach((section, index) => {
        section.element.querySelector('h4')?.classList.add('sr-only');
        const tab = action(section.label, '', () => select(index));
        tab.id = `real-${kind}-tab-${index}`; tab.setAttribute('role', 'tab'); tab.setAttribute('aria-controls', `real-${kind}-panel-${index}`);
        tab.addEventListener('keydown', event => {
          const keys = { ArrowRight: (index + 1) % sections.length, ArrowLeft: (index + sections.length - 1) % sections.length, Home: 0, End: sections.length - 1 };
          if (!(event.key in keys)) return;
          event.preventDefault(); select(keys[event.key]); tabs.querySelectorAll('button')[keys[event.key]].focus();
        });
        tabs.append(tab);
        const panel = node('div', 'real-detail-tab-panel'); panel.id = `real-${kind}-panel-${index}`; panel.setAttribute('role', 'tabpanel'); panel.setAttribute('aria-labelledby', tab.id); panel.append(section.element); panels.append(panel);
      });
      els.detail.append(tabs, panels);
      select(Math.max(0, sections.findIndex(section => section.label === initialTab)));
    } else if (sections.length) els.detail.append(sections[0].element);
    if (note) {
      const source = els.detail.querySelector('.real-stat-sources');
      if (source) source.append(node('p', '', note));
      else els.detail.append(sourceDisclosure('数据说明', node('p', '', note)));
    }
    const revealDetail = () => {
      els.detail.hidden = false;
      $('#real-view').classList.add('real-detail-open');
      els.detail.scrollIntoView({ behavior: window.fcMotion ? 'instant' : 'smooth', block: 'start' });
    };
    if (kind === 'match' && window.fcMotion) window.fcMotion.openMatch(motionOrigin, hero, revealDetail);
    else revealDetail();
  }
  async function showTeam(id, seasonId, publicationVersion) {
    const detailSerial = ++state.detailSerial;
    const revision = state.releaseRevision;
    teamSkeleton(id);
    try {
      const rosterSize = 12, matchSize = 10;
      const cacheKey = `${revision}|${publicationVersion || ''}|${seasonId || ''}|${id}`;
      const rosterPath = page => publishedQuery(`/teams/${encodeURIComponent(id)}/players?${baseQuery({ seasonId, page, pageSize: rosterSize, associationType: 'SEASON_ROSTER' })}`, 'catalogPublicationId', publicationVersion);
      const resultsPath = (page, pageSize = matchSize) => `/matches?${baseQuery({ seasonId, teamId: id, page, pageSize })}`;
      const teamRequests = [
        request(publishedQuery(`/teams/${encodeURIComponent(id)}?${baseQuery({ seasonId })}`, 'catalogPublicationId', publicationVersion)),
        request(rosterPath(1)),
        publicationVersion ? Promise.resolve(null) : cachedDetail(`standings|${cacheKey}`, () => request(`/standings?${baseQuery({ seasonId })}`)).catch(() => null),
        publicationVersion ? Promise.resolve(null) : cachedDetail(`matches|${cacheKey}`, () => request(resultsPath(1, 100))).catch(() => null)
      ];
      const scorerPromise = publicationVersion ? Promise.resolve({}) : cachedDetail(`scorer|${cacheKey}`, () => request(`/leaderboards?${baseQuery({ seasonId, teamId: id, metricDefinitionId: matchMetric('goals'), page: 1, pageSize: 1 })}`)).then(response => ({ response })).catch(error => ({ error }));
      const [teamRes, playersRes, standingsRes, matchesRes] = await Promise.all(teamRequests);
      if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
      const team = teamRes.data || {}; const memberships = items(playersRes.data);
      const standing = team.statistics && team.statistics.standings || standingsRes && standingsRes.data && (standingsRes.data.entries || []).find(entry => entry.teamId === id);
      const hero = node('div', 'real-team-hero real-glass-surface');
      const identity = node('div', 'real-team-identity');
      identity.append(media('team', id, coach.team(team.name), 'real-team-hero-crest'));
      const title = node('div', 'real-team-hero-copy'); title.append(node('span', 'real-overline', seasonLabel()), named('h2', '', coach.team(team.name||id)));
      identity.append(title); hero.append(identity);
      const spotlight = node('div', 'real-team-spotlight'); hero.append(spotlight);
      const scorerSlot = node('p', 'real-source-note', publicationVersion ? '历史目录版本未绑定队内射手。' : '正在读取队内射手…');
      spotlight.append(scorerSlot);
      if (!publicationVersion) scorerPromise.then(async scorerResult => {
        if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
        const scorer = scorerResult.response && scorerResult.response.data && scorerResult.response.data.entries[0];
        if (!scorer || !(scorer.value > 0)) {
          spotlight.replaceChildren(node('p', 'real-source-note', scorerResult.error ? '队内射手数据暂时无法读取。' : '此版本暂无队内进球记录。'));
          return;
        }
        let scorerPlayer = memberships.map(member => member.player).find(player => player && player.id === scorer.playerId);
        if (!scorerPlayer) { try { const response = await request(`/players/${encodeURIComponent(scorer.playerId)}`); scorerPlayer = response.data; } catch (error) { scorerPlayer = null; } }
        if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
        if (!scorerPlayer) { spotlight.replaceChildren(node('p', 'real-source-note', '队内射手数据暂时无法读取。')); return; }
        const scorerLink = action('', 'real-team-scorer', () => showPlayer(scorer.playerId, seasonId));
        scorerLink.append(node('small', '', '队内进球最多'), named('strong', '', scorerPlayer.name), node('span', '', `${scorer.value} 球`));
        scorerLink.title = '按本赛季逐场进球统计；并列时按球员 ID 稳定排序。';
        spotlight.replaceChildren(media('player', scorer.playerId, scorerPlayer.name, 'real-team-hero-player'), scorerLink);
      });
      const facts = node('div', 'real-team-facts');
      if (standing) {
        [['排名', standing.rank], ['积分', standing.points], ['进球', standing.goalsFor], ['净胜球', `${standing.goalDifference > 0 ? '+' : ''}${standing.goalDifference}`]].forEach(([label, value]) => facts.append(detailField(label, value)));
        facts.append(node('p', 'real-team-record', `${standing.played} 场 · ${standing.wins} 胜 · ${standing.draws} 平 · ${standing.losses} 负 · ${standing.goalsAgainst} 失球`));
      } else facts.append(detailField('目录覆盖', team.coverage));
      const keyMetrics = (team.statistics && team.statistics.teamMetrics) || {};
      [['预期进球', 'expectedGoals', ''], ['预期助攻', 'expectedAssists', ''], ['控球率', 'possessionPercentage', '%'], ['射门', 'totalScoringAtt', '']].forEach(([label, code, unit]) => {
        const metric = keyMetrics[code];
        if (!metric || metric.value == null) return;
        const field = detailField(label, metricText(metric.value, unit));
        field.title = `${metric.aggregation === 'AVERAGE' ? '场均' : '已知记录合计'} · ${metric.knownRows}/${metric.totalRows} 场有值`;
        facts.append(field);
      });
      hero.append(facts);
      const roster = detailSection(`赛季收录球员 · ${display(playersRes.meta && playersRes.meta.total, memberships.length)}`);
      const rosterGrid = node('div', 'real-roster-grid');
      remoteDetailList(roster, rosterGrid, playersRes, rosterSize, rosterPath, (list, member) => {
        if (!member.player) return;
        const player = member.player;
        const card = action('', 'real-roster-card', () => showPlayer(player.id, seasonId, publicationVersion));
        card.title = player.name;
        card.append(media('player', player.id, player.name, 'real-roster-photo'), named('strong', '', player.name), node('small', '', app.positionLabel(player.position)));
        list.append(card);
      }, detailSerial, revision);
      const overview = detailSection('球队概览');
      overview.append(node('p', 'real-roster-count', `赛季球员 ${display(playersRes.meta && playersRes.meta.total, memberships.length)} 人`));
      const seasonMatches = items(matchesRes?.data);
      teamSeasonSummary(overview, id, standing, seasonMatches);
      const teamMetrics = team.statistics && team.statistics.teamMetrics || {};
      const technical = node('div', 'real-player-metrics real-team-technical');
      const coverage = node('ul', 'real-coverage-list');
      [['expectedGoals', '赛季预期进球 (xG)'], ['expectedAssists', '赛季预期助攻 (xA)'], ['possessionPercentage', '场均控球率'], ['totalScoringAtt', '射门'], ['ontargetScoringAtt', '射正'], ['bigChanceCreated', '创造绝佳机会'], ['bigChanceMissed', '错失绝佳机会'], ['totalPass', '传球'], ['accuratePass', '成功传球'], ['totalTackle', '抢断'], ['interception', '拦截'], ['totalClearance', '解围'], ['duelWon', '对抗成功'], ['duelLost', '对抗失败'], ['wonCorners', '角球'], ['saves', '扑救'], ['totalYelCard', '黄牌'], ['totalRedCard', '红牌']].forEach(([code, label]) => {
        const metric = teamMetrics[code];
        if (metric?.value == null && !metric?.totalRows) return;
        const field = detailField(label, metricText(metric && metric.value, code === 'possessionPercentage' && metric && metric.value != null ? '%' : ''));
        const note = metric ? `${metric.aggregation === 'AVERAGE' ? '场均' : '已知记录合计'} · ${metric.knownRows}/${metric.totalRows} 场有值` : '此版本未提供球队统计';
        field.title = note; coverage.append(node('li', '', `${label}：${note}`));
        if (metric && metric.knownRows > 0 && metric.knownRows < metric.totalRows) field.append(node('small', 'real-metric-coverage', '部分场次'));
        technical.append(field);
      });
      if (technical.children.length) overview.append(node('h4', 'real-metric-group-title', '技术统计 · PL'), technical, sourceDisclosure('统计来源与覆盖', node('p', '', '排名与胜平负由已发布赛果计算；技术统计来自 PL_R3，控球率取已知场次平均，其余按已知记录累加。覆盖不足时不将空值当作 0。'), coverage));
      const results = detailSection('比赛结果');
      if (matchesRes) remoteDetailList(results, node('div', 'real-team-results'), { ...matchesRes, data:seasonMatches.slice(0,matchSize) }, matchSize, resultsPath, (list, match) => list.append(fixtureLine(match)), detailSerial, revision);
      else results.append(node('p', 'real-empty', publicationVersion ? '历史目录版本未绑定此页的比赛结果。' : '比赛结果暂时无法读取，请重试。'));
      if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
      mountGlassDetail('team', hero, [{ label: '球队概览', element: overview }, { label: '赛季球员', element: roster }, { label: '比赛结果', element: results }], '', { type: 'TEAM', subjectId: id, version: publicationVersion }, '球队概览');
    } catch (error) { if (revision === state.releaseRevision && detailSerial === state.detailSerial) showDetail('球队详情不可用', [['球队ID', id]], app.failureMessage(error)); }
  }
  /* 活动区域热图：用本赛季真实传球方向与半场成功传球次数推算区域密度。
     数据没有事件坐标，所以这是“传球分布热区”，不是跑位轨迹，页面上必须标明口径。 */
  async function loadZoneMetrics(id, seasonId) {
    // 这里必须显式带上活动发布的目录与数据版本：showPlayer 的 publicationVersion 可能是目录版本，
    // 直接当作 realPublicationId 传会让两套发布错配，服务端会判定“发布中没有此球员”。
    const release = app.getRelease() || {};
    const query = baseQuery({ seasonId, catalogPublicationId: release.catalogPublicationId, realPublicationId: release.realPublicationId });
    const response = await request(`/player-profiles/${encodeURIComponent(id)}?${query}`);
    const real = response && response.data && response.data.real;
    const archive = response.data?.archivedPassing;
    return archive ? { metrics: archive.metrics, season: archive.seasonId.split(':').pop().replace('-','/') + ' · 英超归档' }
      : { metrics: real?.realMetrics || {} };
  }

  function buildZoneHeat(metrics, seasonName) {
    const n = value => (typeof value === 'number' && isFinite(value) ? value : 0);
    if (![metrics.plLeftSidePasses, metrics.plRightSidePasses, metrics.plTotalPasses,
          metrics.plPassesOwnHalf, metrics.plPassesOppositionHalf].every(Number.isFinite)) return null;
    const left = n(metrics.plLeftSidePasses), right = n(metrics.plRightSidePasses), total = n(metrics.plTotalPasses);
    const mid = Math.max(0, total - left - right);
    const sideTotal = left + mid + right;
    const own = n(metrics.plPassesOwnHalf), opp = n(metrics.plPassesOppositionHalf);
    const halfTotal = own + opp;
    if (!sideTotal || !halfTotal) return null;
    const box = n(metrics.plTouchesOppositionBox);
    const lanes = [
      { key: 'left', label: '左路', weight: left / sideTotal },
      { key: 'mid', label: '中路', weight: mid / sideTotal },
      { key: 'right', label: '右路', weight: right / sideTotal }
    ];
    const halves = [
      { key: 'own', label: '本方半场', value: own, weight: own / halfTotal },
      { key: 'opp', label: '对方半场', value: opp, weight: opp / halfTotal }
    ];
    const cells = [];
    halves.forEach(half => lanes.forEach(lane => {
      const value = half.value * lane.weight;
      cells.push({ key: `${half.key}-${lane.key}`, label: `${half.label} · ${lane.label}`, value: value, share: half.weight * lane.weight });
    }));
    const maxValue = Math.max(...cells.map(cell => cell.value)) || 1;
    const totalValue = cells.reduce((sum, cell) => sum + cell.value, 0) || 1;

    // 把每个格子的强度折算成核密度采样点，交给通用热图组件渲染
    const LANE_Y = { left: 19, mid: 40, right: 61 }, HALF_X = { own: 34, opp: 88 };
    let seed = 20261203;
    const random = () => { seed = (seed * 1103515245 + 12345) % 2147483648; return seed / 2147483648; };
    const points = [];
    const SAMPLES = 180;
    cells.forEach(cell => {
      const [halfKey, laneKey] = cell.key.split('-');
      const count = Math.round(SAMPLES * (cell.value / totalValue));
      for (let i = 0; i < count; i++) {
        points.push([
          HALF_X[halfKey] + (random() - 0.5) * 18,
          LANE_Y[laneKey] + (random() - 0.5) * 10
        ]);
      }
    });
    if (box > 0) {
      const boxSamples = Math.max(14, Math.min(70, Math.round(box * 6)));
      for (let i = 0; i < boxSamples; i++) points.push([108 + (random() - 0.5) * 16, 40 + (random() - 0.5) * 26]);
    }

    const wrap = node('div', 'real-zone');
    const pitch = node('div', 'real-zone-pitch');
    const panel = node('div', 'real-zone-panel');
    const apps = n(metrics.plAppearances), mins = n(metrics.plMinutes);
    const seasonText = `${seasonName ? seasonName + ' 赛季' : '本赛季'}${apps ? ` ${apps} 场${mins ? ` / ${mins} 分钟` : ''}` : ''}`;
    panel.append(node('p', 'real-zone-caption', `${seasonText} · 成功传球 ${halfTotal} 次（本方 ${own} / 对方 ${opp}）`));
    const list = node('ul', 'real-zone-list');
    cells.slice().sort((a, b) => b.value - a.value).forEach(cell => {
      const row = node('li', 'real-zone-row');
      const bar = node('span', 'real-zone-bar');
      bar.style.setProperty('--zone-share', String(Math.max(0.04, cell.value / maxValue)));
      row.append(node('span', 'real-zone-name', cell.label), bar, node('strong', 'real-zone-value', `${Math.round(cell.value)} 次`), node('span', 'real-zone-share', `${(cell.share * 100).toFixed(1)}%`));
      list.append(row);
    });
    if (box > 0) {
      const row = node('li', 'real-zone-row is-box');
      const bar = node('span', 'real-zone-bar');
      bar.style.setProperty('--zone-share', '1');
      row.append(node('span', 'real-zone-name', '对方禁区触球'), bar, node('strong', 'real-zone-value', `${Math.round(box)} 次`), node('span', 'real-zone-share', '单列'));
      list.append(row);
    }
    panel.append(list);
    panel.append(node('p', 'real-zone-note', '按赛季传球方向与两半场成功传球次数估算活动重心。'));
    wrap.append(pitch, panel);

    const mount = () => {
      if (!window.FCPitchHeat || !pitch.isConnected) return;
      try {
        const heat = window.FCPitchHeat.create(pitch, { radius: 10, showPoints: false, theme: 'auto' });
        heat.setPoints(points);
      } catch (error) { pitch.replaceChildren(); }
    };
    if (window.FCPitchHeat) requestAnimationFrame(mount); else window.addEventListener('load', mount, { once: true });
    return wrap;
  }

  async function showPlayer(id, seasonId, publicationVersion) {
    const detailSerial = ++state.detailSerial;
    const revision = state.releaseRevision;
    try {
      const playerPath = publishedQuery(`/players/${encodeURIComponent(id)}`, 'catalogPublicationId', publicationVersion);
      const statsPath = publishedQuery(`/players/${encodeURIComponent(id)}/statistics?${baseQuery({ seasonId })}`, 'realPublicationId', publicationVersion);
      const [playerRes, statsRes] = await Promise.all([request(playerPath), request(statsPath)]);
      if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
      const player = playerRes.data || {}; const stats = statsRes.data || {};
      state.playerNames.set(id, player.name);
      const seasons = Array.isArray(stats.plSeasonObservations) ? stats.plSeasonObservations : [];
      const pl = seasons.find(row => row.seasonId === seasonId) || (!seasonId && seasons[0]) || {};
      const fpl = stats.fplDerived || {};
      const memberships = Array.isArray(player.memberships) ? player.memberships : [];
      const metricContext = { id, name: player.name, position: player.position, seasonId: seasonId || pl.seasonId || els.season.value,
        version: publicationVersion || (app.getRelease() || {}).realPublicationId,
        catalogPublicationId: publicationVersion || (app.getRelease() || {}).catalogPublicationId, statistics: stats };
      const seasonAssociation = memberships.find(row => row.associationType === 'SEASON_ASSOCIATION' && row.seasonId === seasonId);
      const hero = node('div', 'real-player-hero real-glass-surface');
      hero.append(media('player', id, player.name, 'real-player-hero-portrait'));
      const copy = node('div', 'real-player-hero-copy');
      copy.append(node('span', 'real-overline', seasonLabel()), named('h2', '', display(player.name, id)), node('p', '', app.positionLabel(player.position)));
      copy.append(action('在图中查看', 'quiet-button', () => {
        app.navigate('analytics', 'analysis');
        window.dispatchEvent(new CustomEvent('fc:analysis-focus', { detail: { domain: 'REAL', id, name: player.name, seasonId: metricContext.seasonId } }));
      }));
      hero.append(copy);
      const clubId = seasonAssociation ? seasonAssociation.teamId
        : (Array.isArray(player.teamIds) && player.teamIds.length ? player.teamIds[0] : null);
      if (clubId) {
        const badge = action('', 'real-player-team-badge', () => showTeam(clubId, seasonId || els.season.value));
        badge.title = `查看 ${teamName(clubId)} 球队`;
        badge.append(
          node('span', 'real-player-team-badge-label', '所属球队'),
          media('team', clubId, teamName(clubId), 'real-player-team-badge-crest'),
          named('strong', 'real-player-team-badge-name', teamName(clubId)),
          node('span', 'real-player-team-badge-cta', '查看球队 →')
        );
        hero.classList.add('has-team');
        hero.append(badge);
      }
      const zoneSeason = (state.seasons.find(item => item.id === seasonId) || {}).name || (seasonId ? '' : seasonLabel());
      const zones = detailSection('活动区域');
      const zoneHost = node('div', 'real-zone-host');
      zoneHost.append(node('p', 'real-zone-status', '正在读取本赛季传球分布…'));
      zones.append(zoneHost);
      const overview = detailSection('赛季数据');
      const metrics = node('div', 'real-player-metrics');
      [['进球', fpl.goals, 'goals'], ['出场', fpl.appearancesMinutesPositive, 'appearancesMinutesPositive'], ['上场分钟', fpl.minutes, 'minutes'], ['首发', fpl.starts, 'starts'], ['助攻 · 逐场', fpl.fplAssists, 'fplAssists'], ['助攻 · 英超归档', pl.plGoalAssists, 'plGoalAssists']].forEach(([label, value, code]) => metrics.append(playerMetricField(label, value, code, metricContext)));
      overview.append(metrics);
      const groups = [
        ['进攻与预期表现', [['expectedGoals', '预期进球 (xG)'], ['expectedAssists', '预期助攻 (xA)'], ['expectedGoalInvolvements', '预期进球参与 xGI'], ['penaltiesMissed', '罚失点球'], ['ownGoals', '乌龙球']]],
        ['防守与门将 · 逐场统计', [['fplCleanSheets', '零封 · 逐场'], ['goalsConceded', '失球 · 逐场'], ['expectedGoalsConceded', '预期失球 xGC'], ['saves', '扑救'], ['penaltiesSaved', '扑出点球'], ['clearancesBlocksInterceptions', '解围 / 封堵 / 拦截'], ['recoveries', '夺回球权'], ['tackles', '抢断'], ['defensiveContribution', '防守贡献 · 逐场']]],
        ['纪律记录', [['yellowCards', '黄牌'], ['redCards', '红牌']]],
        ['来源附加评分', [['totalPoints', '来源积分'], ['bonus', '附加分'], ['bps', '表现积分 (BPS)']]]
      ];
      const coverage = node('ul', 'real-coverage-list');
      groups.forEach(([heading, fields]) => {
        const grid = node('div', 'real-player-metrics');
        fields.forEach(([code, label]) => {
          const field = playerMetricField(label, fpl[code], code, metricContext);
          const known = fpl[`${code}KnownRows`];
          if (known != null) {
            field.title = `${known}/${fpl.observedRows} 条逐场观察有值`;
            coverage.append(node('li', '', `${label}：${field.title}`));
            if (known > 0 && known < fpl.observedRows) field.append(node('small', 'real-metric-coverage', '部分记录'));
          }
          grid.append(field);
        });
        overview.append(node('h4', 'real-metric-group-title', heading), grid);
      });
      const sources = node('details', 'real-stat-sources');
      sources.append(node('summary', '', '统计来源与覆盖'));
      const archived = node('div', 'real-player-metrics');
      [['英超归档进球', pl.plGoals, 'plGoals'], ['英超归档助攻', pl.plGoalAssists, 'plGoalAssists'], ['英超归档出场', pl.appearances, 'plAppearances'], ['英超归档分钟', pl.timePlayed, 'plMinutes']].forEach(([label, value, code]) => archived.append(playerMetricField(label, value, code, metricContext, pl.seasonId ? '源文件空白' : '没有本赛季归档记录')));
      sources.append(node('p', '', '出场按上场时间大于 0 分钟计。xG、xA 是来源提供的预期统计；逐场零封、失球与助攻遵循逐场来源定义。来源积分、BPS 和防守贡献按来源规则计分。英超归档为独立来源，保留空白，不混合两种助攻定义。'), archived, coverage);
      overview.append(sources);
      const associations = detailSection('球队来源观察');
      const associationList = node('div', 'real-player-association-list');
      memberships.forEach(row => {
        const entry = node('div', 'real-player-association-row');
        entry.append(media('team', row.teamId, teamName(row.teamId), 'real-player-association-crest'), node('span', '', `${teamName(row.teamId)} · ${display(row.associationType)}`));
        associationList.append(entry);
      });
      if (!memberships.length) associationList.append(node('p', 'real-empty', '未提供球队关联观察。'));
      associations.append(associationList);
      const matches = Array.isArray(stats.playerMatches) ? stats.playerMatches : [];
      const recent = playerMatchHistory(matches, publicationVersion);
      if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
      mountGlassDetail('player', hero, [{ label: '数据概览', element: overview }, { label: '活动区域', element: zones }, { label: '逐场记录', element: recent }, { label: '来源关联', element: associations }], '', { type: 'PLAYER', subjectId: id, version: publicationVersion }, '数据概览');
      loadZoneMetrics(id, metricContext.seasonId).then(({metrics, season}) => {
        if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
        const view = buildZoneHeat(metrics, season || zoneSeason);
        zoneHost.replaceChildren();
        if (!view) { zoneHost.append(node('p', 'real-zone-status', '该球员本赛季没有可用的传球区域统计。')); return; }
        zoneHost.append(view);
      }).catch(error => {
        if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
        const missing = error && (error.status === 404 || /没有此球员/.test(error.message || ''));
        zoneHost.replaceChildren(node('p', 'real-zone-status', missing ? '该球员本赛季没有可用的传球区域统计。' : '区域数据暂时无法读取。'));
      });
    } catch (error) { if (revision === state.releaseRevision && detailSerial === state.detailSerial) showDetail('球员详情不可用', [['球员ID', id]], app.failureMessage(error)); }
  }
  function playerMatchHistory(matches, publicationVersion) {
    const recent = detailSection('比赛表现');
    const played = matches.filter(match => match.minutes > 0);
    const toolbar = node('div', 'real-history-toolbar');
    const summary = node('p', '', `本赛季 ${played.length} 次出场 · 最近比赛在前`);
    let all = false, page = 1; const size = 10;
    const toggle = action('查看全部记录', 'real-glass-button', () => { all = !all; page = 1; render(); });
    const list = node('div', 'real-performance-list');
    const pager = localPager('球员逐场比赛跳转页码', value => { page = value; render(); });
    toolbar.append(summary, toggle); recent.append(toolbar, list, pager);
    function render() {
      toggle.textContent = all ? '只看出场比赛' : `查看全部 ${matches.length} 条记录`;
      toggle.setAttribute('aria-pressed', String(all));
      const ordered = (all ? matches : played).slice().sort((a, b) => (b.kickoffUtc || '').localeCompare(a.kickoffUtc || '') || (b.gameweek || 0) - (a.gameweek || 0) || b.matchId.localeCompare(a.matchId));
      list.replaceChildren();
      ordered.slice((page - 1) * size, page * size).forEach(match => {
        const row = action('', 'real-performance-row', event => showMatch(match.matchId, publicationVersion, event.currentTarget));
        const when = node('span', 'real-performance-date');
        when.append(node('strong', '', match.gameweek ? `第 ${match.gameweek} 轮` : '比赛'), node('small', '', kickoff(match.kickoffUtc)));
        const opponent = node('span', 'real-performance-opponent');
        if (match.opponentTeamId) {
          opponent.append(media('team', match.opponentTeamId, teamName(match.opponentTeamId), 'real-fixture-crest'), named('strong', '', teamName(match.opponentTeamId)), node('small', '', match.venue === 'HOME' ? '主场' : '客场'));
        } else opponent.append(node('strong', '', match.homeTeamId && match.awayTeamId ? `${teamName(match.homeTeamId)} / ${teamName(match.awayTeamId)}` : '比赛信息待补'), node('small', '', match.attributionQuality === 'NOT_APPLICABLE' ? '来源零分钟观察 · 该场归属不适用' : '球员归属待核对'));
        const score = node('span', 'real-performance-score');
        const known = hasScore(match);
        const own = match.venue === 'AWAY' ? match.awayGoals : match.homeGoals;
        const other = match.venue === 'AWAY' ? match.homeGoals : match.awayGoals;
        score.append(node('strong', '', known ? `${own} : ${other}` + (match.finished ? '' : ' 暂定') : '- : -'), node('small', '', known && match.venue ? (own > other ? '胜' : own < other ? '负' : '平') : '主队 : 客队'));
        if (known && match.venue) score.dataset.result = own > other ? 'win' : own < other ? 'loss' : 'draw';
        const minutes = node('span', 'real-performance-stat');
        minutes.append(node('strong', '', match.minutes == null ? '-' : match.minutes === 0 ? '未出场' : `${match.minutes}′`), node('small', '', match.minutes > 0 ? (match.starts === 1 ? '首发' : match.starts === 0 ? '替补' : '上场时间') : '上场时间'));
        const output = node('span', 'real-performance-output');
        [['进球', match.goals], ['助攻 · 逐场', match.fplAssists]].forEach(([label, value]) => { const stat = node('span', value > 0 ? 'highlight' : ''); stat.append(node('strong', '', value == null ? '-' : value), node('small', '', label)); output.append(stat); });
        if (match.yellowCards > 0 || match.redCards > 0) output.append(node('small', 'real-performance-cards', `${match.yellowCards > 0 ? `黄牌 ${match.yellowCards}` : ''} ${match.redCards > 0 ? `红牌 ${match.redCards}` : ''}`.trim()));
        row.append(when, opponent, score, minutes, output, node('span', 'real-fixture-chevron', '›')); list.append(row);
      });
      if (!ordered.length) list.append(node('p', 'real-empty', all ? '没有逐场记录。' : '暂无出场比赛，可切换查看全部记录。'));
      pager.update(page, ordered.length, size);
    }
    render(); return recent;
  }
  function teamSeasonSummary(overview, teamId, standing, matches) {
    const confirmed = matches.filter(match => match.finished && hasScore(match));
    const fields = [];
    if (standing) {
      fields.push(['已完赛',standing.played],['胜',standing.wins],['平',standing.draws],['负',standing.losses],
        ['进球',standing.goalsFor],['失球',standing.goalsAgainst],['净胜球',standing.goalDifference],['积分',standing.points]);
      if (standing.played > 0) fields.push(['胜率',Math.round(100*standing.wins/standing.played)+'%'],
        ['场均进球',metricText(standing.goalsFor/standing.played)],['场均失球',metricText(standing.goalsAgainst/standing.played)]);
    }
    if (confirmed.length) {
      const clean = confirmed.filter(m => (m.homeTeamId === teamId ? m.awayGoals : m.homeGoals) === 0).length;
      fields.push(['零封',clean]);
      for (const [key,label] of [['assists','助攻'],['saves','扑救'],['yellow_cards','黄牌'],['red_cards','红牌']]) {
        let total = 0, known = 0;
        for (const m of confirmed) {
          const stat = m.rawFields?.stats?.find(s => s.identifier === key);
          const rows = stat?.[m.homeTeamId === teamId ? 'h' : 'a'];
          if (!Array.isArray(rows) || rows.some(r => !Number.isFinite(r.value))) continue;
          known++;
          total += rows.reduce((n,row) => n + row.value,0);
        }
        if (known === confirmed.length) fields.push([label,total]);
      }
    }
    if (fields.length) {
      const grid = node('div','real-player-metrics team-season-grid');
      fields.forEach(([k,v]) => grid.append(detailField(k,v)));
      overview.append(node('h4','real-metric-group-title','赛季战绩 · 正式完场'),grid);
    }
    const recent = matches.filter(hasScore).sort((a,b) => b.kickoffUtc.localeCompare(a.kickoffUtc)).slice(0,5);
    if (recent.length) {
      const list = node('div','team-recent-games');
      recent.forEach(m => list.append(fixtureLine(m)));
      overview.append(node('h4','real-metric-group-title','最近五场'),list);
    }
  }
  function matchTimeline(match, version) {
    const section = detailSection('比赛时间线');
    const body = node('div', 'match-timeline-body');
    section.append(body);
    let loaded = false;
    async function load() {
      if (loaded) return;
      if (!hasScore(match) && !match.rawFields?.started) {
        body.replaceChildren(node('p', 'real-source-note', '开球时间 · ' + kickoff(match.kickoffUtc)));
        return;
      }
      loaded = true;
      body.replaceChildren(node('p', 'real-source-note', '正在读取比赛事件…'));
      try {
        const result = await request(publishedQuery('/matches/' + encodeURIComponent(match.id) + '/timeline', 'realPublicationId', version));
        if (result.data.matchId !== match.id) throw new Error('Match changed');
        const events = result.data.events;
        if (!events?.length) {
          loaded = false;
          body.replaceChildren(node('p', 'real-source-note', '本场尚无事件记录。'), action('刷新', 'quiet-button', load));
          return;
        }
        const labels = {goal:'进球', 'own goal':'乌龙球', 'penalty goal':'点球命中', 'penalty saved':'点球被扑',
          'penalty missed':'点球罚失', 'penalty won':'赢得点球', 'yellow card':'黄牌', 'second yellow card':'两黄变红',
          'red card':'红牌', substitution:'换人', 'contentious referee decisions':'VAR 判罚',
          'end 1':'上半场结束', 'end 2':'下半场结束', 'end 14':'全场结束', 'added time':'进入补时'};
        const list = node('ol','match-timeline');
        // Show the running score only when every goal agrees with the published fixture.
        const scoringSide = e => {
          if (!['goal','penalty goal','own goal'].includes(e.type)) return null;
          if (e.teamId !== match.homeTeamId && e.teamId !== match.awayTeamId) return null;
          return (e.teamId === match.homeTeamId) !== (e.type === 'own goal') ? 'home' : 'away';
        };
        const sides = events.map(scoringSide);
        const showScore = hasScore(match) && sides.filter(s => s === 'home').length === match.homeGoals
          && sides.filter(s => s === 'away').length === match.awayGoals;
        let half = 0, home = 0, away = 0;
        const name = id => id && state.playerNames.get(id);
        for (const event of events) {
          const type = event.type;
          const label = type === 'start' ? (++half === 1 ? '上半场开球' : '下半场开球') : labels[type];
          if (!label) continue;
          const item = node('li','timeline-event');
          item.dataset.type = type;
          const time = event.minute ? event.minute + '′' : type === 'start' ? (half === 1 ? '开球' : '易边') : type === 'end 14' ? '终场' : '—';
          const team = event.teamId ? coach.team(teamName(event.teamId)) : '';
          const who = name(event.playerId), other = name(event.otherPlayerId);
          const names = type === 'substitution' ? [who && '上场 ' + who, other && '下场 ' + other].filter(Boolean).join(' · ') : who;
          const description = node('div','timeline-copy');
          description.append(node('strong','',label));
          const side = scoringSide(event);
          if (showScore && side) {
            if (side === 'home') home++; else away++;
            description.append(node('span','timeline-score',home+' : '+away));
          }
          if (names) description.append(node('span','',names));
          item.append(node('time','',time),description,node('span','timeline-team',team || ''));
          list.append(item);
        }
        body.replaceChildren(list,node('p','real-source-note','事件来源 · Premier League'));
      } catch (_) {
        loaded = false;
        body.replaceChildren(node('p', 'real-source-note', '比赛事件加载失败。'),action('重新加载','quiet-button',load));
      }
    }
    return { label:'时间线', element:section, load };
  }
  async function showMatch(id, publicationVersion, source) {
    const motionOrigin = window.fcMotion?.beginMatch(source);
    const detailSerial = ++state.detailSerial;
    const revision = state.releaseRevision;
    try {
      const [response] = await Promise.all([request(publishedQuery(`/matches/${encodeURIComponent(id)}`, 'realPublicationId', publicationVersion)), ensurePlayerDirectory(els.season.value).catch(() => {})]); const data = response.data || {};
      if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
      const teams = Array.isArray(data.teamStatistics) ? data.teamStatistics : [];
      const players = Array.isArray(data.playerStatistics) ? data.playerStatistics : [];
      const hero = scoreStage(data); hero.classList.add('real-match-hero', 'real-glass-surface');
      const overview = detailSection('比赛概览');
      const facts = node('div', 'real-glass-facts');
      [['开球时间', kickoff(data.kickoffUtc)], ['比赛轮次', data.sourceGameweek], ['赛果状态', matchStatus(data)]].forEach(([label, value]) => facts.append(detailField(label, value)));
      overview.append(facts);
      if (revision !== state.releaseRevision || detailSerial !== state.detailSerial) return;
      mountGlassDetail('match', hero, [{ label: '概览', element: overview }, { label: '技术统计', element: comparison(teams, data.homeTeamId, data.awayTeamId, players, data) }, { label: '球员记录', element: matchPlayers(players, data.seasonId, data.homeTeamId, data.awayTeamId, publicationVersion) }, matchTimeline(data, publicationVersion)], '球队与球员统计口径不同；缺少的记录保持空白。', { type: 'MATCH', subjectId: id, version: publicationVersion }, '技术统计', motionOrigin);
    } catch (error) { if (revision === state.releaseRevision && detailSerial === state.detailSerial) showDetail('比赛详情不可用', [['比赛ID', id]], app.failureMessage(error)); }
    finally { window.fcMotion?.endTicket(motionOrigin); }
  }

  function applyFilters(locateUnique = false) {
    state.rankingAutoLocate = locateUnique === true && state.tab === 'leaderboards';
    clearTimeout(searchTimer); state.page = 1; state.rankingHighlights = [];
    if (state.calendarMode && els.date && els.date.value) state.calendarMonth = els.date.value.slice(0, 7);
    loadCurrentTab();
  }
  async function changeStructure(competitionChanged) {
    clearTimeout(searchTimer);
    const selection = ++state.structureSerial, revision = state.releaseRevision;
    state.serial += 1; state.detailSerial += 1; state.page = 1;
    state.calendarMatches = null; state.calendarMonth = ''; state.playerDirectoryPromise = null; state.playerNames.clear(); state.playerTeams.clear();
    setLoading('正在切换赛季…');
    try {
      if (competitionChanged) await loadSeasons(els.competition.value, revision, selection);
      else await loadStages(els.season.value, revision, selection);
      if (selection !== state.structureSerial || revision !== state.releaseRevision) return;
      if (els.season.value) await loadTeamNames(els.season.value, revision, selection);
      if (selection !== state.structureSerial || revision !== state.releaseRevision) return;
      await loadCurrentTab();
    } catch (error) { if (selection === state.structureSerial && revision === state.releaseRevision) { setStatus(app.failureMessage(error), true); els.content.inert = false; els.content.removeAttribute('aria-busy'); } }
  }
  mountDirectoryControls();
  els.rankingType.addEventListener('change', () => setTab(els.rankingType.value));
  els.competition.addEventListener('change', () => changeStructure(true));
  els.season.addEventListener('change', () => changeStructure(false));
  const bindFilter = (control, type, handler) => {
    if (window.jQuery) window.jQuery(control).on(type, event => { handler.call(control, event.originalEvent || event); });
    else control.addEventListener(type, handler);
  };
  bindFilter(els.stage, 'change', applyFilters);
  bindFilter(els.refresh, 'click', async () => {
    state.releaseRefreshInProgress += 1;
    try { await app.refreshRelease(); }
    catch (error) { setStatus(app.failureMessage(error), true); return; }
    finally { state.releaseRefreshInProgress -= 1; }
    await loadStructure();
  });
  bindFilter(els.apply, 'click', () => applyFilters(true));
  bindFilter(els.keyword, 'keydown', event => { if (event.key === 'Enter') { event.preventDefault(); applyFilters(true); } });
  bindFilter(els.keyword, 'input', () => { clearTimeout(searchTimer); state.serial += 1; state.detailSerial += 1; if (state.loaded) searchTimer = setTimeout(applyFilters, 400); });
  if (els.teamFilter) bindFilter(els.teamFilter, 'change', applyFilters);
  [els.date, els.gameweek].forEach(field => { if (field) { bindFilter(field, 'change', applyFilters); bindFilter(field, 'keydown', event => { if (event.key === 'Enter') { event.preventDefault(); applyFilters(); } }); } });
  if (els.calendarToggle) els.calendarToggle.addEventListener('click', () => { state.calendarMode = !state.calendarMode; state.page = 1; if (state.calendarMode && els.date && els.date.value) state.calendarMonth = els.date.value.slice(0, 7); els.calendarToggle.textContent = state.calendarMode ? '列表' : '月历'; loadCurrentTab(); });
  els.previous.addEventListener('click', () => { if (state.page > 1) { state.page -= 1; loadCurrentTab(); } });
  els.next.addEventListener('click', () => { if (state.page < pageCount(state.total, state.pageSize)) { state.page += 1; loadCurrentTab(); } });
  document.addEventListener('change', event => { if (event.target && event.target.id === 'real-metric') applyFilters(); });
  window.addEventListener('fc:release', event => {
    const releaseId = event.detail && event.detail.releaseId || null;
    if (releaseId === state.releaseId) return;
    state.releaseId = releaseId;
    state.releaseRevision += 1;
    clearDetailCache();
    clearTimeout(searchTimer); state.structureSerial += 1;
    state.serial += 1;
    state.detailSerial += 1;
    state.loaded = false;
    state.page = 1;
    state.competitions = []; state.seasons = []; state.stages = [];
    state.teamNames.clear(); state.playerNames.clear(); state.playerTeams.clear(); state.playerDirectoryPromise = null;
    state.calendarMatches = null; state.calendarMonth = '';
    els.content.replaceChildren(); els.detail.hidden = true; $('#real-view').classList.remove('real-detail-open');
    setStatus('数据已更新，正在准备新内容。');
    const realView = $('#real-view');
    if (realView && !realView.hidden && !state.releaseRefreshInProgress) loadStructure();
  });
  window.addEventListener('fc:open-real-record', async event => {
    const record = event.detail || {}; const type = String(record.type || '').toUpperCase(); const id = record.subjectId;
    if (!id || !['TEAM', 'PLAYER', 'MATCH'].includes(type)) return;
    if (type === 'PLAYER' && window.fcPlayerProfiles?.open) return window.fcPlayerProfiles.open({id,sources:record.version?{catalogPublicationId:record.version}:{},seasonId:record.seasonId});
    const tab = type === 'MATCH' ? 'matches' : type === 'TEAM' ? 'teams' : 'players';
    const fragment = type === 'MATCH' ? 'schedule' : tab;
    try {
      if (!state.loaded) await loadStructure();
      if (record.seasonId) {
        if (![...els.season.options].some(option => option.value === record.seasonId)) throw new Error('所选分析赛季不在当前发布目录中。');
        els.season.value = record.seasonId;
      }
      state.openingRecord = true;
      try { app.navigate('real', fragment, tab); } finally { state.openingRecord = false; }
      const loading = loadCurrentTab();
      const detailSerial = state.detailSerial;
      await loading;
      if (detailSerial !== state.detailSerial || $('#real-view').hidden) return;
      if (type === 'MATCH') await showMatch(id, record.version);
      else if (type === 'TEAM') await showTeam(id, els.season.value, record.version);
      else await showPlayer(id, els.season.value, record.version);
    } catch (error) { setStatus(app.failureMessage(error), true); }
  });
  window.addEventListener('fc:analysis-open-real', event => {
    const detail = event.detail || {};
    if (!detail.id) return;
    if (window.fcPlayerProfiles?.open) return window.fcPlayerProfiles.open({id:detail.id,sources:detail.version?{realPublicationId:detail.version}:{},seasonId:detail.seasonId});
    window.dispatchEvent(new CustomEvent('fc:open-real-record', { detail: { type: 'PLAYER', subjectId: detail.id,
      seasonId: detail.seasonId, version: detail.version || (app.getRelease() || {}).realPublicationId } }));
  });
  window.addEventListener('fc:navigate', event => {
    state.detailSerial += 1;
    if (event.detail && event.detail.view === 'real') {
      const requestedTab = event.detail.tab;
      setTab(requestedTab && tabTitles[requestedTab] ? requestedTab : location.hash === '#home' ? 'home' : 'matches', false);
      if (state.openingRecord) return;
      if (!state.loaded) loadStructure(); else loadCurrentTab();
    }
  });
  if (window.fcWorkspaceControls) window.fcWorkspaceControls.mountFilters(els.competition.closest('.filter-panel'), {title:'赛事筛选', contextControls:[els.competition,els.season,els.refresh], apply:()=>{applyFilters(true);}});
  window.addEventListener('fc:open-real-performance', async event => { const d=event.detail||{};if(!d.id)return;if(!state.loaded)await loadStructure();state.openingRecord=true;try{app.navigate('real','schedule','matches');}finally{state.openingRecord=false;}await loadCurrentTab();await showPlayer(d.id,d.seasonId,d.version); });
  const initialTabs = { home: 'home', schedule: 'matches', teams: 'teams', players: 'players', leaderboards: 'leaderboards', standings: 'standings', competitions: 'competitions' };
  setTab(initialTabs[location.hash.slice(1)] || 'home', false);
})();
