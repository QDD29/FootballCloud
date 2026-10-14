(() => {
  'use strict';
  const app = window.fcApp;
  if (!app) return;
  const $ = (selector, root = document) => root.querySelector(selector);
  const els = {
    loginPanel: $('#login-panel'), loginForm: $('#login-form'), loginStatus: $('#login-status'), signedIn: $('#signed-in-panel'),
    workspace: $('#workspace-select'), scenarioForm: $('#scenario-form'), scenarioStatus: $('#scenario-status'), scenarioSelect: $('#scenario-select'),
    scenarioSummary: $('#scenario-summary'), loadScenarios: $('#load-scenarios'), clubs: $('#club-list'), clubCount: $('#club-count'),
    clockTime: $('#clock-new-time'), advanceClock: $('#advance-clock'), clockStatus: $('#clock-status'), clockPreview: $('#clock-preview'), marketKeyword: $('#market-keyword'),
    marketLeague: $('#market-league'), marketClub: $('#market-club'), marketOrigin: $('#market-origin'), marketSearch: $('#market-search'), marketRows: $('#market-rows'),
    marketAttribute: $('#market-attribute'), initClub: $('#market-init-club'), initReason: $('#market-init-reason'),
    marketStatus: $('#market-status'), marketCount: $('#market-count'), offerPlayer: $('#offer-player'), targetClub: $('#offer-target-club'),
    offerForm: $('#offer-form'), offerStatus: $('#offer-status'), loanEnd: $('.loan-end-field'), actingClub: $('#acting-club'),
    offerBox: $('#offer-box'), offerStatusFilter: $('#offer-status-filter'), offerRows: $('#offer-rows'), offersStatus: $('#offers-status'),
    loadOffers: $('#load-offers'), transfers: $('#transfer-rows'), transferStatus: $('#transfer-status'), loadTransfers: $('#load-transfers'),
    transferPlayer: $('#transfer-player-filter'), transferClub: $('#transfer-club-filter'), transferType: $('#transfer-type-filter'), membershipHistory: $('#membership-history')
    , managerForm: $('#manager-form'), managerClub: $('#manager-club'), managerStatus: $('#manager-status'),
    shortlistForm: $('#shortlist-form'), shortlistClub: $('#shortlist-club'), shortlistPlayer: $('#shortlist-player'), shortlistContent: $('#shortlist-content'), shortlistStatus: $('#shortlist-status')
  };
  const state = { user: null, workspaces: [], scenarios: [], scenario: null, clubs: [], candidates: [], offers: [], playerNames: new Map(), clubNames: new Map(), leagueNames: new Map(), serial: 0, membershipSerial: 0, editingOffer: null };
  function display(value, fallback = '未提供') { return value === null || value === undefined || value === '' ? fallback : String(value); }
  function array(data) { return Array.isArray(data) ? data : data && Array.isArray(data.items) ? data.items : []; }
  const typeLabels = { PERMANENT: '永久转会', LOAN: '租借' };
  const statusLabels = { DRAFT: '草稿', SUBMITTED: '已提交', ACCEPTED: '已接受', COMPLETED: '已成交', REJECTED: '已拒绝', EXPIRED: '已过期', CANCELLED: '已取消', WITHDRAWN: '已撤回' };
  const availabilityLabels = { AVAILABLE: '可报价', PENDING_REVIEW: '待核对归属', NOT_PROVIDED: '未提供', UNMATCHED: '未匹配', UNKNOWN: '待核对', UNAVAILABLE: '不可用' };
  function clubName(id) { return state.clubNames.get(id) || '场景球队'; }
  function playerName(id) { return state.playerNames.get(id) || '场景球员'; }
  function media(kind, id, name) {
    if (window.fcMedia && typeof window.fcMedia.image === 'function') return window.fcMedia.image(kind, id, name, 'entity-thumb');
    const fallback = document.createElement('span'); fallback.className = 'entity-thumb fc-media-fallback'; fallback.textContent = kind === 'team' ? '◈' : 'FC'; fallback.setAttribute('aria-label', `${name}暂无图片`); return fallback;
  }
  function originalPlayerId(player) {
    if (player.originType === 'GAME' && String(player.subjectRef || '').startsWith('GAME:FC26:PLAYER:')) return player.subjectRef;
    if (player.originType === 'REAL' && String(player.subjectRef || '').startsWith('REAL:')) return player.subjectRef;
    return null;
  }
  function originalTeamId(club) {
    const id = String(club.sourceTeamId || '');
    return id.startsWith('GAME:FC26:TEAM:') || id.startsWith('REAL:') ? id : null;
  }
  function showStatus(element, text, error = false) { element.textContent = text; element.classList.toggle('error', Boolean(error)); element.setAttribute('role', 'status'); element.setAttribute('aria-live', error ? 'assertive' : 'polite'); }
  function query(values) { const params = new URLSearchParams(); Object.entries(values).forEach(([key, value]) => { if (value !== undefined && value !== null && String(value).trim() !== '') params.set(key, String(value).trim()); }); return params.toString(); }
  function iso(input) { return input ? new Date(input).toISOString() : ''; }
  function randomKey() { return window.crypto && crypto.randomUUID ? crypto.randomUUID() : `fc-${Date.now()}-${Math.random().toString(16).slice(2)}`; }
  function api(path, options) { return app.request(path, options); }
  function labelWorkspace(workspace) { return workspace.name || '我的工作空间'; }
  function workspaceId(workspace) { return display(workspace.workspaceId, display(workspace.id, '')); }
  function showLoginState() {
    const signed = Boolean(state.user);
    els.loginPanel.hidden = signed;
    els.signedIn.hidden = !signed;
    $('#personal-auth-message').hidden = signed;
    if (signed) {
      $('#personal-auth-message').firstChild.textContent = `已登录为 ${display(state.user.username, '用户')}。 `;
      $('#workspace-label').textContent = `${state.workspaces.length} 个可用工作空间`;
      els.workspace.replaceChildren();
      state.workspaces.forEach(item => els.workspace.add(new Option(labelWorkspace(item), workspaceId(item))));
      if (!state.workspaces.length) showStatus(els.scenarioStatus, '此账户没有可用工作空间。', true);
      loadScenarios();
    } else {
      $('#personal-auth-message').firstChild.textContent = '请登录后查看收藏与阵容。 ';
      state.scenarios = []; state.scenario = null; state.clubs = []; state.candidates = []; state.offers = [];
      els.scenarioSelect.replaceChildren(new Option('登录后读取场景', ''));
      els.marketRows.replaceChildren(); els.offerRows.replaceChildren(); els.transfers.replaceChildren(); els.clubs.replaceChildren();
      els.marketSearch.disabled = true; els.loadOffers.disabled = true; els.loadTransfers.disabled = true; els.advanceClock.disabled = true;
      els.offerForm.querySelector('button[type="submit"]').disabled = true;
      els.marketStatus.textContent = '登录后读取场景候选。'; els.offersStatus.textContent = '登录后读取场景报价。';
    }
  }
  function renderScenarioSummary() {
    if (!state.scenario) { els.scenarioSummary.textContent = '请先选择或创建模拟场景。'; els.advanceClock.disabled = true; return; }
    els.scenarioSummary.replaceChildren();
    const lines = [['场景', state.scenario.name], ['模拟时钟', state.scenario.simulationClock], ['起始阵容来源', state.scenario.initializationSource || '已发布资料']];
    lines.forEach(([label, value]) => { const line = document.createElement('div'); const strong = document.createElement('strong'); strong.textContent = `${label}：`; line.append(strong, document.createTextNode(display(value))); els.scenarioSummary.append(line); });
    const note = document.createElement('div'); note.className = 'muted'; note.textContent = display(state.scenario.initializationNote, '初始归属由版本化赛季资料设置。'); els.scenarioSummary.append(note);
    els.advanceClock.disabled = !state.scenario;
  }
  function selectedClubId() { return els.actingClub.value || ''; }
  function renderClubs() {
    els.clubs.replaceChildren(); els.clubCount.textContent = String(state.clubs.length);
    [els.targetClub, els.actingClub, els.managerClub, els.shortlistClub].forEach(select => select.replaceChildren());
    state.clubs.forEach(club => {
      const canManage = club.canManage === true;
      const chip = document.createElement('div'); chip.className = 'club-chip';
      const name = document.createElement('span'); name.style.cssText = 'display:inline-flex;align-items:center;min-width:0'; name.textContent = `${display(club.name)} · ${state.leagueNames.get(club.leagueId) || '联赛资料'}`;
      name.prepend(media('team', originalTeamId(club), display(club.name)));
      const status = document.createElement('small'); status.textContent = canManage ? '可代表' : '只读'; chip.append(name, status); els.clubs.append(chip);
      chip.title = `${display(club.name)} · ${canManage ? '可代表此球队' : '仅查看，无管理权'}`;
      els.managerClub.add(new Option(club.name, club.id));
      if (canManage) {
        els.targetClub.add(new Option(club.name, club.id));
        els.actingClub.add(new Option(club.name, club.id));
        els.shortlistClub.add(new Option(club.name, club.id));
      }
    });
    if (!state.clubs.length) els.clubs.textContent = '场景未返回球队。';
    els.marketSearch.disabled = !state.scenario;
    els.loadOffers.disabled = !state.scenario || els.actingClub.options.length === 0;
    els.loadTransfers.disabled = !state.scenario;
    $('#load-shortlist').disabled = !state.scenario || !els.shortlistClub.options.length;
    refreshOfferButton();
  }
  function refreshOfferButton() {
    const button = els.offerForm.querySelector('button[type="submit"]');
    button.disabled = !state.scenario || !state.candidates.length || !state.clubs.some(club => club.canManage === true);
  }
  async function loadScenarios(preferredId) {
    if (!state.user) return;
    showStatus(els.scenarioStatus, '读取有权访问的场景…');
    try {
      const response = await api('/scenarios');
      state.scenarios = array(response.data);
      els.scenarioSelect.replaceChildren();
      state.scenarios.forEach(scenario => els.scenarioSelect.add(new Option(`${scenario.name} · ${scenario.simulationClock}`, scenario.id)));
      const desired = preferredId || (state.scenario && state.scenario.id);
      if (state.scenarios.length) {
        els.scenarioSelect.value = state.scenarios.some(item => item.id === desired) ? desired : state.scenarios[0].id;
        await selectScenario(els.scenarioSelect.value);
        showStatus(els.scenarioStatus, `${state.scenarios.length} 个场景可用。`);
      } else {
        state.scenario = null; state.clubs = []; state.candidates = []; renderScenarioSummary(); renderClubs();
        els.scenarioSelect.add(new Option('没有可用场景', ''));
        showStatus(els.scenarioStatus, '尚无模拟场景；填写创建表单后开始。', false);
        showStatus(els.marketStatus, '创建或选择模拟场景后查看市场球员。');
        showStatus(els.offersStatus, '创建或选择模拟场景后查看报价。');
      }
    } catch (error) {
      showStatus(els.scenarioStatus, app.failureMessage(error), true);
    }
  }
  async function selectScenario(id) {
    if (!id) return;
    const serial = ++state.serial;
    showStatus(els.scenarioStatus, '正在加载场景与球队…');
    try {
      const [scenarioResponse, clubResponse, clockResponse] = await Promise.all([
        api(`/scenarios/${encodeURIComponent(id)}`),
        api(`/scenarios/${encodeURIComponent(id)}/clubs`),
        api(`/scenarios/${encodeURIComponent(id)}/clock`)
      ]);
      if (serial !== state.serial) return;
      state.scenario = scenarioResponse.data || null;
      state.clubs = array(clubResponse.data);
      state.clubNames.clear(); state.clubs.forEach(club => { if (club.id && club.name) state.clubNames.set(club.id, club.name); });
      await loadScenarioNames(id);
      if (clockResponse.data && state.scenario) state.scenario.clockState = clockResponse.data;
      renderScenarioSummary(); renderClubs();
      await loadMarketDefinitions();
      await loadMarket();
      await loadOffers();
      await loadTransfers();
      if (els.shortlistClub.value) await loadShortlist();
    } catch (error) {
      if (serial !== state.serial) return;
      showStatus(els.scenarioStatus, app.failureMessage(error), true);
    }
  }
  async function loadScenarioNames(scenarioId) {
    const competitionResponse = await api('/competitions?page=1&pageSize=100').catch(() => null);
    state.leagueNames.clear();
    array(competitionResponse && competitionResponse.data).forEach(item => { if (item.id && item.name) state.leagueNames.set(item.id, item.name); });
    const leagues = new Map(); state.clubs.forEach(club => { if (club.leagueId) leagues.set(club.leagueId, state.leagueNames.get(club.leagueId) || '已发布联赛'); });
    els.marketLeague.replaceChildren(new Option('英超场景范围内全部联赛', ''));
    [...leagues].forEach(([id, name]) => els.marketLeague.add(new Option(name, id)));
    [els.marketClub, els.transferClub].forEach(select => { const first = select.options[0] ? select.options[0].cloneNode(true) : new Option('全部球队', ''); select.replaceChildren(first); state.clubs.forEach(club => select.add(new Option(club.name, club.id))); });
    state.playerNames.clear();
    try {
      for (let page = 1; page <= 20; page++) {
        const response = await api(`/scenarios/${encodeURIComponent(scenarioId)}/market?${query({ page, pageSize: 100 })}`);
        const items = array(response.data);
        items.forEach(player => { if (player.id && player.name) state.playerNames.set(player.id, player.name); });
        const data = response.data || {}; const total = Number(data.total ?? (response.meta && response.meta.total) ?? 0);
        if (!items.length || (total && page * 100 >= total) || items.length < 100) break;
      }
    } catch (_) { /* Directory interaction remains available if name preloading is unavailable. */ }
  }
  async function createScenario(event) {
    event.preventDefault();
    if (!state.user) { showStatus(els.scenarioStatus, '请先登录。', true); return; }
    const form = new FormData(els.scenarioForm);
    if (!form.get('workspaceId')) { showStatus(els.scenarioStatus, '选择一个工作空间。', true); return; }
    const timeValue = form.get('initialTime');
    let initialTime;
    try { initialTime = iso(timeValue); } catch (_) { showStatus(els.scenarioStatus, '模拟时间无效。', true); return; }
    showStatus(els.scenarioStatus, '正在创建场景…');
    try {
      const release = app.getRelease();
      const params = query({ catalogPublicationId: release && release.catalogPublicationId, gameSnapshotId: release && release.gameSnapshotId, identityMappingVersion: release && release.identityMappingVersion });
      const body = {
        workspaceId: String(form.get('workspaceId')),
        name: String(form.get('name')).trim(),
        initialTime,
        initializationSource: String(form.get('initializationSource') || 'REAL'),
        confirmInitialMembership: form.get('confirmInitialMembership') === 'on',
        manageAllClubs: form.get('manageAllClubs') === 'on'
      };
      const response = await api(`/scenarios?${params}`, { method: 'POST', body: JSON.stringify(body) });
      const scenario = response.data || {};
      showStatus(els.scenarioStatus, `场景已创建：${scenario.name || '新场景'}。`);
      els.scenarioForm.reset();
      await loadScenarios(scenario.id);
    } catch (error) { showStatus(els.scenarioStatus, app.failureMessage(error), true); }
  }

  function marketOptions() {
    return query({ page: 1, pageSize: 100, keyword: els.marketKeyword.value, leagueId: els.marketLeague.value, clubId: els.marketClub.value,
      originType: els.marketOrigin.value, overallMin: $('#market-overall-min').value, overallMax: $('#market-overall-max').value,
      potentialMin: $('#market-potential-min').value, potentialMax: $('#market-potential-max').value, position: $('#market-position').value,
      attributeCode: els.marketAttribute.value, minValue: $('#market-attribute-min').value, maxValue: $('#market-attribute-max').value });
  }
  async function loadMarketDefinitions() {
    const release = app.getRelease() || {}; const snapshotId = state.scenario && state.scenario.gameSnapshotId || release.gameSnapshotId;
    els.marketAttribute.replaceChildren(new Option('不按能力筛选', ''));
    if (!snapshotId) return;
    try {
      const response = await api(`/game/attribute-definitions?${query({ snapshotId })}`);
      array(response.data).filter(item => item.interpretationStatus === 'APPROVED').forEach(item => els.marketAttribute.add(new Option(`${display(item.label, item.rawCode)} · ${item.rawCode}`, item.rawCode)));
    } catch (error) { showStatus(els.marketStatus, `能力筛选定义不可用：${app.failureMessage(error)}`, true); }
  }
  async function loadMarket() {
    if (!state.scenario) return;
    showStatus(els.marketStatus, '正在读取场景球员目录…');
    els.marketRows.replaceChildren();
    try {
      const response = await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/market?${marketOptions()}`);
      state.candidates = array(response.data);
      state.candidates.forEach(player => { if (player.id && player.name) state.playerNames.set(player.id, player.name); });
      els.initClub.replaceChildren(); state.clubs.filter(club => club.canManage === true).forEach(club => els.initClub.add(new Option(club.name, club.id)));
      els.offerPlayer.replaceChildren(new Option('选择可报价球员', ''));
      state.candidates.filter(player => player.id && player.owningClub && player.availability === 'AVAILABLE')
        .forEach(player => els.offerPlayer.add(new Option(`${display(player.name, player.id)} · ${display(player.clubName || player.owningClub)}`, player.id)));
      els.marketCount.textContent = String(response.meta && response.meta.total !== undefined ? response.meta.total : state.candidates.length);
      state.candidates.forEach(player => {
        const row = document.createElement('tr');
        const name = document.createElement('td'); const button = document.createElement('button'); button.type = 'button'; button.className = 'data-link'; button.style.cssText = 'display:inline-flex;align-items:center;gap:2px'; button.textContent = display(player.name); button.prepend(media('player', originalPlayerId(player), display(player.name))); button.addEventListener('click', () => selectOfferPlayer(player)); name.append(button);
        row.append(name, cell(player.originType === 'GAME' ? 'FC 快照' : player.originType === 'REAL' ? '英超目录' : display(player.originType)), cell(player.clubName || clubName(player.playingClub)), cell(state.leagueNames.get(player.leagueId) || (player.leagueId ? '英超' : '未提供')), cell(availabilityLabels[player.availability] || display(player.availability)));
        const actionCell = document.createElement('td'); const choose = document.createElement('button'); choose.type = 'button'; choose.className = 'small-action'; choose.textContent = '起草报价'; choose.disabled = !player.owningClub || player.availability !== 'AVAILABLE'; choose.title = choose.disabled ? '该球员的初始归属待核对或不可报价' : '';
        choose.addEventListener('click', () => selectOfferPlayer(player)); actionCell.append(choose);
        const initialize = document.createElement('button'); initialize.type = 'button'; initialize.className = 'small-action'; initialize.textContent = '设定模拟归属';
        const targetClub = state.clubs.find(club => club.id === els.initClub.value && club.canManage === true);
        initialize.disabled = Boolean(player.owningClub) || !targetClub || !state.scenario || state.scenario.ownerId !== (state.user && (state.user.id || state.user.userId));
        initialize.title = initialize.disabled ? '仅场景所有者可为待定球员初始化归属，并且须管理目标球队' : '';
        initialize.addEventListener('click', () => initializePlayer(player)); actionCell.append(initialize);
        const history = document.createElement('button'); history.type = 'button'; history.className = 'small-action'; history.textContent = '归属轨迹'; history.addEventListener('click', () => loadMembershipHistory(player)); actionCell.append(history);
        row.append(actionCell); els.marketRows.append(row); 
      });
      els.shortlistPlayer.replaceChildren(new Option('选择场景球员', ''));
      state.candidates.forEach(player => els.shortlistPlayer.add(new Option(`${display(player.name)} · ${player.clubName || clubName(player.playingClub)}`, player.id)));
      els.shortlistForm.querySelector('button[type="submit"]').disabled = !state.candidates.length || !state.clubs.some(club => club.canManage === true);
      if (!state.candidates.length) { const row = document.createElement('tr'); const td = document.createElement('td'); td.colSpan = 6; td.textContent = '当前场景没有符合条件的候选。'; row.append(td); els.marketRows.append(row); }
      showStatus(els.marketStatus, `显示 ${state.candidates.length} 名场景球员。游戏属性筛选仅在场景返回关联数据时提供。`);
      refreshOfferButton();
    } catch (error) { showStatus(els.marketStatus, app.failureMessage(error), true); state.candidates = []; refreshOfferButton(); }
  }
  function cell(value, className) { const td = document.createElement('td'); if (className) td.className = className; td.textContent = display(value); return td; }
  function selectOfferPlayer(player) {
    const id = player.id;
    if (!id || !player.owningClub || player.availability !== 'AVAILABLE') {
      showStatus(els.offerStatus, '该球员缺少可靠模拟归属，不能起草交易报价。', true); return;
    }
    state.editingOffer = null; els.offerPlayer.disabled = false; els.targetClub.disabled = false;
    els.offerForm.querySelector('button[type="submit"]').textContent = '保存草稿 →';
    els.offerPlayer.value = id;
    const targets = state.clubs.filter(club => club.canManage === true && club.id !== player.owningClub);
    els.targetClub.replaceChildren();
    targets.forEach(club => els.targetClub.add(new Option(club.name, club.id)));
    if (!targets.length) showStatus(els.offerStatus, '没有可代表且不同于球员当前归属的目标球队。', true);
    else showStatus(els.offerStatus, `球员当前归属：${player.clubName || clubName(player.owningClub)}。选择目标队后可起草报价。`);
    refreshOfferButton();
    showSimTab('offers');
    $('#offer-form').scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
  function localTimeToIso(value) {
    if (!value) return '';
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? '' : date.toISOString();
  }
  async function createOffer(event) {
    event.preventDefault();
    if (!state.scenario) return;
    const form = new FormData(els.offerForm);
    const toClub = String(form.get('actingClub') || els.targetClub.value || '');
    const playerSelectId = els.offerPlayer.value;
    const candidate = state.editingOffer ? { id: state.editingOffer.playerId, owningClub: state.editingOffer.fromClub } : state.candidates.find(item => item.id === playerSelectId);
    const fee = String(form.get('fee') || '').trim();
    const expiresAt = localTimeToIso(String(form.get('expiresAt') || ''));
    const type = String(form.get('type'));
    const loanEndAt = localTimeToIso(String(form.get('loanEndAt') || ''));
    if (!candidate || !candidate.owningClub || !toClub || candidate.owningClub === toClub || !/^[0-9]+(?:\.[0-9]{1,2})?$/.test(fee) || !expiresAt) {
      showStatus(els.offerStatus, '请选择有可靠归属的球员和不同的目标球队，并填写金额与到期时间。', true); return;
    }
    if (type === 'LOAN' && !loanEndAt) { showStatus(els.offerStatus, '租借报价必须填写租借结束时间。', true); return; }
    showStatus(els.offerStatus, '正在保存模拟报价草稿…');
    try {
      const editing = state.editingOffer;
      const response = await api(editing ? `/offers/${encodeURIComponent(editing.id)}` : `/scenarios/${encodeURIComponent(state.scenario.id)}/offers`, {
        method: editing ? 'PUT' : 'POST',
        body: JSON.stringify({ playerId: candidate.id, fromClub: candidate.owningClub, toClub, actingClub: toClub, type, fee, currency: 'GBP', expiresAt, ...(editing ? { expectedVersion: editing.version, idempotencyKey: randomKey() } : {}), ...(type === 'LOAN' ? { loanEndAt } : {}) })
      });
      const offer = response.data || {};
      showStatus(els.offerStatus, `${editing ? '草稿已更新' : '草稿已保存'}：${playerName(offer.playerId)}。提交后请切换来源球队及收件箱处理。`);
      state.editingOffer = null; els.offerPlayer.disabled = false; els.targetClub.disabled = false;
      els.offerForm.querySelector('button[type="submit"]').textContent = '保存草稿 →';
      els.actingClub.value = toClub; els.offerBox.value = 'outbox'; els.offerStatusFilter.value = '';
      await loadOffers();
    } catch (error) { showStatus(els.offerStatus, app.failureMessage(error), true); }
  }

  async function loadOffers() {
    if (!state.scenario || !selectedClubId()) { els.offerRows.replaceChildren(); showStatus(els.offersStatus, '先选择场景中可代表的球队。'); return; }
    showStatus(els.offersStatus, '正在读取报价…');
    try {
      const response = await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/offers?${query({ actingClub: selectedClubId(), box: els.offerBox.value, status: els.offerStatusFilter.value, page: 1, pageSize: 100 })}`);
      state.offers = array(response.data); els.offerRows.replaceChildren();
      state.offers.forEach(offer => {
        const row = document.createElement('tr');
        row.append(cell(playerName(offer.playerId))); row.append(cell(`${clubName(offer.fromClub)} → ${clubName(offer.toClub)}`));
        row.append(cell(`${typeLabels[offer.type] || display(offer.type)} · ${display(offer.currency, 'GBP')} ${display(offer.fee)}`, 'fee-text'));
        const statusCell = document.createElement('td'); const tag = document.createElement('span'); tag.className = `state-tag ${offer.status}`; tag.textContent = statusLabels[offer.status] || display(offer.status); statusCell.append(tag); row.append(statusCell);
        const actionCell = document.createElement('td'); const actions = document.createElement('div'); actions.className = 'offer-actions';
        (Array.isArray(offer.allowedActions) ? offer.allowedActions.filter(action => ['accept', 'reject'].includes(action) ? selectedClubId() === offer.fromClub : action === 'cancel' ? true : selectedClubId() === offer.toClub) : []).forEach(action => {
          const button = document.createElement('button'); button.type = 'button'; button.className = `small-action${['reject', 'cancel', 'delete'].includes(action) ? ' danger' : ''}`; button.textContent = ({ submit: '提交', accept: '接受', reject: '拒绝', withdraw: '撤回', cancel: '取消成交', complete: '确认成交', delete: '删除草稿', edit: '编辑草稿' })[action] || action;
          button.addEventListener('click', () => actOnOffer(offer, action)); actions.append(button);
        });
        if (!actions.children.length) actions.textContent = '无可用操作';
        actionCell.append(actions); row.append(actionCell); els.offerRows.append(row);
      });
      if (!state.offers.length) { const row = document.createElement('tr'); const td = document.createElement('td'); td.colSpan = 5; td.textContent = '此方向与状态下没有报价。'; row.append(td); els.offerRows.append(row); }
      showStatus(els.offersStatus, `${state.offers.length} 条报价；操作按钮由后端 allowedActions 决定。`);
    } catch (error) { showStatus(els.offersStatus, app.failureMessage(error), true); }
  }
  async function actOnOffer(offer, action) {
    if (action === 'edit') { editOffer(offer); return; }
    const actionLabels = { submit: '提交', accept: '接受', reject: '拒绝', withdraw: '撤回', cancel: '取消', complete: '确认成交', delete: '删除草稿' };
    let reason;
    if (['reject', 'cancel'].includes(action)) { reason = await app.prompt(`${actionLabels[action]}原因`); if (reason === null) return; if (!reason.trim()) { showStatus(els.offersStatus, '请填写操作原因。', true); return; } }
    if (action === 'complete' && !(await app.confirm('确认成交？只有此操作会在模拟场景中变更球员归属。'))) return;
    const body = { actingClub: selectedClubId(), expectedVersion: offer.version, idempotencyKey: randomKey(), ...(reason ? { reason } : {}) };
    showStatus(els.offersStatus, `正在${actionLabels[action] || action}…`);
    try {
      if (action === 'delete') await api(`/offers/${encodeURIComponent(offer.id)}`, { method: 'DELETE', body: JSON.stringify(body) });
      else await api(`/offers/${encodeURIComponent(offer.id)}/${action}`, { method: 'POST', body: JSON.stringify(body) });
      showStatus(els.offersStatus, `操作完成：${actionLabels[action] || action}。`);
      await loadOffers();
      if (action === 'complete') { await loadMarket(); await loadTransfers(); await loadScenarios(state.scenario.id); showSimTab('history'); }
    } catch (error) { showStatus(els.offersStatus, app.failureMessage(error), true); }
  }
  async function loadTransfers() {
    state.membershipSerial += 1;
    els.membershipHistory.hidden = true;
    els.membershipHistory.replaceChildren();
    if (!state.scenario) return;
    showStatus(els.transferStatus, '正在读取模拟成交历史…');
    try {
      const response = await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/transfers?${query({ clubId: els.transferClub.value, type: els.transferType.value })}`);
      const data = response.data || {}; const transfers = Array.isArray(data.transfers) ? data.transfers : [];
      els.transfers.replaceChildren();
      const nameFilter = els.transferPlayer.value.trim().toLocaleLowerCase();
      transfers.filter(item => !nameFilter || playerName(item.playerId).toLocaleLowerCase().includes(nameFilter)).forEach(item => {
        const row = document.createElement('tr'); row.append(cell(timestamp(item.completedAt))); const playerCell = document.createElement('td'); const playerButton = document.createElement('button'); playerButton.type = 'button'; playerButton.className = 'data-link'; playerButton.textContent = playerName(item.playerId); playerButton.addEventListener('click', () => loadMembershipHistory({ id: item.playerId, name: playerName(item.playerId) })); playerCell.append(playerButton); row.append(playerCell, cell(`${clubName(item.fromClub)} → ${clubName(item.toClub)}`), cell(typeLabels[item.type] || display(item.type)), cell(`${display(item.currency, 'GBP')} ${display(item.fee)}`, 'fee-text')); els.transfers.append(row);
      });
      if (!transfers.length) { const row = document.createElement('tr'); const td = document.createElement('td'); td.colSpan = 5; td.textContent = '当前场景尚无成交记录。'; row.append(td); els.transfers.append(row); }
      showStatus(els.transferStatus, `${transfers.length} 笔模拟成交；此处不代表现实交易。`);
    } catch (error) { showStatus(els.transferStatus, app.failureMessage(error), true); }
  }
  async function advanceClock() {
    if (!state.scenario || !els.clockTime.value) { showStatus(els.clockStatus, '请选择新的模拟时间。', true); return; }
    const newTime = localTimeToIso(els.clockTime.value);
    const body = { newTime, expectedVersion: state.scenario.version, idempotencyKey: randomKey() };
    showStatus(els.clockStatus, '先检查到期报价与归还租借…');
    try {
      const previewResponse = await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/clock`);
      const preview = previewResponse.data || {}; const targetMs = new Date(newTime).getTime();
      const activeOffers = Array.isArray(preview.openOffers) ? preview.openOffers : [];
      const activeLoans = Array.isArray(preview.activeLoans) ? preview.activeLoans : [];
      const expires = activeOffers.filter(item => Number(item.expiresAt) <= targetMs);
      const returns = activeLoans.filter(item => item.status === 'ACTIVE' && Number(item.endsAt) <= targetMs);
      els.clockPreview.textContent = `当前模拟时间 ${display(preview.simulationClock, state.scenario.simulationClock)} → ${new Date(targetMs).toLocaleString()}；预计过期报价 ${expires.length} 笔，租借归还 ${returns.length} 笔。`;
      if (!(await app.confirm(`推进后预计会处理 ${expires.length} 笔到期报价、${returns.length} 笔租借归还。只影响当前模拟场景，继续吗？`))) { showStatus(els.clockStatus, '已取消推进。'); return; }
      showStatus(els.clockStatus, '正在推进模拟时钟并处理预览中的项目…');
      const response = await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/clock/advance`, { method: 'POST', body: JSON.stringify(body) });
      const data = response.data || {};
      showStatus(els.clockStatus, `时间已推进。到期报价 ${display(data.expiredOffers, '0')} 条；租借回归 ${display(data.returnedLoans, '0')} 人。`);
      await loadScenarios(state.scenario.id); await loadOffers(); await loadTransfers();
    } catch (error) { showStatus(els.clockStatus, app.failureMessage(error), true); }
  }
  async function initializePlayer(player) {
    const clubId = els.initClub.value; const reason = els.initReason.value.trim();
    if (!clubId || !reason) { showStatus(els.marketStatus, '为未定归属球员指定已管理的初始代表队并填写模拟设定依据。', true); return; }
    if (!(await app.confirm('此操作只为当前模拟场景设定初始归属，不修改现实或 FC 原始数据。继续吗？'))) return;
    try {
      await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/players/${encodeURIComponent(player.id)}/initialize`, { method: 'POST', body: JSON.stringify({ clubId, expectedVersion: player.version, confirmSimulationOnly: true, reason }) });
      showStatus(els.marketStatus, `${display(player.name)} 的场景归属已初始化。`); await loadMarket();
    } catch (error) { showStatus(els.marketStatus, app.failureMessage(error), true); }
  }
  function timestamp(value) {
    if (value === null || value === undefined || value === '') return '未提供';
    const numeric = typeof value === 'number' || /^\d+$/.test(String(value)) ? Number(value) : Date.parse(value);
    return Number.isFinite(numeric) ? new Date(numeric).toLocaleString() : String(value);
  }
  async function loadMembershipHistory(player) {
    if (!state.scenario) return;
    const serial = ++state.membershipSerial;
    const scenarioId = state.scenario.id;
    showSimTab('history');
    const panel = els.membershipHistory; panel.hidden = false; panel.textContent = `正在读取 ${display(player.name, player.id)} 的场景归属轨迹…`;
    try {
      const response = await api(`/scenarios/${encodeURIComponent(scenarioId)}/players/${encodeURIComponent(player.id)}/memberships`); const data = response.data || {}; const history = Array.isArray(data.history) ? data.history : [];
      if (serial !== state.membershipSerial || !state.scenario || state.scenario.id !== scenarioId) return;
      panel.replaceChildren(); const heading = document.createElement('h3'); heading.textContent = `${display(player.name, player.id)} · 场景归属轨迹`; panel.append(heading);
      const registration = data.registration || {}; const current = document.createElement('p'); current.textContent = `当前所有权 ${clubName(registration.owningClub)} · 当前效力 ${clubName(registration.playingClub)}${registration.activeLoanId ? ' · 有效租借' : ''}`; panel.append(current);
      history.forEach(item => { const row = document.createElement('div'); row.className = 'personal-entry'; const span = document.createElement('span'); span.textContent = `${timestamp(item.validFrom)} — ${item.validTo ? timestamp(item.validTo) : '当前'} · ${clubName(item.owningClub)} → ${clubName(item.playingClub)} · ${({ INITIAL: '初始归属', INITIAL_SETTING: '初始归属', PERMANENT: '永久转会', LOAN: '租借生效', LOAN_RETURN: '租借回归', MANUAL_INITIALIZATION: '模拟初始化' })[item.reason] || display(item.reason)}${item.initializationEvidence ? ` · ${item.initializationEvidence}` : ''}`; row.append(span); panel.append(row); });
      if (!history.length) { const p = document.createElement('p'); p.textContent = '当前没有归属历史记录。'; panel.append(p); }
    } catch (error) { if (serial === state.membershipSerial) panel.textContent = app.failureMessage(error); }
  }
  async function loadShortlist() {
    if (!state.scenario || !selectedClubId()) { els.shortlistContent.textContent = '选择可代表球队后读取场景候选名单。'; return; }
    els.shortlistContent.textContent = '正在读取…';
    try {
      const response = await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/shortlist?${query({ actingClub: els.shortlistClub.value })}`);
      const entries = array(response.data); els.shortlistContent.replaceChildren();
      entries.forEach(entry => {
        const row = document.createElement('div'); row.className = 'personal-entry';
        const info = document.createElement('div'); const strong = document.createElement('strong');
        const player = state.candidates.find(item => item.id === entry.playerId); strong.textContent = display(player && player.name, playerName(entry.playerId));
        const small = document.createElement('small'); small.textContent = display(entry.note, '无备注'); info.append(strong, small); row.append(info);
        const remove = document.createElement('button'); remove.type = 'button'; remove.className = 'delete-personal'; remove.textContent = '移除'; remove.addEventListener('click', async () => {
          try { await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/shortlist/${encodeURIComponent(entry.id)}`, { method: 'DELETE', body: JSON.stringify({ actingClub: els.shortlistClub.value }) }); await loadShortlist(); }
          catch (error) { showStatus(els.shortlistStatus, app.failureMessage(error), true); }
        }); row.append(remove); els.shortlistContent.append(row);
      });
      if (!entries.length) els.shortlistContent.textContent = '此代表球队的场景名单为空。';
      showStatus(els.shortlistStatus, `${entries.length} 项；只保存在当前模拟场景。`);
    } catch (error) { els.shortlistContent.textContent = app.failureMessage(error); }
  }
  async function addShortlist(event) {
    event.preventDefault(); if (!state.scenario) return;
    const data = new FormData(els.shortlistForm);
    try {
      await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/shortlist?${query({ actingClub: data.get('actingClub') })}`, { method: 'POST', body: JSON.stringify({ actingClub: data.get('actingClub'), playerId: data.get('playerId'), note: data.get('note') || '' }) });
      showStatus(els.shortlistStatus, '已加入场景候选名单。'); await loadShortlist();
    } catch (error) { showStatus(els.shortlistStatus, app.failureMessage(error), true); }
  }
  async function assignManager(event) {
    event.preventDefault(); if (!state.scenario) return;
    const data = new FormData(els.managerForm);
    try {
      await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/managers`, { method: 'POST', body: JSON.stringify({ clubId: data.get('clubId'), userId: String(data.get('userId')).trim(), active: true }) });
      showStatus(els.managerStatus, '已授予工作空间成员场景球队管理权。'); await selectScenario(state.scenario.id);
    } catch (error) { showStatus(els.managerStatus, app.failureMessage(error), true); }
  }
  async function onSession(detail) {
    state.user = detail && detail.user; state.workspaces = detail && Array.isArray(detail.workspaces) ? detail.workspaces : [];
    showLoginState();
  }
  els.loginForm.addEventListener('submit', async event => {
    event.preventDefault(); const form = new FormData(els.loginForm);
    const submit = els.loginForm.querySelector('button[type="submit"]'); submit.disabled = true; els.loginForm.setAttribute('aria-busy', 'true');
    showStatus(els.loginStatus, '正在登录…');
    try {
      await api('/session', { method: 'POST', body: JSON.stringify({ username: String(form.get('username')).trim(), password: String(form.get('password')) }) });
      els.loginForm.reset(); await app.refreshSession();
      showStatus(els.loginStatus, '登录成功。');
    } catch (error) { showStatus(els.loginStatus, app.failureMessage(error), true); }
    finally { submit.disabled = false; els.loginForm.setAttribute('aria-busy', 'false'); }
  });
  els.scenarioForm.addEventListener('submit', createScenario);
  els.loadScenarios.addEventListener('click', () => loadScenarios());
  els.scenarioSelect.addEventListener('change', () => selectScenario(els.scenarioSelect.value));
  els.marketSearch.addEventListener('click', loadMarket);
  [els.marketLeague, els.marketClub, els.marketOrigin, $('#market-position'), els.marketAttribute].forEach(el => el.addEventListener('change', loadMarket));
  els.marketKeyword.addEventListener('keydown', event => { if (event.key === 'Enter') { event.preventDefault(); loadMarket(); } });
  function showSimTab(tabName) {
    document.querySelectorAll('[data-sim-tab]').forEach(item => { const active = item.dataset.simTab === tabName; item.classList.toggle('active', active); if (active) item.setAttribute('aria-current', 'page'); else item.removeAttribute('aria-current'); });
    document.querySelectorAll('[data-sim-section]').forEach(section => { section.hidden = section.dataset.simSection !== tabName; });
  }
  function inputLocalTime(value) { const d = new Date(value); return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16); }
  function editOffer(offer) {
    state.editingOffer = offer;
    if (![...els.offerPlayer.options].some(item => item.value === offer.playerId)) els.offerPlayer.add(new Option(playerName(offer.playerId), offer.playerId));
    els.offerPlayer.value = offer.playerId; els.offerPlayer.disabled = true;
    els.targetClub.replaceChildren(new Option(clubName(offer.toClub), offer.toClub)); els.targetClub.disabled = true;
    els.offerForm.elements.type.value = offer.type; els.offerForm.elements.fee.value = offer.fee;
    els.offerForm.elements.expiresAt.value = inputLocalTime(offer.expiresAt);
    els.offerForm.elements.loanEndAt.value = offer.loanEndAt ? inputLocalTime(offer.loanEndAt) : '';
    els.loanEnd.hidden = offer.type !== 'LOAN'; els.offerForm.elements.loanEndAt.required = offer.type === 'LOAN';
    els.offerForm.querySelector('button[type="submit"]').textContent = '保存草稿修改 →';
    showStatus(els.offerStatus, `编辑 ${playerName(offer.playerId)} 的草稿；版本 ${offer.version}。`);
    showSimTab('offers'); els.offerForm.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
  document.querySelectorAll('[data-sim-tab]').forEach(button => button.addEventListener('click', () => {
    showSimTab(button.dataset.simTab);
    if (button.dataset.simTab === 'offers') loadOffers(); if (button.dataset.simTab === 'history') loadTransfers();
  }));
  showSimTab('market');
  $('#load-offers').addEventListener('click', loadOffers);
  els.actingClub.addEventListener('change', loadOffers);
  els.offerBox.addEventListener('change', loadOffers);
  els.offerStatusFilter.addEventListener('change', loadOffers);
  $('#load-transfers').addEventListener('click', loadTransfers);
  els.transferPlayer.addEventListener('input', loadTransfers);
  [els.transferClub, els.transferType].forEach(el => el.addEventListener('change', loadTransfers));
  els.advanceClock.addEventListener('click', advanceClock);
  els.shortlistForm.addEventListener('submit', addShortlist); $('#load-shortlist').addEventListener('click', loadShortlist); els.shortlistClub.addEventListener('change', loadShortlist); els.managerForm.addEventListener('submit', assignManager);
  els.offerForm.addEventListener('submit', createOffer);
  els.offerForm.elements.type.addEventListener('change', () => { const isLoan = els.offerForm.elements.type.value === 'LOAN'; els.loanEnd.hidden = !isLoan; els.loanEnd.querySelector('input').required = isLoan; });
  window.addEventListener('fc:session', event => onSession(event.detail));
  window.addEventListener('fc:navigate', event => { if (event.detail && event.detail.view === 'simulation' && state.user && !state.scenarios.length) loadScenarios(); });
  onSession(app.getSession());
})();
