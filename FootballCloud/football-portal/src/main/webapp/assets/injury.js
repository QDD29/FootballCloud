// 用途：展示现实负荷风险和个人方案的伤情、康复操作。
/* 现实英超负荷按轮次聚合，个人伤情写入当前阵容方案。 */
(() => {
  'use strict';
  const app = window.fcApp;
  const host = document.querySelector('#injury-view');
  if (!app || !host) return;

  const LEVEL = { LOW: '低风险', MEDIUM: '中风险', HIGH: '高风险', UNKNOWN: '未知' };
  const POSITION_LABEL = { GK: '门将', DEF: '后卫', MID: '中场', FWD: '前锋' };
  const state = { booted: false, mode: 'pro', teams: [], teamId: null, gw: '20', serial: 0, playerId: null,
    squads: [], squadId: null, squadListSerial: 0, availability: null, writes: new Map() };

  host.innerHTML = `
    <header class="injury-hero">
      <div class="injury-hero-copy">
        <div class="eyebrow">智能数据 / 体能健康</div>
        <h1 id="injury-title">体能健康</h1>
        <p class="injury-lede">按公开逐场出场分钟评估负荷：近 2 场为短期窗口，近 8 场为基准窗口，锚点是最近一场比赛；切到第 38 轮即为赛季末。</p>
      </div>
      <nav class="injury-modes" aria-label="数据范围">
        <button type="button" data-mode="mine" aria-pressed="false">我的球队</button>
        <button type="button" data-mode="pro" aria-pressed="true">现实英超球队</button>
      </nav>
    </header>
    <section class="injury-controls" aria-label="负荷视图筛选">
      <form id="injury-filters" class="injury-filters">
        <label class="filter-field" id="injury-squad-field" hidden><span>我的阵容</span><select id="injury-squad" aria-label="我的阵容"><option value="">读取中…</option></select></label>
        <label class="filter-field" id="injury-team-field"><span>球队</span><select id="injury-team" aria-label="球队"><option value="">读取中…</option></select></label>
        <label class="filter-field"><span>轮次截面</span><select id="injury-gw" aria-label="轮次截面"><option value="20">第 20 轮</option></select></label>
        <button class="primary-button filter-submit" type="submit">应用视图 <span aria-hidden="true">→</span></button>
      </form>
      <div class="injury-controls-side">
        <span id="injury-meta" class="subtle">正在读取…</span>
        <button id="injury-refresh" class="quiet-button" type="button">↻ 刷新</button>
      </div>
    </section>
    <div class="injury-layout">
      <div class="injury-main">
        <div class="injury-metrics">
          <div class="injury-metric"><div class="k">阵容健康指数</div><div class="v" id="injury-health">—</div><div class="s" id="injury-health-note">按可靠出场样本计算</div></div>
          <div class="injury-metric is-high"><div class="k">高风险</div><div class="v" id="injury-high">—</div><div class="s">建议轮休或降低负荷</div></div>
          <div class="injury-metric is-medium"><div class="k">中风险</div><div class="v" id="injury-medium">—</div><div class="s">关注近 2 场负荷变化</div></div>
          <div class="injury-metric is-thin"><div class="k">出场样本不足</div><div class="v" id="injury-thin">—</div><div class="s">场次或分钟不足，仅供参考</div></div>
        </div>
        <section class="panel injury-board" aria-labelledby="injury-board-title">
          <div class="panel-heading"><div><span class="section-kicker">名单</span><h2 id="injury-board-title">负荷看板</h2></div><span id="injury-count" class="count-badge">未提供</span></div>
          <div id="injury-status" class="directory-status" role="status" aria-live="polite">正在读取…</div>
          <div class="table-scroll">
            <table class="data-table injury-table" hidden aria-label="球员负荷风险">
              <thead><tr><th scope="col">球员</th><th scope="col">位置</th><th scope="col">风险分</th><th scope="col">等级</th><th scope="col">负荷比</th><th scope="col">近 8 场场均</th><th scope="col">近 2 场</th></tr></thead>
              <tbody id="injury-rows"></tbody>
            </table>
          </div>
          <div class="injury-board-foot"><span id="injury-foot-left">—</span><span>点击球员查看因子分解</span></div>
        </section>
      </div>
      <aside class="panel injury-detail" id="injury-detail" aria-labelledby="injury-detail-title">
        <div class="panel-heading"><div><span class="section-kicker">选中球员</span><h2 id="injury-detail-title">健康档案</h2></div><span class="subtle" id="injury-detail-tag">未选择</span></div>
        <div class="injury-detail-body" id="injury-detail-body"><div class="injury-empty">点击左侧球员查看因子分解与近期负荷。</div></div>
      </aside>
    </div>
    <section class="panel injury-availability" id="injury-availability" hidden aria-labelledby="injury-availability-title">
      <div class="panel-heading">
        <div><span class="section-kicker">我的球队</span><h2 id="injury-availability-title">伤病与康复</h2></div>
        <span class="count-badge" id="injury-availability-count">—</span>
      </div>
      <div class="injury-availability-body" id="injury-availability-body"><div class="injury-empty">读取阵容后显示。</div></div>
    </section>
    <details class="panel injury-model">
      <summary>模型说明 · 窗口、权重与阈值</summary>
      <div class="injury-model-body" id="injury-model-body"><div class="injury-empty">正在读取…</div></div>
    </details>`;

  const el = id => host.querySelector('#injury-' + id);
  const esc = value => String(value == null ? '' : value).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));

  function squadPlaceholder(text) {
    const select = el('squad');
    const option = document.createElement('option');
    option.value = '';
    option.textContent = text;
    select.replaceChildren(option);
    select.value = '';
  }

  const positionText = player => {
    const group = POSITION_LABEL[player.positionGroup] || player.positionGroup || '—';
    return player.position && player.position !== player.positionGroup ? group + ' · ' + player.position : group;
  };

  function portrait(player, className) {
    if (window.fcMedia && typeof window.fcMedia.image === 'function') {
      const image = window.fcMedia.image('player', player.playerId, player.name, className);
      if (image instanceof HTMLElement) {
        if (image.tagName === 'IMG') image.loading = 'eager';
        image.querySelectorAll('img').forEach(node => { node.loading = 'eager'; });
        return image;
      }
    }
    const fallback = document.createElement('span');
    fallback.className = className;
    fallback.textContent = String(player.name || '?').slice(0, 1);
    fallback.setAttribute('aria-label', player.name || '');
    return fallback;
  }

  const gwQuery = () => state.gw ? '?gameweek=' + encodeURIComponent(state.gw) : '';
  const one = value => value == null ? '—' : Number(value).toFixed(1);
  const two = value => value == null ? '—' : Number(value).toFixed(2);
  const roundLabel = value => value == null ? '—' : '第 ' + value + ' 轮';

  function buildGameweeks() {
    const select = el('gw');
    select.replaceChildren();
    for (let i = 1; i <= 38; i++) {
      const option = document.createElement('option');
      option.value = String(i);
      option.textContent = i === 38 ? '第 38 轮（赛季末）' : '第 ' + i + ' 轮';
      select.append(option);
    }
    select.value = state.gw;
  }

  function setMode(mode) {
    state.mode = mode;
    host.querySelectorAll('[data-mode]').forEach(button => button.setAttribute('aria-pressed', String(button.dataset.mode === mode)));
    el('team-field').hidden = mode !== 'pro';
    el('squad-field').hidden = mode !== 'mine';
    renderAvailability();
  }

  async function loadTeams() {
    const body = await app.request('/teams?pageSize=100');
    const teams = (body.data || []).slice().sort((a, b) => String(a.name).localeCompare(String(b.name)));
    state.teams = teams;
    const select = el('team');
    select.replaceChildren(...teams.map(team => {
      const option = document.createElement('option');
      option.value = team.id;
      option.textContent = team.name;
      return option;
    }));
    state.teamId = (teams.find(team => /Liverpool/i.test(team.name)) || teams[0] || {}).id || null;
    if (state.teamId) select.value = state.teamId;
  }

  async function loadSquads() {
    const serial = ++state.squadListSerial;
    const session = app.getSession();
    if (!session.user) { state.squads = []; state.squadId = null; squadPlaceholder('未登录'); return false; }
    const [saves, lineups] = await Promise.all(['/me/lineup-saves', '/me/lineups'].map(path =>
      app.request(path).then(body => body.data || []).catch(() => [])
    ));
    if (serial !== state.squadListSerial) return null;
    const activated = new Set(saves.map(item => item.activatedFromLineupId).filter(Boolean));
    const merged = new Map();
    [...saves, ...lineups].forEach(item => {
      if (!item.archived && !item.activatedTo && !activated.has(item.id) &&
          Array.isArray(item.slots) && item.slots.length && !merged.has(item.id)) {
        merged.set(item.id, { ...item, name: item.name || item.teamName || '我的阵容' });
      }
    });
    const items = [...merged.values()];
    state.squads = items;
    if (!merged.has(state.squadId)) state.squadId = items[0]?.id || null;
    if (!items.length) { squadPlaceholder('无阵容方案'); return false; }
    const select = el('squad');
    select.replaceChildren(...items.map(item => {
      const option = document.createElement('option');
      option.value = item.id;
      option.textContent = item.name;
      return option;
    }));
    if (state.squadId) select.value = state.squadId;
    return items.length > 0;
  }

  const levelChip = level => {
    const value = LEVEL[level] ? level : 'UNKNOWN';
    return `<span class="injury-level" data-level="${value}">${LEVEL[value]}</span>`;
  };

  const scoreCell = score => {
    const value = score == null ? 0 : Number(score);
    const level = score == null ? 'UNKNOWN' : value >= 55 ? 'HIGH' : value >= 28 ? 'MEDIUM' : 'LOW';
    return `<div class="injury-score"><span class="bar"><i data-level="${level}" style="width:${Math.max(value, 2)}%"></i></span><span class="val">${score == null ? '—' : score}</span></div>`;
  };

  function renderRows(players) {
    const tbody = el('rows');
    tbody.replaceChildren();
    (players || []).forEach(player => {
      const row = document.createElement('tr');
      row.dataset.player = player.playerId;
      row.tabIndex = 0;
      row.setAttribute('aria-selected', 'false');
      row.innerHTML = `
        <td><div class="injury-person"><span class="injury-head" data-slot="head"></span><span class="who">${esc(player.name)}</span></div></td>
        <td><span class="pos">${esc(positionText(player))}</span></td>
        <td>${scoreCell(player.score)}</td>
        <td>${levelChip(player.level)}${player.reliable ? '' : '<span class="injury-flag" title="出场场次或分钟不足，分数仅供参考">样本少</span>'}</td>
        <td class="num">${player.loadComparable && player.loadRatio != null ? two(player.loadRatio) : '—'}</td>
        <td class="num">${one(player.chronicPerMatch)}</td>
        <td class="num">${player.acuteMinutes == null ? '—' : Math.round(Number(player.acuteMinutes))}</td>`;
      row.querySelector('[data-slot="head"]').replaceWith(portrait(player, 'injury-head'));
      const choose = () => {
        tbody.querySelectorAll('tr').forEach(other => other.setAttribute('aria-selected', 'false'));
        row.setAttribute('aria-selected', 'true');
        state.playerId = player.playerId;
        state.autoPick = false;
        loadPlayer(player.playerId);
      };
      row.addEventListener('click', choose);
      row.addEventListener('keydown', event => { if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); choose(); } });
      tbody.append(row);
    });
    el('status').hidden = true;
    host.querySelector('.injury-table').hidden = false;
    const rows = Array.from(tbody.querySelectorAll('tr'));
    const active = state.playerId && rows.find(row => row.dataset.player === state.playerId);
    if (active) active.setAttribute('aria-selected', 'true');
    else if (rows.length) {
      const first = rows[0];
      first.setAttribute('aria-selected', 'true');
      state.playerId = first.dataset.player;
      state.autoPick = true;
      loadPlayer(state.playerId);
    }
  }

  function renderBoard(data) {
    const counts = data.levelCounts || {};
    el('health').textContent = data.healthIndex == null ? '—' : (Number(data.healthIndex) * 100).toFixed(1);
    el('health-note').textContent = data.mode === 'mine' ? '按本队出场样本计算' : '按可靠出场样本计算';
    el('high').textContent = counts.high == null ? '—' : counts.high;
    el('medium').textContent = counts.medium == null ? '—' : counts.medium;
    el('thin').textContent = data.scoredPlayers == null ? '—' : Math.max(0, (data.scoredPlayers || 0) - (data.reliablePlayers || 0));
    el('count').textContent = (data.players || []).length + ' 人';
    el('foot-left').textContent = '已评分 ' + (data.scoredPlayers || 0) + ' 人 · 可靠出场样本 ' + (data.reliablePlayers || 0) + ' 人';
    renderRows(data.players);
  }

  function summarize(players, label) {
    const scored = players.filter(player => player.score != null);
    const reliable = players.filter(player => player.reliable);
    const average = scored.length ? scored.reduce((sum, player) => sum + Number(player.score || 0), 0) / scored.length : null;
    return {
      mode: 'mine',
      teamName: label,
      healthIndex: average == null ? null : (100 - average) / 100,
      levelCounts: {
        high: players.filter(player => player.level === 'HIGH').length,
        medium: players.filter(player => player.level === 'MEDIUM').length
      },
      scoredPlayers: scored.length,
      reliablePlayers: reliable.length,
      players
    };
  }

  // 伤情状态只作用于「我的球队」，存在浏览器本地：不入库，也不改队友的交易/训练模块。
  // 时长口径与训练模块保持一致：轮休 24 小时、轻伤 72 小时、伤停 168 小时（真实时间），到期后才可确认复出。
  const INJURY_TIERS = {
    REST: { label: '建议轮休', hours: 24 },
    LIGHT: { label: '轻伤', hours: 72 },
    STRIKE: { label: '伤停', hours: 168 }
  };

  function injuryState(record) {
    if (!record) return { status: 'HEALTHY', label: '无伤情登记', detail: '' };
    const left = record.remainingHours == null
      ? Math.max(0, Number(record.finishesAt || 0) - Date.now()) / 3600000
      : Number(record.remainingHours);
    if (record.status === 'READY' || left <= 0) return { status: 'READY', label: '待确认复出', detail: '' };
    return { status: 'RECOVERING', label: record.tier === 'REST' ? '轮休中' : '康复中',
      detail: '剩 ' + Math.max(1, Math.round(left)) + ' 小时' };
  }

  const injuryPath = squadId => '/me/lineup-saves/' + encodeURIComponent(squadId) + '/injuries';

  function renderAvailability() {
    const panel = el('availability');
    if (!panel) return;
    panel.hidden = state.mode !== 'mine';
    if (state.mode !== 'mine') return;
    const body = el('availability-body');
    const availability = state.availability;
    el('availability-count').textContent = '—';
    if (el('squad').value && el('squad').value !== state.squadId) {
      body.innerHTML = '<div class="injury-empty">请应用所选阵容后再操作。</div>';
      return;
    }
    if (availability?.status === 'loading') {
      body.innerHTML = '<div class="injury-empty">正在读取伤情…</div>';
      return;
    }
    if (availability?.status === 'failed') {
      body.innerHTML = '<div class="injury-empty">这份阵容的伤情暂时无法读取。 <button class="quiet-button" type="button" data-injury-action="retry">重试</button></div>';
      return;
    }
    const players = availability?.players || [];
    if (!players.length) { panel.hidden = true; return; }
    const records = new Map(availability.records.map(record => [record.playerId, record]));
    const counts = { HEALTHY: 0, RECOVERING: 0, READY: 0 };
    body.innerHTML = players.map(player => {
      const record = records.get(player.playerId);
      const st = injuryState(record);
      counts[st.status]++;
      const tier = record ? (INJURY_TIERS[record.tier] || {}).label || '' : '';
      const disabled = availability.busy ? 'disabled' : '';
      const actions = !record
        ? `<button class="quiet-button" type="button" data-injury-action="set" data-tier="REST" data-player="${esc(player.playerId)}" ${disabled}>轮休</button>
           <button class="quiet-button" type="button" data-injury-action="set" data-tier="LIGHT" data-player="${esc(player.playerId)}" ${disabled}>轻伤</button>
           <button class="quiet-button" type="button" data-injury-action="set" data-tier="STRIKE" data-player="${esc(player.playerId)}" ${disabled}>伤停</button>`
        : `<button class="primary-button" type="button" data-injury-action="complete" data-record="${esc(record.id)}" ${st.status === 'READY' ? disabled : 'disabled'}>确认复出</button>
           <button class="quiet-button" type="button" data-injury-action="clear" data-record="${esc(record.id)}" ${disabled}>解除</button>`;
      return `<div class="injury-avail-row">
        <span class="injury-avail-name">${esc(player.name)}${player.hasLoad ? '' : '<small class="subtle"> · 负荷暂无数据</small>'}</span>
        <span class="injury-stat" data-status="${st.status}">${esc(tier ? tier + ' · ' : '')}${esc(st.label)}<em>${esc(st.detail)}</em></span>
        <span class="injury-avail-actions">${actions}</span>
      </div>`;
    }).join('');
    el('availability-count').textContent = '无伤情登记 ' + counts.HEALTHY +
      ' · 记录未到期 ' + counts.RECOVERING + ' · 待确认复出 ' + counts.READY;
  }

  function bindAvailability() {
    const body = el('availability-body');
    if (!body) return;
    body.addEventListener('click', async event => {
      const button = event.target.closest('button[data-injury-action]');
      const availability = state.availability;
      if (!button || button.disabled || !body.contains(button) || state.mode !== 'mine' ||
          !availability || availability.busy || availability.squadId !== el('squad').value) return;
      const action = button.dataset.injuryAction;
      if (action === 'retry') { await refresh(); return; }
      if (availability.status !== 'ready') return;
      const base = injuryPath(availability.squadId);
      availability.busy = true;
      renderAvailability();
      let pending;
      try {
        if (action === 'set') {
          pending = app.request(base, {
            method: 'POST',
            body: JSON.stringify({ playerId: button.dataset.player, tier: button.dataset.tier })
          });
        } else if (action === 'complete') {
          pending = app.request(base + '/' + encodeURIComponent(button.dataset.record) + '/complete', { method: 'POST', body: '{}' });
        } else if (action === 'clear') {
          pending = app.request(base + '/' + encodeURIComponent(button.dataset.record), { method: 'DELETE' });
        }
        if (pending) {
          state.writes.set(availability.squadId, pending);
          availability.records = (await pending).data.injuries;
        }
      } catch (failure) {
        if (state.availability !== availability || state.mode !== 'mine') return;
        el('status').hidden = false;
        el('status').classList.add('error');
        el('status').textContent = '伤情操作失败：' + (failure.message || '未知错误');
      } finally {
        if (state.writes.get(availability.squadId) === pending) state.writes.delete(availability.squadId);
        availability.busy = false;
        if (state.availability === availability) renderAvailability();
      }
    });
  }

  async function loadTeam() {
    if (!state.teamId) return;
    const serial = ++state.serial;
    el('status').hidden = false;
    el('status').classList.remove('error');
    el('status').textContent = '正在读取 ' + (el('team').selectedOptions[0]?.textContent || '') + ' 的负荷风险…';
    try {
      const body = await app.request('/injury/teams/' + encodeURIComponent(state.teamId) + gwQuery());
      if (serial !== state.serial) return;
      const data = body.data || {};
      el('meta').textContent = (data.teamName || '') + ' · ' + (state.gw ? '第 ' + state.gw + ' 轮截面' : '赛季末截面');
      renderBoard(data);
    } catch (failure) {
      if (serial !== state.serial) return;
      el('status').hidden = false;
      el('status').classList.add('error');
      el('status').textContent = '读取失败：' + (failure.message || '未知错误');
    }
  }

  async function squadPlayerDetails(squad, slots) {
    if (squad.contextType !== 'SIMULATION') return new Map();
    const wanted = new Set(slots.map(slot => slot.playerId));
    const players = new Map();
    const market = '/scenarios/' + encodeURIComponent(squad.contextId) + '/market';
    for (let page = 1; page <= 20 && players.size < wanted.size; page++) {
      const query = new URLSearchParams({ page, pageSize: 100, clubId: squad.actingClub });
      try {
        const body = await app.request(market + '?' + query);
        const rows = body.data || [];
        rows.forEach(player => { if (wanted.has(player.id)) players.set(player.id, player); });
        if (rows.length < 100 || page * 100 >= Number(body.meta?.total)) break;
      } catch (_) { break; }
    }
    return players;
  }

  async function loadSquad() {
    const serial = ++state.serial;
    const squad = state.squads.find(item => item.id === state.squadId);
    const availability = squad ? { squadId: squad.id, status: 'loading' } : null;
    state.availability = availability;
    renderAvailability();
    el('status').hidden = false;
    el('status').classList.remove('error');
    host.querySelector('.injury-table').hidden = true;
    if (!squad) {
      el('status').textContent = app.getSession().user
        ? '还没有阵容方案。请到「我的工作台」创建阵容后再回来。'
        : '未登录。请先登录，并在「我的工作台」创建阵容方案。';
      el('meta').textContent = '我的球队 · 无可用阵容';
      el('health').textContent = '—';
      el('high').textContent = '—';
      el('medium').textContent = '—';
      el('thin').textContent = '—';
      el('count').textContent = '0 人';
      el('foot-left').textContent = '—';
      renderRows([]);
      renderAvailability();
      return;
    }
    const slots = squad.slots.filter(slot => slot.playerId);
    el('status').textContent = '正在读取「' + squad.name + '」的 ' + slots.length + ' 名球员…';
    el('meta').textContent = squad.name + ' · ' + slots.length + ' 名阵容球员 · ' +
      (state.gw ? '第 ' + state.gw + ' 轮截面' : '赛季末截面');
    try {
      const query = gwQuery();
      const injuryRecords = (async () => {
        await state.writes.get(squad.id)?.catch(() => {});
        return app.request(injuryPath(squad.id)).then(body => {
          if (body.data?.lineupId !== squad.id || !Array.isArray(body.data.injuries)) return null;
          return body.data.injuries;
        }).catch(() => null);
      })();
      const details = await squadPlayerDetails(squad, slots);
      const responses = await Promise.all(slots.map(async slot => {
        const detail = details.get(slot.playerId);
        const realId = slot.playerId.startsWith('REAL:') ? slot.playerId : detail?.playerProfile?.realPlayerId;
        const load = realId ? await app.request('/injury/players/' + encodeURIComponent(realId) + query)
          .then(body => body.data || null)
          .catch(() => null) : null;
        let name = detail?.name || load?.name || slot.name;
        if (!name && squad.contextType === 'GAME') {
          const snapshot = new URLSearchParams({ snapshotId: squad.contextId });
          name = await app.request('/game/players/' + encodeURIComponent(slot.playerId) + '/attributes?' + snapshot)
            .then(body => body.data?.name).catch(() => null);
        }
        return { load, player: { playerId: slot.playerId, name: name || slot.playerId, hasLoad: load?.risk?.score != null } };
      }));
      const records = await injuryRecords;
      if (serial !== state.serial) return;
      const players = responses.map(result => result.load).filter(Boolean).map(data => {
        const risk = data.risk || {};
        return {
          playerId: data.playerId, name: data.name, position: data.position, positionGroup: data.positionGroup,
          score: risk.score, level: risk.level, reliable: risk.reliable, loadRatio: risk.loadRatio,
          chronicPerMatch: risk.chronicPerMatch, consecutiveAppearances: risk.consecutiveAppearances,
          loadComparable: risk.loadComparable, acuteMinutes: risk.acuteMinutes, acuteMatches: risk.acuteMatches
        };
      }).sort((a, b) => Number(b.score || 0) - Number(a.score || 0));
      availability.players = responses.map(result => result.player);
      availability.records = records;
      availability.status = records === null ? 'failed' : 'ready';
      renderBoard(summarize(players, squad.name));
      renderAvailability();
    } catch (failure) {
      if (serial !== state.serial) return;
      availability.status = 'failed';
      renderAvailability();
      el('status').hidden = false;
      el('status').classList.add('error');
      el('status').textContent = '读取失败：' + (failure.message || '未知错误');
    }
  }

  // 三项因子权重固定为 50 / 35 / 15，后端不再有年龄因子。
  const NOMINAL_WEIGHT = { loadSpike: 50, matchVolume: 35, consecutiveAppearances: 15 };

  const factorsHtml = factors => {
    const list = factors || [];
    const rows = list.map(factor => {
      const percent = Math.round((factor.value == null ? 0 : Number(factor.value)) * 100);
      const weight = NOMINAL_WEIGHT[factor.code] || Math.round((Number(factor.weight) || 0) * 100);
      return `<div class="injury-factor">
      <div class="row"><span><i class="dot" data-factor="${esc(factor.code)}"></i>${esc(factor.label)} · 权重 ${weight}%</span><span>当前水平 ${percent}%</span></div>
      <div class="track"><i data-factor="${esc(factor.code)}" style="width:${percent}%;opacity:${percent > 0 ? 1 : 0}"></i></div>
    </div>`;
    }).join('');
    if (!rows) return '<div class="injury-empty">暂无因子</div>';
    return rows;
  };

  function timelineHtml(rows) {
    if (!rows || !rows.length) return '<div class="injury-empty">暂无出场记录</div>';
    const max = Math.max.apply(null, rows.map(row => Number(row.minutes) || 0).concat([1]));
    const BAR_HEIGHT = 63;
    const bars = rows.slice().reverse().map(row => {
      const minutes = Number(row.minutes) || 0;
      const height = Math.max(Math.round((minutes / max) * BAR_HEIGHT), 2);
      const label = row.gameweek == null ? '—' : 'R' + row.gameweek;
      return `<div class="col" title="${esc(label)} · ${esc(minutes)} 分钟"><i style="height:${height}px"></i><span>${esc(label)}</span></div>`;
    }).join('');
    return `<div class="injury-timeline">${bars}</div><div class="injury-timeline-caption">最近 ${rows.length} 场出场分钟（按轮次）</div>`;
  }

  function renderDetail(body) {
    const data = body.data || {};
    const risk = data.risk || {};
    const level = LEVEL[risk.level] ? risk.level : 'UNKNOWN';
    el('detail-tag').textContent = data.teamName || '—';
    el('detail-body').innerHTML = `
      <div class="injury-detail-person">
        <span id="injury-detail-head"></span>
        <div>
          <div class="injury-detail-name">${esc(data.name || '')}</div>
          <div class="injury-detail-sub">${esc(positionText(data))}</div>
        </div>
      </div>
      <div class="injury-detail-score">
        <strong class="injury-score-value" data-level="${level}">${risk.score == null ? '—' : risk.score}</strong>
        <div><span class="injury-level" data-level="${level}">${LEVEL[level]}</span>
          <div class="meta">${esc(positionText(data))} · 锚点 ${esc(roundLabel(risk.anchorGameweek))}</div>
        </div>
      </div>
      <div class="injury-detail-facts">
        <div>近 2 场分钟<strong>${risk.acuteMinutes == null ? '—' : Math.round(Number(risk.acuteMinutes))}</strong></div>
        <div>近 8 场场均<strong>${one(risk.chronicPerMatch)}</strong></div>
        <div>负荷比<strong>${risk.loadComparable && risk.loadRatio != null ? two(risk.loadRatio) : '不可比'}</strong></div>
        <div>连续出场<strong>${risk.consecutiveAppearances == null ? '—' : risk.consecutiveAppearances} 场</strong></div>
        <div>出场与分钟<strong>${risk.appearances || 0} 场 / ${risk.totalMinutes || 0} 分钟</strong></div>
      </div>
      <div class="section-kicker">因子分解</div>
      <div style="margin:8px 0 16px">${factorsHtml(data.factors)}</div>
      <div class="section-kicker">近期负荷</div>
      ${timelineHtml(data.timeline)}`;
    const headSlot = el('detail-head');
    if (headSlot) headSlot.replaceWith(portrait(data, 'injury-head-large'));
    const detail = host.querySelector('#injury-detail');
    const rect = detail.getBoundingClientRect();
    if (!state.autoPick && window.matchMedia('(max-width: 1180px)').matches && (rect.top > window.innerHeight - 160 || rect.bottom < 80)) detail.scrollIntoView({ block: 'start' });
  }

  async function loadPlayer(playerId) {
    const serial = state.serial;
    el('detail-body').innerHTML = '<div class="injury-empty">正在读取…</div>';
    try {
      const body = await app.request('/injury/players/' + encodeURIComponent(playerId) + gwQuery());
      if (serial !== state.serial) return;
      renderDetail(body);
    } catch (failure) {
      if (serial !== state.serial) return;
      el('detail-body').innerHTML = `<div class="injury-empty">读取失败：${esc(failure.message || '未知错误')}</div>`;
    }
  }

  async function loadModel() {
    try {
      const body = await app.request('/injury/model');
      const model = body.data || {};
      const weights = model.weights || {};
      const reliability = model.reliability || {};
      el('model-body').innerHTML = `
        <div class="injury-kv">
          <div><div class="k">规则版本</div><div class="v">${esc(model.ruleVersion || '—')}</div></div>
          <div><div class="k">窗口（按场次）</div><div class="v">近 ${esc(model.windows?.acuteMatches)} 场 · 近 ${esc(model.windows?.chronicMatches)} 场</div></div>
          <div><div class="k">分级阈值</div><div class="v">高 ≥ ${esc(model.thresholds?.high)} · 中 ≥ ${esc(model.thresholds?.medium)}</div></div>
          <div><div class="k">负荷比起算</div><div class="v">＞ ${esc(model.thresholds?.loadRatioFrom)}</div></div>
          <div><div class="k">因子权重</div><div class="v">负荷突增 ${Math.round((weights.loadSpike || 0) * 100)}% · 场均负荷 ${Math.round((weights.matchVolume || 0) * 100)}% · 连续出场 ${Math.round((weights.consecutiveAppearances || 0) * 100)}%</div></div>
          <div><div class="k">可靠样本门槛</div><div class="v">≥ ${esc(reliability.minMinutes)} 分钟 · ≥ ${esc(reliability.minAppearances)} 场</div></div>
          <div><div class="k">负荷比门槛</div><div class="v">近 8 场场均 ＜ ${esc(reliability.minComparableChronicPerMatch)} 分钟时，负荷突增不参与评分</div></div>
          <div><div class="k">连续出场口径</div><div class="v">从最近一场往前连续出场（≥45 分钟）的场次，3 场以内记 0，连续 8 场记满分</div></div>
          <div><div class="k">锚点口径</div><div class="v">${esc(model.anchor || '—')}</div></div>
        </div>`;
    } catch (failure) {
      el('model-body').innerHTML = `<div class="injury-empty">模型说明读取失败：${esc(failure.message || '未知错误')}</div>`;
    }
  }

  async function refresh() {
    if (state.mode === 'mine') return loadSquad();
    return loadTeam();
  }

  async function boot() {
    if (state.booted) return;
    state.booted = true;
    buildGameweeks();
    try {
      await loadTeams();
    } catch (failure) {
      el('status').hidden = false;
      el('status').classList.add('error');
      el('status').textContent = '球队列表读取失败：' + (failure.message || '未知错误');
    }
    let hasSquad = false;
    try { hasSquad = await loadSquads(); } catch (_) { hasSquad = false; }
    bindAvailability();
    window.setInterval(() => {
      if (el('availability') && !el('availability').hidden) renderAvailability();
    }, 30000);
    if (hasSquad !== null && !state.picked) setMode(hasSquad ? 'mine' : 'pro');
    await refresh();
    loadModel();
  }

  host.querySelectorAll('[data-mode]').forEach(button => button.addEventListener('click', () => {
    if (state.mode === button.dataset.mode) return;
    state.picked = true;
    setMode(button.dataset.mode);
    state.playerId = null;
    el('detail-body').innerHTML = '<div class="injury-empty">点击左侧球员查看因子分解与近期负荷。</div>';
    el('detail-tag').textContent = '未选择';
    refresh();
  }));

  el('filters').addEventListener('submit', event => {
    event.preventDefault();
    state.gw = el('gw').value;
    state.teamId = el('team').value;
    state.squadId = el('squad').value || state.squadId;
    state.playerId = null;
    el('detail-body').innerHTML = '<div class="injury-empty">点击左侧球员查看因子分解与近期负荷。</div>';
    el('detail-tag').textContent = '未选择';
    refresh();
  });
  el('team').addEventListener('change', () => { state.teamId = el('team').value; });
  el('squad').addEventListener('change', renderAvailability);
  el('gw').addEventListener('change', () => { state.gw = el('gw').value; });
  el('refresh').addEventListener('click', () => { state.teamId = el('team').value; state.squadId = el('squad').value || state.squadId; state.gw = el('gw').value; refresh(); });

  window.addEventListener('fc:navigate', event => {
    if (event.detail && event.detail.view === 'injury') boot();
  });
  // 登录/切换工作区后重新读取个人阵容；用户还没手动选过模式时自动切到「我的球队」。
  window.addEventListener('fc:session', () => {
    if (!state.booted) return;
    if (state.mode === 'mine') {
      ++state.serial;
      state.availability = null;
      renderAvailability();
    }
    loadSquads().then(hasSquad => {
      if (hasSquad === null) return;
      if (!state.picked && hasSquad) { setMode('mine'); refresh(); return; }
      if (state.mode === 'mine') refresh();
    }).catch(() => {});
  });
  if (document.documentElement.dataset.workspaceView === 'injury' || location.hash === '#injury') boot();
})();
