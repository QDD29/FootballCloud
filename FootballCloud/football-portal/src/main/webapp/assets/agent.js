/* User-scoped, resumable trade assistant. Untrusted model/source text is rendered as text only. */
(() => {
 'use strict';
 const app = window.fcApp; if (!app) return;
 const el = (tag, text, cls) => { const n = document.createElement(tag); if (text != null) n.textContent = text; if (cls) n.className = cls; return n; };
 const button = (text, fn, cls) => { const b = el('button', text, cls); b.type = 'button'; b.addEventListener('click', () => attempt(fn)); return b; };
 const uid = () => crypto.randomUUID();
 const state = { run: null, settings: null, saves: [], busy: false, generation: 0, selected: '', userId: null, needsSync: false, pendingCreate: null, pendingMessage: null, switchToken: null, localCommands: 0, peerDirty: false, identityEpoch: 0, sessionRevision: null };
 const followup = { view: false, data: null, detail: null, filters: { targetKind: 'ALL', status: 'ALL', dueStatus: 'ALL', playerId: '' }, page: 1, revision: 0, loading: false, pending: null, pendingRoute: null, preparing: false, drafts: new Map() };
 const pendingApprovals = new Set();
 const channel = typeof window.BroadcastChannel === 'function' ? new window.BroadcastChannel('footballcloud-agent-sync-v1') : null;
 let peerReading = false, retryTimer = null;
 const labels = { WAITING_INPUT: '等待你的回复', READY: '准备继续', RUNNING: '正在处理', WAITING_CONFIRMATION: '等待最终确认', PAUSED: '已暂停', MANUAL: '已手动接管', ERROR: '模型请求已停止', COMPLETED: '已完成' };
 const actionLabels = { settle: '确认成交', return: '确认归还', buyout: '确认买断', pay_obligation: '确认支付分期', settle_clause: '确认结算条款', exercise_clause: '确认申请行使权利' };
 const toolLabels = { trade_read: '读取项目数据', trade_explain:'按项目数据解释交易', verified_scouting_read:'发布前复核选人数据', scouting_reply:'按项目数据解释或澄清', set_requirements: '整理需求与授权', prepare_trade: '推进报价与谈判', request_confirmation: '生成最终确认', restored_confirmation: '恢复时核对并更新确认', recovered_manual_completion: '核实手动完成记录', recovered_concurrent_completion: '核实其他会话完成记录', web_search: '检索外部资料', web_fetch: '核实来源原文', provider_request: '模型请求' };
 const root = el('aside', null, 'fc-agent'); root.hidden = true; root.setAttribute('aria-label', '交易 Agent');
 toolLabels.clarify_trade='核对并询问缺失或冲突条件'; toolLabels.clarification_gate='拦截无依据的重复澄清';
 const conditionLabels={operation:'交易方向',maxCashCommitment:'总现金支出上限',maxAnnualSalary:'完整年薪上限',minIncome:'最低收入',contractYears:'合同年限',signingFee:'签字费',agentFee:'经纪费',squadRole:'队内定位',allowInstallments:'是否分期',allowClauses:'是否附加条款',allowedOutgoingPlayerIds:'允许送出的球员',outgoingContracts:'送出球员的新合同',counterpartyClubId:'接收球队',loanEndAt:'租借截止时间',borrowerSalarySharePercent:'工资承担比例'};
 toolLabels.purchase_right_selected='绑定已申请购买权的球员'; toolLabels.recruitment_select='绑定已选球员'; toolLabels.candidate_selected='保存用户选定球员';
 const launcher = button('交易 Agent', open, 'fc-agent-launch');
 const header = el('header'); header.append(el('h2', '交易 Agent'), button('模型设置', showSettings), button('关闭', close));
 const scope = el('div', null, 'agent-scope');
 const saveLabel = el('label', '当前阵容存档'); const saveSelect = el('select'); saveSelect.setAttribute('aria-label', 'Agent 当前存档'); saveLabel.append(saveSelect);
 const historyRow = el('div', null, 'agent-row'); const historySelect = el('select'); historySelect.setAttribute('aria-label', '历史对话'); const newConversation = button('新对话', createRun); historyRow.append(historySelect, newConversation);
 const status = el('div', '先选择存档，再告诉我你的交易需求。', 'agent-state'); scope.append(saveLabel, historyRow, status);
 const taskNav = el('div', null, 'agent-controls'); const chatTab=button('对话',()=>switchTasks(false)), taskTab=button('后续事项',()=>switchTasks(true));taskNav.append(chatTab,taskTab);scope.append(taskNav);
 const taskPane=el('div',null,'agent-tasks');taskPane.hidden=true;
 const messages = el('div', null, 'agent-messages'); messages.setAttribute('aria-live', 'polite'); messages.setAttribute('aria-relevant', 'additions');
 const errorBox = el('div', null, 'agent-error'); errorBox.hidden = true; errorBox.setAttribute('role', 'alert');
 const composer = el('form', null, 'agent-composer'); const input = el('textarea'); input.placeholder = '例如：帮我找一名适合球队的年轻中场，先看看有什么选择。'; input.maxLength = 1000; input.setAttribute('aria-label', '向交易 Agent 描述需求');
 const controls = el('div', null, 'agent-controls'); const send = el('button', '发送', 'primary'); send.type = 'submit';
 const reconnect = button('恢复连接', recover); reconnect.hidden = true;
 const pause = button('暂停', () => control('pause')); const resume = button('继续', continueRun); const takeover = button('手动接管', async () => { const selected = state.selected, id = state.run && state.run.id; if (state.run) await control('takeover'); if (selected === state.selected && (!id || state.run && state.run.id === id)) openManual(); });
 controls.append(send, pause, resume, takeover, reconnect); composer.append(input, controls, el('p', '按授权条件推进，最终执行前确认一次。关闭面板会暂停任务。', 'agent-hint'));
 const settingsPane = el('form', null, 'agent-settings'); settingsPane.hidden = true;
 root.append(header, scope, messages, taskPane, errorBox, composer, settingsPane); document.body.append(launcher, root);
 function passwordRequired() { const user=app.getSession().user;return Boolean(user&&user.mustChangePassword); }
 function passwordError() { return Object.assign(new Error('当前账号须先修改初始密码，重新登录后再配置模型和使用交易 Agent。'),{status:403,code:'PASSWORD_CHANGE_REQUIRED'}); }
 function openPasswordChange() { invalidateView();root.hidden=true;launcher.hidden=false;app.navigate('users','users');const form=document.querySelector&&document.querySelector('#password-form');if(form&&form.scrollIntoView)form.scrollIntoView({block:'start'}); }
 function showPasswordRequirement() { settingsPane.hidden=scope.hidden=composer.hidden=taskPane.hidden=true;messages.hidden=false;errorBox.hidden=true;messages.replaceChildren(el('h3','请先修改初始密码'),el('p','当前账号仍使用初始密码。请先修改密码并重新登录，再测试、保存模型配置或推进交易。','agent-hint'),button('前往修改密码',openPasswordChange,'primary')); }
 async function api(path, method = 'GET', body) {
  if(method!=='GET'&&passwordRequired())throw passwordError();
  const generation = state.generation, epoch = state.identityEpoch, owner = app.getSession().user && app.getSession().user.id, command = method !== 'GET' && (path.startsWith('/runs') && !path.endsWith('/step') || ['/followups/prepare','/followups/purchase'].includes(path));
  if (command) { state.localCommands++; renderStatus(); }
  try { const result = (await app.request('/agent' + path, { method, ...(body === undefined ? {} : { body: JSON.stringify(body) }) })).data;
   if (epoch !== state.identityEpoch || owner !== (app.getSession().user && app.getSession().user.id)) { const error = new Error('账号已切换，旧请求已丢弃。'); error.stale = true; throw error; }
   const user = app.getSession().user; if (channel && user && user.id === owner && method !== 'GET' && result && result.lineupId && !(path.endsWith('/step') && result.status === 'RUNNING')) channel.postMessage({ owner, lineupId: result.lineupId, runId: result.id, progress: path.endsWith('/step') });
   if (method !== 'GET' && generation !== state.generation && result && result.lineupId === state.selected && state.run && result.id === state.run.id) state.peerDirty = true;
   return result;
  }
  catch (e) { if (generation === state.generation && method !== 'GET' && path.startsWith('/runs') && e.status !== 403 && e.code !== 'AGENT_PROVIDER_RATE_LIMITED') { state.needsSync = true; render(); } throw e; }
  finally { if (command && epoch === state.identityEpoch) { state.localCommands--; renderStatus(); } if (state.peerDirty && !state.busy && !state.localCommands) Promise.resolve().then(syncPeer); }
 }
 function fail(e) { if(passwordRequired()){showPasswordRequirement();return;}errorBox.textContent = state.needsSync ? '连接中断或请求结果未能核对。请点击“恢复连接”读取服务器进度；核对前不会再次执行交易。' : app.failureMessage ? app.failureMessage(e) : e.message; errorBox.hidden = false; }
 async function attempt(fn) { const selected = state.selected; errorBox.hidden = true; try { await fn(); } catch (e) { if (!e.stale && (selected === state.selected || state.needsSync)) fail(e); } }
 function inView(generation, selected, id) { return generation === state.generation && selected === state.selected && (!id || state.run && state.run.id === id); }
 function scopedRun() { if (state.run && state.run.lineupId !== state.selected) throw new Error('会话与当前存档不一致，请重新选择会话。'); return state.run; }
 async function syncPeer() {
  if (peerReading || root.hidden || state.switchToken || state.busy || state.localCommands || !state.run) return;
  state.peerDirty = false; peerReading = true; const selected = state.selected, id = state.run.id, generation = state.generation, epoch = state.identityEpoch;
  try { const result = await api('/runs/' + id); if (!inView(generation, selected, id) || result.lineupId !== selected) return; state.run = result; if (!state.pendingCreate && !state.pendingMessage) { state.needsSync = false; errorBox.hidden = true; } render(); window.dispatchEvent(new CustomEvent('fc:agent-trade-updated', { detail: { lineupId: selected } })); }
  catch (e) { if (inView(generation, selected, id)) { state.needsSync = true; render(); fail(e); } }
  finally { if (epoch === state.identityEpoch) peerReading = false; if (state.peerDirty && !state.busy && !state.localCommands) Promise.resolve().then(syncPeer); }
 }
 if (channel) channel.onmessage = event => {
  const message = event.data, user = app.getSession().user; if (!message || !user || message.owner !== user.id || message.lineupId !== state.selected) return;
  window.dispatchEvent(new CustomEvent('fc:agent-trade-updated', { detail: { lineupId: state.selected } }));
  if (!state.run || message.runId !== state.run.id) return; state.peerDirty = true;
  if (!message.progress && !state.localCommands && !state.switchToken) invalidateView();
  Promise.resolve().then(syncPeer);
 };
 window.addEventListener('focus', () => { if (state.run) { state.peerDirty = true; Promise.resolve().then(syncPeer); } });
 function invalidateView() { state.generation++; state.busy = false; }
 async function pauseOld() { invalidateView(); if (state.run && ['READY', 'RUNNING'].includes(state.run.status)) await api('/runs/' + state.run.id + '/pause', 'POST', {}); }
 async function open() {
  root.hidden = false; launcher.hidden = true; input.focus(); const epoch = state.identityEpoch;
  if (!app.getSession().user) { renderStatus(); messages.replaceChildren(el('p', '请先登录，再配置模型和选择自己的阵容存档。', 'agent-empty')); send.disabled = true; return; }
  if(passwordRequired()){showPasswordRequirement();return;}
  state.settings = await api('/settings'); await loadSaves(); if (epoch !== state.identityEpoch) return; render(); if(followup.view)await loadTasks();
  if (!state.settings.configured && !followup.view) await showSettings();
 }
 async function close() { await pauseOld(); root.hidden = true; launcher.hidden = false; launcher.focus(); }
 async function loadSaves() {
  const generation = state.generation, user = app.getSession().user; const data = (await app.request('/me/lineup-saves')).data; if (generation !== state.generation || !user || !app.getSession().user || user.id !== app.getSession().user.id) return; state.saves = (Array.isArray(data) ? data : data.items || []).filter(s => s.saveManaged && !s.archived);
  const old = state.selected; saveSelect.replaceChildren(new Option('选择存档', ''));
  for (const save of state.saves) saveSelect.add(new Option(`${save.name} · ${save.teamName}`, save.id));
  state.selected = state.saves.some(s => s.id === old) ? old : state.saves.length === 1 ? state.saves[0].id : ''; saveSelect.value = state.selected;
  if (state.selected) await loadHistory(); else { state.run = null; historySelect.replaceChildren(new Option('暂无对话', '')); }
 }
 async function loadHistory() {
  const id = state.selected, generation = ++state.generation; const runs = await api('/runs?lineupId=' + encodeURIComponent(id)); if (generation !== state.generation) return;
  historySelect.replaceChildren(new Option('选择历史对话', '')); for (const r of runs) historySelect.add(new Option(`${r.title} · ${labels[r.status] || r.status}`, r.id));
  const current = state.run && runs.some(r => r.id === state.run.id) ? state.run.id : runs.length ? runs[0].id : '';
  const selectedRun = current ? await api('/runs/' + current) : null; if (!inView(generation, id)) return; if (selectedRun && selectedRun.lineupId !== id) throw new Error('会话与当前存档不一致。'); state.run = selectedRun; historySelect.value = current; render();
 }
 async function createRun() {
  if (!state.selected) throw new Error('请先选择一个阵容存档。'); if (state.needsSync || state.switchToken) throw new Error('请先完成存档切换或恢复连接。');
  if(followup.pending)throw new Error('请先恢复连接并核对正在创建的事项任务。');
  const selected = state.selected, previous = state.run; invalidateView(); const generation = state.generation;
  if (previous && ['READY', 'RUNNING'].includes(previous.status)) await api('/runs/' + previous.id + '/pause', 'POST', {});
  if (!inView(generation, selected)) return null;
  if (!state.pendingCreate || state.pendingCreate.lineupId !== selected) state.pendingCreate = { lineupId: selected, clientId: uid() };
  const result = await api('/runs', 'POST', state.pendingCreate); if (generation !== state.generation || selected !== state.selected) return;
  state.pendingCreate = null; state.run = result; await loadHistory(); if (selected !== state.selected || !state.run || state.run.id !== result.id) return null; render(); input.focus(); return result;
 }
 async function changeScope(selected, historyId) {
  if(followup.pending){saveSelect.value=state.selected;historySelect.value=state.run?state.run.id:'';throw new Error('请先恢复连接并核对正在创建的事项任务。');}
  const previous = state.run, token = uid(); invalidateView(); const generation = state.generation;
  state.selected = selected; state.run = null; state.needsSync = false; state.pendingCreate = state.pendingMessage = null; clearTasks(); state.peerDirty = false; state.switchToken = token; input.value = ''; render();
  try {
   if (previous && ['READY', 'RUNNING'].includes(previous.status)) await api('/runs/' + previous.id + '/pause', 'POST', {});
   if (!inView(generation, selected)) return;
   if (historyId !== undefined) { const result = historyId ? await api('/runs/' + historyId) : null; if (!inView(generation, selected)) return; if (result && result.lineupId !== selected) throw new Error('会话与当前存档不一致。'); state.run = result; }
   else if (selected) await loadHistory();
  } finally { if (state.switchToken === token) { state.switchToken = null; render(); if (followup.view && state.selected) await loadTasks(); if (state.peerDirty) Promise.resolve().then(syncPeer); } }
 }
 saveSelect.addEventListener('change', () => attempt(() => changeScope(saveSelect.value)));
 historySelect.addEventListener('change', () => attempt(() => changeScope(state.selected, historySelect.value)));
 async function control(action) { if (!scopedRun() || state.switchToken) return; const id = state.run.id, selected = state.selected; invalidateView(); const generation = state.generation; const result = await api('/runs/' + id + '/' + action, 'POST', {}); if (!inView(generation, selected, id)) return; state.run = result; render(); }
 async function recover() {
  if(followup.pending){await prepareTask(true);return;}
  const selected = state.selected; invalidateView(); const generation = state.generation;
  const id = state.pendingCreate ? 'agent-' + state.pendingCreate.clientId : state.run && state.run.id;
  if (id) {
   let result; try { result = await api('/runs/' + id); } catch (e) { if (!state.pendingCreate || e.status !== 404) throw e; result = null; }
   if (generation !== state.generation || selected !== state.selected) return;
   state.run = result; if (result && state.pendingCreate) { historySelect.add(new Option(`${result.title} · ${labels[result.status] || result.status}`, result.id)); historySelect.value = result.id; state.pendingCreate = null; }
   if (result && state.pendingMessage && result.messages.some(m => m.clientMessageId === state.pendingMessage.clientId)) { if (input.value.trim() === state.pendingMessage.text) input.value = ''; state.pendingMessage = null; }
  }
  state.needsSync = false; errorBox.hidden = true; render();
  window.dispatchEvent(new CustomEvent('fc:agent-trade-updated', { detail: { lineupId: selected } }));
 }
 async function continueRun() { if (!scopedRun() || state.switchToken) return; const id = state.run.id, selected = state.selected; await recover(); if (!state.run || state.run.id !== id || selected !== state.selected) return; if (state.run.providerFailure && state.run.providerFailure.retryAt > Date.now()) throw new Error('供应商重试等待时间尚未到，原条件已保留。'); if (['PAUSED', 'MANUAL', 'ERROR'].includes(state.run.status) || state.run.canRecheck) await control('resume'); if (state.run && state.run.id === id && selected === state.selected) await pump(); }
 function openManual() { if (!state.selected) return; app.navigate('simulation', 'market'); window.dispatchEvent(new CustomEvent('fc:open-trade-lineup', { detail: { lineupId: state.selected } })); }
 composer.addEventListener('submit', event => { event.preventDefault(); attempt(() => submitMessage(input.value.trim())); });
 async function submitMessage(text, candidateSelection) {
  if (!text) return; if (state.needsSync || state.switchToken) throw new Error('请先完成存档切换或恢复连接。'); scopedRun(); if (!state.settings || !state.settings.configured) { await showSettings(); return; }
  const selected = state.selected;
  if (!state.run) { const created = await createRun(); if (!created || selected !== state.selected || !state.run || state.run.id !== created.id) return; }
  if (!state.run) return; const id = state.run.id; invalidateView(); const generation = state.generation;
  if (!state.pendingMessage || state.pendingMessage.runId !== id || state.pendingMessage.text !== text) {
   const exact = ['确认成交', '确认执行', '确认这笔交易'].includes(text); if (exact && !state.run.approval) throw new Error('当前没有有效确认卡，请先重新核对方案。');
   state.pendingMessage = { runId: id, text, clientId: uid(), ...(exact ? { approvalId: state.run.approval.id } : {}), ...(candidateSelection ? { candidateSelection } : {}) };
  }
  const result = await api('/runs/' + id + '/messages', 'POST', { text, clientId: state.pendingMessage.clientId, ...(state.pendingMessage.approvalId ? { approvalId: state.pendingMessage.approvalId } : {}), ...(state.pendingMessage.candidateSelection ? { candidateSelection: state.pendingMessage.candidateSelection } : {}) });
  if (!inView(generation, selected, id)) return; state.pendingMessage = null; state.run = result; input.value = ''; render(); await pump();
 }
 async function chooseCandidate(run, report, player) {
  if (!state.run || state.run.id !== run.id || state.selected !== run.lineupId || state.run.scoutingCurrentReportId !== report.reportId || state.busy || state.localCommands) throw new Error('候选或当前存档已更新，请读取最新结果后选择。');
  if (input.value.trim() && (!state.pendingMessage || input.value.trim() !== state.pendingMessage.text)) throw new Error('请先发送或清空正在编辑的需求，再选择球员。');
  const own=player.owningClub===report.clubId&&player.playingClub===report.clubId;
  const text = own?`选定本队球员 ${player.name}，准备卖出或租出。请先明确交易方向和缺少的条件；条件完整后自动谈判到最终确认。`:`选定 ${player.name}，开始谈判。请保留我已明确的预算和条件，只询问尚未明确的部分；条件完整后自动推进到最终确认。`;
  input.value = text; await submitMessage(text, { reportId: report.reportId, playerId: player.id });
 }
 async function pump() {
  if (state.busy || !scopedRun() || state.switchToken) return; const id = state.run.id, generation = ++state.generation; state.busy = true; renderStatus();
  try {
   while (generation === state.generation && !root.hidden && ['READY', 'RUNNING'].includes(state.run.status)) {
    const result = await api('/runs/' + id + '/step', 'POST', {}); if (generation !== state.generation) break; state.run = result; render();
    if (result.status === 'RUNNING') { status.textContent = '另一页面正在处理此任务，稍后点击“继续”查看结果。'; break; }
   }
  } catch (e) { if (generation === state.generation) throw e; }
  finally { if (generation === state.generation) { state.busy = false; render(); if (state.peerDirty) Promise.resolve().then(syncPeer); } }
 }
 function renderStatus() {
  if (retryTimer !== null) { window.clearTimeout(retryTimer); retryTimer = null; }
  const s = state.run && state.run.status; status.textContent = state.busy ? '正在读取数据或推进任务…' : s ? `${labels[s] || s} · 本轮 ${state.run.stepsThisTurn} 步` : state.saves.length ? '选好存档后，直接描述你的需求。' : '请先在“我的空间”创建一个阵容存档。';
  if (state.run && historySelect.value === state.run.id && historySelect.selectedOptions[0]) historySelect.selectedOptions[0].textContent = `${state.run.title} · ${labels[s] || s}`;
  if (state.needsSync) status.textContent = '连接中断，等待核对服务器进度';
  if (state.switchToken) status.textContent = '正在切换存档或会话…';
  reconnect.hidden = !state.needsSync; reconnect.disabled = !state.selected;
  send.disabled = state.needsSync || !state.selected || !app.getSession().user; pause.disabled = state.needsSync || !s || !['READY', 'RUNNING', 'WAITING_CONFIRMATION'].includes(s); resume.disabled = state.needsSync || !s || state.busy || !(['READY', 'RUNNING', 'PAUSED', 'MANUAL', 'ERROR'].includes(s) || state.run.canRecheck); takeover.disabled = state.needsSync || !state.selected;
  resume.textContent = state.run && state.run.canRecheck ? '重新核对' : '继续';
  const failure = state.run && state.run.providerFailure;
  if (s === 'ERROR' && failure && !state.needsSync && !state.switchToken) {
   const wait = Math.max(0, Number(failure.retryAt || 0) - Date.now()); status.textContent = failure.message + (wait ? ` · ${Math.ceil(wait / 1000)} 秒后可继续，条件已保留。` : ' · 原条件已保留，处理后点击继续。');
   if (wait) { resume.disabled = true; retryTimer = window.setTimeout(renderStatus, Math.min(1000, wait)); }
  }
  if (state.switchToken || state.localCommands) send.disabled = pause.disabled = resume.disabled = takeover.disabled = true;
  input.disabled = !!state.switchToken || !app.getSession().user; newConversation.disabled = !app.getSession().user || !state.selected || !!state.switchToken || !!state.localCommands;
 }
 function details(title, object) { const d = el('details'); d.append(el('summary', title), el('pre', JSON.stringify(object, null, 2))); return d; }
 function facts(parent, values) { const list = el('dl'); for (const [key, value] of values) if (value !== null && value !== undefined) list.append(el('dt', key), el('dd', String(value))); parent.append(list); }
 function money(value) { return value === undefined || value === null || String(value).trim() === '' || !Number.isFinite(Number(value)) ? '未提供' : `£${Number(value).toLocaleString('en-GB', { maximumFractionDigits: 2 })}`; }
 function conversationText(message) { return message.role === 'assistant' && message.toolName ? '操作请求：' + (toolLabels[message.toolName] || '项目工具') : message.text; }
 function requirementCard(run) {
  const r = run.requirements, unresolved = r.unresolved || [];
  const latest = Math.max(0, ...run.messages.filter(m => m.role === 'user').map(m => Number(m.sequence) || 0));
  const current = run.status === 'COMPLETED' || Number(r.latestUserSequence) === latest;
  const card = el('section', null, 'agent-card');
  const followup={PAY_INSTALLMENT:'支付分期',PAY_CLAUSE:'结算条款',RETURN:'归还租借',EXERCISE_CLAUSE:'申请购买权',BUYOUT:'租借买断'}[r.operation];
  const summary=followup ? `任务：${followup}。执行对象、金额和条件请核对最终确认卡；${r.operation==='BUYOUT'?'保留已同意的合同。':r.operation==='RETURN'?'按存档恢复出借前合同或结束租借合同，既有付款义务保留。':'现有合同保持不变。'}` : r.summary;
  card.append(el('h3', !current ? '上次需求（等待更新）' : unresolved.length ? '需求澄清中' : '当前需求'), el('p', summary));
  if (!current) card.append(el('p', '你已补充或修改条件，以下记录尚未更新，不能用于执行。'));
  else if (unresolved.length) card.append(el('p', '条件尚未明确，当前记录不构成交易授权。待明确：' + unresolved.map(x=>conditionLabels[x]||x).join('；')));
  else facts(card, followup&&r.operation!=='BUYOUT' ? [['支出上限', money(r.maxCashCommitment)]] : [['支出上限', money(r.maxCashCommitment)], ['年薪上限', money(r.maxAnnualSalary)], ['最低收入', money(r.minIncome)]]);
  card.append(details(current && !unresolved.length ? '完整授权条件' : '查看需求记录', r)); return card;
 }
 function recruitmentCard(run) {
  const r=run.recruitment,card=el('section',null,'agent-card');card.append(el('h3','已选定：'+r.playerName));
  card.append(el('p', {NEEDS_TERMS:'正在明确交易预算和条件',NEGOTIATING:'按已明确条件推进谈判',FINAL_CONFIRMATION:'方案已谈妥，等待你的最终确认',COMPLETED:'已按最终确认完成交易'}[r.phase]||'已保存交易对象'));
  if(r.unresolved&&r.unresolved.length)card.append(el('p','待明确：'+r.unresolved.map(x=>conditionLabels[x]||x).join('；')));
  if(r.sourceKind==='PURCHASE_RIGHT'){card.append(el('p','来源：已申请的购买权。原零元申请不授权本次买入。'));if(r.sourceRight&&r.sourceRight.fixedFeeGBP!=null)card.append(el('p','约定回购转会费：'+money(r.sourceRight.fixedFeeGBP)+'，不含签字费、经纪费，也不是总预算。'));}
  card.append(el('p','选定球员不等于支出授权；中途改条件会使旧确认失效。','agent-hint'));return card;
 }
 function approvalCard(a) {
  const snap = a.snapshot, target = snap.target || {}, terms = target.terms || {}, preview = terms.preview || {}, card = el('section', null, 'agent-card');
  card.append(el('h3', actionLabels[snap.action] || '最终执行确认'), el('p', '请核对以下实际方案。确认后将写入当前模拟存档。'));
  if(snap.purchaseRight)card.append(el('p','本次是独立买入成交确认；此前购买权申请没有付款或改变球员归属。'));
  if(snap.action==='return'){returnEffectText(card,snap.returnEffect||{});facts(card,[['租借约定截止',projectTime(target.endsAt)]]);}
  if(snap.action==='exercise_clause')card.append(el('p','本次仅记录权利申请，不付款、不改变球员归属。后续交易需要另行谈判与最终确认。'));
  const typeLabels = {INSTALLMENT:'分期付款',BONUS:'表现奖金',SELL_ON:'转售分成',BUYBACK:'回购权',FIRST_REFUSAL:'优先购买权',BUYOUT:'租借买断'};
  if (target.type === 'BONUS') facts(card, [['触发条件', {APPEARANCES:'出场',GOALS:'进球',ASSISTS:'助攻',HONOUR:'荣誉'}[target.conditionType]]]);
  if(snap.action==='buyout'){const contract=snap.contract||{};facts(card,[['沿用合同年薪',money(contract.annualSalary)],['沿用合同年限',contract.years==null?'未提供':contract.years+' 年']]);}
  if (snap.action !== 'settle') facts(card, [['操作', actionLabels[snap.action]], ['条款或待办', typeLabels[target.type]], ['分期期数', target.sequenceNumber ? `第 ${target.sequenceNumber} 期` : null], ['条款比例', target.percentage != null ? `${target.percentage}%` : null], ['触发次数', target.threshold], ['买断费用', snap.action === 'buyout' && target.buyoutAmount != null ? money(target.buyoutAmount) : null]]);
  facts(card, [['球员', target.playerName || (snap.player && snap.player.displayName)], ['转出球队', target.fromClubName], ['转入球队', target.toClubName], ['交易类型', target.type === 'LOAN' ? '租借' : target.type === 'PERMANENT' ? (terms.exchangeAssets || []).length ? '球员交换' : '永久转会' : (typeLabels[target.type] || actionLabels[snap.action])], ['固定费用', target.fee != null ? money(target.fee) : null], ['现金方向', snap.cashDirection === 'PAY' ? '我方支付' : snap.cashDirection === 'RECEIVE' ? '我方收取' : null], ['本次付款', snap.action !== 'settle' ? money(snap.payment) : null], ['首付款', terms.upfrontAmount != null ? money(terms.upfrontAmount) : null], ['后续分期', preview.futureInstallments != null ? money(preview.futureInstallments) : null], ['球员年薪', terms.annualSalary != null ? money(terms.annualSalary) : null], ['合同年限', terms.contractYears], ['签字费', terms.signingFee != null ? money(terms.signingFee) : null], ['经纪费', terms.agentFee != null ? money(terms.agentFee) : null], ['工资分担', terms.borrowerSalarySharePercent != null ? `${terms.borrowerSalarySharePercent}%（租入方）` : null], ['租借截止', target.loanEndAt], ['确认有效期', new Date(a.expiresAt).toLocaleString()]]);
  const exchangeAssets = terms.exchangeAssets || [], exchangePlayers = snap.exchangePlayers || [];
  const exchangeNamesMissing = exchangeAssets.some(asset => !exchangePlayers.some(p => p.id === asset.playerId && p.name));
  if (exchangeAssets.length) {
   const exchange = el('section', null, 'agent-exchange'); exchange.append(el('h4', '我方送出球员与新合同'));
   const roles = {CORE:'核心',STARTER:'主力',ROTATION:'轮换',BENCH:'替补'};
   for (const asset of exchangeAssets) {
    const player = exchangePlayers.find(p => p.id === asset.playerId);
    exchange.append(el('p', player && player.name ? player.name : '球员姓名待核对'));
    facts(exchange, [['接收球队', target.fromClubName], ['新合同年薪', money(asset.annualSalary)], ['新合同年限', asset.contractYears], ['队内定位', roles[asset.squadRole] || '未知']]);
   }
   if (exchangeNamesMissing) exchange.append(el('p', '当前确认卡缺少球员姓名，请重新核对方案后生成新卡。'));
   card.append(exchange);
  }
  if ((terms.clauses || []).length) {
   const clauses = el('section', null, 'agent-clauses'); clauses.append(el('h4', '附加条款与未来义务'));
   const conditions = {APPEARANCES:'出场',GOALS:'进球',ASSISTS:'助攻',HONOUR:'荣誉'};
   for (const c of terms.clauses) clauses.append(el('p', `${typeLabels[c.type] || c.type}：${c.type === 'SELL_ON' ? `${c.percentage}%` : c.type === 'FIRST_REFUSAL' ? '保留优先购买权，申请后仍需另行成交' : c.type === 'BONUS' ? `${conditions[c.conditionType] || c.conditionType}达到 ${c.threshold} 次，支付 ${money(c.amount)}` : c.type === 'BUYOUT' ? `${c.buyoutType === 'MANDATORY' ? '强制' : '可选'}买断 ${money(c.amount)}，须另行确认` : `${money(c.amount)}，申请后仍需另行成交`}`));
   card.append(clauses);
  }
  card.append(details('查看完整条款、归属和资金快照', snap));
  const row = el('div', null, 'agent-approval-actions');
  const confirm = button(actionLabels[snap.action] || '确认执行', async () => { confirm.disabled = true; try { await approve(a.id, 'confirm'); } finally { confirm.disabled = state.needsSync; } }, 'primary');
  const reject = button('拒绝并调整', () => approve(a.id, 'reject')); reject.disabled = pendingApprovals.has(state.run.id + ':' + a.id); confirm.disabled = reject.disabled || exchangeNamesMissing; row.append(confirm, reject); card.append(row); return card;
 }
 function scoutingCards(run) {
  const latest = Math.max(0, ...run.messages.filter(m => m.role === 'user').map(m => Number(m.sequence) || 0)), reports = new Map();
  for (const step of run.steps || []) {
   if (!['trade_read','verified_scouting_read'].includes(step.toolName) || step.status !== 'SUCCEEDED') continue;
   try { const report = JSON.parse(step.resultJson); if (report && report.saveId === run.lineupId && ['squad_analysis', 'candidates', 'comparison'].includes(report.reportType) && Array.isArray(report.players)) reports.set(report.reportType, report); } catch (_) {}
  }
  return Array.from(reports.values()).sort((a, b) => Number(a.latestUserSequence) - Number(b.latestUserSequence) || Number(a.generatedAt || 0) - Number(b.generatedAt || 0)).map(report => {
   const current = Number(report.latestUserSequence) === latest && (run.scoutingCurrentReportId === undefined || report.reportId === run.scoutingCurrentReportId), card = scoutingCard(report, current, run);
   if (current) return card;
   const history = el('details', null, 'agent-scouting-history'); history.append(el('summary', '历史报告（需求已更新）：' + {squad_analysis:'阵容资料分析',candidates:'候选球员',comparison:'球员对比'}[report.reportType]), card); return history;
  });
 }
 function scoutingCard(report, current, run) {
  const card = el('section', null, 'agent-card agent-scouting'), kind = report.reportType, meta = report.meta || {};
  const title = {squad_analysis:'阵容资料分析', candidates:'候选球员', comparison:'球员对比'}[kind];
  card.append(el('h3', (current ? '' : '上次') + title));
  if (!current) card.append(el('p', '你已补充或修改需求，这份报告尚未更新，不能沿用旧筛选结论。', 'agent-hint'));
  card.append(el('p', report.scope, 'agent-hint'));
  card.append(el('p', report.verifiedExplanation && ['SCOUTING_FACTS_V1','SCOUTING_FACTS_V2'].includes(report.verifiedExplanation.version) ? '推荐理由、数字和比较结论均根据本轮项目数据生成。' : '历史版本报告，请重新查询以生成按项目数据核验的解释。', 'agent-hint'));
  if (report.generatedAt) card.append(el('p', '读取于 ' + new Date(report.generatedAt).toLocaleString() + '；状态为当时快照，提交交易前会重新核验。', 'agent-hint'));
  const shown = report.players.length, numeric = value => value === null || value === undefined || String(value).trim() === '' ? '未知' : String(value);
  const metricDefs=Array.isArray(report.metricDefinitions)?report.metricDefinitions:[], metricLabels=Object.fromEntries(metricDefs.map(d=>[d.code,d.label])), extraMetrics=metricDefs.filter(d=>d.focused&&!['overallrating','potential'].includes(d.code));
  if (kind === 'squad_analysis') {
   const summary = report.summary || {}, finance = report.finance || {};
   facts(card, [['可用球员', `${summary.totalPlayers} 人（读取 ${summary.observedPlayers} 人）`], ['已知总评均值', summary.meanKnownOverall == null ? '未知' : `${summary.meanKnownOverall}（${summary.knownOverallCount} 人有数据）`], ['可用预算', money(finance.availableBudget)], ['已预留义务', money(finance.reservedObligations)]]);
   const positions = Object.entries(summary.knownPositions || {}).map(([name, count]) => `${name} ${count} 人`);card.append(el('p', positions.length ? '项目已知位置：' + positions.join('、') : '项目未提供可核实的位置，当前不能判断哪个位置最薄弱。'));
   if (!summary.complete) card.append(el('p', '本次名单未全部读取，统计仅代表当前样本。', 'agent-hint'));
   if(extraMetrics.length)facts(card,extraMetrics.map(d=>{const s=(report.metricStatistics||{})[d.code]||{};return [d.label,`已知均值 ${numeric(s.mean)} · 已知 ${s.knownCount||0} 人 / 未知 ${s.missingCount||0} 人`];}));
  } else {
   const sorts = {simulatedValue:'模拟估值', overallrating:'FC 总评', potential:'FC 潜力', age:'项目年龄', salary:'项目年薪', name:'姓名', club:'球队', requestedOrder:'指定球员顺序'};
   card.append(el('p', `展示 ${shown} 人 / 符合范围 ${meta.total == null ? '未知' : meta.total} 人${kind === 'candidates' ? ` · 第 ${meta.page || 1} 页` : ''}`));
   if (meta.sortBy) card.append(el('p', `排序：${sorts[meta.sortBy] || metricLabels[meta.sortBy] || meta.sortBy}${meta.sortBy === 'requestedOrder' ? '' : meta.sortDirection === 'desc' ? '，从高到低' : '，从低到高'}`, 'agent-hint'));
   if (kind === 'candidates') {
    if (meta.orderingNote) card.append(el('p', meta.orderingNote, 'agent-hint'));
    if (meta.remainingAfterPage != null) card.append(el('p', `共 ${meta.totalPages} 页；本页之后还剩 ${meta.remainingAfterPage} 人。`, 'agent-hint'));
    const labels = {q:'关键词', keyword:'关键词', position:'位置', positions:'位置', leagueId:'联赛', clubId:'球队', originType:'资料来源', contractStatus:'合同状态', ageMin:'最低年龄', ageMax:'最高年龄', simulatedValueMin:'模拟估值下限（GBP）', simulatedValueMax:'模拟估值上限（GBP）', salaryMin:'年薪下限（GBP）', salaryMax:'年薪上限（GBP）', overallMin:'最低 FC 总评', overallMax:'最高 FC 总评', potentialMin:'最低 FC 潜力', potentialMax:'最高 FC 潜力', attributeCode:'项目能力指标', minValue:'指标下限', maxValue:'指标上限', ranges:'能力区间'};
    const sourceCriteria=report.criteria||{}, criteria = Object.entries(sourceCriteria).filter(([key]) => labels[key]&&!['attributeCode','minValue','maxValue','ranges'].includes(key)).map(([key, value]) => [labels[key], String(value)]);
    const interval=r=>[r.min==null?'':`至少 ${r.min}`,r.max==null?'':`至多 ${r.max}`].filter(Boolean).join('，')||'须有已知值';
    if(sourceCriteria.attributeCode)criteria.push([metricLabels[sourceCriteria.attributeCode]||sourceCriteria.attributeCode,interval({min:sourceCriteria.minValue,max:sourceCriteria.maxValue})]);
    if(sourceCriteria.ranges)try{for(const r of JSON.parse(sourceCriteria.ranges))criteria.push([metricLabels[r.code]||r.code,interval(r)]);}catch(_){criteria.push(['能力范围','资料无法读取，请重新查询']);}
    if (criteria.length) { const filters = el('details'); filters.append(el('summary', '查看本次筛选条件')); facts(filters, criteria); card.append(filters); }
   }
  }
  const missing = report.missingCounts || {}, missingLabels = {position:'位置', age:'年龄', annualSalary:'年薪', overallrating:'总评', potential:'潜力'};
  const gaps = Object.entries(missingLabels).filter(([k]) => missing[k] > 0).map(([k, label]) => `${label} ${missing[k]} 人未知`);
  if (gaps.length) card.append(el('p', '本次读取的资料缺口：' + gaps.join('；'), 'agent-hint'));
  const metricGaps=extraMetrics.filter(d=>(report.metricMissingCounts||{})[d.code]>0).map(d=>`${d.label} ${report.metricMissingCounts[d.code]} 人未知`);if(metricGaps.length)card.append(el('p','关注指标的资料缺口：'+metricGaps.join('；'),'agent-hint'));
  const list = el(kind === 'squad_analysis' ? 'details' : 'div', null, 'agent-candidate-list');
  if (kind === 'squad_analysis') list.append(el('summary', `查看 ${shown} 名球员的项目数据`));
  report.players.forEach((p, index) => {
   const row = el('article', null, 'agent-candidate');row.append(el('h4', `${index + 1}. ${p.name}`), el('p', p.clubName || (p.availability === 'FREE_AGENT' ? '模拟自由球员' : '所属球队未知'), 'agent-hint'));
   const attrs = p.gameAttributes || {}, status = {AVAILABLE:'读取时可谈判', FREE_AGENT:'已确认模拟自由球员', NEGOTIATION_LOCKED:'已被报价占用', LOANED_OUT:'租借中', PENDING_REVIEW:'归属待核对'};
   facts(row, [['位置', p.position || '未知'], ['FC 总评 / 潜力', `${numeric(attrs.overallrating)} / ${numeric(attrs.potential)}`], ['模拟估值', money(p.simulatedValuation)], ['项目年薪', p.annualSalary == null ? '未知，需协商' : money(p.annualSalary)], ['年龄（模拟设定）', numeric(p.age)], ['状态', status[p.availability] || '未知']]);
   if(extraMetrics.length){const metrics=el(extraMetrics.length>8?'details':'div');if(extraMetrics.length>8)metrics.append(el('summary',`查看 ${extraMetrics.length} 项关注能力`));else metrics.append(el('p','本轮关注能力','agent-hint'));facts(metrics,extraMetrics.map(d=>[d.label,numeric(attrs[d.code])]));row.append(metrics);}
   row.append(el('p', '潜力减总评：' + numeric(p.ratingGap) + '（算术差，不是成长预测）', 'agent-hint'));
   const source = {SIMULATED_FROM_GAME_RATING:'根据游戏能力规则计算', SIMULATED_DEFAULT:'默认模拟规则估值', SIMULATED_USER:'用户模拟设定'};
   row.append(el('p', source[p.valuationSource] || '项目模拟估值', 'agent-hint'));
   const owned=p.owningClub===report.clubId&&p.playingClub===report.clubId,external=p.owningClub!==report.clubId&&p.playingClub!==report.clubId;
   if(current&&run&&run.id&&['AVAILABLE','FREE_AGENT'].includes(p.availability)&&(owned||external)){const choose=button(owned?'选定转出球员':'选定并谈判',()=>chooseCandidate(run,report,p));choose.disabled=state.busy||state.needsSync||!!state.switchToken||!!state.localCommands;row.append(choose);}
   list.append(row);
  });card.append(list, el('p', report.note, 'agent-hint'));if(report.metricNote)card.append(el('p',report.metricNote,'agent-hint'));return card;
 }
 function messageBubble(m, latest, currentReportId) {
  const text=conversationText(m);if(!text)return null;
  const stale=m.tradeFactsHistorical || m.tradeFactsBasis && Number(m.tradeFactsBasis.latestUserSequence)!==latest || m.scoutingHistorical || m.scoutingBasis && (Number(m.scoutingBasis.latestUserSequence)!==latest || currentReportId!==undefined && m.scoutingBasis.reportId!==currentReportId);
  if(stale && m.toolName)return null;
  const bubble=el('div',null,'agent-message '+m.role);bubble.append(el('small',m.role==='user'?'你':m.scoutingBasis||m.tradeFactsBasis?'交易 Agent · 项目数据核验':'交易 Agent'),document.createTextNode(text));
  if(!stale)return bubble;
  const previous=el('details',null,'agent-scouting-history');previous.append(el('summary','历史说明（条件或交易状态已更新，不能作为当前结论）'),bubble);return previous;
 }
 async function approve(id, action) {
  if (state.needsSync || state.switchToken || !scopedRun()) throw new Error('请先完成存档切换或恢复连接。');
  const runId = state.run.id, selected = state.selected, key = runId + ':' + id; if (pendingApprovals.has(key)) return; pendingApprovals.add(key); invalidateView(); const generation = state.generation; render();
  try { const result = await api('/runs/' + runId + '/approvals/' + id + '/' + action, 'POST', {}); if (!inView(generation, selected, runId)) return; state.run = result; render(); window.dispatchEvent(new CustomEvent('fc:agent-trade-updated', { detail: { lineupId: selected } })); }
  finally { pendingApprovals.delete(key); if (selected === state.selected && state.run && state.run.id === runId) render(); }
 }
 function render() {
  renderTasks();
  if (state.run && state.run.lineupId !== state.selected) state.run = null;
  renderStatus(); const scroll = messages.scrollHeight - messages.scrollTop - messages.clientHeight < 100; messages.replaceChildren();
  if (!state.run || !state.run.messages.length) { const empty = el('div', null, 'agent-empty'); empty.append(el('h3', '告诉我你想怎么补强球队'), el('p', '我会结合当前存档、球队和预算查找选择。有不明确的条件会问你，谈妥后再请你确认。'), el('p', '例如：“我想租一名中场，预算不高，先帮我看看。”')); messages.append(empty); }
  if (state.run) {
   const latest=Math.max(0,...state.run.messages.filter(m=>m.role==='user').map(m=>Number(m.sequence)||0));for (const m of state.run.messages) { const bubble=messageBubble(m,latest,state.run.scoutingCurrentReportId);if(bubble)messages.append(bubble); }
   if (state.run.recruitment) messages.append(recruitmentCard(state.run));
   if (state.run.requirements) messages.append(requirementCard(state.run));
   for (const card of scoutingCards(state.run)) messages.append(card);
   if (!state.needsSync && state.run.approval && state.run.approval.status === 'PENDING') messages.append(approvalCard(state.run.approval));
   if (state.run.steps.length) { const log = el('details'); log.append(el('summary', `操作记录（${state.run.steps.length}）`)); for (const s of state.run.steps) { const entry = el('div', `${toolLabels[s.toolName] || s.toolName} · ${s.status === 'SUCCEEDED' ? '完成' : '失败'}`, 'agent-step ' + (s.status === 'FAILED' ? 'failed' : '')); entry.append(details('查看依据与结果', { arguments: JSON.parse(s.argumentsJson), result: JSON.parse(s.resultJson) })); log.append(entry); } messages.append(log); }
   if (state.run.evidence.length) { const sources = el('details', null, 'agent-evidence'); sources.append(el('summary', `外部参考来源（${state.run.evidence.length}，待核实）`)); for (const e of state.run.evidence) { const item = el('p'); try { const u = new URL(e.url); if (['http:', 'https:'].includes(u.protocol)) { const a = el('a', e.title || e.url); a.href = u.href; a.target = '_blank'; a.rel = 'noopener noreferrer'; item.append(a); } } catch (_) {} item.append(el('small', ` · ${e.publishedAt || '发布日期未知'} · 读取于 ${new Date(e.retrievedAt).toLocaleString()}`)); sources.append(item); } messages.append(sources); }
  }
  if (scroll) messages.scrollTop = messages.scrollHeight;
 }
 function clearTasks(){followup.revision++;followup.data=followup.detail=null;followup.loading=false;followup.filters={targetKind:'ALL',status:'ALL',dueStatus:'ALL',playerId:''};followup.page=1;followup.pending=null;followup.pendingRoute=null;followup.preparing=false;followup.drafts.clear();taskPane.replaceChildren();taskPane.hidden=true;}
 async function switchTasks(enabled){if(followup.pending){throw new Error('请先恢复连接并核对正在创建的事项任务。');}await pauseOld();followup.view=enabled;settingsPane.hidden=true;scope.hidden=false;render();if(enabled)await loadTasks();}
 function taskQuery(extra={}){const params=new URLSearchParams({lineupId:state.selected,...followup.filters,...extra});if(!params.get('playerId'))params.delete('playerId');return params.toString();}
 async function loadTasks(){
  const selected=state.selected,epoch=state.identityEpoch,revision=++followup.revision;followup.detail=null;followup.data=null;if(!selected){render();return;}
  followup.loading=true;render();try{const data=await api('/followups?'+taskQuery({page:followup.page}));if(revision!==followup.revision||selected!==state.selected||epoch!==state.identityEpoch)return;followup.data=data;}
  finally{if(revision===followup.revision&&epoch===state.identityEpoch){followup.loading=false;render();}}
 }
 async function taskDetail(row){
  if(followup.pending||followup.preparing)return;const selected=state.selected,epoch=state.identityEpoch,revision=++followup.revision;followup.detail=null;followup.loading=true;render();
  try{const data=await api('/followups?'+taskQuery({targetKind:row.kind,targetId:row.id}));if(revision!==followup.revision||selected!==state.selected||epoch!==state.identityEpoch)return;followup.detail={...data.items[0],explanation:data.explanation};}
  finally{if(revision===followup.revision&&epoch===state.identityEpoch){followup.loading=false;render();if(followup.detail){const node=taskPane.querySelectorAll('section')[0];if(node&&node.scrollIntoView)node.scrollIntoView({block:'nearest'});}}}
 }
 async function startPurchase(){
  if(followup.preparing||followup.pending||state.needsSync||state.localCommands||state.switchToken)throw new Error('请先核对服务器进度。');const row=followup.detail;if(!row||!row.purchaseContinuation||!row.purchaseContinuation.available)throw new Error('请刷新购买权详情后重试。');
  followup.pending={lineupId:state.selected,targetId:row.id,fingerprint:row.fingerprint,clientId:uid()};followup.pendingRoute='/followups/purchase';await prepareTask(true);
 }
 async function prepareTask(retry=false,action,budget){
  if(followup.preparing)return;if(!retry){if(followup.pending||state.needsSync||state.localCommands||state.switchToken)throw new Error('请先核对服务器进度。');const row=followup.detail;if(!row)throw new Error('请重新打开事项详情。');if(!/^[0-9]{1,16}(\.[0-9]{1,2})?$/.test(budget))throw new Error('请填写明确的非负现金预算，最多两位小数。');followup.pending={lineupId:state.selected,targetKind:row.kind,targetId:row.id,action:action.action,fingerprint:row.fingerprint,maxCashCommitment:budget,clientId:uid()};followup.pendingRoute='/followups/prepare';}
  if(!followup.pending)return;const body=followup.pending,epoch=state.identityEpoch;followup.preparing=true;render();
  try{const run=await api(followup.pendingRoute||'/followups/prepare','POST',body);if(epoch!==state.identityEpoch||body.lineupId!==state.selected)return;followup.pending=null;followup.pendingRoute=null;followup.detail=null;followup.data=null;state.needsSync=false;state.run=run;followup.view=false;errorBox.hidden=true;await loadHistory();}
  catch(error){if(epoch===state.identityEpoch){if(error.status>=400&&error.status<500){followup.pending=null;followup.pendingRoute=null;followup.detail=null;state.needsSync=false;}else state.needsSync=true;}throw error;}
  finally{if(epoch===state.identityEpoch){followup.preparing=false;render();}}
 }
 function projectTime(value){if(value===undefined||value===null||String(value).trim()==='')return '待核对';const date=new Date(value);return Number.isFinite(date.getTime())?date.toISOString().replace('T',' ').replace('.000Z',' UTC'):'待核对';}
 function returnEffectText(parent,effect){parent.append(el('p',effect.summary||'归还不付款、不退还已付租借费；既有付款义务保留。'));const contract=effect.parentContract;if(effect.restoreMode==='RESTORE_PARENT_CONTRACT'&&contract)parent.append(el('p',`恢复出借前合同：完整年薪 ${money(contract.annualSalary)}，期限 ${contract.years==null?'待核对':contract.years+' 年'}。`));}
 function renderTaskAction(detail,row,action){
  const form=el('form');form.append(el('h4',action.operation==='RETURN'?'归还租借':action.operation==='BUYOUT'?'租借买断':actionLabels[action.action]||'准备确认'));
  if(action.operation==='RETURN'){returnEffectText(form,action.returnEffect||{});const submit=el('button','准备归还确认','primary');submit.type='submit';submit.disabled=followup.preparing||state.needsSync;form.append(submit);form.addEventListener('submit',event=>{event.preventDefault();attempt(()=>prepareTask(false,action,'0'));});detail.append(form);return;}
  const label=el('label','本次现金预算上限（GBP）'),budget=el('input');budget.type='text';budget.inputMode='decimal';budget.setAttribute('aria-label','本次现金预算上限（GBP）');const draftKey=row.kind+':'+row.id+':'+action.action;budget.value=followup.drafts.has(draftKey)?followup.drafts.get(draftKey):action.paymentGBP;budget.addEventListener('input',()=>followup.drafts.set(draftKey,budget.value));label.append(budget);form.append(el('p',`本次实际支付：${money(action.paymentGBP)}`));
  if(action.operation==='BUYOUT')form.append(el('p',`沿用已约定合同：完整年薪 ${money(action.retainedAnnualSalary)}，${action.retainedContractYears} 年。`));if(action.operation==='EXERCISE_CLAUSE')form.append(el('p','此入口仅申请权利，不付款、不改变归属；后续交易另行谈判和确认。'));const submit=el('button','以该预算准备确认','primary');submit.type='submit';submit.disabled=followup.preparing||state.needsSync;form.append(label,submit);form.addEventListener('submit',event=>{event.preventDefault();attempt(()=>prepareTask(false,action,budget.value.trim()));});detail.append(form);
 }
 function renderTasks(){
  const visible=followup.view&&settingsPane.hidden;taskPane.hidden=!visible;historyRow.hidden=followup.view;messages.hidden=composer.hidden=visible||!settingsPane.hidden;chatTab.disabled=taskTab.disabled=!!followup.pending;
  saveSelect.disabled=historySelect.disabled=!!followup.pending||!!state.localCommands||!!state.switchToken;if(!visible)return;taskPane.replaceChildren();
  taskPane.append(el('p','查看与筛选直接读取当前存档。准备确认只生成确认卡；最终确认后才执行。','agent-hint'));
  if(followup.pending){taskPane.append(el('p','事项请求正在核对，原目标和预算已保留。'),button('恢复事项请求',()=>prepareTask(true)));return;}
  const filters=el('div',null,'agent-task-filters');
  const select=(label,key,options)=>{const wrap=el('label',label),control=el('select');control.setAttribute('aria-label',label);for(const [value,name] of options)control.add(new Option(name,value));control.value=followup.filters[key];control.disabled=followup.loading||!state.selected;control.addEventListener('change',()=>attempt(async()=>{followup.filters[key]=control.value;followup.page=1;await loadTasks();}));wrap.append(control);filters.append(wrap);};
  select('事项类型','targetKind',[['ALL','全部类型'],['OBLIGATION','付款义务'],['CLAUSE','附加条款'],['LOAN','租借管理']]);
  select('事项状态','status',[['ALL','全部状态'],['PENDING','待支付'],['ACTIVE','进行中'],['SETTLED','已结算'],['BOUGHT_OUT','已买断'],['RETURNED','已归还'],['LAPSED','已失效'],['EXERCISE_REQUESTED','已申请购买权'],['EXERCISED','购买权已实现']]);
  select('到期筛选','dueStatus',[['ALL','全部到期状态'],['DUE','已到期（模拟时间）'],['UPCOMING','未到期'],['UNKNOWN','日期待核对'],['CLOSED','已处理'],['NOT_APPLICABLE','不按日期到期']]);
  const players=(followup.data&&followup.data.players||[]).map(p=>[p.id,p.name]);if(followup.filters.playerId&&!players.some(p=>p[0]===followup.filters.playerId))players.push([followup.filters.playerId,'当前筛选球员']);select('事项球员','playerId',[['','全部球员'],...players]);taskPane.append(filters,button('刷新事项',loadTasks));
  if(followup.loading){taskPane.append(el('p','正在读取当前事项…'));return;}const data=followup.data;if(!data){taskPane.append(el('p',state.selected?'点击刷新读取事项。':'请先选择阵容存档。'));return;}
  taskPane.append(el('p','存档模拟时间：'+projectTime(data.simulationClock)+'。到期不会自动归还或付款。','agent-hint'));
  taskPane.append(el('p',`筛选结果 ${data.total} 项 · 第 ${data.page}/${data.totalPages} 页`),el('p',`当前球队全部未付义务：${money(data.pendingAmountGBP)}（${data.pendingObligations} 笔）。租借、条款与义务可能关联同一付款。`,'agent-hint'));
  if(!data.items.length)taskPane.append(el('p','没有符合当前筛选的事项。'));
  for(const row of data.items){const card=el('article',null,'agent-task-card');card.append(el('h3',row.playerName),el('p',`${({OBLIGATION:'付款义务',CLAUSE:'附加条款',LOAN:'租借管理'})[row.kind]} · ${row.type}${row.type==='INSTALLMENT'?' · 第 '+row.sequenceNumber+' 期':''} · ${row.statusLabel}`),el('p','记录金额：'+money(row.amount)),el('p',`${row.dueStatusLabel||'日期待核对'}${row.dueAt?' · '+projectTime(row.dueAt):''}`,'agent-hint'),el('p',row.nextStep,'agent-hint'),button('查看详情',()=>taskDetail(row)));taskPane.append(card);}
  const nav=el('div',null,'agent-controls'),prev=button('上一页',async()=>{followup.page--;await loadTasks();}),next=button('下一页',async()=>{followup.page++;await loadTasks();});prev.disabled=data.page<=1;next.disabled=data.page>=data.totalPages;nav.append(prev,next);taskPane.append(nav);
  if(followup.detail){const row=followup.detail,detail=el('section',null,'agent-task-detail');detail.setAttribute('aria-label','事项详情');detail.append(el('h3','事项详情 · '+row.playerName),el('p',row.explanation,'agent-task-explanation'));
   for(const action of row.nextActions||[])renderTaskAction(detail,row,action);
   if(row.purchaseContinuation){const c=row.purchaseContinuation,section=el('section');section.append(el('h4','继续买入谈判'),el('p',c.notice));if(c.fixedFeeGBP!=null)section.append(el('p','适用回购固定转会费：'+money(c.fixedFeeGBP)+'；购买总预算另行明确。'));if(c.available){const start=button('继续买入谈判',startPurchase,'primary');start.disabled=followup.preparing||state.needsSync;section.append(start);}else section.append(el('p',c.reason,'agent-hint'));detail.append(section);}
   detail.append(button('关闭详情',()=>{followup.revision++;followup.detail=null;render();}));taskPane.append(detail);
  }
 }
 window.addEventListener('fc:agent-trade-updated',event=>{if(event.detail&&event.detail.lineupId===state.selected){followup.revision++;followup.detail=followup.data=null;if(followup.view&&!followup.preparing&&!followup.pending&&!root.hidden)attempt(loadTasks);}});
 async function showSettings() {
  if (!app.getSession().user) throw new Error('请先登录。'); const epoch = state.identityEpoch;
  if(passwordRequired()){showPasswordRequirement();return;}
  const guard = () => { if (epoch !== state.identityEpoch || settingsPane.hidden || !app.getSession().user) { const error = new Error('登录状态已变化，请重新打开模型设置。'); error.stale = true; throw error; } };
  state.settings = await api('/settings'); const s = state.settings;
  settingsPane.replaceChildren(); settingsPane.hidden = false; taskPane.hidden=true; scope.hidden = messages.hidden = composer.hidden = true;
  settingsPane.append(el('h3', '连接你的模型'), el('p', '模型将收到你在此对话中的内容及完成任务所需的存档数据。API Key 加密保存在服务器，不会显示或保存在浏览器中。', 'agent-hint'));
  const provider = el('select'), model = el('input'), key = el('input'), base = el('input'), web = el('input'); key.type = 'password'; key.autocomplete = 'new-password'; key.placeholder = s.configured ? '已保存；留空保留原 Key' : '填写 API Key'; model.required = true; model.maxLength = 160; key.maxLength = 4096; base.type = 'url'; web.type = 'checkbox'; web.checked = s.webEnabled;
  for (const p of s.providers) provider.add(new Option(p.name, p.id)); provider.value = s.provider; model.value = s.modelName; base.value = s.baseUrl;
  const field = (title, control) => { const label = el('label', title); label.append(control); settingsPane.append(label); return label; };
  field('供应商 / 接口类型', provider); field('模型名称', model); field('API Key', key); const baseLabel = field('API 地址（例如 https://example.com/v1）', base); const webLabel = field('允许使用供应商联网辅助', web); webLabel.className = 'agent-check';
  const hint = el('p', '', 'agent-hint'); settingsPane.append(hint);
  function updateProvider(changed) { const p = s.providers.find(p => p.id === provider.value); baseLabel.hidden = !p.customUrl; base.required = !!p.customUrl; if (changed) { base.value = p.baseUrl; model.value = p.suggestedModel || ''; key.value = ''; key.placeholder = '更换接口须重新填写 API Key'; } hint.textContent = p.webSearch ? 'DeepSeek 支持同一 API Key 的搜索/网页读取，供应商会按实际调用计费。' : '此接口支持对话和交易工具；当前联网适配仅在 DeepSeek 提供。'; }
  provider.addEventListener('change', () => updateProvider(true)); updateProvider(false);
  const row = el('div', null, 'agent-controls'), submit = el('button', '保存配置', 'primary'); submit.type = 'submit';
  row.append(submit, button('测试当前配置', async () => { guard(); if (!settingsPane.reportValidity()) return; hint.textContent = '正在测试当前填写的配置…'; const result = await api('/settings/test', 'POST', { provider: provider.value, modelName: model.value.trim(), apiKey: key.value.trim(), baseUrl: base.value.trim() }); guard(); hint.textContent = result.connected ? '当前配置已连接：' + result.reply + '。点击保存配置后用于对话。' : '连接失败'; }), button('返回对话', () => { settingsPane.hidden = true; scope.hidden = messages.hidden = composer.hidden = false; render(); })); settingsPane.append(row);
  settingsPane.onsubmit = event => { event.preventDefault(); attempt(async () => { guard(); submit.disabled = true; try { state.settings = await api('/settings', 'PUT', { provider: provider.value, modelName: model.value.trim(), apiKey: key.value.trim(), baseUrl: base.value.trim(), webEnabled: web.checked, maxSteps: s.maxSteps, expectedVersion: s.version }); guard(); s.version = state.settings.version; key.value = ''; key.placeholder = '已保存；留空保留原 Key'; hint.textContent = '配置已保存。可以测试连接，然后返回对话。'; } finally { submit.disabled = false; } }); };
 }
 root.addEventListener('keydown', event => { if (event.key === 'Escape') attempt(close); });
 window.addEventListener('fc:session', () => {
  const session = app.getSession(), user = session.user, revision = session.revision === undefined ? session.csrfToken : session.revision;
  if ((user && user.id) !== state.userId || revision !== state.sessionRevision) {
   invalidateView(); state.identityEpoch++; state.sessionRevision = revision; state.run = null; state.settings = null; state.saves = []; state.selected = ''; state.needsSync = false;
   state.pendingCreate = state.pendingMessage = null; clearTasks();followup.view=false; state.switchToken = null; state.peerDirty = false; state.localCommands = 0; peerReading = false; pendingApprovals.clear(); state.userId = user && user.id;
   input.value = ''; settingsPane.querySelectorAll('input').forEach(n => { n.value = ''; }); settingsPane.onsubmit = null; settingsPane.replaceChildren(); settingsPane.hidden = true;
   scope.hidden = messages.hidden = composer.hidden = false; saveSelect.replaceChildren(new Option('选择存档', '')); historySelect.replaceChildren(new Option('暂无对话', ''));
   messages.replaceChildren(); errorBox.hidden = true; renderStatus(); if (!root.hidden) attempt(open);
  }
 });
 window.addEventListener('fc:agent-context', event => { if (root.hidden && event.detail && event.detail.lineupId) state.selected = event.detail.lineupId; });
})();
