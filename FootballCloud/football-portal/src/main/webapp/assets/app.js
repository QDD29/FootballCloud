// 用途：维护会话和导航，向各功能视图提供统一 API 请求入口。
(() => {
  'use strict';

  const API_BASE = `${document.body.dataset.apiBase || './api/v1'}`.replace(/\/$/, '');
  const PAGE_SIZE = 40;
  const RADAR_FIELDS = [
    { code: 'acceleration', label: '加速' },
    { code: 'finishing', label: '终结' },
    { code: 'shortpassing', label: '短传' },
    { code: 'dribbling', label: '盘带' },
    { code: 'standingtackle', label: '站立抢断' },
    { code: 'stamina', label: '耐力' }
  ];
  const GROUP_LABELS = {
    overview: '综合能力', pace: '速度 / 动作', movement: '速度 / 动作',
    shooting: '射门', passing: '传球', dribbling: '控球', control: '控球', defending: '防守',
    physical: '身体', goalkeeper: '门将', goalkeeping: '门将', uninterpreted: '待解释原始字段'
  };

  const state = {
    snapshotId: '', snapshots: [], players: [], page: 1, total: 0, selectedId: '',
    compared: [], playerNameById: new Map(), playerById: new Map(), teamNames: new Map(), attributeFilter: '', currentPlayer: null, attributes: [], warnings: [], requestSerial: 0, directorySerial: 0, definitions: []
  };
  const session = { user: null, csrfToken: null, workspaces: [], revision: 0 };
  let sessionReadSerial = 0, sessionKnown = false;
  const sessionChannel = typeof window.BroadcastChannel === 'function' ? new window.BroadcastChannel('footballcloud-session-sync-v1') : null;
  function staleSession() { const error = new Error('登录状态已变化，旧请求已丢弃。'); error.stale = true; return error; }
  function applySession(user, csrfToken, workspaces) {
    const changed = !sessionKnown || JSON.stringify([session.user, session.csrfToken, session.workspaces]) !== JSON.stringify([user, csrfToken, workspaces]);
    sessionKnown = true;
    if (!changed) return;
    session.revision++;
    session.user = user;
    session.csrfToken = csrfToken;
    session.workspaces = workspaces;
    renderSession(user);
    window.dispatchEvent(new CustomEvent('fc:session', { detail: { user, workspaces, revision: session.revision } }));
  }
  function renderSession(user) {
    els.userLabel.textContent = '主教练工作台';
    els.userLabel.title = user ? safeText(user.displayName || user.username, '已登录') : '账户设置';
    $('#logout-button').hidden = !user; $('#account-action').hidden = Boolean(user); $('#account-action').textContent = '登录';
    const role = user && user.role;
    applyPortalAudience($('[data-nav="admin"]'), role, ['ADMIN', 'MAINTAINER']);
    applyPortalAudience($('[data-nav="users"]'), role, ['ADMIN']);
  }
  function applyPortalAudience(link, role, templateRoles) {
    const audience = link.dataset?.portalRoles;
    link.hidden = !(audience ? audience.split(' ') : templateRoles).includes(role);
  }
  function clearSession() { sessionReadSerial++; applySession(null, null, []); }
  if (sessionChannel) sessionChannel.onmessage = event => { if (event.data && event.data.changed === true) { clearSession(); loadUser(); } };
  window.addEventListener('focus', () => loadUser());
  let activeRelease = null;
  let releaseRefreshSerial = 0;
  const $ = (selector, root = document) => root.querySelector(selector);
  const els = {
    connection: $('#connection-state'), globalNotice: $('#global-notice'),
    snapshotSelect: $('#snapshot-select'), snapshotMeta: $('#snapshot-meta'),
    filters: $('#player-filters'), search: $('#search-input'), team: $('#team-input'), minRating: $('#min-rating'),
    refresh: $('#refresh-button'), rows: $('#player-rows'), directoryStatus: $('#directory-status'),
    count: $('#player-count'), pageLabel: $('#page-label'), previous: $('#previous-page'), next: $('#next-page'),
    detailEmpty: $('#detail-empty'), detailLoading: $('#detail-loading'), detailContent: $('#detail-content'),
    detailName: $('#detail-name'), detailTeam: $('#detail-team'), detailOverall: $('#detail-overall'),
    detailPotential: $('#detail-potential'), matchStatus: $('#match-status'), detailDate: $('#detail-date'),
    detailBatch: $('#detail-batch'), detailDictionary: $('#detail-dictionary'), radar: $('#radar-chart'),
    radarCaption: $('#radar-caption'), attributeGroups: $('#attribute-groups'), attributeCount: $('#attribute-count'),
    heatmap: $('#fc-attribute-heatmap'),
    provenance: $('#provenance-summary'), compareSelection: $('#compare-selection'), compareButton: $('#compare-button'),
    compareResult: $('#comparison-result'), warningCount: $('#warning-count'), userLabel: $('#user-label')
  };

  class ApiFailure extends Error {
    constructor(message, status, code, requestId) {
      super(message);
      this.status = status;
      this.code = code;
      this.requestId = requestId;
    }
  }

  function asArray(data, key = 'items') {
    if (Array.isArray(data)) return data;
    return data && Array.isArray(data[key]) ? data[key] : [];
  }

  function firstDefined(...values) {
    return values.find(value => value !== undefined && value !== null && value !== '');
  }

  function safeText(value, fallback = '未提供') {
    return value === undefined || value === null || value === '' ? fallback : String(value);
  }

  function displayNumber(value) {
    if (value === undefined || value === null || value === '') return '未提供';
    const number = Number(value);
    return Number.isFinite(number) ? String(number) : String(value);
  }

  function positionLabel(value) {
    const labels = {
      GK: '门将', GKP: '门将', GOALKEEPER: '门将', GOALKEEPERS: '门将',
      DEF: '后卫', DEFENDER: '后卫', DEFENDERS: '后卫',
      MID: '中场', MIDFIELDER: '中场', MIDFIELDERS: '中场',
      FWD: '前锋', FW: '前锋', FORWARD: '前锋', FORWARDS: '前锋',
      CB: '中后卫', LCB: '左中后卫', RCB: '右中后卫',
      LB: '左后卫', RB: '右后卫', LWB: '左翼卫', RWB: '右翼卫',
      CDM: '后腰', DM: '后腰', CM: '中前卫', CAM: '前腰', AM: '前腰',
      LM: '左中场', RM: '右中场', LW: '左边锋', RW: '右边锋',
      ST: '中锋', STRIKER: '中锋', CF: '中锋', SS: '影锋',
      'CENTRE-BACK': '中后卫', 'CENTER-BACK': '中后卫',
      'LEFT-BACK': '左后卫', 'RIGHT-BACK': '右后卫',
      'DEFENSIVE MIDFIELD': '后腰', 'CENTRAL MIDFIELD': '中前卫',
      'ATTACKING MIDFIELD': '前腰', 'LEFT WINGER': '左边锋', 'RIGHT WINGER': '右边锋',
      'CENTRE-FORWARD': '中锋', 'CENTER-FORWARD': '中锋'
    };
    const text = String(value == null ? '' : value).trim();
    if (!text || /^(UNKNOWN|UNDEFINED|NULL|N\/A|—|-)$/i.test(text)) return '未标注';
    if (labels[text.toUpperCase()]) return labels[text.toUpperCase()];
    if (/[,/;|、]/.test(text)) return text.split(/[,/;|、]+/).map(positionLabel).join(' / ');
    return /[\u4e00-\u9fff]/.test(text) ? text : '未标注';
  }

  function identifier(player) {
    return String(firstDefined(player && player.gamePlayerId, player && player.id, ''));
  }

  function playerName(player) {
    return safeText(firstDefined(player && player.name, player && player.displayName), '未命名球员');
  }

  function mediaImage(kind, id, name, className) {
    if (window.fcMedia && typeof window.fcMedia.image === 'function') {
      const media = window.fcMedia.image(kind, id, name, className);
      if (media instanceof Node) return media;
    }
    const fallback = document.createElement('span');
    fallback.className = `${className} fc-media-fallback`;
    fallback.textContent = kind === 'player' ? '◯' : '◈';
    fallback.setAttribute('aria-label', `${safeText(name, '未知')}暂无图片`);
    return fallback;
  }

  function node(tag, className, content) {
    const element = document.createElement(tag);
    if (className) element.className = className;
    if (content !== undefined) element.textContent = String(content);
    return element;
  }

  function approvedValue(attribute) {
    if (!attribute || attribute.interpretationStatus !== 'APPROVED') return null;
    const value = attribute.numericValue;
    const number = value === null || value === undefined || value === '' ? NaN : Number(value);
    return Number.isFinite(number) && number >= 0 && number <= 100 ? number : null;
  }

  function setConnection(kind, label) {
    els.connection.classList.remove('ready', 'error');
    if (kind) els.connection.classList.add(kind);
    els.connection.lastChild.textContent = label;
    els.connection.hidden = kind !== 'error';
  }

  function announce(message, isError = true) {
    els.globalNotice.hidden = !message;
    els.globalNotice.textContent = message || '';
    els.globalNotice.classList.toggle('notice-info', Boolean(message) && !isError);
    els.globalNotice.setAttribute('aria-live', isError ? 'assertive' : 'polite');
  }

  function failureMessage(error, action) {
    let message = error.message || '请求未能完成。';
    if (action === 'login' && error.status === 401) message = '账号或密码错误，或账号暂时锁定。请核对密码后重试。';
    else if (error.status === 401 || error.code === 'UNAUTHENTICATED') message = '当前请求需要有效会话。请登录后重试。';
    else if (error.code === 'CSRF_MISMATCH') message = '登录状态已变化，请重新登录并核对任务。';
    else if (error.code === 'PASSWORD_CHANGE_REQUIRED' || (error.status === 403 && error.message === '初始密码须先修改')) message = '当前账号须先修改初始密码。请到“账号管理 → 修改密码”，修改后重新登录，再继续操作。';
    else if (error.status === 403 || error.code === 'FORBIDDEN') message = '当前账户没有权限执行这项操作。';
    else if (error.status === 404 || error.code === 'NOT_FOUND') message = '服务尚未提供此资源，或资源不存在。';
    else if (error.status === 503 || error.code === 'SERVICE_UNAVAILABLE') message = '业务服务暂不可用，请稍后重试。';
    else if (error instanceof TypeError) message = '无法连接到 Football Cloud 服务，请检查服务状态后重试。';
    const requestId = error.requestId ? ` 请求编号：${error.requestId}` : '';
    return `${message}${requestId}`;
  }

  // 按钮不可用时说明原因：标题始终写入，页面上只给主要操作留一行可见提示。
  function explain(target, reason, options = {}) {
    if (!target) return;
    let hint = target.nextElementSibling;
    if (!hint || !hint.classList.contains('blocked-hint')) hint = null;
    if (!reason) {
      target.disabled = false; target.removeAttribute('title'); target.removeAttribute('aria-describedby');
      target.classList.remove('is-blocked');
      if (hint) hint.remove();
      return;
    }
    target.disabled = true; target.title = reason; target.classList.add('is-blocked');
    if (options.inline === false) { if (hint) hint.remove(); return; }
    if (!hint) { hint = document.createElement('p'); hint.className = 'blocked-hint'; target.after(hint); }
    hint.textContent = reason;
  }

  async function api(path, options = {}) {
    const method = String(options.method || 'GET').toUpperCase();
    const revision = session.revision, owner = session.user && session.user.id;
    const privateRequest = /^\/(agent\/|me(?:\/|$)|scenarios(?:\/|$)|offers\/|admin\/|workspaces\/)/.test(path);
    const identityRequest = path === '/me' || path === '/session' || path === '/me/password';
    const identityWrite = method !== 'GET' && (path === '/session' || path === '/me/password');
    if (identityWrite) sessionReadSerial++;
    const headers = requestHeaders(options, method, owner, privateRequest && path !== '/me');
    const response = await fetch(`${API_BASE}${path}`, { ...options, method, credentials: 'same-origin', headers });
    let body;
    try { body = await response.json(); } catch (_) { body = null; }
    if (privateRequest && !identityRequest && revision !== session.revision) throw staleSession();
    if (!response.ok || !body) {
      const detail = body && (body.error || body);
      if (path !== '/me' && !(path === '/session' && method === 'POST') && (response.status === 401 || detail && detail.code === 'CSRF_MISMATCH')) { clearSession(); Promise.resolve().then(loadUser); }
      throw new ApiFailure(
        safeText(detail && detail.message, `服务返回 HTTP ${response.status}`),
        response.status,
        detail && detail.code,
        (body && body.meta && body.meta.requestId) || (detail && detail.requestId)
      );
    }
    if (identityWrite) { clearSession(); if (sessionChannel) sessionChannel.postMessage({ changed: true }); }
    setConnection('ready', '业务服务已连接');
    return body;
  }

  function requestHeaders(options, method, owner, sendActor) {
    const isForm = typeof FormData !== 'undefined' && options.body instanceof FormData;
    const headers = {
      Accept: 'application/json',
      ...(options.body && !isForm ? { 'Content-Type': 'application/json' } : {}),
      ...(options.headers || {})
    };
    if (owner && sendActor) headers['X-Actor-Id'] = owner;
    if (!['GET', 'HEAD', 'OPTIONS'].includes(method) && session.csrfToken) headers['X-CSRF-Token'] = session.csrfToken;
    return headers;
  }

  function updateWarnings(warnings) {
    state.warnings = Array.isArray(warnings) ? warnings : [];
    els.warningCount.textContent = '';
  }

  function buildQuery(values) {
    const query = new URLSearchParams();
    Object.entries(values).forEach(([key, value]) => {
      if (value !== undefined && value !== null && String(value).trim() !== '') query.set(key, String(value).trim());
    });
    return query.toString();
  }

  async function loadSnapshots() {
    els.snapshotSelect.disabled = true;
    try {
      const response = await api('/game/snapshots?product=FC26');
      state.snapshots = asArray(response.data);
      els.snapshotSelect.replaceChildren();
      if (!state.snapshots.length) {
        const option = new Option('暂无球员数据', '');
        els.snapshotSelect.add(option);
        els.snapshotMeta.textContent = '暂无球员数据';
        setDirectoryState('暂无球员数据，请稍后刷新。', false);
        return;
      }
      state.snapshots.forEach(snapshot => {
        const id = String(firstDefined(snapshot.gameSnapshotId, snapshot.snapshotId, snapshot.id, ''));
        const date = safeText(firstDefined(snapshot.gameDate, snapshot.snapshotDate), '日期未提供');
        const batch = firstDefined(snapshot.exportBatch, snapshot.exportBatchId);
        const option = new Option(date, id);
        option.dataset.date = date;
        option.dataset.batch = batch || '';
        els.snapshotSelect.add(option);
      });
      if (!state.snapshotId || !state.snapshots.some(s => String(firstDefined(s.gameSnapshotId, s.snapshotId, s.id, '')) === state.snapshotId)) {
        state.snapshotId = els.snapshotSelect.value;
      }
      els.snapshotSelect.value = state.snapshotId;
      const chosen = selectedSnapshot();
      els.snapshotMeta.textContent = chosen ? `更新日期 ${safeText(firstDefined(chosen.gameDate, chosen.snapshotDate), '—')}` : '';
      await Promise.all([loadGameTeams(), loadAttributeDefinitions()]);
      await loadPlayers(1);
    } catch (error) {
      setConnection('error', '业务服务不可用');
      const message = failureMessage(error);
      announce(message);
      setDirectoryState(message, true);
    } finally {
      els.snapshotSelect.disabled = false;
    }
  }

  async function loadGameTeams() {
    if (!state.snapshotId) return;
    const snapshotId = state.snapshotId;
    const prior = els.team.value;
    state.teamNames = new Map();
    try {
      const response = await api(`/game/teams?${buildQuery({ snapshotId })}`);
      if (snapshotId !== state.snapshotId) return;
      const teams = asArray(response.data);
      els.team.replaceChildren(new Option('全部球队', ''));
      state.teamNames = new Map(teams.map(team => [String(team.gameTeamId), String(team.name || team.gameTeamId)]));
      teams.forEach(team => els.team.add(new Option(safeText(team.name, team.gameTeamId), team.gameTeamId)));
      if (teams.some(team => String(team.gameTeamId) === prior)) els.team.value = prior;
    } catch (error) {
      if (snapshotId !== state.snapshotId) return;
      els.team.replaceChildren(new Option('球队目录不可用', ''));
      console.info('Game team directory is unavailable.', error);
    }
  }

  function selectedSnapshot() {
    const id = state.snapshotId;
    return state.snapshots.find(snapshot => String(firstDefined(snapshot.gameSnapshotId, snapshot.snapshotId, snapshot.id, '')) === id) || null;
  }

  function setDirectoryState(message, isError) {
    els.directoryStatus.textContent = message;
    els.directoryStatus.classList.toggle('error', Boolean(isError));
  }

  function renderPlayerRows() {
    els.rows.replaceChildren();
    state.players.forEach(player => {
      const id = identifier(player);
      const row = document.createElement('tr');
      row.dataset.playerId = id;
      row.dataset.selected = String(id === state.selectedId);
      const nameCell = document.createElement('td');
      const open = document.createElement('button');
      open.type = 'button';
      open.className = 'player-name-button';
      open.setAttribute('aria-label', `查看 ${playerName(player)} 的能力`);
      const avatar = mediaImage('player', id, playerName(player), 'mini-avatar fc-directory-portrait');
      const name = document.createElement('strong');
      name.textContent = playerName(player);
      name.title = name.textContent;
      open.append(avatar, name);
      open.addEventListener('click', () => loadAttributes(player, true));
      nameCell.append(open);
      const teamCell = document.createElement('td');
      teamCell.className = 'team-cell';
      const teamId = firstDefined(player.gameTeamId, player.teamId);
      const teamName = safeText(firstDefined(player.gameTeamName, player.teamName, state.teamNames.get(String(teamId)), teamId));
      if (teamId) teamCell.append(mediaImage('team', teamId, teamName, 'fc-directory-crest'));
      const teamLabel = document.createElement('span'); teamLabel.textContent = teamName; teamLabel.title = teamName; teamCell.append(teamLabel);
      const ratingCell = document.createElement('td');
      ratingCell.className = 'rating-cell';
      ratingCell.textContent = displayNumber(player.overallrating);
      const sortCode = $('#game-sort').value;
      if (!['name', 'team', 'overallrating'].includes(sortCode)) {
        const label = $('#game-sort').selectedOptions[0] && $('#game-sort').selectedOptions[0].textContent || sortCode;
        ratingCell.append(node('small', 'fc-sort-value', `${label} ${displayNumber(player.numericAttributes && player.numericAttributes[sortCode])}`));
      }
      const compareCell = document.createElement('td');
      const compare = document.createElement('input');
      compare.type = 'checkbox';
      compare.className = 'compare-check';
      compare.checked = state.compared.includes(id);
      compare.disabled = !id || (!compare.checked && state.compared.length >= 3);
      compare.setAttribute('aria-label', `将 ${playerName(player)} 加入比较`);
      compare.addEventListener('change', () => toggleCompared(player));
      compareCell.append(compare);
      const previewCell = document.createElement('td');
      const preview = node('button', 'quiet-button fc-preview-button', '预览能力');
      preview.type = 'button'; preview.setAttribute('aria-label', `预览 ${playerName(player)} 的能力`);
      preview.addEventListener('click', () => previewAbility(player)); previewCell.append(preview);
      row.append(nameCell, teamCell, ratingCell, previewCell, compareCell);
      els.rows.append(row);
    });
    const detailCompare = $('#fc-detail-compare');
    if (detailCompare) {
      const selected = state.compared.includes(state.selectedId);
      detailCompare.textContent = selected ? '移出比较' : '加入比较';
      detailCompare.disabled = !selected && state.compared.length >= 3;
      detailCompare.setAttribute('aria-pressed', String(selected));
    }
  }

  async function loadAttributeDefinitions() {
    const snapshotId = state.snapshotId;
    try {
      const response = await api(`/game/attribute-definitions?${buildQuery({ snapshotId })}`);
      if (snapshotId !== state.snapshotId) return;
      state.definitions = asArray(response.data).filter(item => item.interpretationStatus === 'APPROVED');
      const previous = $('#game-sort').value;
      $('#game-sort').replaceChildren(new Option('姓名', 'name'), new Option('所属球队', 'team'));
      state.definitions.forEach(item => $('#game-sort').add(new Option(item.label || item.rawCode, item.rawCode)));
      if ([...$('#game-sort').options].some(option => option.value === previous)) $('#game-sort').value = previous;
      $('#game-range-add').disabled = false;
      document.querySelectorAll('.fc-range-code').forEach(select => populateRangeFields(select));
    } catch (error) {
      if (snapshotId === state.snapshotId) announce(`能力筛选字典读取失败。${failureMessage(error)}`);
    }
  }

  function populateRangeFields(select) {
    const old = select.value;
    select.replaceChildren(new Option('选择能力', ''));
    state.definitions.forEach(item => select.add(new Option(item.label || item.rawCode, item.rawCode)));
    select.value = old;
  }

  function collectGameRanges() {
    const ranges = [], seen = new Set();
    for (const row of document.querySelectorAll('.fc-range-row')) {
      const code = row.querySelector('select').value;
      const minText = row.querySelector('[data-range="min"]').value;
      const maxText = row.querySelector('[data-range="max"]').value;
      if (!code && !minText && !maxText) continue;
      if (!code || (!minText && !maxText)) throw new Error('每个能力条件请选择能力，并至少填写一个范围边界。');
      if (seen.has(code)) throw new Error('同一能力请在一条条件中设置范围。');
      const min = minText === '' ? 0 : Number(minText), max = maxText === '' ? 100 : Number(maxText);
      if (!Number.isFinite(min) || !Number.isFinite(max) || min < 0 || max > 100 || min > max) throw new Error('能力范围须在 0–100 内，且下限不能大于上限。');
      seen.add(code); ranges.push({ code, min, max });
    }
    return ranges;
  }

  function addGameRange() {
    if (document.querySelectorAll('.fc-range-row').length >= 12) { announce('最多同时设置 12 个能力范围。'); return; }
    const row = node('div', 'fc-range-row');
    const field = node('select', 'fc-range-code'); field.setAttribute('aria-label', '筛选能力'); populateRangeFields(field);
    const input = bound => {
      const element = node('input'); element.type = 'number'; element.min = 0; element.max = 100; element.step = 1;
      element.dataset.range = bound; element.placeholder = bound === 'min' ? '最低 0' : '最高 100';
      element.setAttribute('aria-label', bound === 'min' ? '能力范围下限' : '能力范围上限'); return element;
    };
    const remove = node('button', 'quiet-button', '移除'); remove.type = 'button'; remove.addEventListener('click', () => row.remove());
    row.append(field, input('min'), node('span', '', '至'), input('max'), remove); $('#game-range-rows').append(row); field.focus();
  }

  let previewSerial = 0;
  let previewReturnFocus = null;
  async function previewAbility(player) {
    const dialog = $('#game-preview');
    const serial = ++previewSerial, snapshotId = state.snapshotId;
    previewReturnFocus = document.activeElement;
    $('#game-preview-title').textContent = '能力预览';
    const content = $('#game-preview-content'); content.replaceChildren(node('p', 'subtle', '正在读取能力…'));
    if (!dialog.open) dialog.showModal();
    try {
      const response = await api(`/game/players/${encodeURIComponent(identifier(player))}/attributes?${buildQuery({ snapshotId })}`);
      if (serial !== previewSerial || snapshotId !== state.snapshotId || !dialog.open) return;
      const data = response.data || {}, attributes = normalizedAttributes(data.attributes);
      const hero = node('div', 'fc-preview-hero');
      hero.append(mediaImage('player', identifier(player), playerName(player), 'fc-preview-portrait'));
      const overview = node('div');
      overview.append(node('h3', '', playerName(data) === '未命名球员' ? playerName(player) : playerName(data)),
        node('p', 'subtle', state.teamNames.get(String(data.gameTeamId || player.gameTeamId)) || '球队未标注'),
        node('strong', '', `综合评分 ${displayNumber(approvedValue(attributes.find(a => a.rawCode === 'overallrating')))} · 成长空间 ${displayNumber(approvedValue(attributes.find(a => a.rawCode === 'potential')))}`));
      hero.append(overview);
      const chart = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); chart.setAttribute('role', 'img'); chart.setAttribute('aria-label', `${playerName(player)} 的六项能力雷达图`);
      const caption = node('div', 'fc-preview-caption'); renderRadar(chart, attributes, caption, true);
      const compare = node('button', 'primary-button', state.compared.includes(identifier(player)) ? '移出比较' : '加入比较'); compare.type = 'button';
      compare.disabled = !state.compared.includes(identifier(player)) && state.compared.length >= 3;
      if (compare.disabled) compare.textContent = '已选满 3 人';
      compare.addEventListener('click', () => { toggleCompared(player); dialog.close(); });
      content.replaceChildren(hero, chart, caption, node('p', 'subtle', 'FC 游戏能力'), compare);
    } catch (error) {
      if (serial !== previewSerial || !dialog.open) return;
      const retry = node('button', 'quiet-button', '重试'); retry.type = 'button'; retry.onclick = () => previewAbility(player);
      content.replaceChildren(node('p', '', failureMessage(error)), retry);
    }
  }

  function initializeGameTools() {
    const toolbar = node('div', 'fc-game-sort');
    const sortLabel = node('label', 'filter-field'); sortLabel.append(node('span', '', '排序方式'));
    const sort = node('select'); sort.id = 'game-sort'; sort.add(new Option('姓名', 'name')); sort.add(new Option('所属球队', 'team')); sortLabel.append(sort);
    const directionLabel = node('label', 'filter-field'); directionLabel.append(node('span', '', '顺序'));
    const direction = node('select'); direction.id = 'game-sort-direction'; direction.add(new Option('升序', 'asc')); direction.add(new Option('降序', 'desc')); directionLabel.append(direction);
    toolbar.append(sortLabel, directionLabel); $('.directory-panel .panel-heading').after(toolbar);
    [sort, direction].forEach(select => select.addEventListener('change', () => loadPlayers(1)));
    const ranges = node('div', 'fc-game-ranges');
    const header = node('div', 'fc-range-heading'); header.append(node('strong', '', '多项能力范围'));
    const add = node('button', 'quiet-button', '+ 添加能力条件'); add.type = 'button'; add.id = 'game-range-add'; add.disabled = true; add.onclick = addGameRange;
    const reset = node('button', 'quiet-button', '清空筛选'); reset.type = 'button';
    reset.onclick = () => { $('#game-range-rows').replaceChildren(); els.search.value = ''; els.team.value = ''; els.minRating.value = ''; loadPlayers(1); };
    header.append(add, reset); const rows = node('div'); rows.id = 'game-range-rows';
    const rangeHelp = node('details', 'fc-filter-help');
    rangeHelp.append(node('summary', '', '条件说明'), node('p', '', '同时满足所有条件；空白上下限按 0 和 100 处理。'));
    ranges.append(header, rows, rangeHelp);
    els.filters.append(ranges);
    const pages = node('nav', 'coach-pages');
    pages.id = 'game-page-controls';
    pages.setAttribute('aria-label', '能力目录分页');
    els.pageLabel.parentElement.append(pages);
    const dialog = node('dialog', 'fc-ability-preview'); dialog.id = 'game-preview'; dialog.setAttribute('aria-labelledby', 'game-preview-title');
    const heading = node('div', 'fc-preview-heading'); const title = node('h2'); title.id = 'game-preview-title';
    const close = node('button', 'quiet-button', '关闭'); close.type = 'button'; close.onclick = () => dialog.close();
    heading.append(title, close); const body = node('div'); body.id = 'game-preview-content'; dialog.append(heading, body); document.body.append(dialog);
    dialog.addEventListener('click', event => { if (event.target === dialog) { const box = dialog.getBoundingClientRect(); if (event.clientX < box.left || event.clientX > box.right || event.clientY < box.top || event.clientY > box.bottom) dialog.close(); } });
    dialog.addEventListener('close', () => { ++previewSerial; if (previewReturnFocus && previewReturnFocus.isConnected) previewReturnFocus.focus(); });
  }

  async function loadPlayers(page = 1) {
    if (!state.snapshotId) return;
    let ranges;
    try { ranges = collectGameRanges(); } catch (error) { announce(error.message); return; }
    const queryKey = JSON.stringify([state.snapshotId, els.search.value, els.team.value, els.minRating.value, ranges, $('#game-sort').value, $('#game-sort-direction').value]);
    if (state.directoryQuery !== queryKey) { page = 1; state.directoryQuery = queryKey; }
    const serial = ++state.directorySerial;
    state.page = page;
    const params = buildQuery({
      snapshotId: state.snapshotId,
      page,
      pageSize: PAGE_SIZE,
      keyword: els.search.value,
      gameTeamId: els.team.value,
      minOverall: els.minRating.value,
      ranges: ranges.length ? JSON.stringify(ranges) : '',
      sortBy: $('#game-sort').value, sortDirection: $('#game-sort-direction').value
    });
    setDirectoryState('正在读取球员…', false);
    els.previous.disabled = true; els.next.disabled = true;
    $('#game-page-controls').inert = true;
    els.rows.replaceChildren();
    try {
      const response = await api(`/game/players?${params}`);
      if (serial !== state.directorySerial) return;
      const data = response.data || {};
      state.players = asArray(data);
      state.players.forEach(player => { const id = identifier(player); if (id) { state.playerNameById.set(id, playerName(player)); state.playerById.set(id, player); } });
      state.total = Number(data.total ?? state.players.length);
      renderPlayerRows();
      const pageCount = Math.max(1, Math.ceil(state.total / PAGE_SIZE));
      els.count.textContent = Number.isFinite(state.total) ? String(state.total) : '—';
      els.pageLabel.textContent = `第 ${page} / ${pageCount} 页`;
      const pages = $('#game-page-controls');
      pages.inert = false;
      window.fcCoachShell.renderPages(pages,page,pageCount,loadPlayers,state.total===0);
      els.previous.disabled = page <= 1;
      els.next.disabled = page >= pageCount || state.players.length === 0;
      setDirectoryState(state.players.length ? '' : '没有符合筛选条件的球员。', false);
      updateWarnings(response.warnings);
      if (state.selectedId && !state.players.some(player => identifier(player) === state.selectedId)) {
        resetPlayerDetail();
      }
    } catch (error) {
      setConnection('error', '业务服务不可用');
      if (serial !== state.directorySerial) return;
      const message = failureMessage(error);
      setDirectoryState(message, true);
      announce(message);
      els.count.textContent = '—';
      els.pageLabel.textContent = `第 ${page} 页`;
    }
  }

  function groupLabel(group) {
    if (!group) return '未分组';
    return GROUP_LABELS[String(group).toLowerCase()] || String(group);
  }

  function normalizedAttributes(items) {
    return (Array.isArray(items) ? items : []).map(item => {
      const value = item.numericValue === null || item.numericValue === undefined || item.numericValue === '' ? null : Number(item.numericValue);
      return { ...item, numericValue: Number.isFinite(value) ? value : null };
    });
  }

  function renderRadar(svg, attributes, caption, compact = false) {
    const ns = 'http://www.w3.org/2000/svg';
    svg.replaceChildren();
    const width = 420;
    const height = compact ? 300 : 340;
    svg.setAttribute('viewBox', `0 0 ${width} ${height}`);
    const description = document.createElementNS(ns, 'title');
    description.textContent = '六项能力，刻度 0 至 100；未提供的数值不绘制。';
    svg.append(description);
    const cx = width / 2;
    const cy = height / 2 + (compact ? 0 : 2);
    const radius = compact ? 88 : 106;
    const attrByCode = new Map(attributes.map(attribute => [attribute.rawCode, attribute]));
    const points = RADAR_FIELDS.map((field, index) => {
      const angle = -Math.PI / 2 + (Math.PI * 2 * index / RADAR_FIELDS.length);
      const x = cx + Math.cos(angle) * radius;
      const y = cy + Math.sin(angle) * radius;
      const attribute = attrByCode.get(field.code);
      const number = attribute && attribute.interpretationStatus === 'APPROVED' && attribute.numericValue !== null && attribute.numericValue !== undefined && attribute.numericValue !== '' ? Number(attribute.numericValue) : NaN;
      const value = Number.isFinite(number) ? number : null;
      return { ...field, angle, x, y, attribute, value, valid: value !== null && value >= 0 && value <= 100 };
    });
    const outOfScale = points.filter(point => point.value !== null && !point.valid);
    const grids = document.createDocumentFragment();
    [20, 40, 60, 80, 100].forEach(tick => {
      const ringPoints = RADAR_FIELDS.map((_, index) => {
        const angle = -Math.PI / 2 + (Math.PI * 2 * index / RADAR_FIELDS.length);
        return `${cx + Math.cos(angle) * radius * tick / 100},${cy + Math.sin(angle) * radius * tick / 100}`;
      }).join(' ');
      const polygon = document.createElementNS(ns, 'polygon');
      polygon.setAttribute('points', ringPoints);
      polygon.setAttribute('class', 'radar-grid');
      grids.append(polygon);
    });
    points.forEach(point => {
      const line = document.createElementNS(ns, 'line');
      line.setAttribute('x1', cx); line.setAttribute('y1', cy); line.setAttribute('x2', point.x); line.setAttribute('y2', point.y); line.setAttribute('class', 'radar-axis');
      grids.append(line);
      const label = document.createElementNS(ns, 'text');
      const labelRadius = radius + 24;
      label.setAttribute('x', cx + Math.cos(point.angle) * labelRadius);
      label.setAttribute('y', cy + Math.sin(point.angle) * labelRadius + 3);
      label.setAttribute('text-anchor', Math.cos(point.angle) > .2 ? 'start' : (Math.cos(point.angle) < -.2 ? 'end' : 'middle'));
      label.setAttribute('class', 'radar-label');
      label.textContent = point.label;
      const valueLabel = document.createElementNS(ns, 'tspan');
      valueLabel.setAttribute('x', label.getAttribute('x'));
      valueLabel.setAttribute('dy', 18);
      valueLabel.setAttribute('class', 'radar-value-label');
      valueLabel.textContent = point.valid ? displayNumber(point.value) : '未提供';
      label.append(valueLabel);
      grids.append(label);
    });
    const center = document.createElementNS(ns, 'circle');
    center.setAttribute('cx', cx); center.setAttribute('cy', cy); center.setAttribute('r', 2); center.setAttribute('class', 'radar-center');
    grids.append(center);
    svg.append(grids);

    const valid = points.filter(point => point.valid);
    if (!outOfScale.length && valid.length >= 3) {
      if (valid.length === points.length) {
        const area = document.createElementNS(ns, 'polygon');
        area.setAttribute('points', valid.map(point => `${cx + Math.cos(point.angle) * radius * point.value / 100},${cy + Math.sin(point.angle) * radius * point.value / 100}`).join(' '));
        area.setAttribute('class', 'radar-area');
        svg.append(area);
      } else {
        points.forEach((point, index) => {
          const next = points[(index + 1) % points.length];
          if (!point.valid || !next.valid) return;
          const segment = document.createElementNS(ns, 'line');
          segment.setAttribute('x1', cx + Math.cos(point.angle) * radius * point.value / 100);
          segment.setAttribute('y1', cy + Math.sin(point.angle) * radius * point.value / 100);
          segment.setAttribute('x2', cx + Math.cos(next.angle) * radius * next.value / 100);
          segment.setAttribute('y2', cy + Math.sin(next.angle) * radius * next.value / 100);
          segment.setAttribute('class', 'radar-segment');
          svg.append(segment);
        });
      }
      valid.forEach(point => {
        const marker = document.createElementNS(ns, 'circle');
        marker.setAttribute('cx', cx + Math.cos(point.angle) * radius * point.value / 100);
        marker.setAttribute('cy', cy + Math.sin(point.angle) * radius * point.value / 100);
        marker.setAttribute('r', compact ? 3 : 4);
        marker.setAttribute('class', 'radar-point');
        const title = document.createElementNS(ns, 'title');
        title.textContent = `${point.label} · ${point.value}`;
        marker.append(title);
        svg.append(marker);
      });
    }

    caption.textContent = outOfScale.length ? '部分数值超出 0 至 100 刻度，暂无法绘图。' : valid.length < 3 ? '已提供能力不足三项，暂无法绘制雷达图。' : valid.length < points.length ? '未提供的能力留空，仅连接相邻有效数值。' : '';
    caption.hidden = !caption.textContent;
  }

  function renderDistribution(attributes) {
    const chart = $('#fc-attribute-distribution');
    const byCode = new Map(attributes.map(attribute => [attribute.rawCode, attribute]));
    chart.replaceChildren();
    const heading = document.createElement('div'); heading.className = 'fc-distribution-heading';
    const title = document.createElement('strong'); title.textContent = '属性分布';
    const note = document.createElement('span'); note.textContent = '六项能力 · 刻度 0 至 100';
    heading.append(title, note);
    const rail = document.createElement('div'); rail.className = 'fc-distribution-rail';
    [0, 20, 40, 60, 80, 100].forEach(tick => {
      const mark = document.createElement('span'); mark.className = 'fc-distribution-tick';
      mark.style.left = `${tick}%`; mark.setAttribute('aria-hidden', 'true'); rail.append(mark);
    });
    RADAR_FIELDS.forEach((field, index) => {
      const value = approvedValue(byCode.get(field.code));
      if (value === null) return;
      const point = document.createElement('span'); point.className = 'fc-distribution-point';
      point.style.left = `${value}%`; point.style.setProperty('--point-index', index);
      point.dataset.pointIndex = String(index);
      point.title = `${field.label} · ${value}`;
      point.setAttribute('aria-label', `${field.label} ${value}`);
      rail.append(point);
    });
    const ends = document.createElement('div'); ends.className = 'fc-distribution-ends';
    ['0', '50', '100'].forEach(value => { const span = document.createElement('span'); span.textContent = value; ends.append(span); });
    const legend = document.createElement('div'); legend.className = 'fc-distribution-legend';
    RADAR_FIELDS.forEach((field, index) => {
      const value = approvedValue(byCode.get(field.code));
      const item = document.createElement('span'); item.style.setProperty('--point-index', index);
      item.textContent = `${field.label} ${value === null ? '未提供' : displayNumber(value)}`;
      if (value === null) item.classList.add('is-missing');
      legend.append(item);
    });
    chart.append(heading, rail, ends, legend);
  }

  function renderRadarBars(attributes) {
    const byCode = new Map(attributes.map(attribute => [attribute.rawCode, attribute]));
    const bars = $('#fc-radar-bars');
    bars.replaceChildren();
    RADAR_FIELDS.forEach(field => {
      const value = approvedValue(byCode.get(field.code));
      const row = node('div', 'fc-radar-bar-row');
      row.append(node('span', 'fc-radar-bar-label', field.label));
      const track = node('span', 'fc-radar-bar-track');
      if (value !== null) {
        const fill = node('span', 'fc-radar-bar-fill'); fill.style.width = `${value}%`; track.append(fill);
      } else row.classList.add('is-missing');
      row.append(track, node('strong', '', value === null ? '未提供' : displayNumber(value)));
      bars.append(row);
    });
  }

  const HEAT_GROUP_ORDER = ['综合能力', '速度 / 动作', '射门', '传球', '控球', '防守', '身体', '门将', '待解释原始字段', '未分组'];

  function renderHeatmap(attributes) {
    if (!els.heatmap) return;
    const rated = attributes.filter(attribute => attribute.interpretationStatus === 'APPROVED'
      && Number.isFinite(attribute.numericValue) && attribute.numericValue >= 0 && attribute.numericValue <= 100
      && !['overallrating', 'potential'].includes(attribute.rawCode));
    els.heatmap.replaceChildren();
    if (!rated.length) { els.heatmap.hidden = true; return; }
    els.heatmap.hidden = false;
    const heading = node('div', 'fc-heat-heading');
    heading.append(node('strong', '', '能力热力图'), node('span', 'subtle', 'FC26 已发布属性 · 0–100'));
    const legend = node('div', 'fc-heat-legend');
    legend.append(node('span', '', '低'), node('span', 'fc-heat-ramp'), node('span', '', '高'));
    heading.append(legend);
    els.heatmap.append(heading, node('p', 'fc-heat-note', '按 FC 能力值着色，颜色越深表示该项能力越高。'));
    const ranked = [...rated].sort((a, b) => b.numericValue - a.numericValue);
    const summary = node('div', 'fc-heat-summary');
    const strongest = ranked.slice(0, 3).map(item => `${safeText(item.label, item.rawCode)} ${displayNumber(item.numericValue)}`).join(' · ');
    const weakest = ranked.slice(-3).reverse().map(item => `${safeText(item.label, item.rawCode)} ${displayNumber(item.numericValue)}`).join(' · ');
    summary.append(node('span', '', `最强：${strongest}`), node('span', '', `最弱：${weakest}`));
    els.heatmap.append(summary);
    const grouped = new Map();
    rated.forEach(attribute => {
      const key = groupLabel(attribute.group);
      if (!grouped.has(key)) grouped.set(key, []);
      grouped.get(key).push(attribute);
    });
    const groups = node('div', 'fc-heat-groups');
    [...grouped.entries()].sort(([a], [b]) => {
      const ai = HEAT_GROUP_ORDER.indexOf(a), bi = HEAT_GROUP_ORDER.indexOf(b);
      return (ai < 0 ? 99 : ai) - (bi < 0 ? 99 : bi);
    }).forEach(([label, items]) => {
      const section = node('section', 'fc-heat-group');
      const title = node('h4', '', label); title.append(node('small', '', `${items.length} 项`)); section.append(title);
      const cells = node('div', 'fc-heat-cells');
      items.sort((a, b) => b.numericValue - a.numericValue).forEach(attribute => {
        const cell = node('span', 'fc-heat-cell');
        cell.style.setProperty('--heat-pct', `${(8 + attribute.numericValue * 0.38).toFixed(1)}%`);
        cell.title = `${safeText(attribute.label, attribute.rawCode)} · ${displayNumber(attribute.numericValue)}`;
        cell.append(node('span', 'fc-heat-label', safeText(attribute.label, attribute.rawCode)), node('strong', '', displayNumber(attribute.numericValue)));
        cells.append(cell);
      });
      section.append(cells); groups.append(section);
    });
    els.heatmap.append(groups);
  }

  function renderAttributes(attributes) {
    attributes = attributes.filter(attribute => attribute.interpretationStatus === 'APPROVED');
    renderHeatmap(attributes);
    const groups = new Map();
    attributes.forEach(attribute => {
      const key = groupLabel(attribute.group);
      if (!groups.has(key)) groups.set(key, []);
      groups.get(key).push(attribute);
    });
    els.attributeGroups.replaceChildren();
    const orderedGroups = [...groups.entries()].sort((a, b) => a[0].localeCompare(b[0], 'zh-CN'));
    orderedGroups.forEach(([label, items]) => {
      const isRaw = label === '待解释原始字段';
      const query = state.attributeFilter.trim().toLocaleLowerCase();
      const visibleItems = query ? items.filter(item => [label, item.rawCode, item.label, item.rawValue].some(value => String(value || '').toLocaleLowerCase().includes(query))) : items;
      if (query && !visibleItems.length) return;
      const section = document.createElement(isRaw ? 'details' : 'section');
      section.className = `attribute-group${isRaw ? ' raw-attribute-group' : ''}`;
      if (isRaw) section.open = Boolean(query);
      const heading = document.createElement(isRaw ? 'summary' : 'h4');
      const groupTitle = document.createElement('span'); groupTitle.textContent = isRaw ? `${label} · 原值可查` : label;
      const count = document.createElement('span'); count.className = 'subtle'; count.textContent = `${items.length} 项`;
      heading.append(groupTitle, count);
      section.append(heading);
      visibleItems.forEach(attribute => {
        const row = document.createElement('div');
        row.className = 'attribute-row';
        const name = document.createElement('span');
        name.className = 'attribute-label';
        name.title = safeText(attribute.label, '能力');
        name.textContent = safeText(attribute.label, safeText(attribute.rawCode, '未提供字段代码'));
        const track = document.createElement('span');
        const value = attribute.numericValue;
        const approved = attribute.interpretationStatus === 'APPROVED' && value !== null;
        if (approved && value >= 0 && value <= 100) {
          track.className = 'attribute-track';
          const fill = document.createElement('span');
          fill.className = 'attribute-fill';
          fill.style.width = `${value}%`;
          track.append(fill);
        } else {
          track.className = 'attribute-pending';
          track.textContent = attribute.interpretationStatus === 'APPROVED' ? (value === null ? '未提供' : '超出显示刻度') : '待解释';
        }
        const shownValue = document.createElement('span');
        shownValue.className = `attribute-value${approved ? '' : ' pending'}`;
        shownValue.textContent = approved ? displayNumber(value) : safeText(attribute.rawValue, '未提供');
        row.append(name, track, shownValue);
        row.title = `${name.textContent} · ${shownValue.textContent}`;
        if (approved && value >= 0 && value <= 100 && window.fcMetricPreview) {
          row.removeAttribute('title');
          window.fcMetricPreview.attach(row, { domain: 'GAME', playerId: state.selectedId, name: playerName(state.currentPlayer || {}),
            version: state.snapshotId, metric: attribute.rawCode, label: name.textContent, value, source: 'FC26', series: [] });
        }
        section.append(row);
      });
      els.attributeGroups.append(section);
    });
    if (!els.attributeGroups.children.length) {
      const empty = document.createElement('p');
      empty.className = 'muted';
      empty.textContent = attributes.length ? '没有符合搜索条件的能力。' : '暂无能力数据。';
      els.attributeGroups.append(empty);
    }
    els.attributeCount.textContent = `${attributes.length} 项能力${state.attributeFilter ? ' · 已筛选' : ''}`;
  }

  function provenanceEntry(label, value) {
    const row = document.createElement('div');
    const strong = document.createElement('strong');
    strong.textContent = `${label}：`;
    row.append(strong, document.createTextNode(safeText(value)));
    return row;
  }

  function renderDetail(player, response) {
    const data = response.data || {};
    const attributes = normalizedAttributes(data.attributes);
    state.currentPlayer = { ...data, ...player };
    state.attributes = attributes;
    state.selectedId = identifier(player);
    state.playerNameById.set(state.selectedId, playerName(data) !== '未命名球员' ? playerName(data) : playerName(player));
    els.detailEmpty.hidden = true;
    els.detailLoading.hidden = true;
    els.detailContent.hidden = false;
    els.detailName.textContent = playerName(data) !== '未命名球员' ? playerName(data) : playerName(player);
    const teamId = firstDefined(data.gameTeamId, player.gameTeamId);
    const teamName = firstDefined(data.gameTeamName, data.teamName, state.teamNames.get(String(teamId)), teamId);
    const portrait = $('.player-placeholder', els.detailContent);
    portrait.removeAttribute('aria-hidden');
    portrait.replaceChildren(mediaImage('player', state.selectedId, els.detailName.textContent, 'fc-detail-portrait'));
    const teamLabel = document.createElement('span'); teamLabel.textContent = teamName || '球队未标注';
    els.detailTeam.replaceChildren();
    if (teamId) els.detailTeam.append(mediaImage('team', teamId, teamName, 'fc-detail-crest'));
    els.detailTeam.append(teamLabel);
    const overall = approvedValue(attributes.find(attribute => attribute.rawCode === 'overallrating'));
    const potential = approvedValue(attributes.find(attribute => attribute.rawCode === 'potential'));
    els.detailOverall.textContent = displayNumber(firstDefined(player.overallrating, data.overallrating, overall));
    els.detailPotential.textContent = displayNumber(firstDefined(player.potential, data.potential, potential));
    if (window.fcMetricPreview) {
      [[els.detailOverall.closest('.rating-orb'), 'overallrating', '综合评分', overall], [els.detailPotential.parentElement, 'potential', '成长空间', potential]].forEach(([element, metric, label, value]) => {
        window.fcMetricPreview.attach(element, { domain: 'GAME', playerId: state.selectedId, name: els.detailName.textContent,
          version: state.snapshotId, metric, label, value, source: 'FC26', series: [] });
      });
    }
    const match = safeText(firstDefined(data.matchStatus, player.matchStatus), 'UNMATCHED');
    els.matchStatus.hidden = true;
    els.detailDate.textContent = safeText(firstDefined(data.gameDate, data.snapshotDate, selectedSnapshot() && selectedSnapshot().gameDate));
    els.detailBatch.textContent = safeText(firstDefined(data.exportBatch, selectedSnapshot() && selectedSnapshot().exportBatch));
    els.detailDictionary.textContent = safeText(firstDefined(data.dictionaryVersion, response.meta && response.meta.dictionaryVersion));
    $('#fc-favorite').onclick = () => window.dispatchEvent(new CustomEvent('fc:add-favorite', { detail: { type: 'GAME_PLAYER', subjectId: state.selectedId, version: state.snapshotId } }));
    let detailAnalysis = $('#fc-detail-analysis');
    if (!detailAnalysis) {
      detailAnalysis = node('button', 'quiet-button', '在图中查看'); detailAnalysis.type = 'button'; detailAnalysis.id = 'fc-detail-analysis';
      $('.player-hero', els.detailContent).append(detailAnalysis);
    }
    detailAnalysis.onclick = () => {
      const detail = { domain: 'GAME', id: state.selectedId, name: els.detailName.textContent, snapshotId: state.snapshotId };
      navigate('analytics', 'analysis'); window.dispatchEvent(new CustomEvent('fc:analysis-focus', { detail }));
    };
    let detailCompare = $('#fc-detail-compare');
    if (!detailCompare) {
      detailCompare = node('button', 'primary-button');
      detailCompare.id = 'fc-detail-compare';
      detailCompare.type = 'button';
      $('.player-hero', els.detailContent).append(detailCompare);
    }
    detailCompare.onclick = () => toggleCompared(state.currentPlayer);
    renderRadar(els.radar, attributes, els.radarCaption);
    renderRadarBars(attributes);
    renderDistribution(attributes);
    renderAttributes(attributes);
    const sourceRows = attributes.filter(attribute => attribute.sourcePath || attribute.sourceRowNumber);
    const pending = attributes.filter(attribute => attribute.interpretationStatus !== 'APPROVED');
    els.provenance.replaceChildren(
      provenanceEntry('游戏快照', safeText(firstDefined(data.snapshotId, state.snapshotId))),
      provenanceEntry('导出批次', safeText(data.exportBatch)),
      provenanceEntry('字典版本', safeText(firstDefined(data.dictionaryVersion, response.meta && response.meta.dictionaryVersion))),
      provenanceEntry('匹配状态', match),
      provenanceEntry('属性来源记录', `${sourceRows.length} 条字段带有来源定位`),
      provenanceEntry('待解释字段', `${pending.length} 项；保留原始值并从图表中排除`)
    );
    state.players = state.players.map(item => identifier(item) === state.selectedId ? { ...item, ...player } : item);
    state.playerById.set(state.selectedId, { ...player, ...data, overallrating: firstDefined(player.overallrating, data.overallrating, overall), potential: firstDefined(player.potential, data.potential, potential) });
    $('#game-view').classList.add('has-player-detail');
    renderPlayerRows();
    updateWarnings(response.warnings);
  }

  function resetPlayerDetail() {
    ++state.requestSerial;
    state.selectedId = '';
    state.currentPlayer = null;
    state.attributes = [];
    els.detailContent.hidden = true;
    els.detailContent.inert = false;
    els.detailContent.removeAttribute('aria-busy');
    els.detailLoading.hidden = true;
    els.detailEmpty.hidden = false;
    $('#detail-feedback').hidden = true;
    $('#detail-retry').onclick = null;
    $('#game-view').classList.remove('has-player-detail');
    $('.detail-panel', $('#game-view')).hidden = true;
    const preview = $('#game-preview'); if (preview && preview.open) preview.close();
    $('#detail-title').textContent = '选择一名球员';
  }

  async function loadAttributes(player, scrollToDetail = false) {
    const id = identifier(player);
    if (!id || !state.snapshotId) return;
    const serial = ++state.requestSerial;
    const snapshotId = state.snapshotId;
    const isCurrent = () => serial === state.requestSerial && snapshotId === state.snapshotId;
    const hasPrevious = !els.detailContent.hidden && !!state.currentPlayer;
    state.selectedId = id;
    renderPlayerRows();
    $('.detail-panel', $('#game-view')).hidden = false;
    els.detailContent.inert = true;
    els.detailContent.setAttribute('aria-busy', 'true');
    els.detailEmpty.hidden = true;
    els.detailLoading.hidden = false;
    $('#detail-loading-text').textContent = `正在读取 ${playerName(player)} 的属性…${hasPrevious ? '下方暂保留上一位球员。' : ''}`;
    $('#detail-feedback').hidden = true;
    try {
      const params = buildQuery({ snapshotId });
      const response = await api(`/game/players/${encodeURIComponent(id)}/attributes?${params}`);
      if (!isCurrent()) return;
      renderDetail(player, response);
      if (scrollToDetail) $('.detail-panel', $('#game-view')).scrollIntoView({ behavior: 'smooth', block: 'start' });
    } catch (error) {
      if (!isCurrent()) return;
      els.detailLoading.hidden = true;
      els.detailEmpty.hidden = hasPrevious;
      state.selectedId = hasPrevious ? identifier(state.currentPlayer) : '';
      renderPlayerRows();
      $('#detail-feedback').hidden = false;
      $('#detail-feedback-text').textContent = `未能读取 ${playerName(player)}。${hasPrevious ? `仍显示 ${playerName(state.currentPlayer)}。` : ''} ${failureMessage(error)}`;
      $('#detail-retry').onclick = () => loadAttributes(player, scrollToDetail);
    } finally {
      if (isCurrent()) {
        els.detailContent.inert = false;
        els.detailContent.removeAttribute('aria-busy');
      }
    }
  }

  function comparedPlayer(id) {
    return state.playerById.get(id) || state.players.find(player => identifier(player) === id) || (state.currentPlayer && identifier(state.currentPlayer) === id ? state.currentPlayer : { gamePlayerId: id, name: state.playerNameById.get(id) || id });
  }

  function toggleCompared(player) {
    const id = identifier(player);
    if (state.compared.includes(id)) {
      if (state.selectedId === id) resetPlayerDetail();
      state.compared = state.compared.filter(item => item !== id);
      window.dispatchEvent(new CustomEvent('fc:comparison-remove', { detail: { id } }));
    }
    else if (state.compared.length < 3) state.compared.push(id);
    renderCompareSelection();
    renderPlayerRows();
  }

  let comparisonSerial = 0;

  function invalidateComparison() {
    comparisonSerial += 1;
    els.compareResult.replaceChildren();
    els.compareButton.disabled = state.compared.length < 2 || state.compared.length > 3;
    els.compareButton.firstChild.textContent = '比较所选球员 ';
  }

  function renderCompareSelection() {
    invalidateComparison();
    els.compareSelection.replaceChildren();
    if (!state.compared.length) {
      const empty = document.createElement('span'); empty.className = 'muted'; empty.textContent = '尚未选择球员'; els.compareSelection.append(empty);
    }
    state.compared.forEach(id => {
      const player = comparedPlayer(id);
      const chip = document.createElement('span'); chip.className = 'selected-player';
      const label = node('button','comparison-profile',player ? playerName(player) : id);
      label.type = 'button';
      label.addEventListener('click', () => loadAttributes(comparedPlayer(id), true));
      label.title = label.textContent;
      const remove = document.createElement('button'); remove.type = 'button'; remove.textContent = '×'; remove.setAttribute('aria-label', `移除 ${label.textContent}`);
      remove.addEventListener('click', () => toggleCompared(comparedPlayer(id)));
      chip.append(mediaImage('player', id, label.textContent, 'fc-selected-portrait'), label, remove); els.compareSelection.append(chip);
    });
    const status = node('span', 'fc-selection-count', `${state.compared.length} / 3 人`);
    els.compareSelection.append(status);
    els.compareButton.disabled = state.compared.length < 2 || state.compared.length > 3;
  }

  function renderComparison(data) {
    els.compareResult.replaceChildren();
    const players = Array.isArray(data.players) ? data.players.filter(player => state.compared.includes(player.gamePlayerId)) : [];
    const series = Array.isArray(data.series) ? data.series : [];
    const byCode = new Map(series.map(item => [item.rawCode, item]));
    const selectedCodes = RADAR_FIELDS.map(field => field.code);
    const colors = ['var(--fc-accent)', 'var(--fc-success)', 'var(--fc-warning)'];
    const valueFor = (row, playerId) => {
      const aligned = row && Array.isArray(row.values) ? row.values.find(item => item.gamePlayerId === playerId) : null;
      if (!aligned || aligned.numericValue === null || aligned.numericValue === undefined || aligned.numericValue === '') return null;
      const number = Number(aligned.numericValue);
      return Number.isFinite(number) && number >= 0 && number <= 100 ? number : null;
    };
    const metadata = node('div', 'compare-metadata');
    metadata.hidden = true;
    const hero = node('div', 'fc-compare-heroes');
    hero.style.setProperty('--compare-count', Math.max(1, players.length));
    players.forEach((player, index) => {
      const local = comparedPlayer(player.gamePlayerId);
      const card = node('article', 'fc-compare-hero');
      card.style.setProperty('--player-color', colors[index]);
      card.append(node('span', 'fc-compare-player-index', String.fromCharCode(65 + index)));
      card.append(mediaImage('player', player.gamePlayerId, player.name, 'fc-compare-portrait'));
      const info = node('div', 'fc-compare-hero-info');
      const teamId = firstDefined(player.gameTeamId, local.gameTeamId);
      const teamName = safeText(state.teamNames.get(String(teamId)), '球队');
      const crest = node('div', 'fc-compare-team');
      if (teamId) crest.append(mediaImage('team', teamId, teamName, 'fc-compare-crest'));
      const teamText = node('span', '', teamName); teamText.title = teamName; crest.append(teamText);
      const name = node('h3', '', safeText(player.name, playerName(local))); name.title = name.textContent;
      info.append(crest, name);
      const ratings = node('div', 'fc-compare-ratings');
      ratings.append(node('span', '', `综合评分 ${displayNumber(local.overallrating)}`), node('span', '', `成长空间 ${displayNumber(local.potential)}`));
      info.append(ratings); card.append(info); hero.append(card);
    });
    const board = node('section', 'fc-compare-board');
    const heading = node('div', 'fc-compare-board-heading');
    heading.append(node('h3', '', '关键属性对比'));
    const legend = node('div', 'fc-compare-legend');
    players.forEach((player, index) => {
      const item = node('span', '', `${String.fromCharCode(65 + index)} · ${safeText(player.name, '未命名球员')}`);
      item.title = item.textContent;
      item.style.setProperty('--player-color', colors[index]);
      legend.append(item);
    });
    heading.append(legend); board.append(heading);
    const scaleHelp = node('details', 'fc-filter-help');
    scaleHelp.append(node('summary', '', '指标说明'), node('p', '', '刻度 0 至 100；差值范围为已提供数值的最大值与最小值之差。'));
    board.append(scaleHelp);
    const rows = node('div', 'fc-compare-axis-list');
    const axisHead = node('div', 'fc-compare-axis-heading');
    axisHead.append(node('span', '', '能力'), node('span', '', '各球员数值'), node('span', '', '差值范围'));
    rows.append(axisHead);
    selectedCodes.forEach(code => {
      const definition = byCode.get(code);
      if (!definition) return;
      const row = node('div', 'fc-compare-axis-row');
      const label = node('strong', 'fc-compare-axis-label', safeText(definition.label, code));
      const axis = node('div', 'fc-compare-axis');
      const tickLabels = node('div', 'fc-compare-axis-ticks');
      [0, 25, 50, 75, 100].forEach(tick => { const label = node('span', '', tick); label.style.left = `${tick}%`; tickLabels.append(label); });
      const rail = node('div', 'fc-compare-axis-rail');
      [0, 25, 50, 75, 100].forEach(tick => { const mark = node('span', 'fc-compare-scale-mark'); mark.style.left = `${tick}%`; rail.append(mark); });
      const numbers = [];
      players.forEach((player, index) => {
        const value = valueFor(definition, player.gamePlayerId);
        if (value === null) return;
        numbers.push(value);
        const dot = node('span', 'fc-compare-axis-dot');
        dot.style.left = `${value}%`;
        dot.style.setProperty('--player-color', colors[index]);
        dot.style.setProperty('--player-index', index);
        dot.dataset.playerIndex = String(index); dot.dataset.value = value;
        dot.textContent = String.fromCharCode(65 + index);
        dot.title = `${safeText(player.name)} · ${safeText(definition.label, code)} ${displayNumber(value)}`;
        dot.setAttribute('aria-label', dot.title);
        rail.append(dot);
      });
      if (numbers.length > 1) {
        const connector = node('span', 'fc-compare-axis-connector');
        const low = Math.min(...numbers); const high = Math.max(...numbers);
        connector.style.left = `${low}%`; connector.style.width = `${high - low}%`;
        rail.prepend(connector);
      }
      const values = node('div', 'fc-compare-axis-values');
      players.forEach((player, index) => {
        const value = valueFor(definition, player.gamePlayerId);
        const item = node('span', value === null ? 'is-missing' : '', `${String.fromCharCode(65 + index)} · ${value === null ? '未提供' : displayNumber(value)}`);
        item.title = `${safeText(player.name)}：${value === null ? '未提供' : displayNumber(value)}`;
        item.style.setProperty('--player-color', colors[index]); values.append(item);
      });
      axis.append(tickLabels, rail, values);
      const delta = node('span', 'fc-compare-delta', numbers.length > 1 ? displayNumber(Math.max(...numbers) - Math.min(...numbers)) : '未提供');
      row.append(label, axis, delta); rows.append(row);
    });
    board.append(rows);
    const radarGrid = node('div', 'compare-radar-grid fc-compare-radars');
    radarGrid.style.setProperty('--compare-count', Math.max(1, players.length));
    players.forEach((player, index) => {
      const card = node('section', 'compare-radar-card');
      card.style.setProperty('--player-color', colors[index]);
      const heading = node('h4', '', `${String.fromCharCode(65 + index)} · ${safeText(player.name, '未命名球员')}`);
      heading.title = heading.textContent;
      const chart = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      chart.setAttribute('role', 'img'); chart.setAttribute('aria-label', `${heading.textContent} 的六项能力`);
      const attributes = selectedCodes.map(code => ({ rawCode: code, label: byCode.get(code) && byCode.get(code).label, interpretationStatus: 'APPROVED', numericValue: valueFor(byCode.get(code), player.gamePlayerId) }));
      const caption = node('div', 'chart-caption'); renderRadar(chart, attributes, caption, true);
      card.append(heading, chart, caption); radarGrid.append(card);
    });
    const details = node('section', 'fc-compare-details');
    const controls = node('div', 'fc-compare-detail-controls');
    controls.append(node('h3', '', '逐项属性'), node('span', 'fc-compare-count', `${series.length} 项属性`));
    const tabs = node('div', 'fc-compare-tabs');
    const keyButton = node('button', 'is-active', '关键属性'); keyButton.type = 'button';
    const allButton = node('button', '', `全部属性 · ${series.length}`); allButton.type = 'button';
    tabs.append(keyButton, allButton); details.append(controls);
    const tableWrap = node('div', 'compare-table-wrap');
    const table = node('table', 'compare-table');
    const thead = document.createElement('thead'); const headerRow = document.createElement('tr');
    ['能力', ...players.map(player => safeText(player.name, '未命名球员')), '差值范围'].forEach(label => { const th = node('th', '', label); th.scope = 'col'; headerRow.append(th); });
    thead.append(headerRow); table.append(thead);
    const tbody = document.createElement('tbody');
    series.forEach(item => {
      const row = document.createElement('tr'); row.dataset.keyAttribute = String(selectedCodes.includes(item.rawCode));
      row.dataset.search = `${safeText(item.label, item.rawCode)} ${item.rawCode}`.toLocaleLowerCase('zh-CN');
      row.append(node('td', '', safeText(item.label, item.rawCode)));
      const values = players.map(player => valueFor(item, player.gamePlayerId));
      const numbers = values.filter(value => value !== null);
      const low = numbers.length ? Math.min(...numbers) : null;
      const best = numbers.length > 1 ? Math.max(...numbers) : null;
      row.dataset.spread = numbers.length > 1 ? String(best - low) : '0';
      values.forEach((value, index) => {
        const cell = node('td', value === null ? 'missing' : 'number', value === null ? '未提供' : displayNumber(value));
        if (value !== null && best !== null && best > low && value === best) cell.classList.add('is-best');
        cell.title = value === null ? `${safeText(players[index].name)}：未提供` : `${safeText(players[index].name)}：${displayNumber(value)}`;
        row.append(cell);
      });
      row.append(node('td', numbers.length > 1 ? 'number' : 'missing', numbers.length > 1 ? displayNumber(best - low) : '未提供'));
      tbody.append(row);
    });
    table.append(tbody);
    const tools = node('div', 'fc-compare-table-tools');
    const attributeSearch = node('input', 'fc-compare-attribute-filter');
    attributeSearch.type = 'search'; attributeSearch.placeholder = '搜索能力名称，例如：传球';
    attributeSearch.setAttribute('aria-label', '筛选对比能力');
    const diffToggle = node('input'); diffToggle.type = 'checkbox'; diffToggle.id = 'fc-compare-diff-only';
    const diffLabel = node('label', 'fc-compare-diff-toggle'); diffLabel.append(diffToggle, node('span', '', '仅看有差异'));
    tools.append(tabs, attributeSearch, diffLabel);
    tableWrap.append(tools, table); details.append(tableWrap);
    let tableMode = 'all';
    const applyRows = () => {
      const query = attributeSearch.value.trim().toLocaleLowerCase('zh-CN');
      const onlyDifferent = diffToggle.checked;
      [...tbody.rows].forEach(row => {
        const inTab = tableMode === 'all' || row.dataset.keyAttribute === 'true';
        const inSearch = !query || row.dataset.search.includes(query);
        const inDiff = !onlyDifferent || Number(row.dataset.spread) > 0;
        row.hidden = !(inTab && inSearch && inDiff);
      });
    };
    const setMode = mode => {
      tableMode = mode;
      const all = mode === 'all';
      keyButton.classList.toggle('is-active', !all); allButton.classList.toggle('is-active', all);
      keyButton.setAttribute('aria-pressed', String(!all)); allButton.setAttribute('aria-pressed', String(all));
      applyRows();
    };
    keyButton.addEventListener('click', () => setMode('key'));
    allButton.addEventListener('click', () => setMode('all'));
    attributeSearch.addEventListener('input', applyRows);
    diffToggle.addEventListener('change', applyRows);
    setMode('all');
    const visuals = node('details', 'fc-compare-visuals');
    visuals.append(node('summary', '', `雷达与刻度对比 · ${selectedCodes.length} 项关键能力`), board, radarGrid);
    els.compareResult.append(metadata, hero, details, visuals);
  }

  async function comparePlayers() {
    if (state.compared.length < 2 || state.compared.length > 3) return;
    const serial = ++comparisonSerial;
    const snapshotId = state.snapshotId;
    const gamePlayerIds = [...state.compared];
    const isCurrent = () => serial === comparisonSerial && snapshotId === state.snapshotId
      && gamePlayerIds.length === state.compared.length
      && gamePlayerIds.every((id, index) => id === state.compared[index]);
    els.compareButton.disabled = true;
    els.compareButton.firstChild.textContent = '正在比较… ';
    els.compareResult.replaceChildren();
    try {
      const definitions = await api(`/game/attribute-definitions?${buildQuery({ snapshotId })}`);
      if (!isCurrent()) return;
      const approvedCodes = asArray(definitions.data)
        .filter(item => item.interpretationStatus === 'APPROVED' && item.rawCode)
        .map(item => item.rawCode);
      const codes = [...new Set([...RADAR_FIELDS.map(field => field.code), ...approvedCodes])].slice(0, 40);
      const response = await api('/game/player-comparisons', {
        method: 'POST',
        body: JSON.stringify({ snapshotId, gamePlayerIds, attributeCodes: codes })
      });
      if (!isCurrent()) return;
      renderComparison(response.data || {});
      updateWarnings(response.warnings);
      (els.compareResult.closest?.('.compare-panel') || els.compareResult).scrollIntoView({block:'start'});
    } catch (error) {
      if (!isCurrent()) return;
      const panel = document.createElement('div'); panel.className = 'compare-error'; panel.textContent = failureMessage(error); els.compareResult.append(panel);
    } finally {
      if (isCurrent()) {
        els.compareButton.disabled = state.compared.length < 2 || state.compared.length > 3;
        els.compareButton.firstChild.textContent = '比较所选球员 ';
      }
    }
  }

  async function loadUser() {
    const serial = ++sessionReadSerial;
    try {
      const response = await api('/me'); if (serial !== sessionReadSerial) return;
      const data = response.data || {};
      applySession(data.user || data, data.csrfToken, Array.isArray(data.workspaces) ? data.workspaces : []);
    } catch (error) {
      if (serial !== sessionReadSerial) return;
      if (error.status === 401 || error.code === 'UNAUTHENTICATED') { applySession(null, null, []); return; }
      console.info('Session status is unavailable.');
    }
  }

  async function refreshRelease() {
    const serial = ++releaseRefreshSerial;
    try {
      const response = await api('/releases/active');
      if (serial !== releaseRefreshSerial) return activeRelease;
      activeRelease = response.data || null;
      const label = $('#real-release-label');
      if (label) label.textContent = activeRelease ? `发布版本 ${safeText(activeRelease.releaseId, '已激活')}` : '活动发布版本未提供';
      window.dispatchEvent(new CustomEvent('fc:release', { detail: activeRelease }));
      return activeRelease;
    } catch (error) {
      if (serial !== releaseRefreshSerial) throw error;
      activeRelease = null;
      const label = $('#real-release-label');
      if (label) label.textContent = '活动发布版本不可用';
      window.dispatchEvent(new CustomEvent('fc:release', { detail: null }));
      throw error;
    }
  }

  let dialogQueue = Promise.resolve();
  function requestDialog(kind, message, defaultValue = '') {
    const task = dialogQueue.then(() => new Promise(resolve => {
      const dialog = $('#fc-dialog'); const form = $('#fc-dialog-form'); const inputRow = $('#fc-dialog-input-row');
      const input = $('#fc-dialog-input'); const priorFocus = document.activeElement;
      const isPrompt = kind === 'prompt';
      $('#fc-dialog-title').textContent = isPrompt ? '请输入内容' : '请确认';
      $('#fc-dialog-message').textContent = String(message ?? '');
      $('#fc-dialog-input-label').textContent = isPrompt ? String(message ?? '内容') : '';
      inputRow.hidden = !isPrompt; input.value = isPrompt ? String(defaultValue ?? '') : '';
      dialog.returnValue = '';
      let restored = false;
      const restoreFocus = () => {
        if (restored) return; restored = true;
        if (priorFocus && document.contains(priorFocus) && typeof priorFocus.focus === 'function') priorFocus.focus({ preventScroll: true });
      };
      const onClose = () => {
        dialog.removeEventListener('cancel', onCancel);
        document.documentElement.classList.remove('material-modal-open');
        form.removeEventListener('submit', onSubmit); input.removeEventListener('keydown', onInputKeydown);
        const accepted = dialog.returnValue === 'confirm'; const value = input.value;
        restoreFocus(); resolve(kind === 'confirm' ? accepted : accepted ? value : null);
      };
      const onSubmit = event => {
        const value = event.submitter && event.submitter.value === 'confirm' ? 'confirm' : 'cancel';
        if (window.fcMotion) { event.preventDefault(); window.fcMotion.closeDialog(dialog, value); }
        else if (value === 'confirm') dialog.returnValue = value;
      };
      const onCancel = event => { if (window.fcMotion) { event.preventDefault(); window.fcMotion.closeDialog(dialog, 'cancel'); } };
      const onInputKeydown = event => { if (event.key === 'Enter') { event.preventDefault(); $('#fc-dialog-confirm').click(); } };
      form.addEventListener('submit', onSubmit); input.addEventListener('keydown', onInputKeydown);
      dialog.addEventListener('close', onClose, { once: true });
      dialog.addEventListener('cancel', onCancel);
      try {
        dialog.showModal();
        window.fcMotion?.openDialog(dialog);
        if (isPrompt) { input.focus(); input.select(); }
        else $('#fc-dialog-cancel').focus();
      } catch (_) { dialog.removeEventListener('close', onClose); onClose(); }
    }));
    dialogQueue = task.then(() => undefined, () => undefined);
    return task;
  }

  const viewElements = {
    players: $('#players-view'), home: $('#home-view'), training: $('#training-view'), game: $('#game-view'), real: $('#real-view'), analytics: $('#analytics-view'), injury: $('#injury-view'), tactics: $('#tactics-view'), simulation: $('#simulation-view'), personal: $('#personal-view'), admin: $('#admin-view'), users: $('#users-view')
  };
  function navigate(view, fragment, realTab, confirmedLeave = false) {
    if (!confirmedLeave && view !== 'personal' && document.documentElement.dataset.workspaceView === 'personal' && window.fcPersonalWorkspace?.shouldConfirmLeave?.()) {window.fcPersonalWorkspace.confirmLeave().then(ok=>{if(ok)navigate(view,fragment,realTab,true);});return;}
    closeUserMenu();
    if (view === 'real' && (realTab === 'players' || fragment === 'players') || view === 'game' && fragment !== 'game-comparison') view = 'players';
    const target = viewElements[view] ? view : 'game';
    Object.entries(viewElements).forEach(([key, element]) => { element.hidden = key !== target; element.classList.toggle('active', key === target); });
    const resolvedRealTab = target === 'real' && fragment === 'home' ? 'home' : realTab;
    const activeKey = target === 'players' ? 'players' : target === 'training' ? 'workspace' : target === 'game' ? 'players' : target === 'real' ? (resolvedRealTab === 'standings' ? 'leaderboards' : fragment === 'schedule' ? 'schedule' : (resolvedRealTab || fragment || 'home')) : (target === 'personal' ? 'workspace' : target === 'simulation' ? 'market' : target === 'analytics' ? 'analysis' : target);
    const links = [...document.querySelectorAll('[data-view-target]')];
    const visible = link => !link.hidden && link.getClientRects().length > 0;
    const activeLink = links.find(link => visible(link) && link.dataset.nav === activeKey)
      || links.find(link => link.dataset.nav === activeKey)
      || links.find(link => visible(link) && link.dataset.viewTarget === target);
    links.forEach(link => { const active = link === activeLink; link.classList.toggle('active', active); if (active) link.setAttribute('aria-current', 'page'); else link.removeAttribute('aria-current'); });
    const viewLabels = { players: '球员', home: '工作台', training: '球员训练', game: '能力', analytics: '球员分析', injury: '体能健康', tactics: '战术', real: ({ home: '英超首页', competitions: '赛事中心', teams: '英超球队', players: '英超球员', schedule: '英超赛程', leaderboards: '英超榜单' }[activeKey] || '英超数据'), simulation: '引援评估', personal: '我的空间', admin: '数据管理', users: '账号管理' };
    const contextLabels = { players: '统一球员资料', home: '足球云', training: '模拟训练', game: '球员能力', analytics: '综合分析', injury: '负荷风险', tactics: '战术分析', real: '足球数据', simulation: '转会操作', personal: '个人空间', admin: '平台维护', users: '平台维护' };
    const playerModes = $('#player-mode-tabs');
    playerModes.hidden = true;
    playerModes.querySelectorAll('a').forEach(link => { const selected = link.dataset.playerMode === target; link.classList.toggle('active', selected); if (selected) link.setAttribute('aria-current', 'page'); else link.removeAttribute('aria-current'); });
    document.documentElement.dataset.workspaceView = target;
    $('#global-view-name').textContent = viewLabels[target];
    $('#global-context-label').textContent = contextLabels[target];
    $('#global-context').className = `mode-pill ${target === 'game' ? 'game-pill' : target === 'real' ? 'real-pill' : target === 'simulation' ? 'simulation-pill' : target === 'injury' ? 'injury-pill' : 'personal-pill'}`;
    if (fragment && location.hash !== `#${fragment}`) history.replaceState(null, '', `#${fragment}`);
    window.dispatchEvent(new CustomEvent('fc:navigate', { detail: { view: target, tab: resolvedRealTab || null } }));
    $('#view-startup').hidden = true;
    window.scrollTo(0, 0);
  }
  window.fcApp = {
    request: api,
    formatMoney: window.fcFormatMoney,
    positionLabel,
    getRelease: () => activeRelease,
    refreshRelease,
    getSession: () => ({ user: session.user, csrfToken: session.csrfToken, workspaces: session.workspaces, revision: session.revision }),
    refreshSession: loadUser,
    navigate,
    confirm: message => requestDialog('confirm', message),
    prompt: (message, defaultValue = '') => requestDialog('prompt', message, defaultValue),
    notify: announce,
    explain,
    failureMessage
  };
  document.querySelectorAll('[data-view-target]').forEach(link => {
    const open = event => {
      event.preventDefault();
      navigate(link.dataset.viewTarget, link.getAttribute('href').slice(1), link.dataset.realTab);
    };
    if (window.jQuery) window.jQuery(link).on('click', event => { open(event.originalEvent || event); });
    else link.addEventListener('click', open);
  });
  function closeUserMenu() {
    $('#user-menu').hidden = true;
    $('#user-menu-toggle').setAttribute('aria-expanded', 'false');
  }
  $('#user-menu-toggle').addEventListener('click', () => {
    const open = $('#user-menu').hidden;
    $('#user-menu').hidden = !open;
    $('#user-menu-toggle').setAttribute('aria-expanded', String(open));
  });
  document.addEventListener('click', event => { if (!event.target.closest('.user-menu-wrap')) closeUserMenu(); });
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape' && !$('#user-menu').hidden) { closeUserMenu(); $('#user-menu-toggle').focus(); }
  });
  document.addEventListener('focusin', event => { if (!event.target.closest('.user-menu-wrap')) closeUserMenu(); });
  $('#account-action').addEventListener('click', () => {
    if (session.user) {
      navigate('personal', 'workspace');
      $('#personal-title').scrollIntoView({ behavior: 'smooth', block: 'start' });
      return;
    }
    if (window.fcAuthGate && typeof window.fcAuthGate.open === 'function') { closeUserMenu(); window.fcAuthGate.open(); return; }
    navigate('simulation', 'market');
    window.setTimeout(() => {
      $('#login-panel').scrollIntoView({ behavior: 'smooth', block: 'center' });
      $('#login-form input[name="username"]').focus({ preventScroll: true });
    }, 0);
  });
  $('#personal-login-button').addEventListener('click', () => {
    if (window.fcAuthGate && typeof window.fcAuthGate.open === 'function') { window.fcAuthGate.open(); return; }
    navigate('simulation', 'market');
    window.setTimeout(() => { $('#login-panel').scrollIntoView({ behavior: 'smooth', block: 'center' }); $('#login-form input[name="username"]').focus({ preventScroll: true }); }, 0);
  });
  $('#logout-button').addEventListener('click', async () => {
    try { await api('/session', { method: 'DELETE' }); await loadUser(); announce('已退出登录。', false); }
    catch (error) { announce(failureMessage(error)); }
  });
  const hashViews = {
    'game-comparison': 'game', home: 'home', training: 'training', market: 'simulation',
    workspace: 'personal', admin: 'admin', users: 'users', game: 'game', analysis: 'analytics', injury: 'injury', tactics: 'tactics'
  };
  function navigateFromHash(initial) {
    const fragment = location.hash.slice(1);
    if (['competitions', 'teams', 'players', 'schedule', 'leaderboards', 'standings'].includes(fragment)) {
      navigate('real', fragment, fragment === 'schedule' ? 'matches' : fragment);
    } else if (fragment === 'game-comparison' && !state.compared.length) {
      navigate('players', 'players');
    } else if (initial && !Object.prototype.hasOwnProperty.call(hashViews, fragment)) {
      navigate('home', 'home');
    } else if (hashViews[fragment]) {
      navigate(hashViews[fragment], fragment);
    }
  }
  navigateFromHash(true);
  // 地址栏变化时同步已支持的视图，跳过页面内部锚点。
  window.addEventListener('hashchange', () => navigateFromHash(false));

  els.filters.addEventListener('submit', event => {
    event.preventDefault();
    resetPlayerDetail();
    renderCompareSelection();
    loadPlayers(1);
  });
  els.snapshotSelect.addEventListener('change', async () => {
    const snapshotId = els.snapshotSelect.value;
    state.snapshotId = snapshotId;
    ++state.directorySerial;
    resetPlayerDetail();
    state.compared = []; state.players = []; state.playerById.clear();
    renderPlayerRows(); renderCompareSelection();
    const snap = selectedSnapshot();
    els.snapshotMeta.textContent = snap ? `更新日期 ${safeText(firstDefined(snap.gameDate, snap.snapshotDate), '—')}` : '';
    await Promise.all([loadGameTeams(), loadAttributeDefinitions()]);
    if (snapshotId === state.snapshotId) loadPlayers(1);
  });
  window.addEventListener('fc:open-game-player', async event => {
    const { subjectId, version } = event.detail || {};
    if (!subjectId || !version) return;
    if (window.fcPlayerProfiles?.open) return window.fcPlayerProfiles.open({id:subjectId,sources:{gameSnapshotId:version}});
    navigate('game', 'game');
    if (state.snapshotId !== version) {
      state.snapshotId = version;
      ++state.directorySerial;
      resetPlayerDetail();
      if (![...els.snapshotSelect.options].some(option => option.value === version)) els.snapshotSelect.add(new Option('已保存的数据日期', version));
      els.snapshotSelect.value = version; state.compared = []; state.selectedId = ''; state.playerById.clear(); state.players = []; renderCompareSelection();
      await Promise.all([loadGameTeams(), loadAttributeDefinitions()]);
      if (state.snapshotId !== version) return;
      await loadPlayers(1);
    }
    if (state.snapshotId !== version) return;
    const player = state.players.find(item => identifier(item) === subjectId) || { gamePlayerId: subjectId, name: state.playerNameById.get(subjectId) || '球员' };
    await loadAttributes(player);
    els.detailContent.scrollIntoView({ behavior: 'smooth', block: 'start' });
  });
  let analysisComparisonSerial = 0;
  window.addEventListener('fc:analysis-compare-game', async event => {
    const detail = event.detail || {}, snapshotId = detail.snapshotId;
    const ids = [...new Set(Array.isArray(detail.ids) ? detail.ids : [])].filter(id => typeof id === 'string' && /^GAME:FC26:PLAYER:\d+$/.test(id));
    if (!snapshotId || ids.length < 2 || ids.length > 3) { announce('请选择同一快照中的 2–3 名 FC 球员。'); return; }
    const serial = ++analysisComparisonSerial;
    ++state.directorySerial;
    resetPlayerDetail();
    state.compared = [];
    renderCompareSelection();
    navigate('game', 'game-comparison');
    els.compareResult.textContent = '正在读取所选球员…';
    try {
      if (state.snapshotId !== snapshotId) {
        state.snapshotId = snapshotId; ++state.directorySerial; resetPlayerDetail();
        state.compared = []; state.playerById.clear(); state.players = [];
        if (![...els.snapshotSelect.options].some(option => option.value === snapshotId)) els.snapshotSelect.add(new Option('已选分析快照', snapshotId));
        els.snapshotSelect.value = snapshotId;
        await Promise.all([loadGameTeams(), loadAttributeDefinitions()]);
      }
      const results = await Promise.all(ids.map(id => api(`/game/players/${encodeURIComponent(id)}/attributes?${buildQuery({ snapshotId })}`)));
      if (serial !== analysisComparisonSerial || state.snapshotId !== snapshotId || $('#game-view').hidden) return;
      results.forEach((response, index) => {
        const player = { ...(response.data || {}), gamePlayerId: ids[index] };
        const values = normalizedAttributes(player.attributes);
        player.overallrating = approvedValue(values.find(attribute => attribute.rawCode === 'overallrating'));
        player.potential = approvedValue(values.find(attribute => attribute.rawCode === 'potential'));
        state.playerById.set(ids[index], player); state.playerNameById.set(ids[index], playerName(player));
      });
      state.compared = ids; renderPlayerRows(); renderCompareSelection(); await comparePlayers();
    } catch (error) { if (serial === analysisComparisonSerial && !$('#game-view').hidden) els.compareResult.textContent = failureMessage(error); }
  });
  els.refresh.addEventListener('click', () => loadPlayers(state.page));
  els.previous.addEventListener('click', () => { if (state.page > 1) loadPlayers(state.page - 1); });
  els.next.addEventListener('click', () => loadPlayers(state.page + 1));
  els.compareButton.addEventListener('click', comparePlayers);
  $('#attribute-search').addEventListener('input', event => { state.attributeFilter = event.target.value || ''; renderAttributes(state.attributes); });
  initializeGameTools();
  const gameView = $('#game-view');
  gameView.classList.add('game-glass');
  const distribution = node('div', 'fc-attribute-distribution');
  distribution.id = 'fc-attribute-distribution';
  $('#radar-wrap').after(distribution);
  const radarBars = node('div', 'fc-radar-bars');
  radarBars.id = 'fc-radar-bars';
  els.radar.after(radarBars);
  renderCompareSelection();
  setConnection('', '正在连接服务');
  loadUser();
  refreshRelease().catch(() => {});
  loadSnapshots();
})();
