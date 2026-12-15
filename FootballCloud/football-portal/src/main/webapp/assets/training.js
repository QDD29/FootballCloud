// 用途：展示训练列表、预览、确认和训练助理面板。
(() => {
  'use strict';
  const app = window.fcApp;
  const host = document.querySelector('#training-view');
  if (!app || !host) return;
  const panel = document.createElement('section');
  panel.id = 'training-panel';
  panel.className = 'panel training-panel';
  panel.hidden = true;
  panel.innerHTML = `<div class="panel-heading"><div class="workspace-illustrated-heading"><div><span class="section-kicker">备战方案</span><h2 id="training-title">球员训练</h2></div><img class="workspace-heading-art" src="assets/artwork/tactical-board.png" alt="" width="72" height="72"></div><button id="training-close" type="button" class="quiet-button">返回我的空间</button></div>
    <div id="training-status" class="directory-status" role="status"></div>
    <div class="training-target"><div class="training-target-person"><span>目标球员：</span><span id="training-target-avatar"></span><strong id="training-target-name">尚未选择</strong><span id="training-target-state" role="status"></span></div><select id="training-player" hidden aria-label="当前训练球员"></select><div id="training-player-choice"></div></div>
    <nav class="training-mobile-tabs" aria-label="训练页面"><button id="training-setup-tab" type="button">训练设置</button><button id="training-ability-tab" type="button">能力与进度</button></nav>
    <div class="training-workspace"><section class="training-setup-pane"><h3>训练设置</h3><div class="training-grid"><fieldset class="training-choice-field"><legend>训练方向</legend><select id="training-direction" hidden aria-label="训练方向"><option value="SHOOTING">射门</option><option value="PASSING">传球</option><option value="FITNESS">体能与速度</option><option value="DEFENDING">防守</option><option value="GOALKEEPING">门将</option></select><div id="training-direction-buttons" class="training-choice-group"></div></fieldset><fieldset class="training-choice-field"><legend>训练时长</legend><select id="training-tier" hidden aria-label="训练时长"><option value="SHORT">短期</option><option value="MEDIUM">中期</option><option value="LONG">长期</option></select><div id="training-tier-buttons" class="training-choice-group"></div></fieldset></div><div class="training-start-actions"><button id="training-start" type="button" class="primary-button" disabled>开始训练</button><button id="training-active-open" type="button" class="primary-button" hidden>查看记录并完成</button><button id="training-retry" type="button" class="quiet-button" hidden>核实并重试原请求</button></div><p id="training-recovery" role="status"></p><section class="training-preview-card"><h4 id="training-preview-title">新训练方案预览</h4><div id="training-preview" class="training-note"></div></section><div class="training-detail-buttons"><button id="training-baselines-open" type="button" class="quiet-button">能力基线与训练变化</button><button id="training-recommendations-open" type="button" class="quiet-button">近期表现与推荐</button><button id="training-history-open" type="button" class="quiet-button">训练记录与完成</button></div></section>
    <section class="training-ability-pane"><h3>能力与训练预览</h3><div id="training-progress-summary" role="status"></div><div id="training-abilities"></div><div id="training-value-table"></div></section></div>
    <dialog id="training-baselines-dialog" class="training-info-dialog" aria-label="能力基线与训练变化"><div class="training-info-heading"><h2>能力基线与训练变化</h2><button id="training-baselines-close" type="button" class="quiet-button">关闭</button></div><div id="training-baselines"></div></dialog>
    <dialog id="training-recommendations-dialog" class="training-info-dialog" aria-label="近期表现与推荐"><div class="training-info-heading"><h2>近期表现与推荐</h2><button id="training-recommendations-close" type="button" class="quiet-button">关闭</button></div><div id="training-recommendations" class="training-note"></div></dialog>
    <dialog id="training-history-dialog" class="training-info-dialog" aria-label="训练记录与完成"><div class="training-info-heading"><h2>训练记录与完成</h2><button id="training-history-close" type="button" class="quiet-button">关闭</button></div><div id="training-history" class="training-note"></div></dialog>`;
  host.append(panel);
  const dialogFields = new Map();
  const el = id => dialogFields.get(id) || panel.querySelector(`#training-${id}`);
  const information=['baselines','recommendations','history'];
  for (const name of information) {
    for (const id of [name, name+'-dialog', name+'-close']) dialogFields.set(id, el(id));
    document.body.append(el(name+'-dialog'));
  }
  function closeInformation(){information.forEach(name=>{const dialog=el(name+'-dialog');if(dialog.open)dialog.close();});}
  information.forEach(name=>{el(name+'-open').addEventListener('click',()=>el(name+'-dialog').showModal());el(name+'-close').addEventListener('click',()=>el(name+'-dialog').close());});
  function showTab(tab,scroll=false){if(scroll)panel.querySelector(tab==='ability'?'.training-ability-pane':'.training-setup-pane').scrollIntoView({block:'start',behavior:'smooth'});panel.dataset.trainingTab=tab;el('setup-tab').setAttribute('aria-pressed',tab==='setup');el('ability-tab').setAttribute('aria-pressed',tab==='ability');}
  el('setup-tab').addEventListener('click',()=>showTab('setup',true));el('ability-tab').addEventListener('click',()=>showTab('ability',true));showTab('setup');
  const attributes = { volleys: '凌空射门', penalties: '点球', finishing: '射门精度', shotpower: '射门力量', longshots: '远射', shortpassing: '短传', longpassing: '长传', vision: '视野', stamina: '耐力', acceleration: '加速', sprintspeed: '冲刺速度', defensiveawareness: '防守意识', interceptions: '拦截', standingtackle: '站立抢断', gkdiving: '门将鱼跃', gkhandling: '门将接球', gkreflexes: '门将反应' };
  const tiers = { SHORT: '短期 · 1 天', MEDIUM: '中期 · 3 天', LONG: '长期 · 7 天' };
  const reasonLabels = { GOALS:'进球合计', ASSISTS:'赛季助攻合计', CLEAN_SHEETS:'零封合计（团队指标）', SAVES:'扑救记录合计' };
  function reasonLabel(code) { return Object.entries(reasonLabels).find(([suffix]) => code?.endsWith('_'+suffix))?.[1] || '对应指标合计'; }
  const labels = { SHOOTING: '射门', PASSING: '传球', FITNESS: '体能与速度', DEFENDING: '防守', GOALKEEPING: '门将' };
  const controls = window.fcSelectionControls;
  const directionButtons = controls.group({ host: el('direction-buttons'), select: el('direction'), choices: Object.entries(labels) });
  const tierButtons = controls.group({ host: el('tier-buttons'), select: el('tier'), choices: [['SHORT', '短周期 · 1 天'], ['MEDIUM', '中周期 · 3 天'], ['LONG', '长周期 · 7 天']] });
  const playerChoice = controls.player({ host: el('player-choice'), select: el('player') });
  const state = { userId: null, saveId: null, generation: 0, busy: false, preview: null, history: [], timer: null, command: 0, commands: null, pendingError: null, abilityValues: {}, players:new Map(), historyLoaded:false };
  const path = suffix => `/me/lineup-saves/${encodeURIComponent(state.saveId)}/training${suffix}`;
  const current = generation => generation === state.generation && state.saveId && app.getSession().user && app.getSession().user.id === state.userId;
  const setStatus = (message, error = false) => { el('status').textContent = message; el('status').classList.toggle('error', error); };
  const key = () => window.crypto && window.crypto.randomUUID ? window.crypto.randomUUID() : `training-${Date.now()}-${Math.random().toString(36).slice(2)}`;
  const request = (suffix, options) => app.request(path(suffix), options);
  function pendingCommand(){try{return state.commands?.pending()||null;}catch(e){state.pendingError=e.message;return {invalid:true};}}
  function activeTraining(){return state.history.find(item=>item.status==='ACTIVE');}
  function displayPlan(){const active=activeTraining();return active?{attributes:active.planned||{}}:state.preview;}
  function syncCommands(){const active=activeTraining(),pending=pendingCommand(),blocked=state.busy||!!pending||!!state.pendingError;['player','direction','tier'].forEach(name=>{el(name).disabled=blocked||(name!=='player'&&!!active);});directionButtons.sync();tierButtons.sync();playerChoice.sync();renderTarget();el('start').disabled=blocked||!state.historyLoaded||!state.preview||!!active;el('start').hidden=!!active;el('active-open').hidden=!active;el('active-open').disabled=blocked;el('retry').hidden=!pending||Boolean(pending.invalid);el('retry').disabled=state.busy;el('recovery').textContent=state.pendingError||(pending?'上次请求结果待核实。请重试原请求，系统会使用相同请求标识核对结果。':state.commands&&!state.commands.persistent?'浏览器临时存储不可用，请在关闭页面前确认操作结果。':'');syncAssistantAvailability();}
  function setBusy(value) { state.busy=value;syncCommands(); }

  function clear() {
    window.fcCoachReport.close();
    resetAssistant();
    playerChoice.close();closeInformation();showTab('setup');state.players.clear();state.historyLoaded=false; state.generation++; state.command++; state.saveId = null; state.preview = null; state.history = []; state.commands=null;state.pendingError=null;state.abilityValues={};setBusy(false);
    if (state.timer) clearInterval(state.timer);
    state.timer = null; panel.hidden = true; el('start').disabled = true;
    ['player', 'preview', 'history', 'recommendations','abilities','baselines','value-table'].forEach(name => el(name).replaceChildren());
    playerChoice.sync();
    const empty = document.querySelector('#training-empty'); if (empty) empty.hidden = false;
  }
  function line(target, title, detail) {
    const row = document.createElement('div'); row.className = 'training-row';
    const name = document.createElement('strong'); name.textContent = title;
    const value = document.createElement('span'); value.textContent = detail;
    row.append(name, value); target.append(row);
  }
  const date = millis => new Date(millis).toLocaleString('zh-CN');
  function skeleton(target, label) {
    const placeholder = document.createElement('span');
    placeholder.className = 'training-skeleton';
    placeholder.setAttribute('role', 'status');
    placeholder.setAttribute('aria-label', label);
    target.replaceChildren(placeholder);
  }
  function renderTrainingPreview(){
    const active=activeTraining(),target=el('preview');target.replaceChildren();el('preview-title').textContent=active?'当前训练记录':'新训练方案预览';
    if(!state.historyLoaded){target.textContent='训练记录尚未核实，暂不显示新的训练时段。';return;}
    const plan=displayPlan();if(!plan){target.textContent='训练预览暂不可用，请重试。';return;}
    if(active){line(target,'训练内容',(labels[active.direction]||active.direction)+' · '+(tiers[active.tier]||active.tier));line(target,'开始时间',date(active.startedAt));line(target,'原定结束',date(active.finishesAt));line(target,'训练状态',Date.now()>=active.finishesAt?'已到期，请确认完成；原训练时间不会重算。':'进行中；重新打开页面不会重算训练时段。');}
    Object.entries(plan.attributes||{}).forEach(([code,value])=>line(target,attributes[code]||code,value.baselineKnown?`${value.currentValue} → ${value.expectedValue}（+${value.plannedGain}）`:`— · 预计提升 +${value.plannedGain}`));
    if(!active)line(target,'若现在开始，预计结束',date(plan.finishesAt));
  }
  function openReport(session) {
    const save = state.saveId, owner = state.userId, playerId = session.playerId || el('player').value;
    if (!session.id || !save || !playerId) return;
    const base = path('');
    const stillCurrent = () => state.saveId === save && state.userId === owner
      && app.getSession().user?.id === owner && el('player').value === playerId && !panel.hidden;
    window.fcCoachReport.open({
      session: {...session, playerId}, name: state.players.get(playerId)?.name || '球员',
      direction: labels[session.direction] || '', stillCurrent,
      request: (suffix, options) => app.request(base + suffix, options),
      onArchived(saved) {
        const item = state.history.find(record => record.id === saved.id);
        if (item) { Object.assign(item, saved); renderHistory(); }
      }
    });
  }

  function renderHistory() {
    const target = el('history'); target.replaceChildren();
    renderTrainingPreview();const active=activeTraining();el('progress-summary').textContent=active?(Date.now()<active.finishesAt?'训练进行中 · 预计结束 '+date(active.finishesAt):'训练已到期，请在训练记录中完成'):state.historyLoaded?'暂无进行中的训练 · '+state.history.length+' 条记录':'正在读取训练状态…';renderTarget();syncAssistantAvailability();
    if (!state.history.length) { target.textContent = '尚无训练记录。'; return; }
    state.history.forEach(item => {
      const remaining = Math.max(0, item.finishesAt - Date.now());
      const minutes = Math.ceil(remaining / 60000);
      const status = item.status === 'ACTIVE' ? remaining ? `进行中 · 剩余 ${Math.floor(minutes / 1440)} 天 ${Math.floor(minutes % 1440 / 60)} 小时 ${minutes % 60} 分钟` : '已到期，可完成' : item.status === 'COMPLETED' ? '已完成' : '已中断';
      const row = document.createElement('div'); row.className = 'training-history-item';
      line(row, `${labels[item.direction] || item.direction} · ${tiers[item.tier] || item.tier}`, status);
      line(row, '开始时间', date(item.startedAt));line(row, '原定结束', date(item.finishesAt));
      if (item.status === 'COMPLETED') Object.entries(item.actual || {}).forEach(([code, value]) => line(row, attributes[code] || code, value.baselineKnown ? `实际 +${value.gain} · 完成后 ${value.value}` : `本次提升 +${value.gain}`));
      if (item.status !== 'ACTIVE' && item.status !== 'COMPLETED') line(row, '中止原因', '球员已离队，本次训练未产生增益');
      if (item.status === 'ACTIVE') {
        const button = document.createElement('button'); button.type = 'button'; button.className = 'small-action'; button.textContent = '完成训练'; button.disabled = state.busy || !!pendingCommand() || remaining > 0;
        button.addEventListener('click', () => complete(item)); row.append(button);
      }
      if (item.id) {
        const report = document.createElement('button');
        report.type = 'button';
        report.className = 'small-action';
        report.textContent = item.reportArchived ? '查看已归档报告' : '查看训练报告';
        report.addEventListener('click', () => openReport(item));
        row.append(report);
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
    if(assistant.playerId!==el('player').value)resetAssistant();
    const generation = ++state.generation, playerId = el('player').value;
    state.preview = null; state.history = [];state.historyLoaded=false;state.abilityValues={};syncAssistantAvailability();closeInformation();renderTarget();skeleton(el('abilities'),'载入球员能力');el('value-table').replaceChildren();skeleton(el('baselines'),'载入能力基线');skeleton(el('progress-summary'),'载入训练状态');skeleton(el('history'),'载入训练记录'); el('start').disabled = true;
    skeleton(el('preview'),'计算训练预览'); skeleton(el('recommendations'),'载入近期表现');
    if (!playerId) { el('preview').textContent = '当前球队没有球员。'; el('recommendations').textContent = ''; el('history').textContent = ''; return; }
    const suffix = `/players/${encodeURIComponent(playerId)}`;
    const previewUrl = `/preview?playerId=${encodeURIComponent(playerId)}&direction=${encodeURIComponent(el('direction').value)}&tier=${encodeURIComponent(el('tier').value)}`;
    const results = await Promise.allSettled([request(previewUrl), request(`${suffix}/recommendations`), request(`?playerId=${encodeURIComponent(playerId)}`),request(`${suffix}/abilities`)]);
    if (!current(generation) || el('player').value !== playerId) return;
    const [preview, recommendations, history, abilities] = results;
    if (preview.status === 'fulfilled') {
      state.preview = preview.value.data;
    } else { el('preview').textContent = app.failureMessage(preview.reason); setStatus(app.failureMessage(preview.reason), true); }
    if (recommendations.status === 'fulfilled') {
      const data = recommendations.value.data || {}, target = el('recommendations'); target.replaceChildren();
      if (data.source === 'UNAVAILABLE') target.textContent = '暂无推荐，请选择训练方向。';
      else if (!(data.recommendations || []).length) target.textContent = '暂无推荐，请选择训练方向。';
      else (data.recommendations || []).forEach(item => line(target, labels[item.direction] || item.direction, `${item.knownCount} 场已知记录 · ${reasonLabel(item.reasonCode)} ${item.total ?? '未提供'}`));
      if (data.matches && data.matches.length) line(target, '已确认出场', `${Math.min(5, data.matches.length)} 场`);
    } else el('recommendations').textContent = app.failureMessage(recommendations.reason);
    if (history.status === 'fulfilled') {state.historyLoaded=true; state.history = history.value.data || []; renderHistory(); if (state.history.some(item => item.status === 'ACTIVE')) el('start').disabled = true; }
    else { state.history = []; el('history').textContent = app.failureMessage(history.reason); el('start').disabled = true; state.preview = null; setStatus('训练记录读取失败，请重新选择球员后重试。', true); }
    const active=activeTraining();if(active){el('direction').value=active.direction;el('tier').value=active.tier;}renderTrainingPreview();renderValueTable();if(abilities?.status==='fulfilled'){state.abilityValues=abilities.value.data?.attributes||{};renderAbilities();}else el('abilities').textContent=abilities?app.failureMessage(abilities.reason):'暂无能力资料';
    syncCommands();
  }
  function renderAbilities(){
    renderValueTable();
    const plan=displayPlan(),codes=Object.keys(plan?.attributes||{}),current={},expected={},base=el('baselines');base.replaceChildren();
    for(const [code,v] of Object.entries(state.abilityValues)){line(base,v.label||attributes[code]||code,`原始 ${v.baselineKnown?v.baselineValue:'—'} · 累计训练变化 +${v.simulationBonus??0} · 当前 ${v.baselineKnown?v.value:'—'}`);}
    for(const code of codes){const v=state.abilityValues[code],preview=plan.attributes[code];current[code]=v?.baselineKnown?v.value:preview.baselineKnown?preview.currentValue:null;expected[code]=preview.baselineKnown?preview.expectedValue:null;}
    if(window.fcAbilityChart)window.fcAbilityChart.render(el('abilities'),{comparison:true,trainingScale:true,showLegend:true,showTable:false,axes:codes.map(code=>({code,label:attributes[code]||code})),series:[{label:'当前训练评估',values:current},{label:'本次训练后预计',values:expected}]});
  }
  function renderTarget(){
    const player=state.players.get(el('player').value);el('target-name').textContent=player?.name||'尚未选择';el('target-avatar').replaceChildren();
    if(player&&window.fcMedia)el('target-avatar').append(window.fcMedia.image('player',player.subjectRef||null,player.name,'training-target-portrait'));
    el('target-state').textContent=!player?'':!state.historyLoaded?'读取状态中':activeTraining()?(Date.now()>=activeTraining().finishesAt?'待确认完成':'训练中'):'待安排';
  }
  function renderValueTable(){
    const host=el('value-table');host.replaceChildren();const table=document.createElement('table');table.className='data-table training-value-table';const head=document.createElement('thead'),heading=document.createElement('tr');
    ['指标','原始值','当前评估','训练后预计'].forEach(text=>{const cell=document.createElement('th');cell.textContent=text;heading.append(cell);});head.append(heading);table.append(head);const body=document.createElement('tbody');
    Object.entries(displayPlan()?.attributes||{}).forEach(([code,preview])=>{const value=state.abilityValues[code],row=document.createElement('tr');[attributes[code]||code,value?.baselineKnown?value.baselineValue:'—',preview.baselineKnown?preview.currentValue:'—',preview.baselineKnown?preview.expectedValue:'—'].forEach(text=>{const cell=document.createElement('td');cell.textContent=String(text);row.append(cell);});body.append(row);});table.append(body);host.append(table);
  }
  async function sendCommand(envelope,generation,command,commands){
    try {
      const response = await app.request(envelope.url,{method:'POST',body:envelope.body});
      commands.resolve();
      if (current(generation)) {
        setStatus('训练操作已确认。');
        if (envelope.url.split('?')[0] === path('') && response.data?.id && response.data.playerId === el('player').value)
          openReport(response.data);
        await refresh();
      }
    }
    catch(error){const definitive=error.status>=400&&error.status<500&&error.status!==401&&error.code!=='IDEMPOTENCY_CONFLICT';if(definitive)commands.resolve();if(current(generation)){setStatus(definitive?app.failureMessage(error):'请求结果待核实，请刷新记录后重试原请求。',true);await refresh();}}
    finally{if(command!==state.command)return;setBusy(false);if(current(state.generation)){renderHistory();syncCommands();}}
  }
  async function start(){
    if(state.busy||!state.historyLoaded||activeTraining()||!state.preview||!state.saveId||pendingCommand()||!state.commands)return;
    const generation=state.generation,preview=state.preview,command=++state.command,commands=state.commands;setBusy(true);
    try{if(!await app.confirm(`确认开始${labels[preview.direction]}训练（${tiers[preview.tier]}）？预计结束时间：${date(preview.finishesAt)}。`)){if(current(generation))setStatus('已取消开始训练。');if(command===state.command)setBusy(false);return;}if(!current(generation))return;
      const envelope=commands.begin({url:path(''),playerId:preview.playerId,body:{playerId:preview.playerId,direction:preview.direction,tier:preview.tier,previewHash:preview.previewHash,idempotencyKey:key()}});await sendCommand(envelope,generation,command,commands);
    }catch(e){if(current(generation))setStatus(e.message,true);if(command===state.command)setBusy(false);}
  }
  async function complete(item){
    if(state.busy||!state.saveId||Date.now()<item.finishesAt||pendingCommand()||!state.commands)return;
    const generation=state.generation,command=++state.command,commands=state.commands;setBusy(true);
    try{const envelope=commands.begin({url:path('/'+encodeURIComponent(item.id)+'/complete'),playerId:el('player').value,body:{expectedVersion:item.version,idempotencyKey:key()}});await sendCommand(envelope,generation,command,commands);}
    catch(e){if(current(generation))setStatus(e.message,true);if(command===state.command)setBusy(false);}
  }
  async function retry(){const envelope=pendingCommand();if(!envelope||envelope.invalid||state.busy)return;const generation=state.generation,command=++state.command,commands=state.commands;setBusy(true);try{await loadHistory(generation);if(current(generation))await sendCommand(envelope,generation,command,commands);}catch(e){if(current(generation)){setStatus(app.failureMessage(e),true);setBusy(false);}}}
  const assistant={dialog:null,playerId:null,history:[],proposal:null,serial:0,busy:false};
  const assistantButton=document.createElement('button');assistantButton.type='button';assistantButton.id='training-assistant-launch';assistantButton.className='fc-agent-launch training-assistant-launch';assistantButton.textContent='助教Agent';assistantButton.hidden=true;document.body.append(assistantButton);if(window.fcFloatingLauncher)window.fcFloatingLauncher.attach(assistantButton,window,{storageKey:'footballcloud-coach-position-v1',label:'助教Agent',title:'点击打开助教Agent；宽屏可拖动位置',canDrag:()=>window.innerWidth>700});
  function assistantUnavailableReason(){
    if(!state.saveId||!el('player').value)return '请先选择球员';
    if(!state.historyLoaded)return '该球员训练状态尚未核实，请稍候或刷新记录';
    const active=activeTraining();if(active)return Date.now()>=active.finishesAt?'该球员训练已到期，请先确认完成':'该球员正在训练中';
    if(state.busy||pendingCommand()||state.pendingError)return '训练操作结果待核实，请稍候';
    return '';
  }
  function syncAssistantAvailability(){
    const reason=assistantUnavailableReason();assistantButton.hidden=panel.hidden||!state.saveId||!!assistant.dialog?.open;
    // aria-disabled keeps the launcher focusable so its unavailable reason is discoverable.
    assistantButton.disabled=false;assistantButton.setAttribute('aria-disabled',String(!!reason));assistantButton.setAttribute('aria-description',reason||'可根据当前球员拟定训练建议');
    assistantButton.setAttribute('title',reason||'点击打开助教Agent；宽屏可拖动位置');assistantButton.dataset.availability=reason?'unavailable':'available';
  }
  function resetAssistant(){assistant.serial++;assistant.playerId=null;assistant.history=[];assistant.proposal=null;assistant.busy=false;if(assistant.dialog?.open)assistant.dialog.close();assistantButton.hidden=true;}
  function coachAvatar(role){
    const image=document.createElement('img');image.className='training-chat-avatar';image.src=role==='user'?'assets/chat-avatars/user-default.svg':'assets/chat-avatars/guardiola-coach-ai.png';image.alt='';image.width=image.height=36;image.decoding='async';image.setAttribute('aria-hidden','true');
    if(role!=='user')image.title='AI生成的瓜迪奥拉形象';
    image.addEventListener('error',()=>{image.hidden=true;});return image;
  }
  function coachMessage(role,text){
    const message=document.createElement('div');message.className='training-coach-message '+role;
    const label=document.createElement('strong');label.className='training-coach-speaker';const name=document.createElement('span');name.textContent=role==='user'?'你':'训练助理';label.append(coachAvatar(role),name);
    const body=document.createElement('div');body.className=role==='user'?'training-coach-user-text':'chat-markdown';
    if(role==='assistant'&&window.fcChatMarkdown)window.fcChatMarkdown.render(body,text);else body.textContent=text;
    message.append(label,body);return message;
  }
  function openAssistant(){
    const reason=assistantUnavailableReason();if(reason){setStatus(reason);return;}
    if(!assistant.dialog){const dialog=document.createElement('dialog');dialog.className='training-info-dialog training-assistant-panel';dialog.setAttribute('aria-label','助教Agent');dialog.innerHTML='<div class="training-info-heading"><div class="training-coach-identity"><span data-coach="avatar"></span><div><span class="training-coach-kicker">训练规划</span><h2>助教Agent</h2></div></div><button type="button" class="quiet-button" data-coach="close">关闭</button></div><p data-coach="target"></p><div class="training-assistant-log" data-coach="log" role="log" aria-label="训练助理对话" aria-live="polite"></div><form class="training-assistant-form"><label>训练目标<textarea maxlength="1000" required placeholder="例如：帮他制定三天的传球训练，解释推荐依据。"></textarea></label><div class="training-assistant-actions"><button type="submit" class="primary-button">发送</button><button type="button" class="quiet-button" data-coach="apply" disabled>应用到训练预览</button></div><p class="training-assistant-status" data-coach="status" role="status"></p></form><p class="sync-note">训练建议使用当前账户的助教配置，开始前由教练确认。</p>';document.body.append(dialog);assistant.dialog=dialog;dialog.querySelector('[data-coach="avatar"]').append(coachAvatar('assistant'));dialog.querySelector('[data-coach="close"]').addEventListener('click',()=>dialog.close());dialog.addEventListener('close',()=>{assistant.serial++;assistant.busy=false;syncAssistantAvailability();dialog.querySelector('button[type="submit"]').disabled=false;});dialog.querySelector('form').addEventListener('submit',askAssistant);dialog.querySelector('[data-coach="apply"]').addEventListener('click',async()=>{const plan=assistant.proposal;if(!plan||activeTraining()||assistant.playerId!==el('player').value||state.busy||pendingCommand())return;el('direction').value=plan.direction;el('tier').value=plan.tier;directionButtons.sync();tierButtons.sync();dialog.close();await refresh();setStatus('已应用助理方案，请核对预览后点击“开始训练”。');});}
    if(assistant.playerId!==el('player').value){assistant.history=[];assistant.proposal=null;assistant.dialog.querySelector('[data-coach="log"]').replaceChildren();assistant.dialog.querySelector('[data-coach="apply"]').disabled=true;assistant.dialog.querySelector('[data-coach="status"]').textContent='';assistant.dialog.querySelector('textarea').value='';}
    assistant.playerId=el('player').value;assistant.dialog.querySelector('[data-coach="target"]').textContent='当前球员：'+(state.players.get(assistant.playerId)?.name||'当前球员');assistantButton.hidden=true;assistant.dialog.showModal();assistant.dialog.querySelector('textarea').focus();
  }
  async function askAssistant(event){
    event.preventDefault();if(assistant.busy||assistantUnavailableReason())return;const dialog=assistant.dialog,input=dialog.querySelector('textarea'),message=input.value.trim();if(!message)return;
    const serial=++assistant.serial,generation=state.generation,playerId=assistant.playerId;assistant.busy=true;assistant.proposal=null;dialog.querySelector('[data-coach="apply"]').disabled=true;dialog.querySelector('button[type="submit"]').disabled=true;skeleton(dialog.querySelector('[data-coach="status"]'),'编制训练建议');
    try{const response=await request('/assistant',{method:'POST',body:JSON.stringify({message,playerId,history:assistant.history.slice(-8)})});if(serial!==assistant.serial||!current(generation)||playerId!==el('player').value)return;const data=response.data,log=dialog.querySelector('[data-coach="log"]');for(const [role,text] of [['user',message],['assistant',data.answer]]){log.append(coachMessage(role,text));}assistant.history.push({role:'user',content:message},{role:'assistant',content:data.answer.slice(0,2000)});assistant.proposal=data.preview;dialog.querySelector('[data-coach="apply"]').disabled=!data.preview;dialog.querySelector('[data-coach="status"]').textContent=data.preview?'方案已拟定，可应用到训练预览。':'可继续补充目标或询问依据。';input.value='';log.scrollTop=log.scrollHeight;
    }catch(error){if(serial===assistant.serial)dialog.querySelector('[data-coach="status"]').textContent=app.failureMessage(error);}finally{if(serial===assistant.serial){assistant.busy=false;syncAssistantAvailability();dialog.querySelector('button[type="submit"]').disabled=false;}}
  }
  assistantButton.addEventListener('click',openAssistant);
  window.addEventListener('fc:open-training', async event => {
    clear(); const user = app.getSession().user, detail = event.detail || {};
    if (!user || !detail.saveId) return;
    state.userId = user.id; state.saveId = detail.saveId;
    try {let storage;try{storage=window.sessionStorage;}catch(_){}state.commands=window.fcTrainingCommand.create({storage,ownerId:user.id,saveId:detail.saveId});pendingCommand();}catch(e){state.pendingError=e.message;} app.navigate('training', 'training'); panel.hidden = false; const empty = document.querySelector('#training-empty'); if (empty) empty.hidden = true;
    el('title').textContent = `${detail.name || '备战方案'} · 专项训练`; skeleton(el('status'),'载入球队名单');
    showTab('setup');
    const generation = state.generation;
    try {
      const response = await request('/players'); if (!current(generation)) return;
      const select = el('player'); select.replaceChildren();
      state.players=new Map((response.data||[]).map(player=>[player.id,player]));(response.data || []).forEach(player => { const option = document.createElement('option'); option.value = player.id; option.textContent = player.name; select.append(option); });
      const pending=pendingCommand();if(pending?.playerId&&[...select.children].some(o=>o.value===pending.playerId))select.value=pending.playerId;
      setStatus('选择方向和时长，先预览再开始。'); await refresh();
    } catch (error) { if (current(generation)) setStatus(app.failureMessage(error), true); }
    if (current(generation)) state.timer = setInterval(() => { if (state.saveId && !state.busy) renderHistory(); }, 30000);
  });
  window.addEventListener('fc:session', event => { if (!event.detail || !event.detail.user || event.detail.user.id !== state.userId) {try{window.fcTrainingCommand?.clearOwner(window.sessionStorage,state.userId);}catch(_){}clear();} });
  window.addEventListener('fc:navigate', event => { if (event.detail && event.detail.view !== 'training') clear(); });
  el('close').addEventListener('click', () => { clear(); app.navigate('personal', 'workspace'); });
  ['player', 'direction', 'tier'].forEach(name => el(name).addEventListener('change', () => { if (name==='player') window.fcCoachReport.close(); if (state.saveId && !state.busy) return refresh().catch(error => setStatus(app.failureMessage(error), true)); }));
  el('active-open').addEventListener('click',()=>el('history-dialog').showModal());el('start').addEventListener('click', start);el('retry').addEventListener('click',retry);
})();
