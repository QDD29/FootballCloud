(() => {
  'use strict';
  const app = window.fcApp;
  if (!app) return;
  const $ = selector => document.querySelector(selector);
  const els = {
    favorites: $('#favorites-content'), lineups: $('#lineups-content'), loadFavorites: $('#load-favorites'), loadLineups: $('#load-lineups'),
    form: $('#lineup-form'), teamName: $('#lineup-team-name'), initialBudget: $('#lineup-initial-budget'), budgetSummary: $('#lineup-budget-summary'), season: $('#lineup-season'), slots: $('#lineup-slots'), bench: $('#lineup-bench'), status: $('#lineup-status'), cancelEdit: $('#lineup-cancel-edit'), saveButton: $('#lineup-save-button'),
    playerSearch: $('#lineup-player-search'), playerSearchButton: $('#lineup-player-search-button'), playerCount: $('#lineup-player-count'), playerPage: $('#lineup-player-page'), playerPrev: $('#lineup-player-prev'), playerNext: $('#lineup-player-next'),
    context: $('#lineup-context'), snapshot: $('#lineup-snapshot'), scenario: $('#lineup-scenario'), club: $('#lineup-acting-club')
  };
  const state = { user: null, release: null, draftRelease: null, draftTouched: false, structureSerial: 0, playerRequestSerial: 0, seasons: [], players: [], playerPage: 1, playerPageSize: 30, playerTotal: 0, playerNames: new Map(), playerMediaRefs: new Map(), slotValues: new Map(), editingLineup: null, favorites: [], lineups: [], lineupListSerial: 0, mutationSerial: 0, saving: false, commandKeys: new Map(), busyItems: new Set() };
  const playerJump = document.createElement('div'); playerJump.className = 'fc-page-jump';
  const playerJumpLabel = document.createElement('label'); playerJumpLabel.textContent = '跳至';
  const playerJumpInput = document.createElement('input'); playerJumpInput.id = 'lineup-player-jump'; playerJumpInput.type = 'number'; playerJumpInput.min = '1'; playerJumpInput.step = '1'; playerJumpInput.value = '1'; playerJumpInput.setAttribute('aria-label', '阵容球员目录页码');
  const playerJumpButton = document.createElement('button'); playerJumpButton.type = 'button'; playerJumpButton.className = 'quiet-button'; playerJumpButton.textContent = '跳转';
  playerJumpLabel.append(playerJumpInput); playerJump.append(playerJumpLabel, playerJumpButton); els.playerPage.parentNode.style.flexWrap = 'wrap'; els.playerPage.parentNode.append(playerJump);
  function renderPlayerPager(busy = false) {
    const pages = Math.max(1, Math.ceil(state.playerTotal / state.playerPageSize));
    els.playerPage.textContent = `第 ${state.playerPage} / ${pages} 页 · ${state.playerTotal} 名球员`;
    els.playerPrev.disabled = busy || state.playerPage <= 1; els.playerNext.disabled = busy || state.playerPage >= pages;
    playerJumpInput.max = String(pages); playerJumpInput.value = String(state.playerPage); playerJumpInput.disabled = busy || !state.playerTotal; playerJumpButton.disabled = busy || !state.playerTotal;
  }
  function jumpToPlayerPage() {
    const page = Number(playerJumpInput.value), pages = Math.max(1, Math.ceil(state.playerTotal / state.playerPageSize));
    if (!/^\d+$/.test(playerJumpInput.value.trim()) || !Number.isSafeInteger(page) || page < 1 || page > pages) { setStatus(`请输入 1 到 ${pages} 之间的整数页码。`, true); return; }
    loadPlayers(page);
  }
  playerJumpButton.addEventListener('click', jumpToPlayerPage);
  playerJumpInput.addEventListener('keydown', event => { if (event.key === 'Enter') { event.preventDefault(); event.stopPropagation(); jumpToPlayerPage(); } });
  renderPlayerPager();
  function display(value, fallback = '未提供') { return value === undefined || value === null || value === '' ? fallback : String(value); }
  function list(data) { return Array.isArray(data) ? data : data && Array.isArray(data.items) ? data.items : []; }
  const favoriteTypeLabels = { GAME_PLAYER: 'FC 26 球员', PLAYER: '英超球员', TEAM: '英超球队', MATCH: '英超比赛' };
  function setStatus(text, error = false) { els.status.textContent = text; els.status.classList.toggle('error', error); els.status.setAttribute('aria-live', error ? 'assertive' : 'polite'); }
  function query(obj) { const params = new URLSearchParams(); Object.entries(obj).forEach(([key, value]) => { if (value !== undefined && value !== null && value !== '') params.set(key, value); }); return params.toString(); }
  function money(value) { return value === null || value === undefined || value === '' ? '未设置' : `£${Number(value).toLocaleString('en-GB', { maximumFractionDigits: 2 })}`; }
  function commandKey(operation, body) {
    const fingerprint = `${state.user && state.user.id}|${operation}|${JSON.stringify(body)}`;
    if (!state.commandKeys.has(fingerprint)) state.commandKeys.set(fingerprint, window.crypto && window.crypto.randomUUID ? window.crypto.randomUUID() : `lineup-${Date.now()}-${Math.random().toString(36).slice(2)}`);
    return state.commandKeys.get(fingerprint);
  }
  function saveManaged(item) { return item && item.saveManaged === true; }
  function currentItem(item) { return state.user && state.lineups.some(plan => plan.id === item.id && plan.version === item.version); }
  function setFormBusy(busy) { state.saving = busy; els.form.inert = busy; els.saveButton.disabled = busy || !state.user; els.form.setAttribute('aria-busy', String(busy)); }
  function renderBudget() {
    if (!els.initialBudget || !els.budgetSummary) return;
    const item = state.editingLineup;
    const managed = saveManaged(item), editing = Boolean(item);
    els.initialBudget.closest('label').hidden = editing;
    els.initialBudget.required = !editing;
    els.initialBudget.disabled = editing;
    els.budgetSummary.hidden = !managed;
    els.budgetSummary.textContent = managed ? `当前余额 ${money(item.cashBalance)} · 可用预算 ${money(item.availableBudget)} · 初始预算 ${money(item.initialBudget)}` : '';
    if (els.teamName) { els.teamName.required = !editing || managed; els.teamName.closest('label').hidden = editing && !managed; }
  }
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
    const serial = state.favoriteSerial = (state.favoriteSerial || 0) + 1, userId = state.user.id;
    const current = () => serial === state.favoriteSerial && state.user && state.user.id === userId;
    els.favorites.textContent = '正在读取…';
    try {
      const response = await app.request('/me/favorites'); if (!current()) return; state.favorites = list(response.data); els.favorites.replaceChildren();
      await Promise.all(state.favorites.map(async item => {
        const { title, detail } = await resolveFavorite(item);
        if (!current()) return;
        const row = document.createElement('div'); row.className = 'personal-entry';row.dataset.favoriteType=item.type;row.hidden=state.favoriteFilter&&state.favoriteFilter!=='all'&&window.fcPersonalWorkspace?.favoriteGroup(item.type)!==state.favoriteFilter;
        const mediaKind = item.type === 'TEAM' ? 'team' : 'player';
        const mediaId = ['GAME_PLAYER', 'PLAYER', 'TEAM'].includes(item.type) ? item.subjectId : null;
        row.append(media(mediaKind, mediaId, title));
        const text = document.createElement('div'); const strong = document.createElement('strong'); strong.textContent = title; strong.title = title; const small = document.createElement('small'); small.textContent = [favoriteTypeLabels[item.type] || '收藏记录', detail, new Date(item.createdAt || 0).toLocaleString()].filter(Boolean).join(' · '); text.append(strong, small); row.append(text);
        const actions = document.createElement('div'); actions.className = 'personal-actions';
        const open = document.createElement('button'); open.type = 'button'; open.className = 'small-action'; open.textContent = '打开详情'; open.addEventListener('click', () => openFavorite(item));
        const remove = document.createElement('button'); remove.type = 'button'; remove.className = 'delete-personal'; remove.textContent = '删除'; remove.addEventListener('click', async () => { try { await app.request(`/me/favorites/${encodeURIComponent(item.id)}`, { method: 'DELETE' }); await loadFavorites(); } catch (error) { els.favorites.textContent = app.failureMessage(error); } });
        actions.append(open, remove); row.append(actions); els.favorites.append(row);
      }));
      if (current() && !state.favorites.length) els.favorites.textContent = '还没有收藏。可在球员、球队或比赛详情中点击收藏。';
    } catch (error) { if (current()) els.favorites.textContent = app.failureMessage(error); }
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
      return { title, detail: item.type === 'MATCH' ? [data.kickoffUtc && new Date(data.kickoffUtc).toLocaleString(), data.matchStatus].filter(Boolean).join(' · ') : '' };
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
    const serial = ++state.lineupListSerial, userId = state.user.id;
    const current = () => serial === state.lineupListSerial && state.user && state.user.id === userId;
    els.lineups.textContent = '正在读取…';
    try {
      const [saves, legacy] = await Promise.all([app.request('/me/lineup-saves'), app.request('/me/lineups')]);
      if (!current()) return;
      const merged = new Map();
      const activated = new Set(list(saves.data).map(item => item.activatedFromLineupId || item.sourceLineupId).filter(Boolean));
      list(legacy.data).filter(item => !item.archived && !(item.contextType === 'SIMULATION' && (activated.has(item.id) || item.activatedTo))).forEach(item => merged.set(item.id, item));
      list(saves.data).filter(item => !item.archived).forEach(item => merged.set(item.id, item));
      state.lineups = [...merged.values()].sort((a, b) => Number(saveManaged(b)) - Number(saveManaged(a)));
      state.workspace?.setLineups?.(state.lineups, state.editingLineup?.id);
      els.lineups.replaceChildren();
      state.lineups.forEach(item => {
        const entry = document.createElement('div'); entry.className = 'personal-entry lineup-save-entry'; entry.dataset.lineupId = item.id;
        const text = document.createElement('div'); const strong = document.createElement('strong'); strong.textContent = item.name; strong.title = item.name;
        const small = document.createElement('small'); const warningCount = item.warnings && item.warnings.length || 0;
        small.textContent = [item.teamName, item.formation, `${(item.slots || []).length} 名球员`, saveManaged(item) ? `可用 ${money(item.availableBudget)} · 余额 ${money(item.cashBalance)}` : ({ REAL: '英超历史阵容', GAME: 'FC 26 历史阵容', SIMULATION: '待启用存档' })[item.contextType], warningCount ? `${warningCount} 项阵容提醒` : ''].filter(Boolean).join(' · ');
        text.append(strong, small); entry.append(text);
        const actions = document.createElement('div'); actions.className = 'personal-actions';
        const action = (label, fn, className = 'small-action') => { const button = document.createElement('button'); button.type = 'button'; button.className = className; button.textContent = label; button.disabled = state.busyItems.has(item.id); button.addEventListener('click', () => fn(button)); actions.append(button); return button; };
        action('编辑', () => openLineup(item));
        if (saveManaged(item) && item.contextType === 'SIMULATION') action('球员训练', () => {
          app.navigate('personal', 'workspace');
          window.dispatchEvent(new CustomEvent('fc:open-training', { detail: { saveId: item.id, name: item.name } }));
        });
        if (item.contextType === 'SIMULATION' && item.contextId && item.actingClub) {
          action('进入模拟市场', button => runItemCommand(item, button, async current => {
            const selected = saveManaged(item) ? item : await activateSave(item, current);
            if (!selected || !current()) return;
            app.navigate('simulation', 'market');
            window.dispatchEvent(new CustomEvent('fc:open-trade-lineup', { detail: { scenarioId: selected.contextId, clubId: selected.actingClub, lineupId: selected.id } }));
            if (!saveManaged(item)) await loadLineups();
          }));
        }
        action(saveManaged(item) ? '另存为' : item.contextType === 'SIMULATION' ? '启用独立存档' : '另存为交易存档', button => runItemCommand(item, button, current => copySave(item, current)));
        if (item.contextType !== 'SIMULATION') action('复制历史阵容', button => runItemCommand(item, button, async current => {
          const name = await app.prompt('复制后的阵容名称', `${item.name}（副本）`); if (!current() || name === null || !name.trim()) return;
          await app.request(`/me/lineups/${encodeURIComponent(item.id)}/copy`, { method: 'POST', body: JSON.stringify({ name: name.trim() }) });
          if (current()) await loadLineups();
        }));
        action(saveManaged(item) || item.contextType === 'SIMULATION' ? '归档' : '删除', button => runItemCommand(item, button, async current => {
          const archive = saveManaged(item) || item.contextType === 'SIMULATION';
          if (!await app.confirm(`${archive ? '归档' : '删除'}“${item.name}”？${archive ? '归档后将从可操作存档中移除，历史交易记录仍保留。' : ''}`) || !current()) return;
          await app.request(`/me/${archive ? 'lineup-saves' : 'lineups'}/${encodeURIComponent(item.id)}`, { method: 'DELETE', body: JSON.stringify({ expectedVersion: item.version }) });
          if (!current()) return;
          if (state.editingLineup && state.editingLineup.id === item.id) resetLineupForm();
          await loadLineups();
        }), 'delete-personal');
        entry.append(actions); els.lineups.append(entry);
      });
      if (!state.lineups.length) els.lineups.textContent = '还没有存档。创建球队、设置预算并保存第一份阵容。';
    } catch (error) { if (current()) els.lineups.textContent = app.failureMessage(error); }
  }
  async function runItemCommand(item, button, action) {
    if (!currentItem(item) || state.busyItems.has(item.id)) return;
    const userId = state.user.id;
    const current = () => state.user && state.user.id === userId && currentItem(item);
    state.busyItems.add(item.id); button.disabled = true;
    try { await action(current); } catch (error) { if (current()) setStatus(app.failureMessage(error), true); }
    finally {
      if (state.user && state.user.id === userId) {
        state.busyItems.delete(item.id); button.disabled = false;
        for (const row of els.lineups.children) if (row.dataset.lineupId === item.id)
          row.querySelectorAll('button').forEach(action => { action.disabled = false; });
      }
    }
  }
  async function activateSave(item, current) {
    const body = { expectedVersion: item.version, teamName: item.teamName || item.name };
    if (item.initialBudget === null || item.initialBudget === undefined) {
      const budget = await app.prompt('为旧阵容设定初始预算（GBP）', '100000000');
      if (!current() || budget === null) return null;
      if (!validBudget(budget)) { setStatus('预算须为非负金额，最多两位小数。', true); return null; }
      body.initialBudget = budget.trim();
    }
    body.idempotencyKey = commandKey(`activate:${item.id}`, body);
    const response = await app.request(`/me/lineup-saves/${encodeURIComponent(item.id)}/activate`, { method: 'POST', body: JSON.stringify(body) });
    if (!current()) return null;
    return response.data;
  }
  async function copySave(item, current) {
    if (item.contextType === 'SIMULATION' && !saveManaged(item)) {
      const selected = await activateSave(item, current); if (selected && current()) { await loadLineups(); setStatus('已启用独立存档。'); } return;
    }
    const name = await app.prompt('新存档名称', `${item.name}（副本）`);
    if (!current() || name === null || !name.trim()) return;
    let body, path;
    if (saveManaged(item)) {
      body = { name: name.trim(), expectedVersion: item.version }; path = `/me/lineup-saves/${encodeURIComponent(item.id)}/copy`;
    } else {
      const teamName = await app.prompt('球队名称', item.teamName || item.name); if (!current() || teamName === null || !teamName.trim()) return;
      const budget = await app.prompt('初始预算（GBP）', '100000000'); if (!current() || budget === null) return;
      if (!validBudget(budget)) throw new Error('预算须为非负金额，最多两位小数。');
      body = { name: name.trim(), teamName: teamName.trim(), initialBudget: budget.trim(), sourceType: item.contextType, contextId: item.contextId, formation: item.formation, slots: item.slots, note: item.note || '' }; path = '/me/lineup-saves';
    }
    body.idempotencyKey = commandKey(`copy:${item.id}`, body);
    await app.request(path, { method: 'POST', body: JSON.stringify(body) });
    if (current()) { await loadLineups(); setStatus(saveManaged(item) ? '已复制全部进度，包括余额、成交交易、合同及未结义务。' : '已创建独立交易存档，原阵容仍保留。'); }
  }
  function validBudget(value) { return /^(?:0|[1-9]\d{0,11})(?:\.\d{1,2})?$/.test(String(value).trim()); }
  async function loadStructure() {
    const serial = ++state.structureSerial;
    const release = state.release || app.getRelease() || {};
    const [comps, snapshots] = await Promise.all([
      app.request('/competitions?page=1&pageSize=100'), app.request('/game/snapshots?product=FC26')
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
    if (serial !== state.structureSerial) return;
    if (!state.editingLineup) await loadPlayers();
  }
  async function loadPlayers(page = 1) {
    const serial = ++state.playerRequestSerial;
    const kind = els.context.value; const release = state.draftRelease || state.release || app.getRelease() || {}; let response;
    if (!Number.isSafeInteger(page) || page < 1 || page > 1000000) { setStatus('球员目录页码无效。', true); return; }
    renderPlayerPager(true);
    const common = { page, pageSize: state.playerPageSize, keyword: els.playerSearch.value.trim() };
    try {
      if (kind === 'GAME') {
        if (!els.snapshot.value) throw new Error('当前没有可用 FC 快照。');
        response = await app.request(`/game/players?${query({ ...common, snapshotId: els.snapshot.value })}`);
      } else if (kind === 'SIMULATION') {
        if (!els.scenario.value || !els.club.value) throw new Error('存档的球队信息不完整，请重新打开存档。');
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
      if (!Number.isSafeInteger(state.playerTotal) || state.playerTotal < 0) throw new Error('球员目录总数无效。');
      const pageCount = Math.max(1, Math.ceil(state.playerTotal / state.playerPageSize));
      if (page > pageCount) { await loadPlayers(pageCount); return; }
      state.playerPage = page;
      state.players.forEach(player => { const id = player.id || player.gamePlayerId; if (id) { state.playerNames.set(id, player.name || id); if (kind === 'SIMULATION') state.playerMediaRefs.set(id, player); } });
      renderSlots();
      els.playerCount.textContent = `本页 ${state.players.length} 名球员`;
      const selectedStarters = state.picker ? state.picker.getSlots().filter(slot=>slot.starter).length : [...els.slots.querySelectorAll('select[data-starter="true"]')].filter(select => select.value).length;
      setStatus(`已选择 ${selectedStarters} / 11 名首发`);
    } catch (error) { if (serial !== state.playerRequestSerial) return; state.players = []; state.playerTotal = 0; state.playerPage = 1; renderSlots(); els.playerCount.textContent = '目录不可用'; setStatus(app.failureMessage(error), true); }
    finally { if (serial === state.playerRequestSerial) {renderPlayerPager();state.sourceControls=new Map([els.context,els.season,els.snapshot].map(c=>[c,c.value]));} }
  }
  function slotCaption(slot) { return `${slot.startsWith('S') ? '首发' : '替补'} ${Number(slot.slice(1))}`; }
  function duplicateSlot(slots) {
    const seen = new Map();
    for (const slot of slots) {
      if (seen.has(slot.playerId)) return [seen.get(slot.playerId), slot];
      seen.set(slot.playerId, slot);
    }
    return null;
  }
  function renderSlots() {
    if (window.fcLineupPicker) {
      const container=els.slots.closest('.lineup-picker');
      if(container){
        container.querySelectorAll('.lineup-picker-heading,.lineup-pitch,.lineup-bench-heading,.lineup-bench,.lineup-directory-footer').forEach(n=>{n.hidden=true;});
        let host=container.querySelector('#lineup-picker-modern');if(!host){host=document.createElement('div');host.id='lineup-picker-modern';container.append(host);}
        const release=state.draftRelease||state.release||app.getRelease()||{},source=els.context.value;
        const sources=source==='SIMULATION'?{scenarioId:els.scenario.value,clubId:els.club.value}:source==='GAME'?{gameSnapshotId:els.snapshot.value,...(release.mappingVersion||release.identityMappingVersion?{mappingVersion:release.mappingVersion||release.identityMappingVersion}:{})}:{catalogPublicationId:state.editingLineup?.contextId||release.catalogPublicationId,seasonId:els.season.value};
        if(release.releaseId&&(source==='GAME'&&sources.gameSnapshotId===release.gameSnapshotId||source==='REAL'&&sources.catalogPublicationId===release.catalogPublicationId))sources.releaseId=release.releaseId;
        if(!state.picker)state.picker=window.fcLineupPicker.create({host,source,sources,onChange:(slots,people)=>{state.slotValues=new Map(slots.map(s=>[s.slot,s.playerId]));people.forEach((p,id)=>{if(p.name)state.playerNames.set(id,p.name);});setStatus(`已选择 ${slots.filter(s=>s.starter).length} / 11 名首发`);markDraftTouched();}});
        else state.picker.setContext(source,sources);
        state.picker.setSlots([...state.slotValues].map(([slot,playerId])=>({slot,playerId,starter:slot.startsWith('S'),name:state.playerNames.get(playerId)})));
        return;
      }
    }

    els.slots.replaceChildren(); els.bench.replaceChildren();
    const makeSlot = (slot, starter) => {
      const label = document.createElement('label'); label.className = 'filter-field lineup-slot'; label.dataset.slot = slot;
      const caption = document.createElement('span'); caption.textContent = starter ? `首发 ${Number(slot.slice(1))}` : `替补 ${Number(slot.slice(1))}`;
      const select = document.createElement('select'); select.required = starter && !saveManaged(state.editingLineup); select.dataset.slot = slot; select.dataset.starter = starter ? 'true' : 'false';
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
        selectedName.textContent = name; selectedName.title = name; selectedName.hidden = !name; select.title = name;
        if (select.value) portrait.append(media('player', lineupMediaId(select.value), state.playerNames.get(select.value) || select.selectedOptions[0].textContent));
      };
      select.style.cssText = 'flex:1;min-width:0';
      choice.append(portrait, select);
      updatePortrait();
      select.addEventListener('change', () => {
        const duplicate = select.value && [...state.slotValues].find(([otherSlot, id]) => otherSlot !== slot && id === select.value);
        if (duplicate) {
          const name = state.playerNames.get(select.value) || select.selectedOptions[0].textContent;
          select.value = state.slotValues.get(slot) || '';
          updatePortrait();
          setStatus(`${name} 已在${slotCaption(duplicate[0])}，不能同时放在${slotCaption(slot)}。请先清空原位置。`, true);
          return;
        }
        if (select.value) state.slotValues.set(slot, select.value); else state.slotValues.delete(slot);
        updatePortrait();
        const selectedStarters = [...els.slots.querySelectorAll('select[data-starter="true"]')].filter(control => control.value).length;
        setStatus(`已选择 ${selectedStarters} / 11 名首发`);
      });
      label.append(caption, choice, selectedName); (starter ? els.slots : els.bench).append(label);
    };
    for (let i = 1; i <= 11; i++) makeSlot(`S${i}`, true);
    for (let i = 1; i <= 14; i++) makeSlot(`B${i}`, false);
  }
  function updateLineupContext() {
    document.querySelectorAll('.lineup-simulation-field').forEach(node => { node.hidden = true; });
    els.context.closest('label').hidden = Boolean(state.editingLineup);
    els.season.closest('label').hidden = els.context.value !== 'REAL';
    els.snapshot.closest('label').hidden = els.context.value !== 'GAME';
    els.context.disabled = Boolean(state.editingLineup);
    els.snapshot.disabled = Boolean(state.editingLineup);
    const sourceOptions = $('#lineup-source-options');
    if (sourceOptions) sourceOptions.hidden = els.context.value === 'SIMULATION';
    renderBudget();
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
    if (!state.user || !item || !item.id || state.saving || state.busyItems && state.busyItems.has(item.id)) return;
    if ((state.lineupDirty || state.draftTouched) && !await app.confirm('打开其他阵容将替换当前未保存的修改，是否继续？')) return;
    const serial = state.openLineupSerial = (state.openLineupSerial || 0) + 1;
    const userId = state.user.id;
    const current = () => serial === state.openLineupSerial && state.user && state.user.id === userId;
    const previous = { editing: state.editingLineup, slots: new Map(state.slotValues), draftTouched: state.draftTouched, draftRelease: state.draftRelease, dirty: state.lineupDirty };
    setStatus('正在打开阵容方案…');
    try {
      const response = await app.request(`/me/${item.saveManaged || item.contextType === 'SIMULATION' ? 'lineup-saves' : 'lineups'}/${encodeURIComponent(item.id)}`);
      if (!current()) return;
      const lineup = response.data || item;
      state.lineupDirty = false; state.draftTouched = false; state.draftRelease = null;
      state.editingLineup = lineup; state.slotValues.clear();
      (lineup.slots || []).forEach(slot => { if (slot.slot && slot.playerId) state.slotValues.set(slot.slot, slot.playerId); });
      await loadStructure();
      if (!current()) return;
      els.form.elements.namedItem('name').value = lineup.name || '';
      els.form.elements.namedItem('note').value = lineup.note || '';
      if (els.teamName) els.teamName.value = lineup.teamName || '';
      ensureOption(els.context, lineup.contextType, lineup.contextType === 'SIMULATION' ? '交易存档' : lineup.contextType === 'GAME' ? 'FC 26' : '英超');
      const release = state.release || app.getRelease() || {};
      if (lineup.contextType === 'GAME') ensureOption(els.snapshot, lineup.contextId, '已保存的 FC 快照');
      if (lineup.contextType === 'SIMULATION') {
        ensureOption(els.scenario, lineup.contextId, '存档环境');
        ensureOption(els.club, lineup.actingClub, lineup.teamName || '存档球队');
      }
      if (lineup.contextType === 'REAL' && !els.season.value && els.season.options.length) els.season.selectedIndex = 0;
      if (!release.catalogPublicationId && lineup.contextType === 'REAL') throw new Error('当前暂无可用英超数据。');
      els.form.elements.namedItem('formation').value = lineup.formation;
      await cacheLineupNames(lineup);
      if (!current()) return;
      await loadPlayers(1);
      if (!current()) return;
      renderSlots(); updateLineupContext();
      els.saveButton.textContent = lineup.saveManaged ? '更新存档' : '更新阵容'; els.cancelEdit.hidden = false;
      setStatus(`已打开“${lineup.name}”。`);
      state.workspace?.setLineups?.(state.lineups, lineup.id);
      state.workspace?.open('create',true);
      els.form.scrollIntoView({ behavior: 'smooth', block: 'start' });
    } catch (error) { if (current()) { state.editingLineup = previous.editing; state.slotValues = previous.slots; state.draftTouched = previous.draftTouched; state.draftRelease = previous.draftRelease; state.lineupDirty = previous.dirty; setStatus(app.failureMessage(error), true); } }
  }
  function resetLineupForm() {
    state.openLineupSerial = (state.openLineupSerial || 0) + 1; state.lineupDirty = false;
    state.editingLineup = null; state.slotValues.clear();state.picker?.setSlots([]);
    state.draftTouched = false; state.draftRelease = null;
    els.form.elements.namedItem('name').value = ''; els.form.elements.namedItem('note').value = '';
    if (els.teamName) els.teamName.value = '';
    if (els.initialBudget) els.initialBudget.value = '100000000';
    [...els.context.options].filter(option => option.value === 'SIMULATION').forEach(option => option.remove());
    els.context.value = 'GAME'; els.context.disabled = false; els.snapshot.disabled = false;
    els.saveButton.textContent = '创建存档'; els.cancelEdit.hidden = true;
    updateLineupContext(); renderSlots();
  }
  function cancelLineupEdit() {
    if (state.saving) return;
    resetLineupForm();
    loadStructure().then(() => setStatus('可以创建新的阵容存档。'), error => setStatus(app.failureMessage(error), true));
  }
  async function createLineup(event) {
    event.preventDefault();
    if (!state.user || state.saving) return;
    const release = state.draftRelease || state.release || app.getRelease() || {};
    const fields = new FormData(els.form);
    const kind = els.context.value;
    const slots = state.picker ? state.picker.getSlots() : [...els.slots.querySelectorAll('select'), ...els.bench.querySelectorAll('select')].filter(select => select.value).map(select => ({ slot: select.dataset.slot, playerId: select.value, starter: select.dataset.starter === 'true' }));
    const starters = slots.filter(slot => slot.starter);
    if (starters.length !== 11 && !saveManaged(state.editingLineup)) { setStatus('请选择 11 名首发球员。', true); return; }
    const duplicate = duplicateSlot(slots);
    if (duplicate) {
      const name = state.playerNames.get(duplicate[0].playerId) || duplicate[0].playerId;
      setStatus(`${name} 在${slotCaption(duplicate[0].slot)}与${slotCaption(duplicate[1].slot)}重复，请更换其中一个位置。`, true);
      return;
    }
    const contextId = kind === 'GAME' ? els.snapshot.value : kind === 'SIMULATION' ? els.scenario.value : (state.editingLineup && state.editingLineup.contextType === 'REAL' ? state.editingLineup.contextId : release.catalogPublicationId);
    if (!contextId) { setStatus('当前阵容上下文尚无有效版本或场景。', true); return; }
    const editing = state.editingLineup;
    const body = { name: String(fields.get('name') || '').trim(), formation: fields.get('formation'), slots, note: fields.get('note') || '' };
    if (!body.name) { setStatus('请输入存档名称。', true); return; }
    let path = '/me/lineup-saves', method = 'POST';
    if (editing) {
      body.expectedVersion = editing.version; method = 'PUT';
      path = `/me/${saveManaged(editing) ? 'lineup-saves' : 'lineups'}/${encodeURIComponent(editing.id)}`;
      if (saveManaged(editing)) body.teamName = els.teamName.value.trim();
      else Object.assign(body, { workspaceId: editing.workspaceId, contextType: kind, contextId, ...(kind === 'SIMULATION' ? { actingClub: editing.actingClub } : {}) });
    } else {
      if (!['GAME', 'REAL'].includes(kind)) { setStatus('请选择 FC 26 或英超球员来源。', true); return; }
      if (!validBudget(els.initialBudget.value)) { setStatus('预算须为非负金额，最多两位小数。', true); return; }
      Object.assign(body, { teamName: els.teamName.value.trim(), initialBudget: els.initialBudget.value.trim(), sourceType: kind, contextId });
      body.idempotencyKey = commandKey('create', body);
    }
    if ((!editing || saveManaged(editing)) && !body.teamName) { setStatus('请输入球队名称。', true); return; }
    const userId = state.user.id, serial = ++state.mutationSerial, openSerial = state.openLineupSerial;
    const current = () => state.user && state.user.id === userId && serial === state.mutationSerial && openSerial === state.openLineupSerial;
    setFormBusy(true);
    try {
      await app.request(path, { method, body: JSON.stringify(body) });
      if (!current()) return;
      resetLineupForm();
      await loadLineups();
      if (!state.user || state.user.id !== userId || serial !== state.mutationSerial) return;
      const savedMessage = editing ? '阵容已更新。' : '独立阵容存档已创建。';
      if (!editing) { state.workspace?.reset(); app.notify?.(savedMessage, false); }
      try { await loadStructure(); setStatus(savedMessage); }
      catch (error) { setStatus(`${savedMessage} 空白表单刷新失败：${app.failureMessage(error)}`, true); }
    }
    catch (error) { if (current()) setStatus(app.failureMessage(error), true); }
    finally { if (state.user && state.user.id === userId && serial === state.mutationSerial) setFormBusy(false); }
  }
  function onSession(event) {
    const nextUser = event.detail && event.detail.user;
    if ((state.user && state.user.id) !== (nextUser && nextUser.id)) {
      state.picker?.destroy();state.picker=null;state.workspace?.reset();state.favoriteFilter='all';
      state.openLineupSerial = (state.openLineupSerial || 0) + 1; state.structureSerial++;
      state.playerRequestSerial++; state.lineupListSerial++; state.mutationSerial++;
      state.editingLineup = null; state.lineupDirty = false; state.draftTouched = false; state.draftRelease = null;
      state.players = []; state.playerTotal = 0; state.playerPage = 1; state.lineups = []; state.favorites = [];
      els.favorites.replaceChildren(); els.lineups.replaceChildren();
      state.slotValues.clear(); state.playerNames.clear(); state.playerMediaRefs.clear();
      state.commandKeys.clear(); state.busyItems.clear();
      resetLineupForm(); setFormBusy(false);
    }
    state.user = event.detail && event.detail.user;
    if (!state.user) { state.playerRequestSerial++; state.players = []; state.playerTotal = 0; state.playerPage = 1; renderPlayerPager(); }
    els.saveButton.disabled = !state.user || state.saving;
    if (state.user) { loadFavorites(); loadLineups(); if (!state.editingLineup && !state.draftTouched) loadStructure().catch(error => setStatus(app.failureMessage(error), true)); } else { els.favorites.textContent = '请登录后读取收藏。'; els.lineups.textContent = '请登录后读取阵容。'; }
  }
  function onPersonalNavigate(event) {
    state.openLineupSerial = (state.openLineupSerial || 0) + 1;
    if (event.detail && event.detail.view === 'personal') state.workspace?.reset();
  }
  window.addEventListener('fc:navigate', onPersonalNavigate);
  window.addEventListener('fc:session', onSession);
  window.addEventListener('fc:open-lineup', event => {
    const lineupId = event.detail && event.detail.lineupId;
    if (typeof lineupId === 'string' && lineupId) openLineup({ id: lineupId });
  });
  function markDraftTouched(event) {
    if (event && event.target && event.target.closest('.fc-page-jump')) return;
    state.openLineupSerial = (state.openLineupSerial || 0) + 1;
    state.structureSerial += 1;
    state.lineupDirty = true;
    if (state.editingLineup || state.draftTouched) return;
    state.draftTouched = true;
    state.draftRelease = state.release || app.getRelease();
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
  [els.context, els.season, els.snapshot].forEach(el => el.addEventListener('change', async () => { if(state.slotValues.size&&!await app.confirm('切换球员来源或赛季将清空当前已选名单，是否继续？')){el.value=state.sourceControls?.get(el)||el.value;return;} state.playerRequestSerial++; state.playerPage = 1; state.slotValues.clear();state.picker?.setSlots([]); state.playerMediaRefs.clear(); updateLineupContext(); await loadPlayers(1); }));
  els.playerSearchButton.addEventListener('click', () => loadPlayers(1));
  els.playerSearch.addEventListener('keydown', event => { if (event.key === 'Enter') { event.preventDefault(); loadPlayers(1); } });
  els.playerPrev.addEventListener('click', () => loadPlayers(state.playerPage - 1));
  els.playerNext.addEventListener('click', () => loadPlayers(state.playerPage + 1));
  if(window.fcPersonalWorkspace){
    state.workspace=window.fcPersonalWorkspace.mount({host:$('#personal-view'),form:els.form,lineupsPanel:els.lineups.closest('.panel'),favoritesPanel:els.favorites.closest('.panel'),isDirty:()=>state.lineupDirty||state.draftTouched,confirm:message=>app.confirm(message),onEdit:async item=>{await openLineup(item);state.workspace.setLineups(state.lineups,state.editingLineup?.id);},onCreate:async()=>{if(state.editingLineup){if(state.lineupDirty&&!await app.confirm('开始创建新阵容？当前编辑的未保存修改将被替换。'))return false;resetLineupForm();await loadStructure();}return true;}});
    window.fcPersonalWorkspace.shouldConfirmLeave=()=>state.workspace.current()==='create'&&(state.lineupDirty||state.draftTouched);
    window.fcPersonalWorkspace.confirmLeave=()=>app.confirm('离开阵容编辑页面？草稿会保留，可从我的空间继续。');
    const tabs=document.createElement('div');tabs.className='personal-favorite-tabs';
    [['all','全部'],['players','球员'],['teams','球队'],['other','其他收藏']].forEach(([key,label])=>{const button=document.createElement('button');button.type='button';button.className='quiet-button';button.textContent=label;button.addEventListener('click',()=>{state.favoriteFilter=key;els.favorites.querySelectorAll('[data-favorite-type]').forEach(row=>{row.hidden=key!=='all'&&window.fcPersonalWorkspace.favoriteGroup(row.dataset.favoriteType)!==key;});tabs.querySelectorAll('button').forEach(b=>b.setAttribute('aria-pressed',String(b===button)));});tabs.append(button);});els.favorites.before(tabs);
  }
  onSession({ detail: app.getSession() });
  updateLineupContext();
  state.release = app.getRelease();
  if (state.release) loadStructure().catch(error => setStatus(app.failureMessage(error), true));
})();
