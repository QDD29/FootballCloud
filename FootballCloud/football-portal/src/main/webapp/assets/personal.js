(() => {
  'use strict';
  const app = window.fcApp;
  if (!app) return;
  const $ = selector => document.querySelector(selector);
  const els = {
    favorites: $('#favorites-content'), lineups: $('#lineups-content'), loadFavorites: $('#load-favorites'), loadLineups: $('#load-lineups'),
    form: $('#lineup-form'), workspace: $('#lineup-workspace'), season: $('#lineup-season'), slots: $('#lineup-slots'), bench: $('#lineup-bench'), status: $('#lineup-status'), cancelEdit: $('#lineup-cancel-edit'), saveButton: $('#lineup-save-button'),
    playerSearch: $('#lineup-player-search'), playerSearchButton: $('#lineup-player-search-button'), playerCount: $('#lineup-player-count'), playerPage: $('#lineup-player-page'), playerPrev: $('#lineup-player-prev'), playerNext: $('#lineup-player-next'),
    context: $('#lineup-context'), snapshot: $('#lineup-snapshot'), scenario: $('#lineup-scenario'), club: $('#lineup-acting-club'), memberForm: $('#workspace-member-form'), memberWorkspace: $('#member-workspace')
  };
  const state = { user: null, workspaces: [], release: null, draftRelease: null, draftTouched: false, structureSerial: 0, playerRequestSerial: 0, seasons: [], players: [], playerPage: 1, playerPageSize: 30, playerTotal: 0, playerNames: new Map(), playerMediaRefs: new Map(), slotValues: new Map(), editingLineup: null, favorites: [], lineups: [] };
  function display(value, fallback = '未提供') { return value === undefined || value === null || value === '' ? fallback : String(value); }
  function list(data) { return Array.isArray(data) ? data : data && Array.isArray(data.items) ? data.items : []; }
  const favoriteTypeLabels = { GAME_PLAYER: 'FC 26 球员', PLAYER: '英超球员', TEAM: '英超球队', MATCH: '英超比赛' };
  function setStatus(text, error = false) { els.status.textContent = text; els.status.classList.toggle('error', error); els.status.setAttribute('aria-live', error ? 'assertive' : 'polite'); }
  function query(obj) { const params = new URLSearchParams(); Object.entries(obj).forEach(([key, value]) => { if (value !== undefined && value !== null && value !== '') params.set(key, value); }); return params.toString(); }
  function workspaceName(item) { return item.name || item.displayName || (item.role === 'OWNER' ? '我的工作空间' : '共享工作空间'); }
  function media(kind, id, name) {
    if (window.fcMedia && typeof window.fcMedia.image === 'function') return window.fcMedia.image(kind, id, name, 'entity-thumb');
    const fallback = document.createElement('span'); fallback.className = 'entity-thumb fc-media-fallback'; fallback.textContent = kind === 'team' ? '◈' : 'FC'; fallback.setAttribute('aria-label', `${name}暂无图片`); return fallback;
  }
  function originalPlayerId(player) {
    if (!player || !player.subjectRef) return null;
    if (player.originType === 'GAME' && String(player.subjectRef).startsWith('GAME:FC26:PLAYER:')) return player.subjectRef;
    if (player.originType === 'REAL' && String(player.subjectRef).startsWith('REAL:')) return player.subjectRef;
    return null;
  }
  function lineupMediaId(playerId) {
    if (els.context.value === 'GAME' && String(playerId).startsWith('GAME:FC26:PLAYER:')) return playerId;
    if (els.context.value === 'REAL' && String(playerId).startsWith('REAL:')) return playerId;
    if (els.context.value === 'SIMULATION') return originalPlayerId(state.playerMediaRefs.get(playerId));
    return null;
  }
  function showRow(container, title, detail, onDelete) {
    const row = document.createElement('div'); row.className = 'personal-entry';
    const text = document.createElement('div'); const strong = document.createElement('strong'); strong.textContent = title; const small = document.createElement('small'); small.textContent = detail; text.append(strong, small); row.append(text);
    const button = document.createElement('button'); button.type = 'button'; button.className = 'delete-personal'; button.textContent = '删除'; button.addEventListener('click', onDelete); row.append(button); container.append(row);
  }
  async function loadFavorites() {
    if (!state.user) { els.favorites.textContent = '请登录后读取收藏。'; return; }
    els.favorites.textContent = '正在读取…';
    try {
      const response = await app.request('/me/favorites'); state.favorites = list(response.data); els.favorites.replaceChildren();
      await Promise.all(state.favorites.map(async item => {
        const { title, detail } = await resolveFavorite(item);
        const row = document.createElement('div'); row.className = 'personal-entry';
        const mediaKind = item.type === 'TEAM' ? 'team' : 'player';
        const mediaId = ['GAME_PLAYER', 'PLAYER', 'TEAM'].includes(item.type) ? item.subjectId : null;
        row.append(media(mediaKind, mediaId, title));
        const text = document.createElement('div'); const strong = document.createElement('strong'); strong.textContent = title; const small = document.createElement('small'); small.textContent = `${favoriteTypeLabels[item.type] || '收藏记录'} · ${detail} · ${new Date(item.createdAt || 0).toLocaleString()}`; text.append(strong, small); row.append(text);
        const actions = document.createElement('div'); actions.className = 'personal-actions';
        const open = document.createElement('button'); open.type = 'button'; open.className = 'small-action'; open.textContent = '打开详情'; open.addEventListener('click', () => openFavorite(item));
        const remove = document.createElement('button'); remove.type = 'button'; remove.className = 'delete-personal'; remove.textContent = '删除'; remove.addEventListener('click', async () => { try { await app.request(`/me/favorites/${encodeURIComponent(item.id)}`, { method: 'DELETE' }); await loadFavorites(); } catch (error) { els.favorites.textContent = app.failureMessage(error); } });
        actions.append(open, remove); row.append(actions); els.favorites.append(row);
      }));
      if (!state.favorites.length) els.favorites.textContent = '还没有收藏。可在球员、球队或比赛详情中点击收藏。';
    } catch (error) { els.favorites.textContent = app.failureMessage(error); }
  }
  async function resolveFavorite(item) {
    try {
      let response;
      if (item.type === 'GAME_PLAYER') response = await app.request(`/game/players/${encodeURIComponent(item.subjectId)}/attributes?${query({ snapshotId: item.dataVersion })}`);
      else if (item.type === 'MATCH') response = await app.request(`/matches/${encodeURIComponent(item.subjectId)}?${query({ realPublicationId: item.dataVersion })}`);
      else response = await app.request(`/${item.type === 'TEAM' ? 'teams' : 'players'}/${encodeURIComponent(item.subjectId)}?${query({ catalogPublicationId: item.dataVersion })}`);
      const data = response.data || {};
      let title = data.name || data.displayName || '';
      if (item.type === 'MATCH') {
        const catalogPublicationId = (state.release || app.getRelease() || {}).catalogPublicationId;
        const fetchTeam = id => id && catalogPublicationId ? app.request(`/teams/${encodeURIComponent(id)}?${query({ catalogPublicationId })}`).then(result => result.data && result.data.name).catch(() => '') : Promise.resolve('');
        const [homeName, awayName] = await Promise.all([fetchTeam(data.homeTeamId), fetchTeam(data.awayTeamId)]);
        title = `${homeName || '主队'} vs ${awayName || '客队'}`;
      }
      title ||= `${favoriteTypeLabels[item.type] || '收藏对象'}名称暂不可用`;
      return { title, detail: item.type === 'MATCH' ? [data.kickoffUtc && new Date(data.kickoffUtc).toLocaleString(), data.matchStatus].filter(Boolean).join(' · ') || '赛程记录' : '已保存的发布记录' };
    } catch (_) { return { title: `${favoriteTypeLabels[item.type] || '收藏对象'}名称暂不可用`, detail: '源记录暂时无法读取' }; }
  }
  function openFavorite(item) {
    if (item.type === 'GAME_PLAYER') { app.navigate('game', 'game'); window.dispatchEvent(new CustomEvent('fc:open-game-player', { detail: { subjectId: item.subjectId, version: item.dataVersion } })); }
    else window.dispatchEvent(new CustomEvent('fc:open-real-record', { detail: { type: item.type, subjectId: item.subjectId, version: item.dataVersion } }));
  }
  async function addFavorite(detail) {
    if (!state.user) { app.notify('请先登录，再保存收藏。', true); return; }
    const release = state.release || app.getRelease() || {};
    const versionKey = detail.type === 'GAME_PLAYER' ? 'gameSnapshotId' : detail.type === 'MATCH' ? 'realPublicationId' : 'catalogPublicationId';
    const version = detail.version || release[versionKey];
    if (!detail.subjectId || !version) { app.notify('当前发布版本或收藏对象 ID 不完整，无法保存。', true); return; }
    try {
      await app.request(`/me/favorites?${query({ [versionKey]: version })}`, { method: 'POST', body: JSON.stringify({ type: detail.type, subjectId: detail.subjectId }) });
      app.notify('已添加到个人收藏。', false); await loadFavorites();
    } catch (error) { app.notify(app.failureMessage(error), true); }
  }
  async function loadLineups() {
    if (!state.user) { els.lineups.textContent = '请登录后读取阵容。'; return; }
    els.lineups.textContent = '正在读取…';
    try {
      const response = await app.request('/me/lineups'); state.lineups = list(response.data); els.lineups.replaceChildren();
      state.lineups.forEach(item => {
        const entry = document.createElement('div'); entry.className = 'personal-entry';
        const text = document.createElement('div'); const strong = document.createElement('strong'); strong.textContent = `${item.name} · ${item.formation}`; const warningCount = item.warnings && item.warnings.length || 0; const small = document.createElement('small'); small.textContent = `${({ REAL: "英超", GAME: "FC 26", SIMULATION: "模拟场景" })[item.contextType] || item.contextType} · ${item.slots.length} 名球员 · ${warningCount ? `${warningCount} 项阵容提醒` : '无方案提醒'}`; text.append(strong, small); entry.append(text);
        const actions = document.createElement('div'); actions.className = 'personal-actions';
        const open = document.createElement('button'); open.type = 'button'; open.className = 'small-action'; open.textContent = '打开 / 编辑'; open.addEventListener('click', () => openLineup(item));
        const copy = document.createElement('button'); copy.type = 'button'; copy.className = 'small-action'; copy.textContent = '复制'; copy.addEventListener('click', async () => {
          const name = await app.prompt('复制后的阵容名称', `${item.name}（副本）`); if (name === null || !name.trim()) return;
          try { await app.request(`/me/lineups/${encodeURIComponent(item.id)}/copy`, { method: 'POST', body: JSON.stringify({ name: name.trim() }) }); await loadLineups(); }
          catch (error) { setStatus(app.failureMessage(error), true); }
        });
        const remove = document.createElement('button'); remove.type = 'button'; remove.className = 'delete-personal'; remove.textContent = '删除'; remove.addEventListener('click', async () => {
          if (!(await app.confirm(`删除阵容“${item.name}”？`))) return;
          try { await app.request(`/me/lineups/${encodeURIComponent(item.id)}`, { method: 'DELETE', body: JSON.stringify({ expectedVersion: item.version }) }); await loadLineups(); }
          catch (error) { setStatus(app.failureMessage(error), true); }
        }); actions.append(open, copy, remove); entry.append(actions); els.lineups.append(entry);
      });
      if (!state.lineups.length) els.lineups.textContent = '还没有阵容方案。使用上方表单选择上下文、首发与替补球员。';
    } catch (error) { els.lineups.textContent = app.failureMessage(error); }
  }
  async function loadStructure() {
    const serial = ++state.structureSerial;
    const release = state.release || app.getRelease() || {};
    const [comps, snapshots, scenarios] = await Promise.all([
      app.request('/competitions?page=1&pageSize=100'), app.request('/game/snapshots?product=FC26'), state.user ? app.request('/scenarios') : Promise.resolve({ data: [] })
    ]);
    if (serial !== state.structureSerial) return;
    const competitions = list(comps.data);
    const competition = competitions.find(item => item.id === 'REAL:PL:COMP:PL') || competitions.find(item => /premier|英超/i.test(item.name || ''));
    els.season.replaceChildren();
    if (competition) {
      const response = await app.request(`/seasons?${query({ competitionId: competition.id, page: 1, pageSize: 100 })}`);
      if (serial !== state.structureSerial) return;
      state.seasons = list(response.data); state.seasons.forEach(item => els.season.add(new Option(item.name, item.id)));
    }
    els.snapshot.replaceChildren(); list(snapshots.data).forEach(item => els.snapshot.add(new Option(`${display(item.gameDate)} · FC 快照`, item.snapshotId)));
    if (release.gameSnapshotId) els.snapshot.value = release.gameSnapshotId;
    els.scenario.replaceChildren(); list(scenarios.data).forEach(item => els.scenario.add(new Option(`${display(item.name, '模拟场景')} · 模拟场景`, item.id)));
    if (els.scenario.options.length && els.context.value === 'SIMULATION') await loadScenarioClubs();
    if (serial !== state.structureSerial) return;
    await loadPlayers();
  }
  async function loadPlayers(page = 1) {
    const serial = ++state.playerRequestSerial;
    const kind = els.context.value; const release = state.draftRelease || state.release || app.getRelease() || {}; let response;
    state.playerPage = Math.max(1, page);
    const common = { page: state.playerPage, pageSize: state.playerPageSize, keyword: els.playerSearch.value.trim() };
    try {
      if (kind === 'GAME') {
        if (!els.snapshot.value) throw new Error('当前没有可用 FC 快照。');
        response = await app.request(`/game/players?${query({ ...common, snapshotId: els.snapshot.value })}`);
      } else if (kind === 'SIMULATION') {
        if (!els.scenario.value || !els.club.value) throw new Error('请选择可访问场景和代表球队。');
        response = await app.request(`/scenarios/${encodeURIComponent(els.scenario.value)}/market?${query({ ...common, clubId: els.club.value })}`);
      } else {
        const catalogPublicationId = state.editingLineup && state.editingLineup.contextType === 'REAL' ? state.editingLineup.contextId : release.catalogPublicationId;
        if (!catalogPublicationId || !els.season.value) throw new Error('请选择已发布目录与赛季。');
        response = await app.request(`/players?${query({ ...common, catalogPublicationId, seasonId: els.season.value })}`);
      }
      if (serial !== state.playerRequestSerial) return;
      state.players = list(response.data);
      if (kind === 'SIMULATION') state.players = state.players.filter(item => !item.playingClub || item.playingClub === els.club.value);
      const data = response.data || {};
      state.playerTotal = Number(data.total ?? (response.meta && response.meta.total) ?? state.players.length);
      state.players.forEach(player => { const id = player.id || player.gamePlayerId; if (id) { state.playerNames.set(id, player.name || id); if (kind === 'SIMULATION') state.playerMediaRefs.set(id, player); } });
      renderSlots();
      const pageCount = Math.max(1, Math.ceil(state.playerTotal / state.playerPageSize));
      els.playerPage.textContent = `第 ${state.playerPage} / ${pageCount} 页 · ${state.playerTotal} 名球员`;
      els.playerCount.textContent = `${state.players.length} 名本页球员 · 姓名搜索可查完整目录`;
      els.playerPrev.disabled = state.playerPage <= 1;
      els.playerNext.disabled = state.playerPage >= pageCount || state.players.length === 0;
      const selectedStarters = [...els.slots.querySelectorAll('select[data-starter="true"]')].filter(select => select.value).length;
      setStatus(`当前筛选显示 ${state.players.length} 名球员（目录共 ${state.playerTotal} 名）；已选择 ${selectedStarters} / 11 名首发，可继续搜索并保留选择。`);
    } catch (error) { if (serial !== state.playerRequestSerial) return; state.players = []; state.playerTotal = 0; renderSlots(); els.playerCount.textContent = '目录不可用'; setStatus(app.failureMessage(error), true); }
  }
  function renderSlots() {
    els.slots.replaceChildren(); els.bench.replaceChildren();
    const makeSlot = (slot, starter) => {
      const label = document.createElement('label'); label.className = 'filter-field lineup-slot'; label.dataset.slot = slot;
      const caption = document.createElement('span'); caption.textContent = starter ? `首发 ${Number(slot.slice(1))}` : `替补 ${Number(slot.slice(1))}`;
      const select = document.createElement('select'); select.required = starter; select.dataset.slot = slot; select.dataset.starter = starter ? 'true' : 'false';
      select.add(new Option(starter ? '选择球员' : '空位', ''));
      const options = new Map();
      state.players.forEach(player => { const id = player.id || player.gamePlayerId; if (id) options.set(id, player); });
      const selectedId = state.slotValues.get(slot);
      if (selectedId && !options.has(selectedId)) options.set(selectedId, { id: selectedId, name: state.playerNames.get(selectedId) || selectedId });
      options.forEach(player => {
        const id = player.id || player.gamePlayerId;
        const detail = player.position ? app.positionLabel(player.position) : player.gameTeamName || player.playingClubName || '';
        select.add(new Option(`${display(player.name, state.playerNames.get(id) || '未提供姓名')}${detail ? ` · ${detail}` : ''}`, id));
      });
      select.value = selectedId || '';
      const choice = document.createElement('span'); choice.className = 'lineup-choice'; choice.style.cssText = 'display:flex;align-items:center;gap:7px;min-width:0';
      const portrait = document.createElement('span'); portrait.style.cssText = 'display:inline-flex;flex:0 0 auto';
      const selectedName = document.createElement('small'); selectedName.className = 'lineup-selected-name';
      const updatePortrait = () => {
        portrait.replaceChildren();
        portrait.hidden = !select.value;
        const name = select.value ? state.playerNames.get(select.value) || select.selectedOptions[0].textContent : '';
        selectedName.textContent = name; selectedName.hidden = !name; select.title = name;
        if (select.value) portrait.append(media('player', lineupMediaId(select.value), state.playerNames.get(select.value) || select.selectedOptions[0].textContent));
      };
      select.style.cssText = 'flex:1;min-width:0';
      choice.append(portrait, select);
      updatePortrait();
      select.addEventListener('change', () => {
        if (select.value) state.slotValues.set(slot, select.value); else state.slotValues.delete(slot);
        updatePortrait();
        const selectedStarters = [...els.slots.querySelectorAll('select[data-starter="true"]')].filter(control => control.value).length;
        setStatus(`当前筛选显示 ${state.players.length} 名球员（目录共 ${state.playerTotal} 名）；已选择 ${selectedStarters} / 11 名首发，可继续搜索并保留选择。`);
      });
      label.append(caption, choice, selectedName); (starter ? els.slots : els.bench).append(label);
    };
    for (let i = 1; i <= 11; i++) makeSlot(`S${i}`, true);
    for (let i = 1; i <= 14; i++) makeSlot(`B${i}`, false);
  }
  function updateLineupContext() {
    document.querySelectorAll('.lineup-simulation-field').forEach(node => { node.hidden = els.context.value !== 'SIMULATION'; });
    els.season.closest('label').hidden = els.context.value !== 'REAL';
    els.snapshot.closest('label').hidden = els.context.value !== 'GAME';
  }
  function ensureOption(select, value, label) {
    if (!value) return;
    if (![...select.options].some(option => option.value === value)) select.add(new Option(label, value));
    select.value = value;
  }
  async function cacheLineupNames(lineup) {
    const ids = [...new Set((lineup.slots || []).map(slot => slot.playerId).filter(Boolean))];
    if (lineup.contextType === 'REAL') {
      await Promise.all(ids.map(async id => {
        try { const response = await app.request(`/players/${encodeURIComponent(id)}?${query({ catalogPublicationId: lineup.contextId })}`); if (response.data && response.data.name) state.playerNames.set(id, response.data.name); } catch (_) { }
      }));
    } else if (lineup.contextType === 'GAME') {
      await Promise.all(ids.map(async id => {
        try { const response = await app.request(`/game/players/${encodeURIComponent(id)}/attributes?${query({ snapshotId: lineup.contextId })}`); if (response.data && response.data.name) state.playerNames.set(id, response.data.name); } catch (_) { }
      }));
    } else {
      for (let page = 1; page <= 20; page++) {
        try {
          const response = await app.request(`/scenarios/${encodeURIComponent(lineup.contextId)}/market?${query({ page, pageSize: 100, clubId: lineup.actingClub })}`);
          const players = list(response.data); players.forEach(player => { if (player.id && player.name) { state.playerNames.set(player.id, player.name); state.playerMediaRefs.set(player.id, player); } });
          const total = Number((response.meta && response.meta.total) || 0); if (!players.length || (total && page * 100 >= total) || players.length < 100) break;
        } catch (_) { break; }
      }
    }
  }
  async function openLineup(item) {
    setStatus('正在打开阵容方案…');
    try {
      const response = await app.request(`/me/lineups/${encodeURIComponent(item.id)}`);
      const lineup = response.data || item;
      state.draftTouched = false; state.draftRelease = null;
      state.editingLineup = lineup; state.slotValues.clear();
      (lineup.slots || []).forEach(slot => { if (slot.slot && slot.playerId) state.slotValues.set(slot.slot, slot.playerId); });
      await loadStructure();
      els.form.elements.namedItem('name').value = lineup.name || '';
      els.form.elements.namedItem('note').value = lineup.note || '';
      els.workspace.value = lineup.workspaceId;
      els.context.value = lineup.contextType;
      const release = state.release || app.getRelease() || {};
      if (lineup.contextType === 'GAME') ensureOption(els.snapshot, lineup.contextId, '已保存的 FC 快照');
      if (lineup.contextType === 'SIMULATION') {
        ensureOption(els.scenario, lineup.contextId, '已保存的模拟场景');
        await loadScenarioClubs(); ensureOption(els.club, lineup.actingClub, '已保存的代表球队');
      }
      if (lineup.contextType === 'REAL' && !els.season.value && els.season.options.length) els.season.selectedIndex = 0;
      if (!release.catalogPublicationId && lineup.contextType === 'REAL') throw new Error('当前暂无可用英超数据。');
      els.form.elements.namedItem('formation').value = lineup.formation;
      await cacheLineupNames(lineup);
      await loadPlayers(1);
      renderSlots(); updateLineupContext();
      els.saveButton.textContent = '更新阵容'; els.cancelEdit.hidden = false;
      setStatus(`已打开“${lineup.name}”，调整后保存会更新此方案。`);
      els.form.scrollIntoView({ behavior: 'smooth', block: 'start' });
    } catch (error) { state.editingLineup = null; setStatus(app.failureMessage(error), true); }
  }
  function cancelLineupEdit() {
    state.editingLineup = null; state.slotValues.clear();
    state.draftTouched = false; state.draftRelease = null;
    els.form.elements.namedItem('name').value = ''; els.form.elements.namedItem('note').value = '';
    els.saveButton.textContent = '保存阵容方案'; els.cancelEdit.hidden = true;
    renderSlots();
    loadStructure().then(() => setStatus('已退出编辑；保存时将新建阵容方案。'), error => setStatus(app.failureMessage(error), true));
  }
  async function createLineup(event) {
    event.preventDefault();
    const release = state.draftRelease || state.release || app.getRelease() || {};
    const fields = new FormData(els.form);
    const kind = els.context.value;
    const slots = [...els.slots.querySelectorAll('select'), ...els.bench.querySelectorAll('select')].filter(select => select.value).map(select => ({ slot: select.dataset.slot, playerId: select.value, starter: select.dataset.starter === 'true' }));
    const starters = slots.filter(slot => slot.starter);
    if (!fields.get('workspaceId') || starters.length !== 11) { setStatus('请选择工作空间和 11 名首发球员。', true); return; }
    if (new Set(slots.map(slot => slot.playerId)).size !== slots.length) { setStatus('首发与替补球员不能重复。', true); return; }
    const contextId = kind === 'GAME' ? els.snapshot.value : kind === 'SIMULATION' ? els.scenario.value : (state.editingLineup && state.editingLineup.contextType === 'REAL' ? state.editingLineup.contextId : release.catalogPublicationId);
    if (!contextId) { setStatus('当前阵容上下文尚无有效版本或场景。', true); return; }
    const body = { name: String(fields.get('name')).trim(), workspaceId: fields.get('workspaceId'), contextType: kind, contextId, formation: fields.get('formation'), slots, note: fields.get('note') || '', ...(kind === 'SIMULATION' ? { actingClub: els.club.value } : {}) };
    try {
      const editing = state.editingLineup;
      if (editing) { body.expectedVersion = editing.version; await app.request(`/me/lineups/${encodeURIComponent(editing.id)}`, { method: 'PUT', body: JSON.stringify(body) }); }
      else await app.request('/me/lineups', { method: 'POST', body: JSON.stringify(body) });
      els.form.elements.namedItem('name').value = ''; els.form.elements.namedItem('note').value = ''; state.slotValues.clear();
      state.editingLineup = null; els.saveButton.textContent = '保存阵容方案'; els.cancelEdit.hidden = true; renderSlots();
      state.draftTouched = false; state.draftRelease = null;
      await loadLineups();
      const savedMessage = editing ? `${kind} 阵容方案已更新。` : `${kind} 阵容方案已保存。`;
      try { await loadStructure(); setStatus(savedMessage); }
      catch (error) { setStatus(`${savedMessage} 空白表单刷新失败：${app.failureMessage(error)}`, true); }
    }
    catch (error) { setStatus(app.failureMessage(error), true); }
  }
  function onSession(event) {
    state.user = event.detail && event.detail.user; state.workspaces = event.detail && event.detail.workspaces || [];
    els.workspace.replaceChildren(); state.workspaces.forEach(item => els.workspace.add(new Option(workspaceName(item), item.workspaceId || item.id)));
    els.memberWorkspace.replaceChildren(); state.workspaces.forEach(item => els.memberWorkspace.add(new Option(workspaceName(item), item.workspaceId || item.id)));
    els.form.querySelector('button[type="submit"]').disabled = !state.user || !state.workspaces.length;
    if (state.user) { loadFavorites(); loadLineups(); if (!state.editingLineup && !state.draftTouched) loadStructure().catch(error => setStatus(app.failureMessage(error), true)); } else { els.favorites.textContent = '请登录后读取收藏。'; els.lineups.textContent = '请登录后读取阵容。'; }
  }
  window.addEventListener('fc:session', onSession);
  function markDraftTouched() {
    if (state.editingLineup || state.draftTouched) return;
    state.draftTouched = true;
    state.draftRelease = state.release || app.getRelease();
    state.structureSerial += 1;
  }
  els.form.addEventListener('input', markDraftTouched);
  els.form.addEventListener('change', markDraftTouched);
  window.addEventListener('fc:release', event => {
    const previous = state.release;
    state.release = event.detail;
    if ((previous && previous.releaseId || null) === (event.detail && event.detail.releaseId || null)) return;
    if (state.editingLineup) {
      setStatus(`活动发布已切换；正在编辑的 ${({ REAL: "英超", GAME: "FC 26", SIMULATION: "模拟场景" })[state.editingLineup.contextType] || "已保存"} 阵容仍使用已保存版本 ${state.editingLineup.contextId}。`);
      return;
    }
    if (state.draftTouched) {
      state.draftRelease ||= previous || event.detail;
      setStatus('活动发布已切换；未保存的阵容草稿保留原发布上下文和已选球员。');
      return;
    }
    state.playerRequestSerial += 1;
    loadStructure().catch(error => setStatus(app.failureMessage(error), true));
  });
  window.addEventListener('fc:add-favorite', event => addFavorite(event.detail || {}));
  els.loadFavorites.addEventListener('click', loadFavorites); els.loadLineups.addEventListener('click', loadLineups); els.form.addEventListener('submit', createLineup);
  els.cancelEdit.addEventListener('click', cancelLineupEdit);
  [els.context, els.season, els.snapshot, els.scenario, els.club].forEach(el => el.addEventListener('change', async () => { state.playerPage = 1; state.slotValues.clear(); state.playerMediaRefs.clear(); updateLineupContext(); if (el === els.scenario) await loadScenarioClubs(); await loadPlayers(1); }));
  els.playerSearchButton.addEventListener('click', () => loadPlayers(1));
  els.playerSearch.addEventListener('keydown', event => { if (event.key === 'Enter') { event.preventDefault(); loadPlayers(1); } });
  els.playerPrev.addEventListener('click', () => loadPlayers(state.playerPage - 1));
  els.playerNext.addEventListener('click', () => loadPlayers(state.playerPage + 1));
  async function loadScenarioClubs() {
    els.club.replaceChildren(); if (!els.scenario.value) return;
    const response = await app.request(`/scenarios/${encodeURIComponent(els.scenario.value)}/clubs`);
    list(response.data).filter(item => item.canManage === true).forEach(item => els.club.add(new Option(item.name, item.id)));
  }
  els.memberForm.addEventListener('submit', async event => {
    event.preventDefault(); const fields = new FormData(els.memberForm);
    try { await app.request(`/workspaces/${encodeURIComponent(fields.get('workspaceId'))}/members`, { method: 'POST', body: JSON.stringify({ userId: String(fields.get('userId')).trim(), active: true }) }); $('#member-status').textContent = '工作空间成员权限已更新。'; await app.refreshSession(); }
    catch (error) { $('#member-status').textContent = app.failureMessage(error); }
  });
  onSession({ detail: app.getSession() });
  updateLineupContext();
  state.release = app.getRelease();
  if (state.release) loadStructure().catch(error => setStatus(app.failureMessage(error), true));
})();
