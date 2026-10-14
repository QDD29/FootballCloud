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
    compared: [], playerNameById: new Map(), playerById: new Map(), teamNames: new Map(), attributeFilter: '', currentPlayer: null, attributes: [], warnings: [], requestSerial: 0, directorySerial: 0
  };
  const session = { user: null, csrfToken: null, workspaces: [] };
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
  }

  function announce(message, isError = true) {
    els.globalNotice.hidden = !message;
    els.globalNotice.textContent = message || '';
    els.globalNotice.classList.toggle('notice-info', Boolean(message) && !isError);
    els.globalNotice.setAttribute('aria-live', isError ? 'assertive' : 'polite');
  }

  function failureMessage(error) {
    let message = error.message || '请求未能完成。';
    if (error.status === 401 || error.code === 'UNAUTHENTICATED') message = '当前请求需要有效会话。请登录后重试。';
    else if (error.status === 403 || error.code === 'FORBIDDEN') message = '当前账户没有权限查看这项数据。';
    else if (error.status === 404 || error.code === 'NOT_FOUND') message = '服务尚未提供此资源，或资源不存在。';
    else if (error.status === 503 || error.code === 'SERVICE_UNAVAILABLE') message = '业务服务暂不可用，请稍后重试。';
    else if (error instanceof TypeError) message = '无法连接到 Football Cloud 服务，请检查服务状态后重试。';
    const requestId = error.requestId ? ` 请求编号：${error.requestId}` : '';
    return `${message}${requestId}`;
  }

  async function api(path, options = {}) {
    const method = String(options.method || 'GET').toUpperCase();
    const isForm = typeof FormData !== 'undefined' && options.body instanceof FormData;
    const headers = { Accept: 'application/json', ...(options.body && !isForm ? { 'Content-Type': 'application/json' } : {}), ...(options.headers || {}) };
    if (!['GET', 'HEAD', 'OPTIONS'].includes(method) && session.csrfToken) headers['X-CSRF-Token'] = session.csrfToken;
    const response = await fetch(`${API_BASE}${path}`, { ...options, method, credentials: 'same-origin', headers });
    let body;
    try { body = await response.json(); } catch (_) { body = null; }
    if (!response.ok || !body) {
      const detail = body && (body.error || body);
      throw new ApiFailure(
        safeText(detail && detail.message, `服务返回 HTTP ${response.status}`),
        response.status,
        detail && detail.code,
        (body && body.meta && body.meta.requestId) || (detail && detail.requestId)
      );
    }
    setConnection('ready', '业务服务已连接');
    return body;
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
      await loadGameTeams();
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
      open.append(avatar, name);
      open.addEventListener('click', () => loadAttributes(player, true));
      nameCell.append(open);
      const teamCell = document.createElement('td');
      teamCell.className = 'team-cell';
      const teamId = firstDefined(player.gameTeamId, player.teamId);
      const teamName = safeText(firstDefined(player.gameTeamName, player.teamName, state.teamNames.get(String(teamId)), teamId));
      if (teamId) teamCell.append(mediaImage('team', teamId, teamName, 'fc-directory-crest'));
      const teamLabel = document.createElement('span'); teamLabel.textContent = teamName; teamCell.append(teamLabel);
      const ratingCell = document.createElement('td');
      ratingCell.className = 'rating-cell';
      ratingCell.textContent = displayNumber(player.overallrating);
      const compareCell = document.createElement('td');
      const compare = document.createElement('input');
      compare.type = 'checkbox';
      compare.className = 'compare-check';
      compare.checked = state.compared.includes(id);
      compare.disabled = !id || (!compare.checked && state.compared.length >= 3);
      compare.setAttribute('aria-label', `将 ${playerName(player)} 加入比较`);
      compare.addEventListener('change', () => toggleCompared(player));
      compareCell.append(compare);
      row.append(nameCell, teamCell, ratingCell, compareCell);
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

  async function loadPlayers(page = 1) {
    if (!state.snapshotId) return;
    const serial = ++state.directorySerial;
    state.page = page;
    const params = buildQuery({
      snapshotId: state.snapshotId,
      page,
      pageSize: PAGE_SIZE,
      keyword: els.search.value,
      gameTeamId: els.team.value,
      minOverall: els.minRating.value
    });
    setDirectoryState('正在读取球员…', false);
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
      els.previous.disabled = page <= 1;
      els.next.disabled = page >= pageCount || state.players.length === 0;
      setDirectoryState(state.players.length ? `显示 ${state.players.length} 名球员` : '没有符合筛选条件的球员。', false);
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

  function renderAttributes(attributes) {
    attributes = attributes.filter(attribute => attribute.interpretationStatus === 'APPROVED');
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
    const match = safeText(firstDefined(data.matchStatus, player.matchStatus), 'UNMATCHED');
    els.matchStatus.hidden = true;
    els.detailDate.textContent = safeText(firstDefined(data.gameDate, data.snapshotDate, selectedSnapshot() && selectedSnapshot().gameDate));
    els.detailBatch.textContent = safeText(firstDefined(data.exportBatch, selectedSnapshot() && selectedSnapshot().exportBatch));
    els.detailDictionary.textContent = safeText(firstDefined(data.dictionaryVersion, response.meta && response.meta.dictionaryVersion));
    $('#fc-favorite').onclick = () => window.dispatchEvent(new CustomEvent('fc:add-favorite', { detail: { type: 'GAME_PLAYER', subjectId: state.selectedId, version: state.snapshotId } }));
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
    if (state.compared.includes(id)) state.compared = state.compared.filter(item => item !== id);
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
      const label = document.createElement('span'); label.textContent = player ? playerName(player) : id;
      const remove = document.createElement('button'); remove.type = 'button'; remove.textContent = '×'; remove.setAttribute('aria-label', `移除 ${label.textContent}`);
      remove.addEventListener('click', () => { state.compared = state.compared.filter(item => item !== id); renderCompareSelection(); renderPlayerRows(); });
      chip.append(mediaImage('player', id, label.textContent, 'fc-selected-portrait'), label, remove); els.compareSelection.append(chip);
    });
    const status = node('span', 'fc-selection-count', `${state.compared.length} / 3 人`);
    els.compareSelection.append(status);
    els.compareButton.disabled = state.compared.length < 2 || state.compared.length > 3;
  }

  function renderComparison(data) {
    els.compareResult.replaceChildren();
    const players = Array.isArray(data.players) ? data.players : [];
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
    players.forEach((player, index) => {
      const local = comparedPlayer(player.gamePlayerId);
      const card = node('article', 'fc-compare-hero');
      card.style.setProperty('--player-color', colors[index]);
      card.append(node('span', 'fc-compare-player-index', String(index + 1)));
      card.append(mediaImage('player', player.gamePlayerId, player.name, 'fc-compare-portrait'));
      const info = node('div', 'fc-compare-hero-info');
      const teamId = firstDefined(player.gameTeamId, local.gameTeamId);
      const teamName = safeText(state.teamNames.get(String(teamId)), '球队');
      const crest = node('div', 'fc-compare-team');
      if (teamId) crest.append(mediaImage('team', teamId, teamName, 'fc-compare-crest'));
      crest.append(node('span', '', teamName));
      info.append(crest, node('h3', '', safeText(player.name, playerName(local))));
      const ratings = node('div', 'fc-compare-ratings');
      ratings.append(node('span', '', `总评 ${displayNumber(local.overallrating)}`), node('span', '', `潜力 ${displayNumber(local.potential)}`));
      info.append(ratings); card.append(info); hero.append(card);
    });
    if (players.length < 3) {
      const empty = node('button', 'fc-compare-add');
      empty.type = 'button';
      empty.setAttribute('aria-label', '从球员目录添加比较球员');
      empty.addEventListener('click', () => {
        const available = $('.compare-check:not(:checked):not(:disabled)', els.rows);
        if (available) available.focus();
        else els.search.focus();
      });
      empty.append(node('span', 'fc-compare-plus', '+'), node('strong', '', '还可添加球员'), node('small', '', '最多比较 3 人'));
      hero.append(empty);
    }
    const board = node('section', 'fc-compare-board');
    const heading = node('div', 'fc-compare-board-heading');
    heading.append(node('h3', '', '关键属性对比'));
    const legend = node('div', 'fc-compare-legend');
    players.forEach((player, index) => {
      const item = node('span', '', `${index + 1} · ${safeText(player.name, '未命名球员')}`);
      item.style.setProperty('--player-color', colors[index]);
      legend.append(item);
    });
    heading.append(legend); board.append(heading);
    board.append(node('p', 'fc-compare-note', '刻度 0 至 100；差值范围为已提供数值的最大值与最小值之差。'));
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
      ['0', '50', '100'].forEach(tick => tickLabels.append(node('span', '', tick)));
      const rail = node('div', 'fc-compare-axis-rail');
      const numbers = [];
      players.forEach((player, index) => {
        const value = valueFor(definition, player.gamePlayerId);
        if (value === null) return;
        numbers.push(value);
        const dot = node('span', 'fc-compare-axis-dot');
        dot.style.left = `${value}%`;
        dot.style.setProperty('--player-color', colors[index]);
        dot.style.setProperty('--player-index', index);
        dot.dataset.playerIndex = String(index);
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
        const item = node('span', value === null ? 'is-missing' : '', `${index + 1} · ${value === null ? '未提供' : displayNumber(value)}`);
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
      const heading = node('h4', '', `${index + 1} · ${safeText(player.name, '未命名球员')}`);
      const chart = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      chart.setAttribute('role', 'img'); chart.setAttribute('aria-label', `${heading.textContent} 的六项能力`);
      const attributes = selectedCodes.map(code => ({ rawCode: code, label: byCode.get(code) && byCode.get(code).label, interpretationStatus: 'APPROVED', numericValue: valueFor(byCode.get(code), player.gamePlayerId) }));
      const caption = node('div', 'chart-caption'); renderRadar(chart, attributes, caption, true);
      card.append(heading, chart, caption); radarGrid.append(card);
    });
    const details = node('section', 'fc-compare-details');
    const controls = node('div', 'fc-compare-detail-controls');
    controls.append(node('h3', '', '逐项属性'));
    const tabs = node('div', 'fc-compare-tabs');
    const keyButton = node('button', 'is-active', '关键属性'); keyButton.type = 'button';
    const allButton = node('button', '', `全部属性 · ${series.length}`); allButton.type = 'button';
    tabs.append(keyButton, allButton); controls.append(tabs); details.append(controls);
    const tableWrap = node('div', 'compare-table-wrap');
    const table = node('table', 'compare-table');
    const thead = document.createElement('thead'); const headerRow = document.createElement('tr');
    ['能力', ...players.map(player => safeText(player.name, '未命名球员')), '差值范围'].forEach(label => { const th = node('th', '', label); th.scope = 'col'; headerRow.append(th); });
    thead.append(headerRow); table.append(thead);
    const tbody = document.createElement('tbody');
    series.forEach(item => {
      const row = document.createElement('tr'); row.dataset.keyAttribute = String(selectedCodes.includes(item.rawCode));
      row.append(node('td', '', safeText(item.label, item.rawCode)));
      const numbers = [];
      players.forEach(player => {
        const value = valueFor(item, player.gamePlayerId);
        const cell = node('td', value === null ? 'missing' : 'number', value === null ? '未提供' : displayNumber(value));
        if (value !== null) numbers.push(value);
        row.append(cell);
      });
      row.append(node('td', numbers.length > 1 ? 'number' : 'missing', numbers.length > 1 ? displayNumber(Math.max(...numbers) - Math.min(...numbers)) : '未提供'));
      tbody.append(row);
    });
    table.append(tbody); tableWrap.append(table); details.append(tableWrap);
    const setMode = mode => {
      const all = mode === 'all';
      keyButton.classList.toggle('is-active', !all); allButton.classList.toggle('is-active', all);
      keyButton.setAttribute('aria-pressed', String(!all)); allButton.setAttribute('aria-pressed', String(all));
      [...tbody.rows].forEach(row => { row.hidden = !all && row.dataset.keyAttribute !== 'true'; });
    };
    keyButton.addEventListener('click', () => setMode('key'));
    allButton.addEventListener('click', () => setMode('all'));
    setMode('key');
    els.compareResult.append(metadata, hero, board, radarGrid, details);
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
      els.compareResult.scrollIntoView({ behavior: 'smooth', block: 'start' });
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
    try {
      const response = await api('/me');
      session.user = response.data && (response.data.user || response.data);
      session.csrfToken = response.data && response.data.csrfToken;
      session.workspaces = Array.isArray(response.data && response.data.workspaces) ? response.data.workspaces : [];
      const user = session.user;
      els.userLabel.textContent = user ? safeText(user.displayName || user.username, '已登录') : '访客';
      $('#logout-button').hidden = !user;
      const role = user && user.role;
      const maintainer = role === 'ADMIN' || role === 'MAINTAINER';
      $('[data-nav="admin"]').hidden = !maintainer;
      $('[data-nav="users"]').hidden = role !== 'ADMIN';
      window.dispatchEvent(new CustomEvent('fc:session', { detail: { user: session.user, workspaces: session.workspaces } }));
    } catch (error) {
      if (error.status === 401 || error.code === 'UNAUTHENTICATED') {
        session.user = null; session.csrfToken = null; session.workspaces = [];
        els.userLabel.textContent = '访客';
        $('#logout-button').hidden = true;
        $('[data-nav="admin"]').hidden = true; $('[data-nav="users"]').hidden = true;
        window.dispatchEvent(new CustomEvent('fc:session', { detail: { user: null, workspaces: [] } }));
        return;
      }
      // Account status does not block public FC snapshot browsing.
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
    game: $('#game-view'), real: $('#real-view'), simulation: $('#simulation-view'), personal: $('#personal-view'), admin: $('#admin-view'), users: $('#users-view')
  };
  function navigate(view, fragment, realTab) {
    const target = viewElements[view] ? view : 'game';
    Object.entries(viewElements).forEach(([key, element]) => { element.hidden = key !== target; element.classList.toggle('active', key === target); });
    const resolvedRealTab = target === 'real' && fragment === 'home' ? 'home' : realTab;
    const activeKey = target === 'real' ? (resolvedRealTab === 'standings' ? 'leaderboards' : fragment === 'schedule' ? 'schedule' : (resolvedRealTab || fragment || 'home')) : (target === 'personal' ? 'workspace' : target === 'simulation' ? 'market' : target);
    const links = [...document.querySelectorAll('[data-view-target]')];
    const visible = link => !link.hidden && link.getClientRects().length > 0;
    const activeLink = links.find(link => visible(link) && link.dataset.nav === activeKey)
      || links.find(link => link.dataset.nav === activeKey)
      || links.find(link => visible(link) && link.dataset.viewTarget === target);
    links.forEach(link => { const active = link === activeLink; link.classList.toggle('active', active); if (active) link.setAttribute('aria-current', 'page'); else link.removeAttribute('aria-current'); });
    const viewLabels = { game: '能力', real: ({ home: '英超首页', competitions: '赛事中心', teams: '英超球队', players: '英超球员', schedule: '英超赛程', leaderboards: '英超榜单' }[activeKey] || '英超数据'), simulation: '模拟市场', personal: '我的空间', admin: '数据管理', users: '账号管理' };
    const contextLabels = { game: '球员能力', real: '英超 · 2025/26', simulation: '模拟转会', personal: '个人空间', admin: '平台维护', users: '平台维护' };
    $('#global-view-name').textContent = viewLabels[target];
    $('#global-context-label').textContent = contextLabels[target];
    $('#global-context').className = `mode-pill ${target === 'game' ? 'game-pill' : target === 'real' ? 'real-pill' : target === 'simulation' ? 'simulation-pill' : 'personal-pill'}`;
    if (fragment && location.hash !== `#${fragment}`) history.replaceState(null, '', `#${fragment}`);
    window.dispatchEvent(new CustomEvent('fc:navigate', { detail: { view: target, tab: resolvedRealTab || null } }));
    $('#view-startup').hidden = true;
    window.scrollTo(0, 0);
  }
  window.fcApp = {
    request: api,
    positionLabel,
    getRelease: () => activeRelease,
    refreshRelease,
    getSession: () => ({ user: session.user, csrfToken: session.csrfToken, workspaces: session.workspaces }),
    refreshSession: loadUser,
    navigate,
    confirm: message => requestDialog('confirm', message),
    prompt: (message, defaultValue = '') => requestDialog('prompt', message, defaultValue),
    notify: announce,
    failureMessage
  };
  document.querySelectorAll('[data-view-target]').forEach(link => link.addEventListener('click', event => {
    event.preventDefault();
    navigate(link.dataset.viewTarget, link.getAttribute('href').slice(1), link.dataset.realTab);
  }));
  $('.user-chip').addEventListener('click', () => {
    if (session.user) {
      navigate('personal', 'workspace');
      $('#personal-title').scrollIntoView({ behavior: 'smooth', block: 'start' });
      return;
    }
    navigate('simulation', 'market');
    window.setTimeout(() => {
      $('#login-panel').scrollIntoView({ behavior: 'smooth', block: 'center' });
      $('#login-form input[name="username"]').focus({ preventScroll: true });
    }, 0);
  });
  $('#personal-login-button').addEventListener('click', () => {
    navigate('simulation', 'market');
    window.setTimeout(() => { $('#login-panel').scrollIntoView({ behavior: 'smooth', block: 'center' }); $('#login-form input[name="username"]').focus({ preventScroll: true }); }, 0);
  });
  $('#logout-button').addEventListener('click', async () => {
    try { await api('/session', { method: 'DELETE' }); await loadUser(); announce('已退出登录。', false); }
    catch (error) { announce(failureMessage(error)); }
  });
  const initialFragment = location.hash.slice(1);
  if (['home', 'competitions', 'teams', 'players', 'schedule', 'leaderboards', 'standings'].includes(initialFragment)) navigate('real', initialFragment, initialFragment === 'schedule' ? 'matches' : initialFragment);
  else if (initialFragment === 'market') navigate('simulation', 'market');
  else if (initialFragment === 'workspace') navigate('personal', 'workspace');
  else if (initialFragment === 'admin') navigate('admin', 'admin');
  else if (initialFragment === 'users') navigate('users', 'users');
  else if (initialFragment === 'game') navigate('game', 'game');
  else navigate('real', 'home', 'home');

  // Keep directly edited/bookmarked hash routes in sync without handling the skip link.
  window.addEventListener('hashchange', () => {
    const fragment = location.hash.slice(1);
    if (['home', 'competitions', 'teams', 'players', 'schedule', 'leaderboards', 'standings'].includes(fragment)) {
      navigate('real', fragment, fragment === 'schedule' ? 'matches' : fragment);
    } else {
      const targets = { market: 'simulation', workspace: 'personal', admin: 'admin', users: 'users', game: 'game' };
      if (targets[fragment]) navigate(targets[fragment], fragment);
    }
  });

  els.filters.addEventListener('submit', event => {
    event.preventDefault();
    resetPlayerDetail();
    renderCompareSelection();
    $('.empty-detail p').textContent = '从球员目录选择一名球员，查看能力与特点。';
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
    await loadGameTeams();
    if (snapshotId === state.snapshotId) loadPlayers(1);
  });
  window.addEventListener('fc:open-game-player', async event => {
    const { subjectId, version } = event.detail || {};
    if (!subjectId || !version) return;
    navigate('game', 'game');
    if (state.snapshotId !== version) {
      state.snapshotId = version;
      ++state.directorySerial;
      resetPlayerDetail();
      if (![...els.snapshotSelect.options].some(option => option.value === version)) els.snapshotSelect.add(new Option('已收藏的数据日期', version));
      els.snapshotSelect.value = version; state.compared = []; state.selectedId = ''; state.playerById.clear(); state.players = []; renderCompareSelection();
      await loadGameTeams();
      if (state.snapshotId !== version) return;
      await loadPlayers(1);
    }
    if (state.snapshotId !== version) return;
    const player = state.players.find(item => identifier(item) === subjectId) || { gamePlayerId: subjectId, name: state.playerNameById.get(subjectId) || '球员' };
    await loadAttributes(player);
    els.detailContent.scrollIntoView({ behavior: 'smooth', block: 'start' });
  });
  els.refresh.addEventListener('click', () => loadPlayers(state.page));
  els.previous.addEventListener('click', () => { if (state.page > 1) loadPlayers(state.page - 1); });
  els.next.addEventListener('click', () => loadPlayers(state.page + 1));
  els.compareButton.addEventListener('click', comparePlayers);
  $('#attribute-search').addEventListener('input', event => { state.attributeFilter = event.target.value || ''; renderAttributes(state.attributes); });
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
