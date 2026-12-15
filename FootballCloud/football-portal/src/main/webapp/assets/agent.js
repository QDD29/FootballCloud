// 用途：展示交易助手会话、流程状态和人工确认入口。
/* User-scoped, resumable trade assistant. Untrusted model/source text is rendered as text only. */
(() => {
 'use strict';
 const app = window.fcApp; if (!app) return;
 const el = (tag, text, cls) => { const n = document.createElement(tag); if (text != null) n.textContent = text; if (cls) n.className = cls; return n; };
 const button = (text, fn, cls) => { const b = el('button', text, cls); b.type = 'button'; b.addEventListener('click', () => attempt(fn)); return b; };
 const uid = () => crypto.randomUUID();
 const state = { run: null, settings: null, saves: [], busy: false, generation: 0, selected: '', userId: null, needsSync: false, pendingCreate: null, pendingMessage: null, submitting: null, switchToken: null, localCommands: 0, peerDirty: false, identityEpoch: 0, sessionRevision: null };
 const followup = { view: false, data: null, detail: null, filters: { targetKind: 'ALL', status: 'ALL', dueStatus: 'ALL', playerId: '' }, page: 1, revision: 0, loading: false, pending: null, pendingRoute: null, preparing: false, drafts: new Map() };
 const pendingApprovals = new Set();
 const operationLabels = {BUY:'买入',SELL:'卖出',LOAN_IN:'租入',LOAN_OUT:'租出',SWAP:'交换',PAY_INSTALLMENT:'支付分期',PAY_CLAUSE:'结算条款',RETURN:'归还租借',EXERCISE_CLAUSE:'申请购买权',BUYOUT:'租借买断'};
 const channel = typeof window.BroadcastChannel === 'function' ? new window.BroadcastChannel('footballcloud-agent-sync-v1') : null;
 let peerReading = false, retryTimer = null;
 const labels = { WAITING_INPUT: '等待你的回复', READY: '准备继续', RUNNING: '正在处理', WAITING_CONFIRMATION: '等待最终确认', PAUSED: '已暂停', MANUAL: '已手动接管', ERROR: '模型请求已停止', COMPLETED: '已完成' };
 const actionLabels = { settle: '确认成交', return: '确认归还', buyout: '确认买断', pay_obligation: '确认支付分期', settle_clause: '确认结算条款', exercise_clause: '确认申请行使权利' };
 const toolLabels = { search_contracts: '查找合同到期球员', verified_missing_terms: '核对缺失条件', delegate_trade: '拟定委托方案', answer_question: '回答项目问题', answer_gate: '核对回答依据', trade_read: '读取项目数据', trade_explain:'按项目数据解释交易', verified_scouting_read:'发布前复核选人数据', scouting_reply:'按项目数据解释或澄清', set_requirements: '整理需求与授权', prepare_trade: '推进报价与谈判', request_confirmation: '生成最终确认', restored_confirmation: '恢复时核对并更新确认', recovered_manual_completion: '核实手动完成记录', recovered_concurrent_completion: '核实其他会话完成记录', web_search: '检索外部资料', web_fetch: '核实来源原文', provider_request: '模型请求' };
 const root = el('aside', null, 'fc-agent'); root.hidden = true; root.setAttribute('aria-label', '交易 Agent');
 toolLabels.clarify_trade='核对并询问缺失或冲突条件'; toolLabels.clarification_gate='拦截无依据的重复澄清';
 const conditionLabels={operation:'交易方向',maxCashCommitment:'总现金支出上限',maxAnnualSalary:'完整年薪上限',minIncome:'最低收入',contractYears:'合同年限',maxContractYears:'合同期限上限',signingFee:'签字费',agentFee:'经纪费',squadRole:'队内定位',allowInstallments:'是否分期',allowClauses:'是否附加条款',allowedOutgoingPlayerIds:'允许送出的球员',outgoingContracts:'送出球员的新合同',counterpartyClubId:'接收球队',loanEndAt:'租借截止时间',borrowerSalarySharePercent:'工资承担比例'};
 toolLabels.delegate_trade='拟定整组谈判方案';toolLabels.transfer_queue='保存交易清单';toolLabels.queue_selected='处理清单目标';toolLabels.queue_advanced='更新清单进度';toolLabels.purchase_right_selected='绑定已申请购买权的球员'; toolLabels.recruitment_select='绑定已选球员'; toolLabels.candidate_selected='保存用户选定球员';
 const launcher = button('交易 Agent', open, 'fc-agent-launch');
 const header = el('header'); header.append(el('h2', '交易 Agent'), button('买入谈判',()=>window.fcBuyNegotiation.open({lineupId:state.selected})), button('模型设置', showSettings), button('关闭', close));
 const scope = el('div', null, 'agent-scope');
 const saveLabel = el('label', '当前存档'); const saveSelect = el('select'); saveSelect.setAttribute('aria-label', 'Agent 当前存档'); saveLabel.append(saveSelect);
 const historyRow = el('div', null, 'agent-row'); const historySelect = el('select'); historySelect.setAttribute('aria-label', '历史对话'); const newConversation = button('新对话', createRun); historyRow.append(historySelect, newConversation);
 const status = el('div', '先选择存档，再告诉我你的交易需求。', 'agent-state'); scope.append(saveLabel, historyRow, status);
 const taskNav = el('div', null, 'agent-controls'); const chatTab=button('对话',()=>switchTasks(false)), taskTab=button('后续事项',()=>switchTasks(true));taskNav.append(chatTab,taskTab);scope.append(taskNav);
 const taskPane=el('div',null,'agent-tasks');taskPane.hidden=true;
 const messages = el('div', null, 'agent-messages'); messages.setAttribute('aria-live', 'polite'); messages.setAttribute('aria-relevant', 'additions');
 const workspace = el('div', null, 'agent-workspace'), chatColumn = el('div', null, 'agent-chat'), tradePanel = el('aside', null, 'agent-trade-panel'); tradePanel.setAttribute('aria-label','当前交易');
 const errorBox = el('div', null, 'agent-error'); errorBox.hidden = true; errorBox.setAttribute('role', 'alert');
 const composer = el('form', null, 'agent-composer'); const input = el('textarea'); input.placeholder = '例如：帮我找一名适合球队的年轻中场，先看看有什么选择。'; input.maxLength = 1000; input.setAttribute('aria-label', '向交易 Agent 描述需求');
 const controls = el('div', null, 'agent-controls'); const send = el('button', '发送', 'primary'); send.type = 'submit';
 const reconnect = button('恢复连接', recover); reconnect.hidden = true;
 const pause = button('暂停', () => control('pause')); const resume = button('继续', continueRun); const takeover = button('手动接管', async () => { const selected = state.selected, id = state.run && state.run.id; if (state.run) await control('takeover'); if (selected === state.selected && (!id || state.run && state.run.id === id)) {if(state.run&&state.run.buyNegotiation)window.fcBuyNegotiation.open({id:state.run.buyNegotiation.id,lineupId:selected,takeover:true});else openManual();} });
 controls.append(send, pause, resume, takeover, reconnect); composer.append(input, controls, el('p', '成交前由你确认 · Enter 发送，Shift+Enter 换行', 'agent-hint'));
 const settingsPane = el('form', null, 'agent-settings'); settingsPane.hidden = true;
 chatColumn.append(messages,taskPane,composer); workspace.append(chatColumn,tradePanel); root.append(header, scope, errorBox, workspace, settingsPane); document.body.append(launcher, root);
 if(window.fcFloatingLauncher)window.fcFloatingLauncher.attach(launcher,window);
 let marketView = document.documentElement?.dataset?.workspaceView === 'simulation';
 function syncLauncher(){launcher.hidden=!marketView||!root.hidden;}
 window.addEventListener('fc:navigate',event=>{
  marketView=event.detail?.view==='simulation';
  invalidateView();root.hidden=true;syncLauncher();
 });
 syncLauncher();
 function passwordRequired() { const user=app.getSession().user;return Boolean(user&&user.mustChangePassword); }
 function passwordError() { return Object.assign(new Error('当前账号须先修改初始密码，重新登录后再配置模型和使用交易 Agent。'),{status:403,code:'PASSWORD_CHANGE_REQUIRED'}); }
 function openPasswordChange() { invalidateView();root.hidden=true;syncLauncher();app.navigate('users','users');const form=document.querySelector&&document.querySelector('#password-form');if(form&&form.scrollIntoView)form.scrollIntoView({block:'start'}); }
 function showPasswordRequirement() { settingsPane.hidden=scope.hidden=composer.hidden=taskPane.hidden=tradePanel.hidden=true;workspace.hidden=messages.hidden=false;errorBox.hidden=true;messages.replaceChildren(el('h3','请先修改初始密码'),el('p','当前账号仍使用初始密码。请先修改密码并重新登录，再测试、保存模型配置或推进交易。','agent-hint'),button('前往修改密码',openPasswordChange,'primary')); }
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
  if (document.documentElement?.dataset?.workspaceView && !marketView) return;
  root.hidden = false; launcher.hidden = true; input.focus(); const epoch = state.identityEpoch;
  if (!app.getSession().user) { renderStatus(); messages.replaceChildren(el('p', '请先登录，再配置模型和选择自己的阵容存档。', 'agent-empty')); send.disabled = true; return; }
  if(passwordRequired()){showPasswordRequirement();return;}
  state.settings = await api('/settings'); await loadSaves(); if (epoch !== state.identityEpoch) return; render(); if(followup.view)await loadTasks();
  if (!state.settings.configured && !followup.view) await showSettings();
 }
 // Start a separate conversation; the server resolves the simulation player in the owned save.
 async function openPlayer(lineupId,playerId) {
  if (!marketView || !lineupId || !playerId || !app.getSession().user) return;
  if (state.busy || state.localCommands || state.switchToken || state.submitting || state.pendingMessage ||
      state.pendingCreate || state.needsSync || followup.pending) {
   root.hidden=false; syncLauncher(); render(); fail(new Error('请先处理当前对话中的待办操作。')); return;
  }
  const epoch=state.identityEpoch, before=state.generation;
  if (input.value.trim() && !await app.confirm('要放弃未发送的内容并为这名球员新建对话吗？')) return;
  if (!marketView || epoch!==state.identityEpoch || before!==state.generation) return;
  root.hidden=false; syncLauncher(); errorBox.hidden=true;
  if (passwordRequired()) { showPasswordRequirement(); return; }
  settingsPane.hidden=true; scope.hidden=false; followup.view=false;
  try {
   await changeScope(lineupId,'');
   if (!marketView || root.hidden || epoch!==state.identityEpoch || state.selected!==lineupId) return;
   const token=uid(), generation=state.generation;
   state.switchToken=token; render();
   try {
    const settings=await api('/settings');
    if (!inView(generation,lineupId)) return;
    state.settings=settings;
    await loadSaves(lineupId);
    if (!inView(generation,lineupId) || root.hidden || state.switchToken!==token) return;
   } finally { if (state.switchToken===token) { state.switchToken=null; render(); } }
   const run=await createRun(playerId);
   if (!run || root.hidden || !marketView || epoch!==state.identityEpoch || state.selected!==lineupId) return;
   if (state.run.recruitment?.playerId!==playerId) throw new Error('当前存档已更新，请重新选择球员。');
   if (!state.settings.configured) await showSettings();
   else if (run.status==='READY') await pump();
  } catch (e) {
   if (epoch===state.identityEpoch && !root.hidden && !e.stale) fail(e);
  }
 }
 window.fcTradeAgent = {openPlayer};
 async function close() { await pauseOld(); root.hidden = true; syncLauncher(); if(!launcher.hidden)launcher.focus(); }
 async function loadSaves(targetLineup) {
  const generation = state.generation, user = app.getSession().user; const data = (await app.request('/me/lineup-saves')).data; if (generation !== state.generation || !user || !app.getSession().user || user.id !== app.getSession().user.id) return; state.saves = (Array.isArray(data) ? data : data.items || []).filter(s => s.saveManaged && !s.archived);
  const old = state.selected; saveSelect.replaceChildren(new Option('选择存档', ''));
  for (const save of state.saves) saveSelect.add(new Option(`${save.name} · ${save.teamName}`, save.id));
  if (targetLineup) {
   historySelect.replaceChildren(new Option('选择历史对话',''));
   if (!state.saves.some(s=>s.id===targetLineup)) {
    state.selected=''; throw new Error('当前存档已更新，请重新选择球员。');
   }
   saveSelect.value=targetLineup;
   return;
  }
  state.selected = state.saves.some(s => s.id === old) ? old : state.saves.length === 1 ? state.saves[0].id : ''; saveSelect.value = state.selected;
  if (state.selected) await loadHistory(); else { state.run = null; historySelect.replaceChildren(new Option('暂无对话', '')); }
 }
 async function loadHistory() {
  const id = state.selected, generation = ++state.generation; const runs = await api('/runs?lineupId=' + encodeURIComponent(id)); if (generation !== state.generation) return;
  historySelect.replaceChildren(new Option('选择历史对话', '')); for (const r of runs) historySelect.add(new Option(`${r.title} · ${labels[r.status] || r.status}`, r.id));
  const current = state.run && runs.some(r => r.id === state.run.id) ? state.run.id : runs.length ? runs[0].id : '';
  const selectedRun = current ? await api('/runs/' + current) : null; if (!inView(generation, id)) return; if (selectedRun && selectedRun.lineupId !== id) throw new Error('会话与当前存档不一致。'); state.run = selectedRun; historySelect.value = current; render();
 }
 async function createRun(marketPlayerId) {
  if (!state.selected) throw new Error('请先选择一个阵容存档。'); if (state.needsSync || state.switchToken) throw new Error('请先完成存档切换或恢复连接。');
  if(followup.pending)throw new Error('请先恢复连接并核对正在创建的事项任务。');
  const selected = state.selected, previous = state.run; invalidateView(); const generation = state.generation;
  if (previous && ['READY', 'RUNNING'].includes(previous.status)) await api('/runs/' + previous.id + '/pause', 'POST', {});
  if (!inView(generation, selected)) return null;
  if (!state.pendingCreate || state.pendingCreate.lineupId !== selected || state.pendingCreate.marketPlayerId !== marketPlayerId)
   state.pendingCreate = { lineupId: selected, clientId: uid(), ...(marketPlayerId ? {marketPlayerId} : {}) };
  const result = await api('/runs', 'POST', state.pendingCreate); if (generation !== state.generation || selected !== state.selected) return;
  state.pendingCreate = null; state.run = result; await loadHistory(); if (selected !== state.selected || !state.run || state.run.id !== result.id) return null; render(); input.focus(); return result;
 }
 async function changeScope(selected, historyId) {
  if(followup.pending){saveSelect.value=state.selected;historySelect.value=state.run?state.run.id:'';throw new Error('请先恢复连接并核对正在创建的事项任务。');}
  const previous = state.run, token = uid(); invalidateView(); const generation = state.generation;
  state.selected = selected; state.run = null; state.needsSync = false; state.pendingCreate = state.pendingMessage = state.submitting = null; clearTasks(); state.peerDirty = false; state.switchToken = token; input.value = ''; render();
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
 input.addEventListener('keydown',event=>{if(event.key==='Enter'&&!event.shiftKey&&!event.isComposing&&event.keyCode!==229){event.preventDefault();if(!send.disabled)attempt(()=>submitMessage(input.value.trim()));}});
 async function submitMessage(text, candidateSelection) {
  if (state.submitting) return;
  const last = state.run && [...(state.run.messages || [])].reverse().find(m => m.role === 'user');
  if (!candidateSelection && state.run && ['READY','RUNNING'].includes(state.run.status) && last && last.text.trim() === text.trim()) { input.value = ''; return; }
  const submission = {}; state.submitting = submission; renderStatus();
  try { await sendMessage(text, candidateSelection); }
  finally { if (state.submitting === submission) { state.submitting = null; renderStatus(); } }
 }
 async function sendMessage(text, candidateSelection) {
  if (!text) return; if (state.needsSync || state.switchToken) throw new Error('请先完成存档切换或恢复连接。'); scopedRun(); if (!state.settings || !state.settings.configured) { await showSettings(); return; }
  const selected = state.selected;
  if (!state.run) { const created = await createRun(); if (!created || selected !== state.selected || !state.run || state.run.id !== created.id) return; }
  if (!state.run) return; const id = state.run.id; invalidateView(); const generation = state.generation;
  if (!state.pendingMessage || state.pendingMessage.runId !== id || state.pendingMessage.text !== text || JSON.stringify(state.pendingMessage.candidateSelection || null) !== JSON.stringify(candidateSelection || null)) {
   const exact = ['确认成交', '确认执行', '确认这笔交易'].includes(text); if (exact && !state.run.approval) throw new Error('当前没有有效确认卡，请先重新核对方案。');
   state.pendingMessage = { runId: id, text, clientId: uid(), ...(exact ? { approvalId: state.run.approval.id } : {}), ...(candidateSelection ? { candidateSelection } : {}) };
  }
  render();
  const result = await api('/runs/' + id + '/messages', 'POST', { text, clientId: state.pendingMessage.clientId, ...(state.pendingMessage.approvalId ? { approvalId: state.pendingMessage.approvalId } : {}), ...(state.pendingMessage.candidateSelection ? { candidateSelection: state.pendingMessage.candidateSelection } : {}) });
  if (!inView(generation, selected, id)) return; state.pendingMessage = null; state.run = result; input.value = ''; state.submitting = null; render(); await pump();
 }
 async function chooseCandidate(run, report, player, operation) {
  if (!state.run || state.run.id !== run.id || state.selected !== run.lineupId || state.run.scoutingCurrentReportId !== report.reportId || state.busy || state.localCommands) throw new Error('候选或当前存档已更新，请读取最新结果后选择。');
  if (input.value.trim() && (!state.pendingMessage || input.value.trim() !== state.pendingMessage.text)) throw new Error('请先发送或清空正在编辑的需求，再选择球员。');
  const own=player.owningClub===report.clubId&&player.playingClub===report.clubId;
  if(operation&&!((own?['SELL','LOAN_OUT']:['BUY','LOAN_IN','SWAP']).includes(operation)))throw new Error('交易方向与球员归属不一致。');
  const text = operation?`选定${own?'本队球员 ':''}${player.name}，${operationLabels[operation]}。保留已明确的条件，缺少的再问我，条件齐全后开始谈判。`:own?`选定本队球员 ${player.name}，准备卖出或租出。请先明确交易方向和缺少的条件；条件完整后自动谈判到最终确认。`:`选定 ${player.name}，开始谈判。请保留我已明确的预算和条件，只询问尚未明确的部分；条件完整后自动推进到最终确认。`;
  input.value = text; await submitMessage(text, { reportId: report.reportId, playerId: player.id });
 }
 async function pump() {
  if (state.busy || !scopedRun() || state.switchToken) return; const id = state.run.id, generation = ++state.generation; state.busy = true; renderStatus();
  try {
   while (generation === state.generation && !root.hidden && ['READY', 'RUNNING'].includes(state.run.status)) {
    const result = await api('/runs/' + id + '/step', 'POST', {}); if (generation !== state.generation) break; state.run = result; render(); if(result.buyNegotiation&&result.buyNegotiation.control==='AGENT'&&result.buyNegotiation.status==='ACTIVE'&&window.fcBuyNegotiation){window.fcBuyNegotiation.open({id:result.buyNegotiation.id,lineupId:result.lineupId});break;}
    if (result.status === 'RUNNING') { status.textContent = '另一页面正在处理此任务，稍后点击“继续”查看结果。'; break; }
   }
  } catch (e) { if (generation === state.generation) throw e; }
  finally { if (generation === state.generation) { state.busy = false; render(); if (state.peerDirty) Promise.resolve().then(syncPeer); } }
 }
 function renderStatus() {
  if (retryTimer !== null) { window.clearTimeout(retryTimer); retryTimer = null; }
  const s = state.run && state.run.status; status.textContent = state.busy ? '正在处理你的需求…' : s ? labels[s] || s : state.saves.length ? '直接说说你想做什么' : '请先在“我的空间”创建阵容存档';
  if (state.run && historySelect.value === state.run.id && historySelect.selectedOptions[0]) historySelect.selectedOptions[0].textContent = `${state.run.title} · ${labels[s] || s}`;
  if (state.needsSync) status.textContent = '连接中断，等待核对服务器进度';
  if (state.switchToken) status.textContent = '正在切换存档或会话…';
  reconnect.hidden = !state.needsSync; reconnect.disabled = !state.selected;
  send.disabled = !!state.submitting || state.needsSync || !state.selected || !app.getSession().user; pause.disabled = state.needsSync || !s || !['READY', 'RUNNING', 'WAITING_CONFIRMATION'].includes(s); resume.disabled = state.needsSync || !s || state.busy || !(['READY', 'RUNNING', 'PAUSED', 'MANUAL', 'ERROR'].includes(s) || state.run.canRecheck); takeover.disabled = state.needsSync || !state.selected;
  resume.textContent = state.run && state.run.canRecheck ? '重新核对' : '继续';
  pause.hidden = !s || !['READY','RUNNING','WAITING_CONFIRMATION'].includes(s); resume.hidden = !s || !(['READY','RUNNING','PAUSED','MANUAL','ERROR'].includes(s) || state.run.canRecheck); takeover.hidden = !state.selected;
  const failure = state.run && state.run.providerFailure;
  if (s === 'ERROR' && failure && !state.needsSync && !state.switchToken) {
   const wait = Math.max(0, Number(failure.retryAt || 0) - Date.now()); status.textContent = failure.message + (wait ? ` · ${Math.ceil(wait / 1000)} 秒后可继续，条件已保留。` : ' · 原条件已保留，处理后点击继续。');
   if (wait) { resume.disabled = true; retryTimer = window.setTimeout(renderStatus, Math.min(1000, wait)); }
  }
  if (state.switchToken || state.localCommands) send.disabled = pause.disabled = resume.disabled = takeover.disabled = true;
  input.disabled = !!state.switchToken || !app.getSession().user; newConversation.disabled = !app.getSession().user || !state.selected || !!state.switchToken || !!state.localCommands;
  renderTradePanel();
 }
 function details(title, object) { const d = el('details'); d.append(el('summary', title), el('pre', JSON.stringify(object, null, 2))); return d; }
 function facts(parent, values) { const list = el('dl'); for (const [key, value] of values) if (value !== null && value !== undefined) list.append(el('dt', key), el('dd', String(value))); parent.append(list); }
 function money(value) { return app.formatMoney(value, { missing: '未提供', trimEmpty: true }); }
 function conversationText(message) { return message.role === 'assistant' && message.toolName ? '' : message.text; }
 function requirementCard(run) {
  const r = run.requirements, unresolved = r.unresolved || [];
  const latest = Math.max(0, ...run.messages.filter(m => m.role === 'user').map(m => Number(m.sequence) || 0));
  const current = run.status === 'COMPLETED' || Number(r.latestUserSequence) === latest;
  const card = el('section', null, 'agent-card');
  const followup={PAY_INSTALLMENT:'支付分期',PAY_CLAUSE:'结算条款',RETURN:'归还租借',EXERCISE_CLAUSE:'申请购买权',BUYOUT:'租借买断'}[r.operation];
  const summary=followup ? `任务：${followup}。执行对象、金额和条件请核对最终确认卡；${r.operation==='BUYOUT'?'保留已同意的合同。':r.operation==='RETURN'?'按存档恢复出借前合同或结束租借合同，既有付款义务保留。':'现有合同保持不变。'}` : r.summary;
  card.append(el('h3', '交易条件'));
  if (!current) { card.append(el('p','已记录条件，等待重新核对。','agent-hint'));return card; }
  if(followup)card.append(el('p',summary,'agent-hint'));
  const named=unresolved.every(x=>Object.prototype.hasOwnProperty.call(conditionLabels,x)), rows=[];
  const allowed=field=>!unresolved.includes(field)&&named&&r[field]!==null&&r[field]!==undefined&&String(r[field]).trim()!=='';
  const outgoing=['SELL','LOAN_OUT'].includes(r.operation);
  for(const [field,label] of [['maxCashCommitment','支出上限'],['maxAnnualSalary','年薪上限'],['minIncome','最低收入']]){
   if(followup&&field!=='maxCashCommitment'&&!(r.operation==='BUYOUT'&&field==='maxAnnualSalary'))continue;
   if(r.operation&&(outgoing&&field==='maxAnnualSalary'||!outgoing&&field==='minIncome'))continue;
   if(allowed(field))rows.push([label,money(r[field])]);
  }
  facts(card,rows);
  if(unresolved.length)card.append(el('p',unresolved.includes('operation')?'先选择交易方向，再补充对应条件。':'还需补充：'+unresolved.map(x=>conditionLabels[x]||x).join('、'),'agent-next-step'));
  const more=el('details');more.append(el('summary','合同与其他条件'));
  const role={CORE:'核心',STARTER:'主力',ROTATION:'轮换',BENCH:'替补'},terms=[];
  for(const [field,label] of [['contractYears','合同年限'],['signingFee','签字费'],['agentFee','经纪费'],['squadRole','队内定位'],['allowInstallments','分期'],['allowClauses','附加条款'],['loanEndAt','租借截止'],['borrowerSalarySharePercent','租入方工资承担']]){
   if(!allowed(field))continue;let value=r[field];if(['signingFee','agentFee'].includes(field))value=money(value);else if(field==='contractYears')value+=' 年';else if(field==='squadRole')value=role[value]||value;else if(typeof value==='boolean')value=value?'允许':'不允许';else if(field==='borrowerSalarySharePercent')value+='%';terms.push([label,value]);
  }
  if(terms.length){facts(more,terms);card.append(more);}return card;
 }
 function recruitmentCard(run) {
  const r=run.recruitment,card=el('section',null,'agent-card');card.append(el('h3','已选定：'+r.playerName));
  card.append(el('p', {NEEDS_TERMS:'正在明确交易预算和条件',NEGOTIATING:'按已明确条件推进谈判',FINAL_CONFIRMATION:'方案已谈妥，等待你的最终确认',COMPLETED:'已按最终确认完成交易'}[r.phase]||'已保存交易对象'));
  if(r.sourceKind==='PURCHASE_RIGHT'){card.append(el('p','来源：已申请的购买权。原零元申请不授权本次买入。'));if(r.sourceRight&&r.sourceRight.fixedFeeGBP!=null)card.append(el('p','约定回购转会费：'+money(r.sourceRight.fixedFeeGBP)+'，不含签字费、经纪费，也不是总预算。'));}
  return card;
 }
 function renderTradePanel() {
  tradePanel.replaceChildren();tradePanel.hidden=passwordRequired();
  tradePanel.append(el('h3','当前交易','agent-panel-title'));
  const save=state.saves.find(s=>s.id===state.selected);if(save)tradePanel.append(el('p',save.teamName||save.name,'agent-team'));
  const currentRun=state.run&&state.run.lineupId===state.selected?state.run:null,entries=currentRun&&currentRun.transferQueue&&currentRun.transferQueue.entries;
  const queueFinished=entries&&entries.length&&entries.every(e=>['COMPLETED','REMOVED'].includes(e.status))&&currentRun.recruitment&&entries.some(e=>e.playerId===currentRun.recruitment.playerId&&e.status==='COMPLETED')&&(!currentRun.requirements||currentRun.requirements.operation==='BUY')&&!currentRun.approval;
  const run=queueFinished?{...currentRun,status:'COMPLETED'}:currentRun;
  if(state.pendingMessage&&run&&state.pendingMessage.runId===run.id){tradePanel.append(el('p','正在核对你的新消息，原方案暂不可确认。','agent-panel-status'));return;}
  if(!run||(!run.recruitment&&!run.requirements&&!run.approval)){tradePanel.append(el('p','还没有交易方案','agent-panel-empty'),el('p','先聊需求、了解球队或比较球员。选定目标后，进度和条件会显示在这里。','agent-hint'));return;}
  if(run.buyNegotiation){const n=run.buyNegotiation,l=n.limits;tradePanel.append(el('p',n.playerName+' · 买入谈判'));if(l)tradePanel.append(el('p','现金上限 £'+Number(l.maxCashCommitment).toLocaleString('en-GB')+' · 年薪上限 £'+Number(l.maxAnnualSalary).toLocaleString('en-GB')+' · '+l.contractYears+' 年'));if(n.pauseReason)tradePanel.append(el('p',n.pauseReason,'agent-panel-status'));tradePanel.append(button('打开谈判与接管',()=>window.fcBuyNegotiation.open({id:run.buyNegotiation.id,lineupId:run.lineupId}),'primary'));return;}
  const isFollowup=run.requirements&&['PAY_INSTALLMENT','PAY_CLAUSE','RETURN','EXERCISE_CLAUSE','BUYOUT'].includes(run.requirements.operation),stageTitles=isFollowup?['核对事项','最终确认','执行完成']:['选定球员','明确条件','自动谈判','最终确认','交易完成'];
  const phase=isFollowup?(run.status==='COMPLETED'?2:run.status==='WAITING_CONFIRMATION'?1:0):run.status==='COMPLETED'?4:run.status==='WAITING_CONFIRMATION'?3:run.recruitment&&run.recruitment.phase==='NEGOTIATING'?2:run.recruitment?1:0;
  const stages=el('ol',null,'agent-progress');stageTitles.forEach((title,index)=>{const item=el('li',title,index===phase?'current':index<phase?'done':'');if(index===phase)item.setAttribute('aria-current','step');stages.append(item);});tradePanel.append(stages);
  if(run.transferQueue&&run.transferQueue.entries){const queue=el('section',null,'agent-card');queue.append(el('h3','交易清单'));for(const entry of run.transferQueue.entries)queue.append(el('p',entry.playerName+' · '+({PENDING:'待处理',COMPLETED:'已成交',REMOVED:'已移除'}[entry.status]||entry.status)));if(run.transferQueue.remainingCashLimitGBP!=null)queue.append(el('p','剩余分配上限 '+money(run.transferQueue.remainingCashLimitGBP),'agent-hint'));tradePanel.append(queue);}
  if(run.recruitment)tradePanel.append(el('h4',run.recruitment.playerName,'agent-target'));
  if(run.requirements){const latest=Math.max(0,...run.messages.filter(m=>m.role==='user').map(m=>Number(m.sequence)||0)),current=run.status==='COMPLETED'||Number(run.requirements.latestUserSequence)===latest;const operation=current&&operationLabels[run.requirements.operation];if(operation)tradePanel.append(el('p',operation,'agent-operation'));tradePanel.append(requirementCard(run));}
  const phaseText=state.needsSync?'连接中断，条件已保留':run.status==='COMPLETED'?'本次操作已完成':state.busy?'正在处理你的最新要求…':run.status==='WAITING_CONFIRMATION'?'方案已就绪，请在对话中核对后确认':run.status==='PAUSED'?'任务已暂停，点击“继续”恢复':run.status==='MANUAL'?'已交由你手动操作':run.status==='ERROR'?'处理暂时中断，原条件已保留':'在对话中补充或修改条件即可';
  tradePanel.append(el('p',phaseText,'agent-panel-status'));
  if(run.recruitment&&run.recruitment.sourceKind==='PURCHASE_RIGHT')tradePanel.append(el('p',run.recruitment.sourceRight&&run.recruitment.sourceRight.fixedFeeGBP!=null?'约定回购费 '+money(run.recruitment.sourceRight.fixedFeeGBP)+'，其他费用另计。':'购买权已申请，本次买入仍需谈判。','agent-hint'));
  if(run.steps&&run.steps.length){const log=el('details',null,'agent-activity');log.append(el('summary','查看执行记录'));for(const s of run.steps){const entry=el('div',`${toolLabels[s.toolName]||'处理任务'} · ${s.status==='SUCCEEDED'?'完成':s.status==='FAILED'?'未完成':'处理中'}`,'agent-step');log.append(entry);}tradePanel.append(log);}
 }
 async function answerDirection(run,operation) {
  if(!state.run||state.run.id!==run.id||state.selected!==run.lineupId||state.busy||state.localCommands||state.needsSync||state.switchToken)throw new Error('任务已变化，请查看当前对话。');
  const r=state.run.requirements,latest=Math.max(0,...state.run.messages.filter(m=>m.role==='user').map(m=>Number(m.sequence)||0));
  if(!r||Number(r.latestUserSequence)!==latest||!(r.unresolved||[]).includes('operation'))throw new Error('交易方向已更新，请查看当前条件。');
  const choices=state.run.recruitment&&state.run.recruitment.direction==='OUTGOING'?['SELL','LOAN_OUT']:['BUY','LOAN_IN','SWAP'];if(!choices.includes(operation))throw new Error('交易方向与当前球员不一致。');
  if(input.value.trim())throw new Error('输入框里还有未发送的内容，请先发送或清空。');
  const text='我要'+operationLabels[operation]+'，其他已明确条件保持不变。';input.value=text;await submitMessage(text);
 }
 function approvalCard(a) {
  const snap = a.snapshot, target = snap.target || {}, terms = target.terms || {}, preview = terms.preview || {}, card = el('section', null, 'agent-card agent-approval');
  card.append(el('h3', actionLabels[snap.action] || '最终执行确认'), el('p', '请核对以下实际方案。确认后将写入当前模拟存档。'));
  if(snap.purchaseRight)card.append(el('p','本次是独立买入成交确认；此前购买权申请没有付款或改变球员归属。'));
  if(snap.action==='return'){returnEffectText(card,snap.returnEffect||{});facts(card,[['租借约定截止',projectTime(target.endsAt)]]);}
  if(snap.action==='exercise_clause')card.append(el('p','本次仅记录权利申请，不付款、不改变球员归属。后续交易需要另行谈判与最终确认。'));
  const typeLabels = {INSTALLMENT:'分期付款',BONUS:'表现奖金',SELL_ON:'转售分成',BUYBACK:'回购权',FIRST_REFUSAL:'优先购买权',BUYOUT:'租借买断'};
  if (target.type === 'BONUS') facts(card, [['触发条件', {APPEARANCES:'出场',GOALS:'进球',ASSISTS:'助攻',HONOUR:'荣誉'}[target.conditionType]]]);
  if(snap.action==='buyout'){const contract=snap.contract||{};facts(card,[['沿用合同年薪',money(contract.annualSalary)],['沿用合同年限',contract.years==null?'未提供':contract.years+' 年']]);}
  if (snap.action !== 'settle') facts(card, [['操作', actionLabels[snap.action]], ['条款或待办', typeLabels[target.type]], ['分期期数', target.sequenceNumber ? `第 ${target.sequenceNumber} 期` : null], ['条款比例', target.percentage != null ? `${target.percentage}%` : null], ['触发次数', target.threshold], ['买断费用', snap.action === 'buyout' && target.buyoutAmount != null ? money(target.buyoutAmount) : null]]);
  facts(card, [['球员', target.playerName || (snap.player && snap.player.displayName)], ['转出球队', target.fromClubName], ['转入球队', target.toClubName], ['交易类型', target.type === 'LOAN' ? '租借' : target.type === 'PERMANENT' ? (terms.exchangeAssets || []).length ? '球员交换' : '永久转会' : (typeLabels[target.type] || actionLabels[snap.action])], ['固定费用', target.fee != null ? money(target.fee) : null], ['现金方向', snap.cashDirection === 'PAY' ? '我方支付' : snap.cashDirection === 'RECEIVE' ? '我方收取' : null], ['本次付款', snap.action !== 'settle' ? money(snap.payment) : null], ['首付款', terms.upfrontAmount != null ? money(terms.upfrontAmount) : null], ['后续分期', preview.futureInstallments != null ? money(preview.futureInstallments) : null], ['球员年薪', terms.annualSalary != null ? money(terms.annualSalary) : null], ['合同年限', terms.contractYears == null ? null : terms.contractYears + ' 年'], ['队内定位', ({CORE:'核心',STARTER:'主力',ROTATION:'轮换',BENCH:'替补'})[terms.squadRole]], ['签字费（转入方支付）', terms.signingFee != null ? money(terms.signingFee) : null], ['经纪费（转入方支付）', terms.agentFee != null ? money(terms.agentFee) : null], ['工资分担', terms.borrowerSalarySharePercent != null ? `${terms.borrowerSalarySharePercent}%（租入方）` : null], ['租借截止', target.loanEndAt], ['确认有效期', new Date(a.expiresAt).toLocaleString()]]);
  const exchangeAssets = terms.exchangeAssets || [], exchangePlayers = snap.exchangePlayers || [];
  const exchangeNamesMissing = exchangeAssets.some(asset => !exchangePlayers.some(p => p.id === asset.playerId && p.name));
  if (exchangeAssets.length) {
   const exchange = el('section', null, 'agent-exchange'); exchange.append(el('h4', '我方送出球员与新合同'));
   const roles = {CORE:'核心',STARTER:'主力',ROTATION:'轮换',BENCH:'替补'};
   for (const asset of exchangeAssets) {
    const player = exchangePlayers.find(p => p.id === asset.playerId);
    exchange.append(el('p', player && player.name ? player.name : '球员姓名待核对'));
    facts(exchange, [['接收球队', target.fromClubName], ['新合同年薪', money(asset.annualSalary)], ['新合同年限', asset.contractYears], ['队内定位', roles[asset.squadRole] || '—']]);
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
  if((terms.installments||[]).length){const schedule=el('section');schedule.append(el('h4','后续付款'));for(const payment of terms.installments)schedule.append(el('p',`第 ${payment.sequenceNumber} 期：${money(payment.amount)}${payment.dueAt?' · '+projectTime(payment.dueAt):''}`));card.append(schedule);}
  const finance=snap.finance||{},costs=el('details');costs.append(el('summary','查看当前资金'));facts(costs,[['现金余额',finance.cashBalance==null?null:money(finance.cashBalance)],['已预留',finance.reservedObligations==null?null:money(finance.reservedObligations)]]);if(finance.cashBalance!=null||finance.reservedObligations!=null)card.append(costs);
  const row = el('div', null, 'agent-approval-actions');
  const confirm = button(actionLabels[snap.action] || '确认执行', async () => { confirm.disabled = true; try { await approve(a.id, 'confirm'); } finally { confirm.disabled = state.needsSync; } }, 'primary');
  const reject = button('拒绝并调整', () => approve(a.id, 'reject')); reject.disabled = pendingApprovals.has(state.run.id + ':' + a.id); confirm.disabled = reject.disabled || exchangeNamesMissing; row.append(confirm, reject); card.append(row); return card;
 }
 function scoutingCards(run) {
  const latest = Math.max(0, ...run.messages.filter(m => m.role === 'user').map(m => Number(m.sequence) || 0)), reports = new Map();
  const published=new Set(run.messages.filter(m=>m.scoutingBasis).map(m=>m.scoutingBasis.reportId));
  for (const step of run.steps || []) {
   if (!['trade_read','verified_scouting_read'].includes(step.toolName) || step.status !== 'SUCCEEDED') continue;
   try { const report = JSON.parse(step.resultJson); if (report && (!report.reportId||published.has(report.reportId)) && report.saveId === run.lineupId && ['squad_analysis', 'candidates', 'comparison'].includes(report.reportType) && Array.isArray(report.players)) reports.set(report.reportType, report); } catch (_) {}
  }
  return Array.from(reports.values()).sort((a, b) => Number(a.latestUserSequence) - Number(b.latestUserSequence) || Number(a.generatedAt || 0) - Number(b.generatedAt || 0)).map(report => {
   const current = Number(report.latestUserSequence) === latest && (run.scoutingCurrentReportId === undefined || report.reportId === run.scoutingCurrentReportId), card = scoutingCard(report, current, run);
   if (current) return card;
   const history = el('details', null, 'agent-scouting-history'); history.append(el('summary', '历史报告：' + {squad_analysis:'阵容资料分析',candidates:'候选球员',comparison:'球员对比'}[report.reportType]), card); return history;
  });
 }
 function playerMiniCard(p, report, index) {
  const profile=p.playerProfile||{},source=p.subjectRef||'',real=profile.realPlayerId||(p.originType==='REAL'&&source.startsWith('REAL:')?source:null),game=profile.gamePlayerId||(p.originType==='GAME'&&source.startsWith('GAME:FC26:PLAYER:')?source:null),snapshot=profile.gameSnapshotId||report&&report.meta&&report.meta.attributeSnapshotId;
  const card=el('div',null,'agent-player-mini'),name=p.name||'未命名球员';
  const portrait=profile.portraitId||real||game;
  if(window.fcMedia&&window.fcMedia.image)card.append(window.fcMedia.image('player',portrait,name,'agent-player-photo'));else card.append(el('span','暂无头像','agent-player-photo agent-player-placeholder'));
  const info=el('div',null,'agent-player-copy');info.append(el('h4',(index==null?'':(index+1)+'. ')+name));
  const age=p.age!=null?p.age:p.values&&p.values.age,position=p.position||p.values&&p.values.position;
  info.append(el('p',[p.clubName||(p.availability==='FREE_AGENT'?'模拟自由球员':''),position||'',age==null?null:age+' 岁（项目）'].filter(Boolean).join(' · '),'agent-hint'));
  const validReal=typeof real==='string'&&real.startsWith('REAL:'),validGame=typeof game==='string'&&game.startsWith('GAME:FC26:PLAYER:')&&snapshot;
  if(validReal||validGame){const link=el('a',validReal?'查看球员详情 ↗':'查看 FC 资料 ↗','agent-player-detail');link.href=validReal?'#players':'#game';link.setAttribute('aria-label','查看 '+name+(validReal?' 的球员详情':' 的 FC 资料'));link.addEventListener('click',event=>{event.preventDefault();attempt(async()=>{await close();window.dispatchEvent(new CustomEvent(validReal?'fc:open-real-record':'fc:open-game-player',{detail:validReal?{type:'PLAYER',subjectId:real,seasonId:profile.seasonId||undefined}:{subjectId:game,version:snapshot}}));});});info.append(link);}else info.append(el('small','详情暂未关联','agent-hint'));
  card.append(info);return card;
 }
 function scoutingCard(report, current, run) {
  const card = el('section', null, 'agent-card agent-scouting'), kind = report.reportType, meta = report.meta || {};
  const title = {squad_analysis:'阵容资料分析', candidates:'候选球员', comparison:'球员对比'}[kind];
  card.append(el('h3', (current ? '' : '上次') + title));
  if (!current) card.append(el('p', '旧条件下的结果，仅供回看。', 'agent-hint'));
  const sourceInfo=el('details',null,'agent-data-info');sourceInfo.append(el('summary','数据说明'));
  sourceInfo.append(el('p',report.scope,'agent-hint'));
  sourceInfo.append(el('p', report.verifiedExplanation && ['SCOUTING_FACTS_V1','SCOUTING_FACTS_V2'].includes(report.verifiedExplanation.version) ? '依据项目数据生成。' : '历史版本数据，可重新查询。', 'agent-hint'));
  if(report.generatedAt)sourceInfo.append(el('p','更新于 '+new Date(report.generatedAt).toLocaleString(),'agent-hint'));
  const shown = report.players.length, numeric = value => value === null || value === undefined || String(value).trim() === '' ? '—' : String(value);
  const metricDefs=Array.isArray(report.metricDefinitions)?report.metricDefinitions:[], metricLabels=Object.fromEntries(metricDefs.map(d=>[d.code,d.label])), extraMetrics=metricDefs.filter(d=>d.focused&&!['overallrating','potential'].includes(d.code));
  if (kind === 'squad_analysis') {
   const summary = report.summary || {}, finance = report.finance || {};
   facts(card, [['可用球员', `${summary.totalPlayers} 人（读取 ${summary.observedPlayers} 人）`], ['已知总评均值', summary.meanKnownOverall == null ? '—' : `${summary.meanKnownOverall}（${summary.knownOverallCount} 人有数据）`], ['可用预算', money(finance.availableBudget)], ['已预留义务', money(finance.reservedObligations)]]);
   const assessment=report.squadAssessment;
   if(assessment&&assessment.version==='SQUAD_ASSESSMENT_V1'){
    card.append(el('p',assessment.coverageText));const advice=el('ul',null,'agent-squad-advice');
    for(const item of assessment.recommendations||[])advice.append(el('li',item.text));const adviceDetails=el('details');adviceDetails.append(el('summary',`查看完整补强建议（${(assessment.recommendations||[]).length} 条）`),advice);card.append(adviceDetails);
    const coverage=el('details');coverage.append(el('summary','查看位置覆盖与能力依据'));
    for(const group of assessment.positionGroups||[]){const row=el('section');row.append(el('h4',`${group.label} ${group.position} · 已知可踢 ${group.eligibleCount} 人`));facts(row,[['主位置人数',group.primaryCount],['当前阵型需求',group.requiredCount]]);if(group.depthNote)row.append(el('p',group.depthNote,'agent-hint'));facts(row,Object.entries(group.metrics||{}).map(([code,s])=>[metricLabels[code]||code,`已知 ${s.knownCount} 人 · 均值 ${numeric(s.mean)} · 最低 ${numeric(s.min)} / 最高 ${numeric(s.max)}`]));coverage.append(row);}card.append(coverage);sourceInfo.append(el('p',assessment.basis,'agent-hint'));
   }else{const positions = Object.entries(summary.knownPositions || {}).map(([name, count]) => `${name} ${count} 人`);card.append(el('p', positions.length ? '项目已知位置：' + positions.join('、') : '项目未提供可核实的位置，当前不能判断哪个位置最薄弱。'));}
   if (!summary.complete) card.append(el('p', '本次名单未全部读取，统计仅代表当前样本。', 'agent-hint'));
   if(extraMetrics.length){const statistics=el('details');statistics.append(el('summary','查看全队能力统计'));facts(statistics,extraMetrics.map(d=>{const s=(report.metricStatistics||{})[d.code]||{};return [d.label,`已知均值 ${numeric(s.mean)} · ${s.knownCount||0} 人有数据`];}));card.append(statistics);}
  } else {
   const sorts = {simulatedValue:'模拟估值', overallrating:'FC 总评', potential:'FC 潜力', age:'项目年龄', salary:'项目年薪', name:'姓名', club:'球队', contractDaysRemaining:'合同剩余天数', gameContractEndYear:'FC快照到期年份（仅年份）', releaseClauseAmount:'模拟解约金', requestedOrder:'指定球员顺序'};
   card.append(el('p', `展示 ${shown} 人 / 符合范围 ${meta.total == null ? '—' : meta.total} 人${kind === 'candidates' ? ` · 第 ${meta.page || 1} 页` : ''}`));
   if (meta.sortBy) card.append(el('p', `排序：${sorts[meta.sortBy] || metricLabels[meta.sortBy] || meta.sortBy}${meta.sortBy === 'requestedOrder' ? '' : meta.sortDirection === 'desc' ? '，从高到低' : '，从低到高'}`, 'agent-hint'));
   if (kind === 'candidates') {
    if (meta.orderingNote) card.append(el('p', meta.orderingNote, 'agent-hint'));
    if (meta.remainingAfterPage != null) card.append(el('p', `共 ${meta.totalPages} 页；本页之后还剩 ${meta.remainingAfterPage} 人。`, 'agent-hint'));
    const labels = {q:'关键词', keyword:'关键词', position:'位置', positions:'位置', leagueId:'联赛', clubId:'球队', originType:'资料来源', contractStatus:'合同状态', birthDateMin:'生日下限', birthDateMax:'生日上限', gameJoinDateMin:'FC原球队入队日期下限', gameJoinDateMax:'FC原球队入队日期上限', preferredFoot:'惯用脚', ageMin:'最低年龄', ageMax:'最高年龄', simulatedValueMin:'模拟估值下限（GBP）', simulatedValueMax:'模拟估值上限（GBP）', salaryMin:'年薪下限（GBP）', salaryMax:'年薪上限（GBP）', overallMin:'最低 FC 总评', overallMax:'最高 FC 总评', potentialMin:'最低 FC 潜力', potentialMax:'最高 FC 潜力', attributeCode:'项目能力指标', minValue:'指标下限', maxValue:'指标上限', ranges:'能力区间', contractDaysMin:'合同剩余天数下限', contractDaysMax:'合同剩余天数上限', gameContractEndYearMin:'FC快照到期年份下限', gameContractEndYearMax:'FC快照到期年份上限', releaseClauseMin:'模拟解约金下限（GBP）', releaseClauseMax:'模拟解约金上限（GBP）'};
    const sourceCriteria=report.criteria||{}, criteria = Object.entries(sourceCriteria).filter(([key]) => labels[key]&&!['attributeCode','minValue','maxValue','ranges'].includes(key)).map(([key, value]) => [labels[key], key==='preferredFoot'?({LEFT:'左脚',RIGHT:'右脚',UNKNOWN:'—'}[value]||String(value)):String(value)]);
    const interval=r=>[r.min==null?'':`至少 ${r.min}`,r.max==null?'':`至多 ${r.max}`].filter(Boolean).join('，')||'须有已知值';
    if(sourceCriteria.attributeCode)criteria.push([metricLabels[sourceCriteria.attributeCode]||sourceCriteria.attributeCode,interval({min:sourceCriteria.minValue,max:sourceCriteria.maxValue})]);
    if(sourceCriteria.ranges)try{for(const r of JSON.parse(sourceCriteria.ranges))criteria.push([metricLabels[r.code]||r.code,interval(r)]);}catch(_){criteria.push(['能力范围','资料无法读取，请重新查询']);}
    if (criteria.length) { const filters = el('details'); filters.append(el('summary', '查看本次筛选条件')); facts(filters, criteria); card.append(filters); }
   }
  }
  const missing = report.missingCounts || {}, missingLabels = {position:'位置', age:'年龄', annualSalary:'年薪', overallrating:'总评', potential:'潜力'};
  const gaps = Object.entries(missingLabels).filter(([k]) => missing[k] > 0).map(([k, label]) => `${label} ${missing[k]} 人暂无数据`);
  if (gaps.length) sourceInfo.append(el('p', '缺少资料：' + gaps.join('；'), 'agent-hint'));
  const metricGaps=extraMetrics.filter(d=>(report.metricMissingCounts||{})[d.code]>0).map(d=>`${d.label} ${report.metricMissingCounts[d.code]} 人暂无数据`);if(metricGaps.length)sourceInfo.append(el('p','关注指标的资料缺口：'+metricGaps.join('；'),'agent-hint'));
  if(kind==='comparison'&&report.players.length){const wrap=el('div',null,'agent-comparison'),table=el('table');const head=el('tr');head.append(el('th','指标'));report.players.forEach(p=>head.append(el('th',p.name)));table.append(head);const rows=[['FC 总评',p=>numeric((p.gameAttributes||{}).overallrating)],['FC 潜力',p=>numeric((p.gameAttributes||{}).potential)],['模拟估值',p=>money(p.simulatedValuation)],...extraMetrics.map(d=>[d.label,p=>numeric((p.gameAttributes||{})[d.code])])];for(const [label,value] of rows){const row=el('tr');row.append(el('th',label));report.players.forEach(p=>row.append(el('td',value(p))));table.append(row);}wrap.append(table);card.append(wrap);}
  const list = el(kind === 'squad_analysis' ? 'details' : 'div', null, 'agent-candidate-list');
  if (kind === 'squad_analysis') list.append(el('summary', `查看 ${shown} 名球员的项目数据`));
  report.players.forEach((p, index) => {
   const row = el('article', null, 'agent-candidate');row.append(playerMiniCard(p,report,index));
   const attrs = p.gameAttributes || {}, status = {AVAILABLE:'读取时可谈判', FREE_AGENT:'已确认模拟自由球员', NEGOTIATION_LOCKED:'已被报价占用', LOANED_OUT:'租借中', PENDING_REVIEW:'归属待核对'};
   if(kind!=='comparison')facts(row, [['FC 总评 / 潜力', `${numeric(attrs.overallrating)} / ${numeric(attrs.potential)}`], ['模拟估值', money(p.simulatedValuation)]]);
   if(extraMetrics.length&&kind!=='comparison'){const metrics=el(extraMetrics.length>5?'details':'div');if(extraMetrics.length>5)metrics.append(el('summary',`查看 ${extraMetrics.length} 项关注能力`));facts(metrics,extraMetrics.map(d=>[d.label,numeric(attrs[d.code])]));row.append(metrics);}
   const playerInfo=el('details');playerInfo.append(el('summary','球员资料'));facts(playerInfo,[['位置',p.position||'—'],...(p.positionOrigin==='GAME_FC26'?[['主位置',p.primaryPosition||'—'],['兼任位置',(p.secondaryPositions||[]).join(' / ')||'无已知兼任'],['位置来源','FC26 游戏快照']]:[]),['项目年薪',p.annualSalary==null?'待协商':money(p.annualSalary)],['年龄（模拟设定）',numeric(p.age)],['状态',status[p.availability]||'—']]);
   playerInfo.append(el('p', '潜力减总评：' + numeric(p.ratingGap) + '（算术差，不是成长预测）', 'agent-hint'));
   const source = {SIMULATED_FROM_GAME_RATING:'根据游戏能力规则计算', SIMULATED_DEFAULT:'默认模拟规则估值', SIMULATED_USER:'用户模拟设定'};
   playerInfo.append(el('p', source[p.valuationSource] || '项目模拟估值', 'agent-hint'));row.append(playerInfo);
   const owned=p.owningClub===report.clubId&&p.playingClub===report.clubId,external=p.owningClub!==report.clubId&&p.playingClub!==report.clubId;
   if(current&&run&&run.id&&['AVAILABLE','FREE_AGENT'].includes(p.availability)&&(owned||external)){const actions=el('div',null,'agent-candidate-actions');for(const operation of owned?['SELL','LOAN_OUT']:['BUY','LOAN_IN','SWAP']){const choose=button(operationLabels[operation],()=>chooseCandidate(run,report,p,operation));choose.disabled=state.busy||state.needsSync||!!state.switchToken||!!state.localCommands;actions.append(choose);}row.append(actions);}
   list.append(row);
  });sourceInfo.append(el('p',report.note,'agent-hint'));if(report.metricNote)sourceInfo.append(el('p',report.metricNote,'agent-hint'));card.append(list,sourceInfo);return card;
 }
 function scoutingBrief(report) {
  if(!report||report.includesSquadAnalysis||!report.verifiedExplanation||!['SCOUTING_FACTS_V1','SCOUTING_FACTS_V2'].includes(report.verifiedExplanation.version))return null;
  const players=report.players||[],kind=report.reportType;
  if(kind==='squad_analysis'){const s=report.summary||{},f=report.finance||{},a=report.squadAssessment;let text=`球队共有 ${s.totalPlayers} 人${s.complete?'':'，本次只读取其中 '+s.observedPlayers+' 人'}，已知总评均值 ${s.meanKnownOverall==null?'—':s.meanKnownOverall}。\n可用预算 ${money(f.availableBudget)}。`;if(a&&a.version==='SQUAD_ASSESSMENT_V1'){text+='\n'+a.coverageText;const recommendations=a.recommendations||[],lines=[...recommendations.filter(r=>['POSITION_GAP','DEPTH'].includes(r.kind)).slice(0,1),...recommendations.filter(r=>!['COVERAGE','POSITION_GAP','DEPTH'].includes(r.kind)).slice(0,3)];for(const r of lines)text+='\n'+r.text;}else if(!Object.keys(s.knownPositions||{}).length)text+='\n缺少位置资料，暂时无法判断哪个位置需要补强。';return text;}
  if(kind==='candidates'&&players.length&&report.criteria&&report.criteria.sortBy==='overallrating'&&report.criteria.sortDirection==='desc'){return (report.criteria.scope==='ALL_PLAYERS'?'在当前存档全部球员中':'在当前可交易候选中')+'，按总评降序：'+players.map(p=>p.name+'（'+(p.gameAttributes&&p.gameAttributes.overallrating!=null?p.gameAttributes.overallrating:'—')+'）').join('、')+'。同分球员不分高下。';}
  if(kind==='candidates')return players.length?`找到 ${report.meta&&report.meta.total!=null?report.meta.total:players.length} 名符合条件的球员，本次展示 ${players.length} 名。可以继续比较，或选择交易方向。`:'没有找到符合当前条件的球员。可以调整筛选条件后再找。';
  if(kind!=='comparison')return null;
  const labels=Object.fromEntries((report.metricDefinitions||[]).map(d=>[d.code,d.label]));labels.overallrating='总评';labels.potential='潜力';labels.simulatedValuation='模拟估值';labels.annualSalary='项目年薪';
  const claims=(report.verifiedExplanation.claims||[]).filter(c=>c.kind==='comparison'),lines=[];
  for(const c of claims.filter(c=>!['simulatedValuation','annualSalary'].includes(c.field)).slice(0,4)){
   const left=players.find(p=>p.id===c.leftPlayerId),right=players.find(p=>p.id===c.rightPlayerId),label=labels[c.field];if(!left||!right||!label)continue;
   if(c.relation==='EQ')lines.push(`${left.name} 与 ${right.name}的${label}相同（${c.leftValue}）。`);
   else if(['GT','LT'].includes(c.relation))lines.push(`${c.relation==='GT'?left.name:right.name} 的${label}高 ${c.difference}（${left.name} ${c.leftValue} / ${right.name} ${c.rightValue}）。`);
  }
  const costs=claims.find(c=>c.field==='simulatedValuation');if(costs){const left=players.find(p=>p.id===costs.leftPlayerId),right=players.find(p=>p.id===costs.rightPlayerId);if(left&&right)lines.push(`模拟估值：${left.name} ${money(costs.leftValue)}，${right.name} ${money(costs.rightValue)}。`);}
  if(!lines.length)return '已整理所选球员的已知数据。缺失指标显示为—。';
  return lines.join('\n');
 }
 function reportForMessage(run,message){
  if(!message.scoutingBasis||!message.scoutingBasis.reportId)return null;
  for(let i=run.steps.length-1;i>=0;i--){
   const step=run.steps[i];
   if(step.status!=='SUCCEEDED'||!['trade_read','verified_scouting_read'].includes(step.toolName))continue;
   try{
    const report=JSON.parse(step.resultJson);
    if(report.saveId!==run.lineupId||report.reportId!==message.scoutingBasis.reportId||Number(report.latestUserSequence)!==Number(message.scoutingBasis.latestUserSequence))continue;
    const prior=run.steps.find(candidate=>candidate.status==='SUCCEEDED'&&candidate.toolName==='verified_scouting_read'&&Number(candidate.sequenceNumber)===Number(step.sequenceNumber)-1);
    if(report.reportType==='candidates'&&step.toolName==='verified_scouting_read'&&prior){
     try{
      const squad=JSON.parse(prior.resultJson);
      report.includesSquadAnalysis=squad.reportType==='squad_analysis'&&squad.saveId===report.saveId&&squad.scenarioId===report.scenarioId&&squad.clubId===report.clubId&&Number(squad.latestUserSequence)===Number(report.latestUserSequence);
     }catch(_){}
    }
    return report;
   }catch(_){}
  }
  return null;
 }
 function messageBubble(m, latest, currentReportId, report) {
  if(m.internal||m.text==='需求已更新，正在按本轮条件重新查询；旧报告不作为当前推荐或比较依据。'||m.role==='tool'||m.role==='assistant'&&m.toolName)return null;
  const text=conversationText(m);if(!text)return null;
  const stale=m.tradeFactsHistorical || m.tradeFactsBasis && Number(m.tradeFactsBasis.latestUserSequence)!==latest || m.scoutingHistorical || m.scoutingBasis && (Number(m.scoutingBasis.latestUserSequence)!==latest || currentReportId!==undefined && m.scoutingBasis.reportId!==currentReportId);
  if(stale && m.toolName)return null;
  const brief=!stale&&m.scoutingBasis&&report&&report.reportId===m.scoutingBasis.reportId&&Number(report.latestUserSequence)===latest?scoutingBrief(report):null;
  const bubble=el('div',null,'agent-message '+m.role);bubble.append(el('small',m.role==='user'?'你':'交易 Agent'),document.createTextNode(brief||text));
  if(brief){const explanation=el('details',null,'agent-full-explanation');explanation.append(el('summary','查看完整分析'),el('p',text));bubble.append(explanation);}
  if(m.contractSearch&&m.questionBasis&&Number(m.questionBasis.latestUserSequence)===latest){const r=m.contractSearch;for(const [key,label] of [['exactPlayers','按精确日期符合'],['yearPlayers','按FC年份确定符合'],['possiblePlayers','边界待确认，可能符合']]){const rows=r[key]||[];if(!rows.length)continue;const group=el('details',null,'agent-contract-results');group.append(el('summary',`${label}（${rows.length} 人）`));const list=el('ol');let shown=0;const more=button('继续显示',()=>append());function append(){for(const p of rows.slice(shown,shown+20)){const item=el('li');item.append(playerMiniCard(p,null,null),document.createTextNode(` · ${key==='exactPlayers'?`${projectTime(p.contractEndAt)}到期，剩${p.contractDaysRemaining}天`:`FC快照 ${p.gameContractEndYear} 年到期${key==='possiblePlayers'?'，具体月日待确认':''}`}`));list.append(item);}shown=Math.min(rows.length,shown+20);more.hidden=shown>=rows.length;more.textContent=`继续显示（还有 ${rows.length-shown} 人）`;}append();group.append(list,more);bubble.append(group);}}
  if(Array.isArray(m.playerCards)&&m.playerCards.length){const cards=el('div',null,'agent-answer-players');for(const p of m.playerCards)cards.append(playerMiniCard(p,null,null));bubble.append(cards);}
  if(!stale)return bubble;
  const previous=el('details',null,'agent-scouting-history');previous.append(el('summary','查看之前的分析'),bubble);return previous;
 }
 async function approve(id, action) {
  if (state.needsSync || state.switchToken || !scopedRun()) throw new Error('请先完成存档切换或恢复连接。');
  const runId = state.run.id, selected = state.selected, key = runId + ':' + id; if (pendingApprovals.has(key)) return;
  if(state.localCommands||state.pendingMessage||state.pendingCreate)throw new Error('正在核对新消息或操作，请等待最新方案。');
  if(input.value.trim())throw new Error('输入框里还有未发送的条件，请先发送或清空，再确认方案。');
  pendingApprovals.add(key); invalidateView(); const generation = state.generation; render();
  try { const result = await api('/runs/' + runId + '/approvals/' + id + '/' + action, 'POST', {}); if (!inView(generation, selected, runId)) return; state.run = result; render(); window.dispatchEvent(new CustomEvent('fc:agent-trade-updated', { detail: { lineupId: selected } })); }
  finally { pendingApprovals.delete(key); if (selected === state.selected && state.run && state.run.id === runId) render(); }
  if(selected===state.selected&&state.run&&state.run.id===runId&&state.run.status==='READY')await pump();
 }
 function render() {
  renderTasks();
  if (state.run && state.run.lineupId !== state.selected) state.run = null;
  renderStatus(); const scroll = messages.scrollHeight - messages.scrollTop - messages.clientHeight < 100; messages.replaceChildren();
  if (!state.run || !state.run.messages.length) { const empty = el('div', null, 'agent-empty'); empty.append(el('h3', '告诉我你想怎么补强球队'), el('p', '我会结合当前存档、球队和预算查找选择。有不明确的条件会问你，谈妥后再请你确认。'), el('p', '例如：“我想租一名中场，预算不高，先帮我看看。”')); messages.append(empty); }
  if (state.run) {
   const latest=Math.max(0,...state.run.messages.filter(m=>m.role==='user').map(m=>Number(m.sequence)||0));for (const m of state.run.messages) { const bubble=messageBubble(m,latest,state.run.scoutingCurrentReportId,reportForMessage(state.run,m));if(bubble)messages.append(bubble); }
   const requirements=state.run.requirements;
   if(state.run.status==='WAITING_INPUT'&&state.run.recruitment&&requirements&&Number(requirements.latestUserSequence)===latest&&(requirements.unresolved||[]).includes('operation')){const choices=el('div',null,'agent-quick-replies');for(const op of state.run.recruitment.direction==='OUTGOING'?['SELL','LOAN_OUT']:['BUY','LOAN_IN','SWAP']){const run=state.run,choice=button(operationLabels[op],()=>answerDirection(run,op));choice.disabled=state.busy||state.needsSync||!!state.switchToken||!!state.localCommands;choices.append(choice);}messages.append(choices);}
   for (const card of scoutingCards(state.run)) messages.append(card);
   if (!state.needsSync && !state.pendingMessage && !state.localCommands && state.run.approval && state.run.approval.status === 'PENDING') messages.append(approvalCard(state.run.approval));
   if (state.run.evidence.length) { const sources = el('details', null, 'agent-evidence'); sources.append(el('summary', `外部参考来源（${state.run.evidence.length}，待核实）`)); for (const e of state.run.evidence) { const item = el('p'); try { const u = new URL(e.url); if (['http:', 'https:'].includes(u.protocol)) { const a = el('a', e.title || e.url); a.href = u.href; a.target = '_blank'; a.rel = 'noopener noreferrer'; item.append(a); } } catch (_) {} item.append(el('small', ` · ${e.publishedAt || '—'} · 读取于 ${new Date(e.retrievedAt).toLocaleString()}`)); sources.append(item); } messages.append(sources); }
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
  const visible=followup.view&&settingsPane.hidden;workspace.hidden=!settingsPane.hidden;taskPane.hidden=!visible;historyRow.hidden=followup.view;messages.hidden=composer.hidden=visible||!settingsPane.hidden;chatTab.disabled=taskTab.disabled=!!followup.pending;chatTab.setAttribute('aria-pressed',String(!followup.view));taskTab.setAttribute('aria-pressed',String(followup.view));
  saveSelect.disabled=historySelect.disabled=!!followup.pending||!!state.localCommands||!!state.switchToken;if(!visible)return;taskPane.replaceChildren();
  taskPane.append(el('p','管理分期、租借和附加条款。付款与归还均需你确认。','agent-hint'));
  if(followup.pending){taskPane.append(el('p','事项请求正在核对，原目标和预算已保留。'),button('恢复事项请求',()=>prepareTask(true)));return;}
  const filters=el('div',null,'agent-task-filters');
  const select=(label,key,options)=>{const wrap=el('label',label),control=el('select');control.setAttribute('aria-label',label);for(const [value,name] of options)control.add(new Option(name,value));control.value=followup.filters[key];control.disabled=followup.loading||!state.selected;control.addEventListener('change',()=>attempt(async()=>{followup.filters[key]=control.value;followup.page=1;await loadTasks();}));wrap.append(control);filters.append(wrap);};
  select('事项类型','targetKind',[['ALL','全部类型'],['OBLIGATION','付款义务'],['CLAUSE','附加条款'],['LOAN','租借管理']]);
  select('事项状态','status',[['ALL','全部状态'],['PENDING','待支付'],['ACTIVE','进行中'],['SETTLED','已结算'],['BOUGHT_OUT','已买断'],['RETURNED','已归还'],['LAPSED','已失效'],['EXERCISE_REQUESTED','已申请购买权'],['EXERCISED','购买权已实现']]);
  select('到期筛选','dueStatus',[['ALL','全部到期状态'],['DUE','已到期（系统时间）'],['UPCOMING','未到期'],['UNKNOWN','日期待核对'],['CLOSED','已处理'],['NOT_APPLICABLE','不按日期到期']]);
  const players=(followup.data&&followup.data.players||[]).map(p=>[p.id,p.name]);if(followup.filters.playerId&&!players.some(p=>p[0]===followup.filters.playerId))players.push([followup.filters.playerId,'当前筛选球员']);select('事项球员','playerId',[['','全部球员'],...players]);taskPane.append(filters,button('刷新事项',loadTasks));
  if(followup.loading){taskPane.append(el('p','正在读取当前事项…'));return;}const data=followup.data;if(!data){taskPane.append(el('p',state.selected?'点击刷新读取事项。':'请先选择阵容存档。'));return;}
  taskPane.append(el('p','电脑系统时间：'+projectTime(data.simulationClock)+(data.timeZone?' · '+data.timeZone:'')+'。到期不会自动归还或付款。','agent-hint'));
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
  settingsPane.replaceChildren(); settingsPane.hidden = false; workspace.hidden=taskPane.hidden=true; scope.hidden = messages.hidden = composer.hidden = true;
  settingsPane.append(el('h3', '连接你的模型'), el('p', '模型将收到你在此对话中的内容及完成任务所需的存档数据。API Key 加密保存在服务器，不会显示或保存在浏览器中。', 'agent-hint'));
  const provider = el('select'), model = el('input'), key = el('input'), base = el('input'), web = el('input'); key.type = 'password'; key.autocomplete = 'new-password'; key.placeholder = s.configured ? '已保存；留空保留原 Key' : '填写 API Key'; model.required = true; model.maxLength = 160; key.maxLength = 4096; base.type = 'url'; web.type = 'checkbox'; web.checked = s.webEnabled;
  for (const p of s.providers) provider.add(new Option(p.name, p.id)); provider.value = s.provider; model.value = s.modelName; base.value = s.baseUrl;
  const field = (title, control) => { const label = el('label', title); label.append(control); settingsPane.append(label); return label; };
  field('供应商 / 接口类型', provider); field('模型名称', model); field('API Key', key); const baseLabel = field('API 地址（例如 https://example.com/v1）', base); const webLabel = field('允许使用供应商联网辅助', web); webLabel.className = 'agent-check';
  const hint = el('p', '', 'agent-hint'); settingsPane.append(hint);
  function updateProvider(changed) { const p = s.providers.find(p => p.id === provider.value); baseLabel.hidden = !p.customUrl; base.required = !!p.customUrl; if (changed) { base.value = p.baseUrl; model.value = p.suggestedModel || ''; key.value = ''; key.placeholder = '更换接口须重新填写 API Key'; } hint.textContent = p.webSearch ? 'DeepSeek 支持同一 API Key 的搜索/网页读取，供应商会按实际调用计费。' : '此接口支持对话和交易工具；当前联网适配仅在 DeepSeek 提供。'; }
  provider.addEventListener('change', () => updateProvider(true)); updateProvider(false);
  const models=el('select'),modelNote=el('p','选定供应商并填写 Key 后获取列表；也可手动填写模型名称。','agent-hint');models.add(new Option('请选择模型',''));models.disabled=true;field('供应商模型列表',models);settingsPane.append(modelNote);let modelRevision=0;
  const invalidateModels=()=>{modelRevision++;models.replaceChildren(new Option('请选择模型',''));models.disabled=true;modelNote.textContent='配置已变化，请重新获取模型列表。';};
  provider.addEventListener('change',invalidateModels);key.addEventListener('input',invalidateModels);base.addEventListener('input',invalidateModels);
  models.addEventListener('change',()=>{if(models.value)model.value=models.value;});
  const fetchModels=button('获取可用模型',async()=>{guard();const revision=++modelRevision;fetchModels.disabled=true;modelNote.textContent='正在获取所选供应商的模型列表…';try{const result=await api('/settings/models','POST',{provider:provider.value,apiKey:key.value.trim(),baseUrl:base.value.trim()});guard();if(revision!==modelRevision)return;models.replaceChildren(new Option('请选择模型',''));for(const item of result.items||[])models.add(new Option(item.label===item.id?item.id:item.label+' · '+item.id,item.id));models.disabled=!(result.items||[]).length;models.value=(result.items||[]).some(item=>item.id===model.value)?model.value:'';modelNote.textContent=result.partial?'已读取部分模型，列表较长；可手动填写其他模型名称。':models.disabled?'未返回可选模型，请手动填写名称。':'模型列表已获取；选择后请测试连接，再用训练问题确认工具支持。';}catch(error){if(revision===modelRevision){models.replaceChildren(new Option('请选择模型',''));models.disabled=true;modelNote.textContent='获取失败：'+app.failureMessage(error)+'；仍可手动填写模型名称。';}}finally{fetchModels.disabled=false;}});settingsPane.append(fetchModels);
  const row = el('div', null, 'agent-controls'), submit = el('button', '保存配置', 'primary'); submit.type = 'submit';
  row.append(submit, button('测试当前配置', async () => { guard(); if (!settingsPane.reportValidity()) return; hint.textContent = '正在测试当前填写的配置…'; const result = await api('/settings/test', 'POST', { provider: provider.value, modelName: model.value.trim(), apiKey: key.value.trim(), baseUrl: base.value.trim() }); guard(); hint.textContent = result.connected ? '当前配置已连接：' + result.reply + '。点击保存配置后用于对话。' : '连接失败'; }), button('返回对话', () => { settingsPane.hidden = true; scope.hidden = messages.hidden = composer.hidden = false; render(); })); settingsPane.append(row);
  settingsPane.onsubmit = event => { event.preventDefault(); attempt(async () => { guard(); submit.disabled = true; try { state.settings = await api('/settings', 'PUT', { provider: provider.value, modelName: model.value.trim(), apiKey: key.value.trim(), baseUrl: base.value.trim(), webEnabled: web.checked, maxSteps: s.maxSteps, expectedVersion: s.version }); guard(); s.version = state.settings.version; key.value = ''; key.placeholder = '已保存；留空保留原 Key'; hint.textContent = '配置已保存。可以测试连接，然后返回对话。'; } finally { submit.disabled = false; } }); };
 }
 root.addEventListener('keydown', event => { if (event.key === 'Escape') attempt(close); });
 window.addEventListener('fc:session', () => {
  const session = app.getSession(), user = session.user, revision = session.revision === undefined ? session.csrfToken : session.revision;
  if ((user && user.id) !== state.userId || revision !== state.sessionRevision) {
   invalidateView(); state.identityEpoch++; state.sessionRevision = revision; state.run = null; state.settings = null; state.saves = []; state.selected = ''; state.needsSync = false;
   state.pendingCreate = state.pendingMessage = state.submitting = null; clearTasks();followup.view=false; state.switchToken = null; state.peerDirty = false; state.localCommands = 0; peerReading = false; pendingApprovals.clear(); state.userId = user && user.id;
   input.value = ''; settingsPane.querySelectorAll('input').forEach(n => { n.value = ''; }); settingsPane.onsubmit = null; settingsPane.replaceChildren(); settingsPane.hidden = true;
   workspace.hidden=scope.hidden = messages.hidden = composer.hidden = false; tradePanel.replaceChildren();saveSelect.replaceChildren(new Option('选择存档', '')); historySelect.replaceChildren(new Option('暂无对话', ''));
   messages.replaceChildren(); errorBox.hidden = true; renderStatus(); if (!root.hidden) attempt(open);
  }
 });
 window.addEventListener('fc:agent-context', event => { if (root.hidden && event.detail && event.detail.lineupId) state.selected = event.detail.lineupId; });
})();
