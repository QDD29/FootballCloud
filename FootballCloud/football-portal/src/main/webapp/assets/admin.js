(() => {
  'use strict';
  const app = window.fcApp;
  if (!app) return;
  const $ = selector => document.querySelector(selector);
  const q = values => { const p = new URLSearchParams(); Object.entries(values).forEach(([k, v]) => { if (v !== undefined && v !== null && v !== '') p.set(k, v); }); return p.toString(); };
  const items = data => Array.isArray(data) ? data : data && Array.isArray(data.items) ? data.items : [];
  const d = (v, fallback = '未提供') => v === undefined || v === null || v === '' ? fallback : String(v);
  const randomKey = () => crypto.randomUUID ? crypto.randomUUID() : `fc-${Date.now()}-${Math.random().toString(16).slice(2)}`;
  const state = { user: null, release: null, batches: [], selectedBatch: null, releases: [], match: null, realSeasonId: null, playerSearchTimer: null };
  const batchLabels = { VALIDATING: '校验中', IMPORTING: '导入中', REVIEW_REQUIRED: '待审查', READY: '待发布', PUBLISHED: '已发布', FAILED: '失败' };
  function importMessage(batch, repeated = false) {
    const lead = `批次 ${d(batch.id)}（版本 ${d(batch.dataVersion)}）`;
    if (batch.status === 'PUBLISHED') return `${lead}已发布${repeated ? '；相同包哈希复用了既有批次。' : '。'}`;
    if (batch.status === 'REVIEW_REQUIRED') return `${lead}已导入，需完成冲突审查后发布。`;
    if (batch.status === 'READY') return `${lead}已完成导入，等待发布。`;
    if (batch.status === 'FAILED') return `${lead}处理失败：${d(batch.errorMessage, '请检查批次记录与服务日志')}。可勾选“重新处理”创建新批次；旧批次保持隔离。`;
    return `${lead}${d(batchLabels[batch.status], batch.status)}；请刷新批次查看最终结果。`;
  }
  function status(id, message, error = false) { const node = $(id); node.textContent = message; node.classList.toggle('error', Boolean(error)); node.setAttribute('aria-live', error ? 'assertive' : 'polite'); }
  function addRow(root, title, subtitle, actions = []) {
    const row = document.createElement('div'); row.className = 'personal-entry'; const info = document.createElement('div');
    const strong = document.createElement('strong'); strong.textContent = title; const small = document.createElement('small'); small.textContent = subtitle; info.append(strong, small); row.append(info);
    const controls = document.createElement('div'); controls.className = 'personal-actions'; actions.forEach(action => controls.append(action)); if (actions.length) row.append(controls); root.append(row); return row;
  }
  function button(label, action, css = 'small-action') { const b = document.createElement('button'); b.type = 'button'; b.className = css; b.textContent = label; b.addEventListener('click', action); return b; }
  async function refreshImports() {
    const node = $('#admin-imports'); node.textContent = '正在读取导入批次…';
    try {
      const response = await app.request('/admin/imports'); state.batches = items(response.data); node.replaceChildren();
      state.batches.forEach(batch => {
        const actions = [];
        if (batch.status === 'REVIEW_REQUIRED' || batch.status === 'READY') actions.push(button('查看审查项', () => { state.selectedBatch = batch.id; loadConflicts(); }));
        if (batch.status === 'IMPORTING' || batch.status === 'VALIDATING') actions.unshift(button('刷新状态', refreshImports));
        if (batch.status === 'FAILED') actions.push(button('重新处理此包', async () => {
          try { const result = await app.request('/admin/imports', { method: 'POST', body: JSON.stringify({ artifactId: batch.artifactId, reprocess: true }) }); status('#admin-artifact-status', importMessage(result.data)); await refreshImports(); }
          catch (error) { status('#admin-artifact-status', app.failureMessage(error), true); }
        }));
        if (batch.status === 'READY') actions.push(button('发布此版本', async () => {
          try { const r = await app.request('/admin/publications', { method: 'POST', body: JSON.stringify({ batchId: batch.id }) }); status('#admin-artifact-status', `已发布 ${d(r.data && r.data.publicationId)}（${d(r.data && r.data.type)}）。`); await refreshImports(); await refreshReleases(); }
          catch (error) { status('#admin-artifact-status', app.failureMessage(error), true); }
        }));
        addRow(node, `${d(batch.type)} · ${d(batchLabels[batch.status], batch.status)}`, `${d(batch.id)} · 版本 ${d(batch.dataVersion)} · ${d(batch.parserVersion)}/${d(batch.ruleVersion)}${batch.errorMessage ? ' · ' + batch.errorMessage : ''}`, actions);
      });
      if (!state.batches.length) node.textContent = '暂无导入批次。';
      prepareReleaseForm();
    } catch (error) { node.textContent = app.failureMessage(error); }
  }
  async function loadConflicts() {
    const node = $('#admin-conflicts'); if (!state.selectedBatch) { node.textContent = '请从左侧批次选择审查对象。'; return; }
    node.textContent = '正在读取审查项…';
    try {
      const response = await app.request(`/admin/conflicts?${q({ batchId: state.selectedBatch })}`); const conflicts = items(response.data); node.replaceChildren();
      conflicts.forEach(issue => {
        const actions = [];
        if (issue.status !== 'RESOLVED') actions.push(button('填写原因并解决', async () => {
          const reason = await app.prompt('审查结论 / 处理原因'); if (reason === null || !reason.trim()) return;
          try { await app.request(`/admin/conflicts/${encodeURIComponent(issue.id)}/resolve`, { method: 'POST', body: JSON.stringify({ reason: reason.trim(), expectedVersion: issue.version }) }); await loadConflicts(); await refreshImports(); }
          catch (error) { status('#admin-artifact-status', app.failureMessage(error), true); }
        }));
        addRow(node, `${d(issue.code)} · ${d(issue.status)}`, `${d(issue.detail)} · 证据 ${d(issue.evidence)}`, actions);
      });
      if (!conflicts.length) node.textContent = '此批次没有待审查冲突。';
    } catch (error) { node.textContent = app.failureMessage(error); }
  }
  async function createArtifact(event) {
    event.preventDefault(); const form = $('#admin-artifact-form'); const data = new FormData(form); const type = String(data.get('type')); const mode = String(data.get('sourceMode'));
    status('#admin-artifact-status', '正在登记资料包…');
    try {
      let artifact;
      if (mode === 'UPLOAD') {
        const file = data.get('file'); if (!(file instanceof File) || !file.size) throw new Error('请选择 ZIP 文件。');
        const upload = new FormData(); upload.set('type', type); upload.set('file', file);
        const result = await app.request('/admin/artifacts', { method: 'POST', body: upload }); artifact = result.data;
      } else {
        const result = await app.request('/admin/artifacts', { method: 'POST', body: JSON.stringify({ type, source: mode }) }); artifact = result.data;
      }
      const imported = await app.request('/admin/imports', { method: 'POST', body: JSON.stringify({ artifactId: artifact.artifactId || artifact.id, reprocess: data.get('reprocess') === 'on' }) });
      status('#admin-artifact-status', `资料包 ${d(artifact.artifactId || artifact.id)}（SHA-256 ${d(artifact.packageHash)}）已登记；${importMessage(imported.data || {})}`);
      await refreshImports();
    } catch (error) { status('#admin-artifact-status', error.message || app.failureMessage(error), true); }
  }
  function syncArtifactSource() {
    const form = $('#admin-artifact-form'), type = form.querySelector('[name="type"]').value, source = form.querySelector('[name="sourceMode"]');
    for (const option of source.options) {
      option.disabled = option.value === 'BUNDLED_REAL' && type !== 'REAL' || option.value === 'BUNDLED_GAME' && type !== 'GAME';
      option.hidden = option.disabled;
    }
    if (source.selectedOptions[0] && source.selectedOptions[0].disabled) source.value = type === 'REAL' ? 'BUNDLED_REAL' : type === 'GAME' ? 'BUNDLED_GAME' : 'UPLOAD';
    const file = $('.admin-upload-field'); file.hidden = source.value !== 'UPLOAD'; file.querySelector('input').required = !file.hidden;
  }
  function prepareReleaseForm() {
    const form=$('#admin-release-form'); if(!form)return;
    const real=state.batches.find(batch=>batch.type==='REAL'&&batch.status==='PUBLISHED'),game=state.batches.find(batch=>batch.type==='GAME'&&batch.status==='PUBLISHED');
    const active=state.release||app.getRelease()||{},defaults=state.releaseDefaults||(state.releaseDefaults={});
    for(const [name,value] of [['realPublicationId',active.realPublicationId||real?.dataVersion],['catalogPublicationId',active.catalogPublicationId||real?.dataVersion],['gameSnapshotId',active.gameSnapshotId||game?.dataVersion]]){const input=form.querySelector('[name="'+name+'"]');if(input&&value&&(!input.value||input.value===defaults[name])){input.value=value;defaults[name]=value;}}
    let hint=$('#admin-release-hint');if(!hint){hint=document.createElement('p');hint.id='admin-release-hint';hint.className='admin-release-hint';hint.setAttribute('role','status');form.before(hint);}
    hint.textContent=(state.release||app.getRelease())?.releaseId?'公开页面使用当前已激活清单。切换数据需创建清单并激活。':real||game?'数据版本已发布；请创建并激活下方清单，公开页面才会显示数据。':'先导入并发布数据版本，再创建清单并激活。';
  }
  async function refreshReleases() {
    const node = $('#admin-releases'); node.textContent = '正在读取发布清单…';
    try {
      const response = await app.request('/admin/releases'); state.releases = items(response.data); node.replaceChildren();
      state.releases.forEach(release => {
        const current = state.release && state.release.releaseId === release.releaseId;
        const actions = [];
        if (!current) actions.push(button('激活', async () => {
          const active = state.release || {};
          if (!(await app.confirm(`将活动数据版本切换为 ${release.releaseId}？`))) return;
          try {
            await app.request(`/admin/releases/${encodeURIComponent(release.releaseId)}/activate`, { method: 'POST', body: JSON.stringify({ expectedVersion: active.version || 0, idempotencyKey: randomKey() }) });
            try { state.release = await app.refreshRelease(); }
            catch (error) { status('#admin-release-status', `激活请求已提交，但活动版本刷新失败：${app.failureMessage(error)}`, true); return; }
            status('#admin-release-status', `发布清单已激活：${release.releaseId}`);
            await refreshReleases();
          } catch (error) { status('#admin-release-status', app.failureMessage(error), true); }
        }));
        addRow(node, `${d(release.releaseId)}${current ? ' · 活动' : ''}`, `赛事 ${d(release.realPublicationId)} · 目录 ${d(release.catalogPublicationId)} · FC ${d(release.gameSnapshotId)} · 映射 ${d(release.identityMappingVersion)}`, actions);
      });
      if (!state.releases.length) node.textContent = '尚无发布清单。';
      prepareReleaseForm();
    } catch (error) { node.textContent = app.failureMessage(error); }
  }
  async function createRelease(event) {
    event.preventDefault(); const data = new FormData($('#admin-release-form')); const body = {};
    ['realPublicationId', 'catalogPublicationId', 'gameSnapshotId', 'identityMappingVersion'].forEach(key => { const value = String(data.get(key) || '').trim(); if (value) body[key] = value; });
    try { const response = await app.request('/admin/releases', { method: 'POST', body: JSON.stringify(body) }); status('#admin-release-status', `已创建清单 ${response.data && response.data.releaseId}；请在下方点击“激活”，公开页面才会切换数据。`); await refreshReleases(); }
    catch (error) { status('#admin-release-status', app.failureMessage(error), true); }
  }
  async function initMatchSelectors() {
    const release = state.release || app.getRelease() || {};
    const snapResponse = await app.request('/game/snapshots?product=FC26'); const snaps = items(snapResponse.data); const snapshotSelect = $('#admin-game-snapshot'); snapshotSelect.replaceChildren();
    snaps.forEach(snap => snapshotSelect.add(new Option(`${d(snap.gameDate)} · ${d(snap.snapshotId)}`, snap.snapshotId)));
    if (release.gameSnapshotId) snapshotSelect.value = release.gameSnapshotId;
    await loadMatchPlayers();
    snapshotSelect.onchange = loadMatchPlayers;
  }
  async function loadMatchPlayers() {
    const snapshotId = $('#admin-game-snapshot').value; if (!snapshotId) return;
    const gameKeyword = $('#admin-game-player-search').value.trim(), realKeyword = $('#admin-real-player-search').value.trim();
    const response = await app.request(`/game/players?${q({ snapshotId, keyword: gameKeyword, page: 1, pageSize: 100 })}`); const gamePlayers = items(response.data); const gameSelect = $('#admin-game-player'); gameSelect.replaceChildren();
    gamePlayers.forEach(player => gameSelect.add(new Option(`${d(player.name)} · ${player.gamePlayerId}`, player.gamePlayerId)));
    const realSelect = $('#admin-real-player'); realSelect.replaceChildren();
    if (!state.realSeasonId) {
      const realResponse = await app.request('/competitions?page=1&pageSize=100'); const competitions = items(realResponse.data); const competition = competitions.find(item => item.id === 'REAL:PL:COMP:PL') || competitions.find(item => /premier|英超/i.test(item.name || ''));
      if (!competition) { realSelect.add(new Option('没有已发布英超赛事', '')); return; }
      const seasons = await app.request(`/seasons?${q({ competitionId: competition.id, page: 1, pageSize: 100 })}`); const season = items(seasons.data)[0];
      if (!season) { realSelect.add(new Option('没有已发布英超赛季', '')); return; }
      state.realSeasonId = season.id;
    }
    const players = await app.request(`/players?${q({ seasonId: state.realSeasonId, keyword: realKeyword, page: 1, pageSize: 100 })}`);
    items(players.data).forEach(player => realSelect.add(new Option(`${d(player.name)} · ${player.id}`, player.id)));
  }
  async function createIdentityMatch(event) {
    event.preventDefault(); const data = new FormData($('#admin-match-form'));
    const mappingVersion = String(data.get('mappingVersion') || '').trim(); const evidence = String(data.get('evidence') || '').trim();
    if (!mappingVersion || !evidence) { status('#admin-match-status', '请输入新的草稿映射版本和可核对的手工证据。', true); return; }
    if (state.releases.some(release => release.identityMappingVersion === mappingVersion)) { status('#admin-match-status', '该映射版本已被发布清单冻结，请输入新的草稿版本。', true); return; }
    try {
      const created = await app.request('/admin/game/identity-matches', { method: 'POST', body: JSON.stringify({ gamePlayerId: data.get('gamePlayerId'), realPlayerId: data.get('realPlayerId'), mappingVersion, evidence }) });
      const match = created.data; state.match = match; renderMatch(match); $('#admin-match-version-filter').value = mappingVersion; status('#admin-match-status', `候选匹配已创建：${match.id} · ${match.status} · 草稿 ${match.mappingVersion} · 记录版本 ${match.version}`); await loadIdentityMatches();
    } catch (error) { status('#admin-match-status', app.failureMessage(error), true); }
  }
  function renderMatch(match) {
    const node = $('#admin-match-review'); node.replaceChildren();
    const actions = [];
    if (match.status === 'CANDIDATE') {
      actions.push(button('确认匹配', () => reviewMatch(match, 'confirm')));
      actions.push(button('拒绝', () => reviewMatch(match, 'reject'), 'small-action danger'));
    } else if (match.status === 'CONFIRMED') actions.push(button('撤销确认', () => reviewMatch(match, 'revoke'), 'small-action danger'));
    addRow(node, `匹配 ${match.id} · ${match.status}`, `${match.gamePlayerId} ↔ ${match.realPlayerId} · ${d(match.evidence)} · 映射 ${d(match.mappingVersion)} · 记录 v${match.version}`, actions);
  }
  async function loadIdentityMatches() {
    const root = $('#admin-match-queue'); root.textContent = '正在读取匹配队列…';
    try {
      const mappingVersion = $('#admin-match-version-filter').value.trim();
      const response = await app.request(`/admin/game/identity-matches?${q({ status: $('#admin-match-status-filter').value, mappingVersion })}`);
      const matches = items(response.data).filter(match => !mappingVersion || match.mappingVersion === mappingVersion); root.replaceChildren();
      matches.forEach(match => {
        const actions = [];
        if (match.status === 'CANDIDATE') { actions.push(button('确认', () => reviewMatch(match, 'confirm'))); actions.push(button('拒绝', () => reviewMatch(match, 'reject'), 'small-action danger')); }
        if (match.status === 'CONFIRMED') actions.push(button('撤销', () => reviewMatch(match, 'revoke'), 'small-action danger'));
        addRow(root, `${d(match.gamePlayerName, match.gamePlayerId)} · ${match.status}`, `${match.gamePlayerId} ↔ ${match.realPlayerId} · ${d(match.evidence)} · ${d(match.mappingVersion)} · v${match.version}`, actions);
      });
      if (!matches.length) root.textContent = mappingVersion ? '当前版本没有符合条件的身份匹配；接口最多返回 100 条。' : '没有符合条件的身份匹配。';
    } catch (error) { root.textContent = app.failureMessage(error); }
  }
  async function reviewMatch(match, action) {
    const message = action === 'confirm' ? '确认依据（人工核对证据）' : '审核原因'; const value = await app.prompt(message); if (value === null || !value.trim()) return;
    const release = state.release || app.getRelease() || {}; const params = action === 'confirm' ? `?${q({ catalogPublicationId: release.catalogPublicationId })}` : '';
    try { const result = await app.request(`/admin/game/identity-matches/${match.id}/${action}${params}`, { method: 'POST', body: JSON.stringify({ expectedVersion: match.version, ...(action === 'confirm' ? { evidence: value.trim() } : { reason: value.trim() }) }) }); state.match = result.data; renderMatch(result.data); status('#admin-match-status', `审核结果：${result.data.status}`); await loadIdentityMatches(); }
    catch (error) { status('#admin-match-status', app.failureMessage(error), true); }
  }
  async function loadUsers() {
    const node = $('#users-list'); node.textContent = '正在读取账号…';
    try {
      const response = await app.request('/admin/users'); const users = items(response.data); node.replaceChildren();
      users.forEach(user => {
        const role = document.createElement('select'); role.setAttribute('aria-label', `${user.username}的账号角色`); ['USER', 'MAINTAINER', 'ADMIN'].forEach(value => role.add(new Option(({ USER: '普通用户', MAINTAINER: '数据维护员', ADMIN: '管理员' })[value], value))); role.value = user.role;
        const saveRole = button('保存角色', async () => updateUser(user, { role: role.value }));
        const toggle = button(user.active ? '停用账号' : '启用账号', async () => updateUser(user, { active: !user.active }));
        addRow(node, `${user.username} · ${user.active ? '启用' : '停用'}${user.mustChangePassword ? ' · 首登改密' : ''}`, `${user.id} · 工作空间 ${d(user.workspaceId)} · v${user.version}`, [role, saveRole, toggle]);
      });
      if (!users.length) node.textContent = '暂无账号。';
    } catch (error) { node.textContent = app.failureMessage(error); }
  }
  async function updateUser(user, patch) {
    try { await app.request(`/admin/users/${encodeURIComponent(user.id)}`, { method: 'PUT', body: JSON.stringify({ ...patch, expectedVersion: user.version }) }); status('#users-status', `账号 ${user.username} 已更新。`); await loadUsers(); }
    catch (error) { status('#users-status', app.failureMessage(error), true); }
  }
  async function createUser(event) {
    event.preventDefault(); const data = new FormData($('#users-create-form'));
    try { const response = await app.request('/admin/users', { method: 'POST', body: JSON.stringify({ username: data.get('username'), password: data.get('password'), role: data.get('role') }) }); $('#users-create-form').reset(); status('#users-status', `账号 ${response.data && response.data.username} 已创建；用户首次登录需要修改密码。`); await loadUsers(); }
    catch (error) { status('#users-status', app.failureMessage(error), true); }
  }
  async function changePassword(event) {
    event.preventDefault(); const data = new FormData($('#password-form'));
    try { await app.request('/me/password', { method: 'POST', body: JSON.stringify({ currentPassword: data.get('currentPassword'), newPassword: data.get('newPassword') }) }); status('#password-status', '密码已修改，当前会话已结束，请重新登录。'); await app.refreshSession(); }
    catch (error) { status('#password-status', app.failureMessage(error), true); }
  }
  function onSession(event) {
    state.user = event.detail && event.detail.user;
    const role = state.user && state.user.role; $('[data-nav="admin"]').hidden = role !== 'ADMIN' && role !== 'MAINTAINER'; $('[data-nav="users"]').hidden = role !== 'ADMIN';
    const roleLabel = ({ USER: '普通用户', MAINTAINER: '数据维护员', ADMIN: '管理员' })[role] || role || '未登录';
    ['admin', 'users'].forEach(view => {
      const root = $(`#${view}-view`); let note = root.querySelector('.workspace-access-note');
      if (!note) { note = document.createElement('p'); note.className = 'workspace-access-note'; note.setAttribute('role', 'status'); root.querySelector('.page-heading').after(note); }
      const allowed = view === 'admin' ? role === 'ADMIN' || role === 'MAINTAINER' : role === 'ADMIN';
      note.textContent = state.user ? `当前账户：${state.user.username} · ${roleLabel}。${allowed ? '可使用本页管理功能。' : view === 'users' ? '账号管理需要管理员权限；可在下方修改自己的密码。' : '数据管理需要维护员或管理员权限。'}` : '请先在模拟市场登录，再使用账户功能。';
    });
    if (role === 'ADMIN' || role === 'MAINTAINER') { refreshImports(); refreshReleases(); initMatchSelectors().catch(error => status('#admin-match-status', app.failureMessage(error), true)); loadIdentityMatches(); }
    if (role === 'ADMIN') loadUsers();
  }
  window.addEventListener('fc:session', onSession);
  window.addEventListener('fc:release', event => {
    if (!state.release || !event.detail || state.release.realPublicationId !== event.detail.realPublicationId) state.realSeasonId = null;
    state.release = event.detail; prepareReleaseForm();
  });
  $('#admin-artifact-form').addEventListener('submit', createArtifact); $('#admin-release-form').addEventListener('submit', createRelease); $('#admin-match-form').addEventListener('submit', createIdentityMatch);
  $('#admin-artifact-form [name="sourceMode"]').addEventListener('change', syncArtifactSource);
  $('#admin-artifact-form [name="type"]').addEventListener('change', syncArtifactSource);
  syncArtifactSource();
  $('#admin-refresh-imports').addEventListener('click', refreshImports); $('#admin-load-conflicts').addEventListener('click', loadConflicts); $('#admin-refresh-releases').addEventListener('click', refreshReleases);
  $('#users-refresh').addEventListener('click', loadUsers); $('#users-create-form').addEventListener('submit', createUser); $('#password-form').addEventListener('submit', changePassword);
  $('#admin-load-matches').addEventListener('click', loadIdentityMatches); $('#admin-match-status-filter').addEventListener('change', loadIdentityMatches);
  $('#admin-match-version-filter').addEventListener('change', loadIdentityMatches);
  $('#admin-new-match-version').addEventListener('click', () => {
    const version = `draft-${randomKey()}`; $('#admin-match-version').value = version; $('#admin-match-version-filter').value = version;
    status('#admin-match-status', `新草稿版本 ${version} 仅存在于表单；创建候选后才会写入审核记录。`);
  });
  ['#admin-game-player-search', '#admin-real-player-search'].forEach(selector => $(selector).addEventListener('input', () => {
    clearTimeout(state.playerSearchTimer);
    state.playerSearchTimer = setTimeout(() => loadMatchPlayers().catch(error => status('#admin-match-status', app.failureMessage(error), true)), 250);
  }));
  onSession({ detail: app.getSession() });
  state.release = app.getRelease();
})();
