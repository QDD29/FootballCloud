(() => {
  'use strict';
  const app = window.fcApp;
  const host = document.querySelector('#personal-view');
  if (!app || !host) return;
  const panel = document.createElement('section');
  panel.id = 'training-panel';
  panel.className = 'panel training-panel';
  panel.hidden = true;
  panel.innerHTML = `<div class="panel-heading"><div><span class="section-kicker">当前模拟存档</span><h2 id="training-title">球员训练</h2></div><button id="training-close" type="button" class="quiet-button">关闭</button></div>
    <div id="training-status" class="directory-status" role="status"></div>
    <div class="training-grid"><label class="filter-field"><span>选择球员</span><select id="training-player"></select></label><label class="filter-field"><span>训练方向</span><select id="training-direction"><option value="SHOOTING">射门</option><option value="PASSING">传球</option><option value="FITNESS">体能与速度</option><option value="DEFENDING">防守</option><option value="GOALKEEPING">门将</option></select></label><label class="filter-field"><span>训练时长</span><select id="training-tier"><option value="SHORT">短期 · 1 天 · 每项 +1</option><option value="MEDIUM">中期 · 3 天 · 每项 +2</option><option value="LONG">长期 · 7 天 · 每项 +3</option></select></label></div>
    <div class="training-columns"><div><h3>近期表现与推荐</h3><div id="training-recommendations" class="training-note"></div><h3>预览 · 模拟能力</h3><div id="training-preview" class="training-note"></div><button id="training-start" type="button" class="primary-button" disabled>开始训练</button></div><div><h3>训练进度</h3><div id="training-history" class="training-note"></div></div></div>`;
  host.append(panel);
  const el = id => panel.querySelector(`#training-${id}`);
  const labels = { SHOOTING: '射门', PASSING: '传球', FITNESS: '体能与速度', DEFENDING: '防守', GOALKEEPING: '门将' };
  const state = { userId: null, saveId: null, generation: 0, busy: false, preview: null, history: [], timer: null };
  const path = suffix => `/me/lineup-saves/${encodeURIComponent(state.saveId)}/training${suffix}`;
  const current = generation => generation === state.generation && state.saveId && app.getSession().user && app.getSession().user.id === state.userId;
  const setStatus = (message, error = false) => { el('status').textContent = message; el('status').classList.toggle('error', error); };
  const key = () => window.crypto && window.crypto.randomUUID ? window.crypto.randomUUID() : `training-${Date.now()}-${Math.random().toString(36).slice(2)}`;
  const request = (suffix, options) => app.request(path(suffix), options);
  function clear() {
    state.generation++; state.saveId = null; state.preview = null; state.history = []; state.busy = false;
    if (state.timer) clearInterval(state.timer);
    state.timer = null; panel.hidden = true; el('start').disabled = true;
  }
  function line(target, title, detail) {
    const row = document.createElement('div'); row.className = 'training-row';
    const name = document.createElement('strong'); name.textContent = title;
    const value = document.createElement('span'); value.textContent = detail;
    row.append(name, value); target.append(row);
  }
  const date = millis => new Date(millis).toLocaleString('zh-CN');
  function renderHistory() {
    const target = el('history'); target.replaceChildren();
    if (!state.history.length) { target.textContent = '尚无训练记录。'; return; }
    state.history.forEach(item => {
      const remaining = Math.max(0, item.finishesAt - Date.now());
      const status = item.status === 'ACTIVE' ? remaining ? `进行中 · 剩余 ${Math.ceil(remaining / 3600000)} 小时` : '已到期，可完成' : item.status === 'COMPLETED' ? '已完成' : '已中断';
      const row = document.createElement('div'); row.className = 'training-history-item';
      line(row, `${labels[item.direction] || item.direction} · ${item.tier}`, status);
      line(row, '预计结束', date(item.finishesAt));
      if (item.status === 'ACTIVE') {
        const button = document.createElement('button'); button.type = 'button'; button.className = 'small-action'; button.textContent = '完成训练'; button.disabled = state.busy || remaining > 0;
        button.addEventListener('click', () => complete(item)); row.append(button);
      }
      target.append(row);
    });
  }
  async function loadHistory(generation) {
    const playerId = el('player').value;
    if (!playerId) return;
    const result = await request(`?playerId=${encodeURIComponent(playerId)}`);
    if (!current(generation) || el('player').value !== playerId) return;
    state.history = result.data || []; renderHistory();
  }
  async function refresh() {
    const generation = ++state.generation, playerId = el('player').value;
    state.preview = null; el('start').disabled = true;
    el('preview').textContent = '正在计算预览…'; el('recommendations').textContent = '正在读取近期表现…';
    if (!playerId) { el('preview').textContent = '当前球队没有球员。'; el('recommendations').textContent = ''; el('history').textContent = ''; return; }
    const suffix = `/players/${encodeURIComponent(playerId)}`;
    const previewUrl = `/preview?playerId=${encodeURIComponent(playerId)}&direction=${encodeURIComponent(el('direction').value)}&tier=${encodeURIComponent(el('tier').value)}`;
    const results = await Promise.allSettled([request(previewUrl), request(`${suffix}/recommendations`), request(`?playerId=${encodeURIComponent(playerId)}`)]);
    if (!current(generation) || el('player').value !== playerId) return;
    const [preview, recommendations, history] = results;
    if (preview.status === 'fulfilled') {
      state.preview = preview.value.data;
      const target = el('preview'); target.replaceChildren();
      Object.entries(state.preview.attributes || {}).forEach(([code, value]) => line(target, code, value.baselineKnown ? `${value.currentValue} → ${value.expectedValue}（+${value.plannedGain}）` : `原始值未知 · 模拟增益 +${value.plannedGain}`));
      line(target, '预计结束', date(state.preview.finishesAt));
      el('start').disabled = state.busy || (history.status === 'fulfilled' && (history.value.data || []).some(item => item.status === 'ACTIVE'));
    } else { el('preview').textContent = app.failureMessage(preview.reason); setStatus(app.failureMessage(preview.reason), true); }
    if (recommendations.status === 'fulfilled') {
      const data = recommendations.value.data || {}, target = el('recommendations'); target.replaceChildren();
      if (data.source === 'UNAVAILABLE') target.textContent = '缺少可靠的比赛或身份关联；仍可手动选择训练方向。';
      else if (!(data.recommendations || []).length) target.textContent = '最近 5 场的可靠指标不足；仍可手动选择训练方向。';
      else (data.recommendations || []).forEach(item => line(target, labels[item.direction] || item.direction, `依据 ${item.knownCount} 场已知指标`));
      if (data.matches && data.matches.length) line(target, '已确认出场', `${Math.min(5, data.matches.length)} 场`);
    } else el('recommendations').textContent = app.failureMessage(recommendations.reason);
    if (history.status === 'fulfilled') { state.history = history.value.data || []; renderHistory(); if (state.history.some(item => item.status === 'ACTIVE')) el('start').disabled = true; }
    else el('history').textContent = app.failureMessage(history.reason);
  }
  async function start() {
    if (state.busy || !state.preview || !state.saveId) return;
    const generation = state.generation, preview = state.preview;
    state.busy = true; el('start').disabled = true; setStatus('正在开始训练…');
    try {
      await request('', { method: 'POST', body: JSON.stringify({ playerId: preview.playerId, direction: preview.direction, tier: preview.tier, previewHash: preview.previewHash, idempotencyKey: key() }) });
      if (current(generation)) { setStatus('训练已开始，时间按电脑系统时钟流逝。'); await refresh(); }
    } catch (error) {
      if (current(generation)) { setStatus(app.failureMessage(error), true); await refresh(); }
    } finally { state.busy = false; if (current(state.generation)) { renderHistory(); el('start').disabled = !state.preview || state.history.some(row => row.status === 'ACTIVE'); } }
  }
  async function complete(item) {
    if (state.busy || !state.saveId || Date.now() < item.finishesAt) return;
    const generation = state.generation; state.busy = true; renderHistory(); setStatus('正在完成训练…');
    try {
      await request(`/${encodeURIComponent(item.id)}/complete`, { method: 'POST', body: JSON.stringify({ expectedVersion: item.version, idempotencyKey: key() }) });
      if (current(generation)) { setStatus('训练完成，模拟能力已提升。'); await refresh(); }
    } catch (error) {
      if (current(generation)) { setStatus(app.failureMessage(error), true); await refresh(); }
    } finally { state.busy = false; if (current(state.generation)) { renderHistory(); el('start').disabled = !state.preview || state.history.some(row => row.status === 'ACTIVE'); } }
  }
  window.addEventListener('fc:open-training', async event => {
    clear(); const user = app.getSession().user, detail = event.detail || {};
    if (!user || !detail.saveId) return;
    state.userId = user.id; state.saveId = detail.saveId; panel.hidden = false;
    el('title').textContent = `${detail.name || '当前存档'} · 球员训练`; setStatus('正在读取球队球员…');
    panel.scrollIntoView({ behavior: 'smooth', block: 'start' });
    const generation = state.generation;
    try {
      const response = await request('/players'); if (!current(generation)) return;
      const select = el('player'); select.replaceChildren();
      (response.data || []).forEach(player => { const option = document.createElement('option'); option.value = player.id; option.textContent = player.name; select.append(option); });
      setStatus('选择方向和时长，先预览再开始。'); await refresh();
    } catch (error) { if (current(generation)) setStatus(app.failureMessage(error), true); }
    if (current(generation)) state.timer = setInterval(() => { if (state.saveId && !state.busy) renderHistory(); }, 30000);
  });
  window.addEventListener('fc:session', event => { if (!event.detail || !event.detail.user || event.detail.user.id !== state.userId) clear(); });
  window.addEventListener('fc:navigate', event => { if (event.detail && event.detail.view !== 'personal') clear(); });
  el('close').addEventListener('click', clear);
  ['player', 'direction', 'tier'].forEach(name => el(name).addEventListener('change', () => { if (state.saveId) return refresh().catch(error => setStatus(app.failureMessage(error), true)); }));
  el('start').addEventListener('click', start);
})();
