// 用途：展示管理员同步设置、待审批次和发布操作。
(() => {
  'use strict';
  const app = window.fcApp;
  if (!app) return;
  const node = (tag, text, css) => { const el = document.createElement(tag); if (text != null) el.textContent = text; if (css) el.className = css; return el; };
  const button = (label, action, css = 'quiet-button') => { const el = node('button', label, css); el.type = 'button'; el.addEventListener('click', action); return el; };
  const date = value => value ? new Date(value).toLocaleString('zh-CN') : '—';
  const labels = { FETCHING: '正在同步', READY: '待发布', PUBLISHED: '已发布', FAILED: '同步失败', NO_CHANGE: '无变化', REJECTED: '已撤回' };
  const dialog = node('dialog', null, 'training-info-dialog data-sync-dialog');
  dialog.setAttribute('aria-label', '数据新鲜度');
  const heading = node('div', null, 'panel-heading'); heading.append(node('h2', '数据新鲜度'), button('关闭', () => dialog.close()));
  const summary = node('div', null, 'sync-summary'); dialog.append(heading, summary, button('刷新状态', refreshPublic)); document.body.append(dialog);
  const menu = document.querySelector('#user-menu'); menu.insertBefore(button('数据新鲜度', () => { menu.hidden=true; document.querySelector('#user-menu-toggle')?.setAttribute('aria-expanded','false'); if(!dialog.open)dialog.showModal(); refreshPublic(); }), document.querySelector('#account-action'));
  let publicSerial = 0, adminSerial = 0, snapshot = null, selectedRun = null, recordPage = 1, recordSerial = 0;
  const admin = node('section', null, 'panel sync-admin'); admin.innerHTML = `<div class="panel-heading"><div><span class="section-kicker">自动更新</span><h2>足球数据同步</h2></div><button type="button" id="sync-refresh" class="quiet-button">刷新状态</button></div><div id="sync-status" role="status"></div><div id="sync-summary" class="sync-summary"></div>
    <form id="sync-settings" class="admin-form"><label class="filter-field admin-check-field"><span>启用自动更新</span><input name="enabled" type="checkbox"></label><label class="filter-field admin-check-field"><span>校验通过自动发布</span><input name="autoPublish" type="checkbox"></label><label class="filter-field"><span>每日时间</span><input name="times" placeholder="04:00,16:00" required maxlength="100"></label><label class="filter-field"><span>时区</span><input name="timeZone" required maxlength="60"></label><label class="filter-field"><span>发布前等待（分钟）</span><input name="reviewMinutes" type="number" min="0" max="1440" required></label><button class="primary-button" type="submit">保存设置</button><button id="sync-now" class="quiet-button" type="button">立即同步</button><button id="sync-clear-overrides" class="quiet-button" type="button">恢复后续同步的来源值</button></form>
    <p class="sync-note">打开网站时后台检查更新，每15分钟最多启动一次；定时计划同时保留。来源为英超官方 FPL，人工更正和已有模拟存档版本继续保留。</p><div id="sync-runs" class="sync-runs"></div><div class="detail-controls"><button id="sync-history-prev" type="button" class="quiet-button">较新批次</button><button id="sync-history-next" type="button" class="quiet-button">更早批次</button></div>
    <section id="sync-records-panel" hidden><div class="panel-heading"><h3>查看与更正数据</h3><button type="button" id="sync-records-close" class="quiet-button">收起</button></div><form id="sync-record-query" class="admin-form"><label class="filter-field"><span>记录类型</span><select name="kind"><option value="matches">比赛</option><option value="players">球员</option><option value="performances">球员逐场数据</option></select></label><label class="filter-field"><span>球员来源编号（逐场查询）</span><input name="playerId" inputmode="numeric"></label><label class="filter-field admin-check-field"><span>查看原始来源值</span><input name="original" type="checkbox" value="true"></label><label class="filter-field"><span>搜索记录</span><input name="query"></label><button class="quiet-button" type="submit">查询</button></form><div id="sync-records"></div><div class="detail-controls"><button id="sync-prev" class="quiet-button" type="button">上一页</button><span id="sync-page"></span><button id="sync-next" class="quiet-button" type="button">下一页</button></div></section>`;
  document.querySelector('#admin-view').prepend(admin);
  const $ = id => admin.querySelector('#sync-' + id), form = $('settings');
  let historyPage = 1, pending = false;
  const isAdmin = () => ['ADMIN', 'MAINTAINER'].includes(app.getSession().user?.role);
  function status(message, error = false) { $('status').textContent = message; $('status').classList.toggle('error', error); }
  function renderSummary(host, data) {
    host.replaceChildren();
    [['数据来源', data.source], ['当前发布数据获取时间', date(data.activeFetchedAt)], ['同步状态', data.running ? '正在同步' : labels[data.lastStatus] || '空闲'], ['最近检查', date(data.lastCheckedAt)], ['最近成功获取', date(data.lastSuccessAt)], ['每日同步', data.enabled ? `${data.times}（${data.timeZone}）` : '已暂停'], ['下次检查', data.enabled ? date(data.nextRunAt) : '—']].forEach(([name, value]) => { const row = node('div', null, 'training-row'); row.append(node('strong', name), node('span', value)); host.append(row); });
    host.append(node('p', data.activeFetchedAt ? data.coverage : '当前发布不是自动同步版本，获取时间未知。', 'sync-note'));
  }
  async function refreshPublic() { const serial = ++publicSerial; summary.textContent = '正在读取…'; try { const response = await app.request('/data-status'); if (serial === publicSerial && dialog.open) renderSummary(summary, response.data); } catch (error) { if (serial === publicSerial) summary.textContent = app.failureMessage(error); } }
  async function refreshAdmin() {
    if (!isAdmin()) return; const serial = ++adminSerial;
    try {
      const response = await app.request('/admin/sync'); if (serial !== adminSerial || !isAdmin()) return; snapshot = response.data; renderSummary($('summary'), snapshot);
      for (const key of ['times', 'timeZone', 'reviewMinutes']) form.elements[key].value = snapshot[key]; for (const key of ['enabled', 'autoPublish']) form.elements[key].checked = snapshot[key];
      const runs = historyPage === 1 ? snapshot.runs : (await app.request(`/admin/sync/runs?page=${historyPage}&pageSize=10`)).data;
      if (serial !== adminSerial || !isAdmin()) return; $('runs').replaceChildren();
      for (const run of runs) {
        const row = node('div', null, 'personal-entry'), info = node('div'); info.append(node('strong', `${labels[run.status] || run.status}${run.status === 'READY' && run.held ? ' · 暂停发布' : ''}`), node('small', `${date(run.startedAt)} · ${run.message || ''}${run.status === 'FETCHING' ? ` · ${run.completedPlayers}/${run.totalPlayers || '—'} 人` : ''}${run.status === 'READY' ? ` · 计划发布 ${date(run.publishAt)}` : ''}`)); row.append(info);
        const actions = node('div', null, 'personal-actions');
        if (['READY', 'PUBLISHED', 'NO_CHANGE'].includes(run.status)) actions.append(button('查看 / 更正', () => { selectedRun = run; recordPage = 1; $('records-panel').hidden = false; loadRecords(); }));
        if (run.status === 'READY') { actions.append(button(run.held ? '恢复自动发布' : '暂停发布', () => action(run, run.held ? 'resume' : 'hold'))); actions.append(button('立即发布', () => action(run, 'publish'))); }
        if (['READY', 'FETCHING'].includes(run.status)) actions.append(button('撤回', () => action(run, 'reject')));
        row.append(actions); $('runs').append(row);
      }
      if (!runs.length) $('runs').textContent = '暂无同步批次。'; $('clear-overrides').disabled = !snapshot.overrideCount; $('history-prev').disabled = historyPage <= 1; $('history-next').disabled = runs.length < 10;
      $('now').disabled = Boolean(snapshot.running) || pending;
    } catch (error) { if (serial === adminSerial) status(app.failureMessage(error), true); }
  }
  async function action(run, name, extra = {}) {
    if (pending) return; if (['publish', 'reject'].includes(name) && !await app.confirm(name === 'publish' ? '确认发布此批次并切换公开数据？已有模拟存档保持原版本。' : '确认撤回此批次？当前公开数据保持可用。')) return;
    pending = true;
    try { const response = await app.request(`/admin/sync/runs/${encodeURIComponent(run.id)}/${name}`, { method: 'POST', body: JSON.stringify({ expectedVersion: run.version, activeVersion: snapshot.activeVersion, ...extra }) }); status('操作已完成。'); if (selectedRun?.id === run.id) selectedRun = response.data; await refreshAdmin(); if (name === 'publish') await app.refreshRelease(); }
    catch (error) { status(app.failureMessage(error), true); await refreshAdmin(); } finally { pending = false; $('now').disabled = Boolean(snapshot?.running); }
  }
  async function loadRecords() {
    if (!selectedRun) return; const serial = ++recordSerial, run = selectedRun, query = new FormData($('record-query')), params = new URLSearchParams(query); params.set('page', recordPage); params.set('pageSize', 10); $('records').textContent = '正在读取…';
    try { const response = await app.request(`/admin/sync/runs/${encodeURIComponent(run.id)}/records?${params}`); if (serial !== recordSerial || selectedRun?.id !== run.id || !isAdmin()) return; const data = response.data; selectedRun.version = data.version; $('records').replaceChildren();
      for (const row of data.items) { const box = node('details', null, 'sync-record'), title = node('summary', row.web_name || row.id?.toString() || `比赛 ${row.fixture}`), raw = node('pre', JSON.stringify(row, null, 2)); box.append(title, raw, button('更正此记录', () => editRecord(run, query.get('kind'), row, query.get('playerId')))); $('records').append(box); }
      $('page').textContent = `第 ${recordPage} 页 · ${data.total} 条`; $('prev').disabled = recordPage <= 1; $('next').disabled = recordPage * 10 >= data.total;
    } catch (error) { if (serial === recordSerial) $('records').textContent = app.failureMessage(error); }
  }
  function queryOriginal(){return $('record-query').elements.original.checked;}
  async function editRecord(run, kind, row, player) {
    const allowed = kind === 'matches' ? ['kickoff_time', 'team_h_score', 'team_a_score', 'finished', 'event'] : kind === 'players' ? ['web_name', 'first_name', 'second_name', 'element_type'] : ['minutes', 'goals_scored', 'assists', 'own_goals', 'yellow_cards', 'red_cards', 'saves', 'clean_sheets', 'starts'];
    if(queryOriginal()) { status('请先取消“查看原始来源值”，再更正当前有效数据。'); return; }
    const field = await app.prompt(`填写要更正的字段：${allowed.join('、')}`); if (!field || !allowed.includes(field)) return;
    const value = await app.prompt(`填写 ${field} 的新值；未知填写 null`, row[field] == null ? 'null' : String(row[field])); if (value === null) return;
    let parsed; try { parsed = ['web_name', 'first_name', 'second_name', 'kickoff_time'].includes(field) && value !== 'null' ? value : JSON.parse(value); } catch (_) { status('请填写有效数字、true / false 或 null。', true); return; }
    const reason = await app.prompt('填写更正原因（后续同步会保留此更正）'); if (!reason?.trim()) return;
    await action(selectedRun, 'correct', { kind, recordId: kind === 'performances' ? `${player}:${row.fixture}` : String(row.id), fields: { [field]: parsed }, reason });
    if (selectedRun) loadRecords();
  }
  form.addEventListener('submit', async event => { event.preventDefault(); if (!snapshot || pending) return; pending = true; const data = new FormData(form); try { await app.request('/admin/sync/settings', { method: 'PUT', body: JSON.stringify({ expectedVersion: snapshot.version, enabled: data.has('enabled'), autoPublish: data.has('autoPublish'), times: data.get('times'), timeZone: data.get('timeZone'), reviewMinutes: Number(data.get('reviewMinutes')) }) }); status('定时设置已保存。'); await refreshAdmin(); } catch (error) { status(app.failureMessage(error), true); } finally { pending = false; } });
  $('now').addEventListener('click', async () => { if (pending) return; pending = true; $('now').disabled = true; try { await app.request('/admin/sync/runs', { method: 'POST', body: '{}' }); status('同步已启动，可刷新查看进度。'); await refreshAdmin(); } catch (error) { status(app.failureMessage(error), true); } finally { pending = false; } });
  $('clear-overrides').addEventListener('click', async () => { if(!snapshot||pending)return; const reason=await app.prompt('填写恢复来源值的原因；只影响下一次同步，不改现有发布。');if(!reason?.trim())return;pending=true;try{await app.request('/admin/sync/overrides/clear',{method:'POST',body:JSON.stringify({expectedVersion:snapshot.version,reason})});status('人工覆盖已清除，下次同步将使用来源值。');await refreshAdmin();}catch(error){status(app.failureMessage(error),true);}finally{pending=false;} });
  $('refresh').addEventListener('click', refreshAdmin); $('record-query').addEventListener('submit', event => { event.preventDefault(); recordPage = 1; loadRecords(); });
  $('records-close').addEventListener('click', () => { ++recordSerial; selectedRun = null; $('records-panel').hidden = true; });
  $('prev').addEventListener('click', () => { if (recordPage > 1) { recordPage--; loadRecords(); } }); $('next').addEventListener('click', () => { recordPage++; loadRecords(); });
  $('history-prev').addEventListener('click', () => { if (historyPage > 1) { historyPage--; refreshAdmin(); } }); $('history-next').addEventListener('click', () => { historyPage++; refreshAdmin(); });
  window.addEventListener('fc:navigate', event => { if (event.detail?.view === 'admin') refreshAdmin(); });
  window.addEventListener('fc:session', () => { ++adminSerial; ++recordSerial; selectedRun = null; snapshot = null; historyPage = 1; $('records-panel').hidden = true; $('runs').replaceChildren(); $('summary').replaceChildren(); status(''); if (isAdmin() && !document.querySelector('#admin-view').hidden) refreshAdmin(); });
  if (!document.querySelector('#admin-view').hidden) refreshAdmin();
})();
