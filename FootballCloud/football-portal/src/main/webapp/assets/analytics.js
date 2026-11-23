// 用途：控制球员分析、指标展示和对比视图。
(() => {
  'use strict';
  let analysisDrawer=null;
  const app = window.fcApp, model = window.fcAnalyticsModel, root = document.getElementById('analytics-root');
  if (!app || !root) return;
  if (!model) { root.textContent = '分析模块未完整加载，请刷新页面。'; return; }
  const defaults = domain => ({ domain, seasonId:'', snapshotId:'', x:domain==='REAL'?'expectedGoals':'acceleration', y:domain==='REAL'?'expectedAssists':'finishing', z:domain==='REAL'?'goals':'stamina', valueMode:'total', minMinutes:domain==='REAL'?'1':'0', position:'', teamId:'', dimension:'2d', projection:'xy' });
  const coach=window.fcCoachFormatter;
  const key = 'football-cloud.analytics.v1';
  let saved = {};
  try { saved = JSON.parse(localStorage.getItem(key) || '{}') || {}; } catch (_) { /* Local preference storage is optional. */ }
  const safeConfig = domain => { const config={...defaults(domain)}; const old=saved[domain]; if(old&&typeof old==='object')Object.keys(config).forEach(name=>{if(typeof old[name]==='string'&&old[name].length<=180)config[name]=old[name];});if(domain==='REAL'&&saved.preferencesVersion!==2&&config.minMinutes==='900')config.minMinutes='1';config.domain=domain;if(!['total','per90'].includes(config.valueMode))config.valueMode='total';if(!['2d','3d'].includes(config.dimension))config.dimension='2d';if(!['xy','xz','yz'].includes(config.projection))config.projection='xy';if(domain==='GAME')config.valueMode='total';return config; };
  const state = { domain:'REAL', configs:{REAL:safeConfig('REAL'),GAME:safeConfig('GAME')}, active:false, ready:false, releaseId:app.getRelease()&&app.getRelease().releaseId||null, metrics:[], points:[], excluded:[], data:null, focusedId:null, search:'', page:1, size:20, sort:'y', order:'desc', locks:Array.isArray(saved.locks)?saved.locks.filter(item=>item&&typeof item.id==='string'&&['REAL','GAME'].includes(item.domain)&&typeof item.name==='string').slice(0,3):[], camera:null, plotRevision:0 };
  const structureGate=model.createGate(), dataGate=model.createGate();
  let plotQueue=Promise.resolve(), resizeFrame=0, searchTimer, pendingFocus=null, webglSupport=null;
  const el={};
  const config=()=>state.configs[state.domain];
  function node(tag,className,text) { const element=document.createElement(tag);if(className)element.className=className;if(text!==undefined)element.textContent=coach.text(text);return element; }
  function button(label,handler,className='') { const element=node('button',className,label);element.type='button';element.addEventListener('click',handler);return element; }
  function field(label,control) { const element=node('label','analysis-field');element.append(node('span','',label),control);return element; }
  function select(id) { const element=node('select');element.id=id;return element; }
  function items(data) { return Array.isArray(data)?data:data&&Array.isArray(data.items)?data.items:[]; }
  function query(values) { const params=new URLSearchParams();Object.entries(values).forEach(([name,value])=>{if(value!==undefined&&value!==null&&value!=='')params.set(name,value);});return params.toString(); }
  function currentRelease() { return app.getRelease()||{}; }
  function request(path,params={}) { return app.request(`${path}?${query({...params,releaseId:state.releaseId})}`); }
  function persist() { try { localStorage.setItem(key,JSON.stringify({...state.configs,locks:state.locks,preferencesVersion:2})); } catch (_) { /* Private browsing may disable persistence. */ } }
  function status(message,error=false) { el.status.textContent=coach.text(message);el.status.classList.toggle('error',error);el.status.setAttribute('aria-live',error?'assertive':'polite'); }
  function loading() { el.status.replaceChildren(node('span','coach-data-skeleton'));el.status.classList.remove?.('error'); }
  function failure(error) { return app.failureMessage?app.failureMessage(error):error.message||String(error); }
  function number(value) { return model.finite(value)===null?'—':new Intl.NumberFormat('zh-CN',{maximumFractionDigits:3}).format(value); }
  function escape(value) { return String(value==null?'':value).replace(/[&<>"']/g,char=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char])); }
  function metric(axis) { return state.metrics.find(item=>item.code===config()[axis]); }
  function metricName(axis) { const definition=metric(axis);return definition?`${coach.metric(definition.code,definition.label)}${config().valueMode==='per90'?' / 90分钟':''}`:axis.toUpperCase(); }
  function exclusionReason(reason) { const code=String(reason||'');const labels={BELOW_MIN_MINUTES:'低于出场分钟下限',MINUTES_UNKNOWN:'出场分钟缺失',POSITION_FILTER:'不符合位置筛选',TEAM_FILTER:'不符合球队筛选'};if(labels[code])return labels[code];const match=/^MISSING_([XYZ]):(.+)$/.exec(code);if(match){const definition=state.metrics.find(item=>item.code===match[2]);return `${match[1]} 轴缺少${definition?definition.label:match[2]}`;}return code||'原因未提供'; }
  function media(point,className) { if(window.fcMedia&&typeof window.fcMedia.image==='function')return window.fcMedia.image('player',point.id,point.name,className);const fallback=node('span',className,point.name.slice(0,1));fallback.setAttribute('aria-label',point.name);return fallback; }
  function mount() {
    const shell=node('div','analysis-workbench'), toolbar=node('section','analysis-toolbar'), top=node('div','analysis-topline');
    top.append(node('h1','','球员分析'));
    const domains=node('div','analysis-domain');domains.setAttribute('aria-label','数据分区');el.domains={};
    [['REAL','现实赛季'],['GAME','技战术能力']].forEach(([domain,label])=>{const control=button(label,()=>switchDomain(domain));control.setAttribute('aria-pressed',String(domain===state.domain));el.domains[domain]=control;domains.append(control);});top.append(domains);toolbar.append(top);
    const filters=node('div','analysis-filters');
    el.context=select('analysis-context');el.contextField=field('赛季',el.context);filters.append(el.contextField);
    el.preset=select('analysis-preset');el.preset.append(new Option('自定义坐标',''));filters.append(field('指标组合',el.preset));
    ['x','y','z'].forEach(axis=>{el[axis]=select(`analysis-${axis}`);el[`${axis}Field`]=field(`${axis.toUpperCase()} 轴`,el[axis]);filters.append(el[`${axis}Field`]);});
    el.mode=select('analysis-value-mode');el.mode.append(new Option('累计值','total'),new Option('每 90 分钟','per90'));filters.append(field('统计方式',el.mode));
    el.minutes=node('input');el.minutes.id='analysis-minutes';el.minutes.type='number';el.minutes.min='0';el.minutes.max='20000';el.minutes.step='1';el.minutesField=field('至少出场分钟',el.minutes);filters.append(el.minutesField);
    el.position=select('analysis-position');filters.append(field('位置',el.position));
    el.team=select('analysis-team');filters.append(field('所属球队',el.team));
    el.search=node('input');el.search.id='analysis-search';el.search.type='search';el.search.placeholder='仅高亮球员';filters.append(field('姓名搜索',el.search));toolbar.append(filters);
    const actions=node('div','analysis-actions');el.apply=button('应用筛选',()=>applyFilters(),'analysis-apply');actions.append(el.apply);
    const viewModes=node('div','analysis-view-mode');viewModes.setAttribute('aria-label','图表维度');el.modes={};[['2d','二维'],['3d','三维']].forEach(([mode,label])=>{const control=button(label,()=>setDimension(mode));el.modes[mode]=control;viewModes.append(control);});actions.append(viewModes);
    el.projections=node('div','analysis-projection');[['xy','XY'],['xz','XZ'],['yz','YZ']].forEach(([projection,label])=>{const control=button(label,()=>setProjection(projection));control.dataset.projection=projection;el.projections.append(control);});actions.append(el.projections);
    el.reset=button('重置视角',()=>{state.camera=null;state.dragMode=null;queuePlot(true);});actions.append(el.reset);toolbar.append(actions);
    el.status=node('div','analysis-status');el.status.setAttribute('role','status');toolbar.append(el.status);
    el.locks=node('div','analysis-locks');toolbar.append(el.locks);shell.append(toolbar);
    const main=node('div','analysis-main'), chartPanel=node('section','analysis-chart-panel'), chartHead=node('div','analysis-chart-head');
    el.summary=node('span','analysis-summary');chartHead.append(el.summary);
    chartHead.append(button('放大',()=>zoomView(0.8)),button('缩小',()=>zoomView(1.25)),el.reset);el.rotate=button('旋转',()=>setDragMode('orbit'));chartHead.append(el.rotate);
    el.pan=button('平移',()=>setDragMode('pan'));chartHead.append(el.pan);chartPanel.append(chartHead);
    el.chart=node('div','analysis-chart');el.chart.id='analysis-plot';el.chart.setAttribute('role','img');el.chart.setAttribute('aria-label','球员指标散点图');chartPanel.append(el.chart);
    el.chart.addEventListener('webglcontextlost',event=>{event.preventDefault();if(config().dimension==='3d')fallback2D('三维图形上下文已丢失，已切换二维。');},true);
    el.hover=node('aside','coach-plot-tip');
    el.hover.hidden=true; el.hover.setAttribute('role','tooltip');
    (document.body || chartPanel).append(el.hover);
    main.append(chartPanel);el.detail=node('dialog','analysis-detail');el.detail.setAttribute('aria-label','球员分析详情');
    el.detail.addEventListener('cancel',event=>{event.preventDefault();closeDetail();});
    el.detail.addEventListener('click',event=>{if(event.target===el.detail&&event.clientX!==undefined){const r=el.detail.getBoundingClientRect();if(event.clientX<r.left||event.clientX>r.right||event.clientY<r.top||event.clientY>r.bottom)closeDetail();}});
    (document.body || main).append(el.detail);shell.append(main);
    const listPanel=node('section','analysis-table-panel'), listTools=node('div','analysis-list-tools');el.listTitle=node('h2','','球员列表');listTools.append(el.listTitle);
    el.sort=select('analysis-sort');[['y','Y 轴'],['x','X 轴'],['z','Z 轴'],['name','姓名'],['team','球队'],['minutes','出场分钟']].forEach(([value,label])=>el.sort.append(new Option(label,value)));el.sort.value=state.sort;listTools.append(field('排序',el.sort));
    el.order=select('analysis-order');el.order.append(new Option('从高到低','desc'),new Option('从低到高','asc'));listTools.append(field('顺序',el.order));listPanel.append(listTools);
    const tableWrap=node('div','analysis-table-scroll'), table=node('table','analysis-table');el.thead=node('thead');el.tbody=node('tbody');table.append(el.thead,el.tbody);tableWrap.append(table);listPanel.append(tableWrap);
    const pager=node('div','analysis-pager');el.pageText=node('span');el.prev=button('‹ 上页',()=>goPage(state.page-1));el.next=button('下页 ›',()=>goPage(state.page+1));
    el.pages=node('nav','coach-pages');el.pages.setAttribute('aria-label','球员分析列表页码');pager.append(el.pageText,el.prev,el.pages,el.next);listPanel.append(pager);main.append(listPanel);
    el.exclusions=node('details','analysis-exclusions');el.exclusionTitle=node('summary');el.exclusionList=node('ul');el.exclusions.append(el.exclusionTitle,el.exclusionList);shell.append(el.exclusions);
    el.sources=node('details','analysis-source');el.sources.append(node('summary','','指标来源与口径'));el.sourceContent=node('div');el.sources.append(el.sourceContent);toolbar.append(el.sources);
    root.replaceChildren(shell);
    if(window.fcWorkspaceControls){
      const setting=button('⚙ 指标设置',()=>analysisDrawer.open(),'primary-button analysis-settings-button');setting.setAttribute('aria-label','设置分析指标组合');chartHead.prepend(setting);top.append(el.contextField);el.search.closest('label').remove();top.append(field('高亮球员',el.search));
      const keys=['x','y','z','mode','minutes','position','team','preset'];
      const read=()=>Object.fromEntries(keys.map(k=>[k,el[k].value]));
      analysisDrawer=window.fcWorkspaceControls.createDrawer({trigger:setting,title:'分析指标设置',readApplied:()=>({...config(),mode:config().valueMode,minutes:config().minMinutes,team:config().teamId,preset:config().x+'|'+config().y}),readDraft:read,writeDraft:value=>keys.forEach(k=>{el[k].value=value[k]||'';}),applyDraft:async value=>{const old={...config()},next={...old,x:value.x,y:value.y,z:value.z,valueMode:value.mode,minMinutes:state.domain==='GAME'?'0':value.minutes,position:value.position,teamId:value.team};model.validate(next,state.metrics);Object.assign(config(),next);await loadPoints();if(!state.data){Object.assign(config(),old);throw Error('分析数据读取失败，请重试。');}persist();}});
      analysisDrawer.content.append(filters);el.apply.hidden=true;
      filters.addEventListener('change',event=>{if(analysisDrawer.dialog.open){if(event.target===el.preset){const pair=el.preset.value.split('|');if(pair.length===2){el.x.value=pair[0];el.y.value=pair[1];}}event.stopPropagation();}},true);
    }
    el.sources.classList.add('analysis-formula');el.sources.querySelector('summary').textContent='计算公式与口径';chartHead.append(el.sources);

    el.context.addEventListener('change',()=>{const cfg=config();if(state.domain==='REAL')cfg.seasonId=el.context.value;else cfg.snapshotId=el.context.value;cfg.teamId='';persist();initializeContext();});
    [el.x,el.y,el.z,el.position,el.team,el.minutes].forEach(control=>control.addEventListener('change',()=>applyFilters()));
    el.mode.addEventListener('change',()=>{config().valueMode=el.mode.value;fillAxes();applyFilters();});
    el.preset.addEventListener('change',()=>{const pair=el.preset.value.split('|');if(pair.length!==2)return;config().x=pair[0];config().y=pair[1];el.x.value=pair[0];el.y.value=pair[1];applyFilters();});
    el.search.addEventListener('input',()=>{clearTimeout(searchTimer);searchTimer=setTimeout(()=>{state.search=el.search.value;queuePlot();},120);});
    el.sort.addEventListener('change',()=>{state.sort=el.sort.value;state.page=1;renderList();});el.order.addEventListener('change',()=>{state.order=el.order.value;state.page=1;renderList();});
    renderDetail();renderLocks();renderList();syncControls();
  }
  function syncControls() {
    const cfg=config();Object.entries(el.domains).forEach(([domain,control])=>control.setAttribute('aria-pressed',String(domain===state.domain)));
    el.contextField.firstChild.textContent=state.domain==='REAL'?'赛季':'能力快照';el.mode.value=cfg.valueMode;el.mode.options[1].disabled=state.domain==='GAME';el.minutes.value=cfg.minMinutes;el.minutesField.hidden=state.domain==='GAME';el.minutes.disabled=state.domain==='GAME';
    el.zField.hidden=cfg.dimension!=='3d'&&cfg.projection==='xy';Object.entries(el.modes).forEach(([mode,control])=>control.setAttribute('aria-pressed',String(mode===cfg.dimension)));
    [...el.projections.children].forEach(control=>{control.setAttribute('aria-pressed',String(cfg.dimension==='2d'&&control.dataset.projection===cfg.projection));control.disabled=!cfg.z&&control.dataset.projection!=='xy';});
    el.pan.disabled=false;if(el.rotate)el.rotate.disabled=cfg.dimension!=='3d';
  }
  function invalidate() { structureGate.invalidate();dataGate.invalidate();state.plotRevision++;state.ready=false;state.data=null;state.points=[];state.excluded=[];state.focusedId=null;state.camera=null;purge();renderDetail();renderList();renderExcluded();el.summary.textContent=''; }
  function purge() { hideHover(); if(window.Plotly&&typeof window.Plotly.purge==='function')window.Plotly.purge(el.chart); }
  async function switchDomain(domain) { if(domain===state.domain)return;invalidate();state.domain=domain;state.search='';el.search.value='';syncControls();renderLocks();await initialize(); }
  async function directory(path,params,ticket) { const out=[];for(let page=1;page<=100;page++){const response=await request(path,{...params,page,pageSize:100});if(!structureGate.accepts(ticket))return null;const values=items(response.data);out.push(...values);const total=Number((response.data&&response.data.total)??(response.meta&&response.meta.total)??values.length);if(values.length<100||out.length>=total)return out;}throw new Error('目录超过读取范围，请缩小联赛范围。'); }
  async function initialize() {
    if(!state.active)return;invalidate();const domain=state.domain,releaseId=state.releaseId,ticket=structureGate.begin(`${domain}|${releaseId}`);loading();
    try {
      let contexts;
      if(domain==='REAL') { const competitions=await directory('/competitions',{},ticket);if(!competitions||!structureGate.accepts(ticket))return;const competition=competitions.find(item=>item.id==='REAL:PL:COMP:PL')||competitions[0];if(!competition)throw new Error('当前发布没有可分析的赛事。');contexts=await directory('/seasons',{competitionId:competition.id},ticket); }
      else { const response=await request('/game/snapshots');if(!structureGate.accepts(ticket))return;contexts=items(response.data); }
      if(!structureGate.accepts(ticket)||domain!==state.domain||releaseId!==state.releaseId)return;
      if(!contexts||!contexts.length)throw new Error(domain==='REAL'?'当前没有可用赛季。':'当前没有已发布 能力快照。');
      const cfg=config(), property=domain==='REAL'?'seasonId':'snapshotId';el.context.replaceChildren();contexts.forEach(item=>el.context.add(new Option(domain==='REAL'?item.name:`${item.gameDate||'日期未提供'} · 能力快照`,domain==='REAL'?item.id:item.snapshotId)));
      if(!contexts.some(item=>(domain==='REAL'?item.id:item.snapshotId)===cfg[property]))cfg[property]=domain==='GAME'&&contexts.some(item=>item.snapshotId===currentRelease().gameSnapshotId)?currentRelease().gameSnapshotId:domain==='REAL'?contexts[0].id:contexts[0].snapshotId;
      el.context.value=cfg[property];await initializeContext();
    } catch(error) { if(structureGate.accepts(ticket)&&state.active){status(failure(error),true);el.chart.textContent='分析目录未能加载。';} }
  }
  async function initializeContext() {
    const cfg=config();dataGate.invalidate();state.plotRevision++;state.data=null;state.points=[];state.excluded=[];state.focusedId=null;purge();renderList();renderDetail();renderLocks();
    const key=`${state.domain}|${state.releaseId}|${cfg.seasonId}|${cfg.snapshotId}`,ticket=structureGate.begin(key),domain=state.domain;loading();el.apply.disabled=true;
    const params={domain,seasonId:domain==='REAL'?cfg.seasonId:undefined,snapshotId:domain==='GAME'?cfg.snapshotId:undefined};
    try {
      const [definitions,teams]=await Promise.all([request('/analytics/metrics',params),domain==='REAL'?directory('/teams',{seasonId:cfg.seasonId},ticket):request('/game/teams',{snapshotId:cfg.snapshotId}).then(response=>items(response.data))]);
      if(!structureGate.accepts(ticket)||domain!==state.domain||!state.active)return;
      state.metrics=Array.isArray(definitions.data&&definitions.data.metrics)?definitions.data.metrics:[];if(state.metrics.length<2)throw new Error('当前数据不足两个可分析指标。');
      el.team.replaceChildren(new Option('全部球队',''));(teams||[]).forEach(item=>el.team.add(new Option(coach.team(item.name),item.id||item.gameTeamId)));if(![...el.team.options].some(option=>option.value===cfg.teamId))cfg.teamId='';el.team.value=cfg.teamId;
      el.position.replaceChildren(new Option('全部位置',''));(domain==='REAL'?['GKP','DEF','MID','FWD','UNKNOWN']:['UNKNOWN']).forEach(position=>el.position.add(new Option(domain==='GAME'?'未解释位置':coach.position(position),position)));el.position.value=cfg.position;
      fillAxes();syncControls();persist();state.ready=true;await loadPoints();
    } catch(error) { if(structureGate.accepts(ticket)&&state.active){status(failure(error),true);el.chart.textContent='指标目录未能加载。';} }
    finally { if(structureGate.accepts(ticket))el.apply.disabled=false; }
  }
  function fillAxes() {
    const cfg=config(),available=state.metrics.filter(item=>model.metricAllowed(item,cfg.valueMode));
    ['x','y','z'].forEach((axis,index)=>{el[axis].replaceChildren();state.metrics.forEach(item=>{const label=coach.metric(item.code,item.label);const option=new Option(state.domain==='REAL'&&item.source?label+' · '+coach.source(item.source):label,item.code);option.disabled=!model.metricAllowed(item,cfg.valueMode);el[axis].add(option);});if(!available.some(item=>item.code===cfg[axis]))cfg[axis]=available[index]&&available[index].code||'';el[axis].value=cfg[axis];});
    el.preset.replaceChildren(new Option('自定义坐标',''));
    const pairs=state.domain==='REAL'?[['expectedGoals','expectedAssists','预期进球 × 预期助攻'],['goals','expectedGoals','进球 × 预期进球'],['fplAssists','expectedAssists','助攻 × 预期助攻'],['saves','fplCleanSheets','扑救 × 零封'],['plGoals','plGoalAssists','英超归档进球 × 助攻']]:[['acceleration','finishing','加速 × 终结'],['vision','shortpassing','视野 × 短传'],['standingtackle','interceptions','抢断 × 拦截'],['overallrating','potential','总评 × 潜力']];
    pairs.forEach(([x,y,label])=>{if(available.some(item=>item.code===x)&&available.some(item=>item.code===y))el.preset.add(new Option(label,`${x}|${y}`));});
    const match=[...el.preset.options].find(option=>option.value===`${cfg.x}|${cfg.y}`);el.preset.value=match?match.value:'';
  }
  function applyFilters() { const cfg=config();['x','y','z'].forEach(axis=>cfg[axis]=el[axis].value);cfg.position=el.position.value;cfg.teamId=el.team.value;cfg.valueMode=el.mode.value;cfg.minMinutes=state.domain==='GAME'?'0':el.minutes.value.trim();state.camera=null;persist();loadPoints(); }
  function setDimension(dimension) { const cfg=config();if(cfg.dimension===dimension)return;cfg.dimension=dimension;cfg.projection='xy';state.camera=null;state.dragMode=null;syncControls();persist();loadPoints(); }
  function setProjection(projection) { const cfg=config();cfg.dimension='2d';cfg.projection=projection;state.camera=null;state.dragMode=null;syncControls();persist();loadPoints(); }
  async function loadPoints() {
    if(!state.active||!state.ready)return;const cfg={...config()},key=model.fingerprint(cfg,state.releaseId),ticket=dataGate.begin(key);state.plotRevision++;state.data=null;state.points=[];state.excluded=[];state.focusedId=null;purge();renderList();renderDetail();renderExcluded();renderLocks();loading();el.apply.disabled=true;
    try {
      model.validate(cfg,state.metrics);
      const z=cfg.dimension==='3d'||cfg.projection!=='xy'?cfg.z:undefined;
      const response=await request('/analytics/players',{domain:cfg.domain,seasonId:cfg.domain==='REAL'?cfg.seasonId:undefined,snapshotId:cfg.domain==='GAME'?cfg.snapshotId:undefined,x:cfg.x,y:cfg.y,z,valueMode:cfg.valueMode,minMinutes:cfg.minMinutes,position:cfg.position,teamId:cfg.teamId});
      if(!dataGate.accepts(ticket,model.fingerprint(config(),state.releaseId))||!state.active)return;
      const data=response.data||{};if(data.domain&&data.domain!==cfg.domain)throw new Error('分析数据分区不匹配，请重新读取。');
      const expected=cfg.domain==='GAME'?cfg.snapshotId:currentRelease().realPublicationId;if(data.version&&expected&&data.version!==expected)throw new Error('分析数据版本已变化，请重新读取。');
      const normalized=model.points(data,z?'3d':'2d');state.data=data;state.points=normalized.valid;state.excluded=[...(Array.isArray(data.excluded)?data.excluded:[]),...normalized.invalid];state.focusedId=null;state.page=1;
      const summary=data.summary||{};const eligible=summary.eligible??summary.total??state.points.length;el.summary.textContent=eligible===state.points.length?`${state.points.length} 名球员`:`${state.points.length} 名有效球员 / ${eligible} 名筛选样本`;
      const below=state.excluded.filter(item=>item.reason==='BELOW_MIN_MINUTES').length;status(state.points.length?'':below?`当前至少出场 ${cfg.minMinutes} 分钟，${below} 名球员未达门槛；请在“指标设置”降低分钟下限。`:'当前筛选没有有效坐标，请调整条件。');renderExcluded();renderSources();renderLocks();renderDetail();renderList();applyPendingFocus();queuePlot();
    } catch(error) { if(!dataGate.accepts(ticket,model.fingerprint(config(),state.releaseId))||!state.active)return;state.data=null;state.points=[];state.excluded=[];state.focusedId=null;purge();el.chart.textContent='分析未能完成，请检查筛选条件后重试。';el.summary.textContent='';status(failure(error),true);renderList();renderDetail();renderExcluded(); }
    finally { if(dataGate.accepts(ticket))el.apply.disabled=false; }
  }
  function renderSources() { el.sourceContent.replaceChildren();el.sourceContent.append(node('p','',model.formulaText({...state.data,domain:state.domain},model.axes(config().dimension,config().projection).map(a=>metric(a)).filter(Boolean),config().valueMode)));const axes=model.axes(config().dimension,config().projection);axes.forEach(axis=>{const definition=metric(axis);if(!definition)return;el.sourceContent.append(node('p','',`${axis.toUpperCase()} · ${definition.label} · ${definition.source||'来源未提供'} · ${definition.unit||'数值'}${config().valueMode==='per90'?' · 每90分钟':''}`));});el.sourceContent.append(node('p','','分位数基于当前筛选样本；搜索与手动锁定不改变样本。缺失值保留缺失，重叠球员不移动坐标。')); }
  function renderExcluded() { el.exclusionTitle.textContent=`筛选外球员 ${state.excluded.length} 人`;el.exclusionList.replaceChildren();state.excluded.forEach(point=>{const item=node('li','',`${point.name||point.id||'球员'} · ${exclusionReason(point.reason)}`);item.title=exclusionReason(point.reason);el.exclusionList.append(item);}); }
  async function openAnalysisFocus(detail) {
    if(!detail||!['REAL','GAME'].includes(detail.domain)||typeof detail.id!=='string')return;
    const prefix=detail.domain==='REAL'?'REAL:':'GAME:FC26:PLAYER:';if(!detail.id.startsWith(prefix)){status('球员 ID 与数据分区不匹配。',true);return;}
    pendingFocus={...detail};state.active=true;
    const cfg=state.configs[detail.domain];if(detail.domain==='REAL'&&detail.seasonId)cfg.seasonId=detail.seasonId;if(detail.domain==='GAME'&&detail.snapshotId)cfg.snapshotId=detail.snapshotId;
    state.domain=detail.domain;state.search=String(detail.name||'');el.search.value=state.search;syncControls();persist();await initialize();
  }
  function applyPendingFocus() {
    if(!pendingFocus||pendingFocus.domain!==state.domain)return;const detail=pendingFocus;pendingFocus=null;
    const cfg=config();if(detail.domain==='REAL'&&detail.seasonId&&detail.seasonId!==cfg.seasonId||detail.domain==='GAME'&&detail.snapshotId&&detail.snapshotId!==cfg.snapshotId){status('该球员所属版本当前不可用，请选择已发布的赛季或快照。',true);return;}
    const point=state.points.find(item=>item.id===detail.id);if(point){state.focusedId=point.id;state.search=point.name;el.search.value=point.name;renderDetail();return;}
    const excluded=state.excluded.find(item=>item.id===detail.id);const reason=excluded?exclusionReason(excluded.reason):'当前样本未包含该球员';status(`${detail.name||detail.id}：${reason}`,true);
    el.detail.replaceChildren(button('关闭详情',closeDetail),node('h2','',detail.name||'球员详情'),node('p','analysis-empty',reason));showDetail();
  }
  function lockPoint(point) { try { state.locks=model.toggleLock(state.locks,point,config());persist();renderLocks();renderDetail();renderList();queuePlot(); } catch(error) { status(error.message,true); } }
  function renderLocks() {
    el.locks.replaceChildren();state.locks.forEach(lock=>{const chip=node('span','analysis-lock');const visible=lock.domain===state.domain&&state.points.some(point=>point.id===lock.id);const label=node('span','',`${lock.name}${visible?'':' · 筛选外'}`);label.title=`${lock.name} · ${lock.domain==='REAL'?'现实赛季':'技战术能力'}${visible?'':' · 不在当前样本'}`;chip.append(label,button('×',()=>{state.locks=state.locks.filter(item=>item!==lock);persist();renderLocks();renderDetail();renderList();queuePlot();}));el.locks.append(chip);});
    const gameLocks=state.locks.filter(lock=>lock.domain==='GAME'&&lock.snapshotId===config().snapshotId);if(state.domain==='GAME'&&gameLocks.length>=2)el.locks.append(button('加入能力比较',()=>window.dispatchEvent(new CustomEvent('fc:analysis-compare-game',{detail:{ids:gameLocks.map(lock=>lock.id),snapshotId:config().snapshotId}}))));
  }
  function focus(id) { hideHover();state.focusedId=id;renderDetail();queuePlot(); }
  function showDetail(){el.detail.hidden=false;if(!el.detail.open){if(window.fcCoachShell)window.fcCoachShell.openModal(el.detail);else el.detail.showModal();}}
  function closeDetail(){state.focusedId=null;if(el.detail.open)el.detail.close();el.detail.hidden=true;queuePlot();}
  function renderDetail() {
    const point=state.points.find(item=>item.id===state.focusedId);el.detail.replaceChildren();if(!point){closeDetail();return;}el.detail.append(button('关闭详情',closeDetail),node('h2','','球员详情'));
    const person=node('div','analysis-person'), copy=node('div');copy.append(node('h3','',point.name),node('p','',`${coach.position(point.position||'UNKNOWN')} · ${point.teamNames.map(coach.team).join(' / ')||'球队未提供'}`));person.append(media(point,'analysis-portrait'),copy);el.detail.append(person);
    const values=node('div','analysis-detail-values');model.axes(config().dimension,config().projection).forEach(axis=>{const row=node('div','analysis-detail-value');row.append(node('span','',metricName(axis)),node('strong','',number(point[axis])));values.append(row);const percentile=point[`percentile${axis.toUpperCase()}`];if(percentile!==null&&percentile!==undefined){const line=node('div','analysis-detail-value');line.append(node('span','',`${axis.toUpperCase()} 轴分位数`),node('strong','',`${number(percentile)}%`));values.append(line);}});el.detail.append(values);
    const actions=node('div','analysis-detail-actions'), locked=state.locks.some(lock=>lock.domain===state.domain&&lock.id===point.id);actions.append(button(locked?'取消锁定':'锁定球员',()=>lockPoint(point)),button('完整资料',()=>{closeDetail();if(state.domain==='REAL')window.dispatchEvent(new CustomEvent('fc:analysis-open-real',{detail:{id:point.id,seasonId:config().seasonId}}));else{app.navigate('game','game');window.dispatchEvent(new CustomEvent('fc:open-game-player',{detail:{subjectId:point.id,version:config().snapshotId}}));}}));el.detail.append(actions);
    const overlap=model.overlapping(state.points,point,config().dimension,config().projection);if(overlap.length>1){const disclosure=node('details','analysis-overlaps');disclosure.open=true;disclosure.append(node('summary','',`相同坐标 ${overlap.length} 人`));const choices=node('div');overlap.forEach(item=>choices.append(button(item.name,()=>focus(item.id))));disclosure.append(choices);el.detail.append(disclosure);}
    const source=node('details','analysis-source');source.append(node('summary','','样本与口径'));if(point.minutes!==null&&point.minutes!==undefined)source.append(node('p','',`${number(point.minutes)} 分钟 · ${point.minutesSource||'出场分钟'}`));point.reasons.forEach(reason=>source.append(node('p','',reason)));['x','y','z'].forEach(axis=>{const coverage=point[`coverage${axis.toUpperCase()}`];if(coverage)source.append(node('p','',`${axis.toUpperCase()} 覆盖 ${coverage.knownRows??'—'} / ${coverage.totalRows??'—'} 行 · ${coverage.quality||'未提供'}${coverage.minutes!==null&&coverage.minutes!==undefined?' · '+number(coverage.minutes)+' 分钟':''}`));});el.detail.append(source);showDetail();
  }
  function listedPoints() { return model.sorted(state.points,state.sort,state.order); }
  function goPage(value) { const target=model.page(value,listedPoints().length,state.size);if(target===null){status(`请输入 1 到 ${model.pages(listedPoints().length,state.size)} 之间的整数页码。`,true);return;}state.page=target;renderList(); }
  function renderList() {
    if(!el.tbody)return;const rows=listedPoints();state.page=Math.min(state.page,model.pages(rows.length,state.size));const axes=model.axes(config().dimension,config().projection);
    el.listTitle.textContent=`球员列表 · ${rows.length}`;el.thead.replaceChildren();const heading=node('tr');['球员','球队',...axes.map(metricName),'操作'].forEach(label=>heading.append(node('th','',label)));el.thead.append(heading);el.tbody.replaceChildren();
    rows.slice((state.page-1)*state.size,state.page*state.size).forEach(point=>{const row=node('tr'),name=node('td'),open=button('',()=>focus(point.id),'analysis-name');open.title=point.name;open.append(media(point,'analysis-table-portrait'),node('span','',point.name));name.append(open);row.append(name,node('td','',point.teamNames.map(coach.team).join(' / ')||'—'));axes.forEach(axis=>row.append(node('td','analysis-number',number(point[axis]))));const action=node('td');const locked=state.locks.some(lock=>lock.domain===state.domain&&lock.id===point.id);action.append(button(locked?'已锁定':'锁定',()=>lockPoint(point)));row.append(action);el.tbody.append(row);});
    if(!rows.length){const row=node('tr'),cell=node('td','analysis-empty','没有符合条件的有效球员');cell.colSpan=axes.length+3;row.append(cell);el.tbody.append(row);}
    const totalPages=model.pages(rows.length,state.size);el.pageText.textContent=`第 ${state.page} / ${totalPages} 页 · ${rows.length} 人`;el.prev.disabled=state.page<=1;el.next.disabled=state.page>=totalPages;coach.pager(el.pages,state.page,totalPages,goPage);
  }
  let hoverTimer=0, hoverSequence=0;
  const hoverStats=new Map();
  function hideHover(){
    clearTimeout(hoverTimer); hoverSequence++;
    if(el.hover)el.hover.hidden=true;
  }
  function showHover(event) {
    hideHover();
    const hit=event.points?.[0], pointer=event.event;
    const point=state.points.find(p=>p.id===hit?.customdata);
    if(!point || !pointer || !Number.isFinite(pointer.clientX))return;
    const serial=hoverSequence,cfg=config(),fields=model.axes(cfg.dimension,cfg.projection);
    const tip=el.hover,copy=node('div','coach-tip-copy');
    copy.append(node('strong','',point.name),node('small','',point.teamNames.map(coach.team).join(' / ')||'球队待确认'));
    tip.replaceChildren(media(point,'coach-tip-portrait'),copy);
    fields.forEach(axis=>copy.append(node('span','',metricName(axis)+'　'+number(point[axis]))));
    tip.hidden=false;
    function place(){
      const margin=8,box=tip.getBoundingClientRect();
      const left=pointer.clientX+16+box.width>window.innerWidth?pointer.clientX-box.width-12:pointer.clientX+16;
      tip.style.left=Math.max(margin,Math.min(left,window.innerWidth-box.width-margin))+'px';
      tip.style.top=Math.max(margin,Math.min(pointer.clientY+12,window.innerHeight-box.height-margin))+'px';
    }
    place();
    const missing=['expectedGoals','expectedAssists'].filter(code=>!fields.some(axis=>cfg[axis]===code && cfg.valueMode==='total'));
    if(cfg.domain!=='REAL' || !missing.length)return;
    const season=cfg.seasonId, version=state.data?.version || currentRelease().realPublicationId;
    const cacheKey=JSON.stringify([version,season,point.id]);
    hoverTimer=setTimeout(async()=>{
      let stats=hoverStats.get(cacheKey);
      if(!stats){
        try {
          const res=await request('/players/'+encodeURIComponent(point.id)+'/statistics',{seasonId:season,realPublicationId:version});
          stats=res.data?.fplDerived || {};
          if(hoverStats.size>=100)hoverStats.delete(hoverStats.keys().next().value);
          hoverStats.set(cacheKey,stats);
        }catch(_){stats={};}
      }
      if(serial!==hoverSequence)return;
      missing.forEach(code=>copy.append(node('span','',coach.metric(code)+' · 赛季　'+number(stats[code]))));place();
    },200);
  }
  function theme() { const style=getComputedStyle(document.documentElement),color=name=>style.getPropertyValue(name).trim();return {text:color('--fc-text')||'#eee',muted:color('--fc-muted')||'#aaa',line:color('--fc-line')||'#444',accent:color('--fc-accent')||'#ad8be1',surface:color('--fc-surface')||'#222',warning:color('--fc-warning')||'#e1b65c',success:color('--fc-success')||'#7dc9af'}; }
  function traces() {
    const cfg=config(),colors=theme(),three=cfg.dimension==='3d',fields=model.axes(cfg.dimension,cfg.projection),representatives=new Set((state.data&&state.data.representativeIds||[]).slice(0,20));
    const labelId=state.focusedId || state.points.find(p=>state.search && model.matches(p,state.search))?.id || state.locks.find(lock=>lock.domain===cfg.domain)?.id || [...representatives][0];
    const trace=(rows,color,size,labels=false)=>({...model.coordinates(rows,cfg.dimension,cfg.projection),type:three?'scatter3d':'scatter',mode:labels?'markers+text':'markers',customdata:rows.map(point=>point.id),text:rows.map((point,index)=>labels&&point.id===labelId?escape(point.name):''),textposition:rows.map((_,index)=>['top center','bottom center','middle right','middle left'][index%4]),textfont:{color:colors.text,size:11},marker:{color,size,opacity:labels?.95:.42,line:{color:colors.surface,width:labels?1:0}},hovertext:rows.map(point=>`${escape(point.name)}<br>${escape(point.teamNames.map(coach.team).join(' / '))}<br>${fields.map(axis=>`${escape(metricName(axis))}: ${number(point[axis])}`).join('<br>')}`),hoverinfo:'none',showlegend:false});
    const highlighted=state.points.filter(point=>state.search&&model.matches(point,state.search)||point.id===state.focusedId||state.locks.some(lock=>lock.domain===state.domain&&lock.id===point.id));const highlightedIds=new Set(highlighted.map(point=>point.id));
    const out=[trace(state.points,colors.muted,three?3:6)];const reps=state.points.filter(point=>representatives.has(point.id)&&!highlightedIds.has(point.id));if(reps.length)out.push(trace(reps,'#0A2E25',three?4:8,true));
    if(highlighted.length)out.push(trace(highlighted,'#EE6C29',three?6:12,true));return out;
  }
  function layout(reset) {
    const cfg=config(),colors=theme(),fields=model.axes(cfg.dimension,cfg.projection),axis=field=>({title:{text:escape(metricName(field)),font:{size:13}},color:colors.muted,gridcolor:'rgba(10,46,37,.16)',zerolinecolor:colors.line,automargin:true,showspikes:false,...(cfg.domain==='GAME'?{range:[0,100],autorange:false}:{})});
    const options={autosize:true,paper_bgcolor:colors.surface,plot_bgcolor:colors.surface,font:{family:'Segoe UI, Microsoft YaHei, sans-serif',color:colors.text},margin:{l:62,r:30,t:32,b:62},hovermode:'closest',showlegend:false,uirevision:reset?Date.now():model.fingerprint(cfg,state.releaseId),dragmode:state.dragMode||(cfg.dimension==='3d'?'orbit':'pan')};
    if(cfg.dimension==='3d'){options.scene={dragmode:state.dragMode||'orbit',xaxis:axis('x'),yaxis:axis('y'),zaxis:axis('z'),aspectmode:'cube',bgcolor:colors.surface,camera:state.camera||{eye:{x:1.5,y:1.5,z:1.2}}};return options;}
    options.xaxis=axis(fields[0]);options.yaxis=axis(fields[1]);options.xaxis.griddash=options.yaxis.griddash='dot';const mx=model.median(state.points.map(point=>point[fields[0]])),my=model.median(state.points.map(point=>point[fields[1]]));options.shapes=[];
    if(mx!==null)options.shapes.push({type:'line',x0:mx,x1:mx,y0:0,y1:1,yref:'paper',line:{color:colors.line,width:1,dash:'dot'}});
    if(my!==null)options.shapes.push({type:'line',y0:my,y1:my,x0:0,x1:1,xref:'paper',line:{color:colors.line,width:1,dash:'dot'}});
    const pair=new Set(fields.map(field=>cfg[field]));
    if(mx!==null && my!==null && state.points.length>1){
      const attacking=pair.has('expectedGoals') && pair.has('expectedAssists');
      options.annotations=[{xref:'paper',yref:'paper',x:.98,y:.96,xanchor:'right',showarrow:false,
        text:attacking?'高产核心区':'双指标高值区',font:{size:13,color:'rgba(10,46,37,.38)'},captureevents:false}];
    }
    if(cfg.domain==='REAL'&&(pair.has('goals')&&pair.has('expectedGoals')||pair.has('fplAssists')&&pair.has('expectedAssists'))){const values=state.points.flatMap(point=>fields.map(field=>point[field])).filter(value=>model.finite(value)!==null);const high=Math.max(0,...values);if(high>0)options.shapes.push({type:'line',x0:0,y0:0,x1:high,y1:high,line:{color:colors.accent,width:1,dash:'dash'}});}
    return options;
  }
  function setDragMode(mode) { if(!window.Plotly)return;if(config().dimension==='3d'&&!['orbit','pan'].includes(mode))return;state.dragMode=mode;[el.pan,el.rotate].forEach((control,i)=>control?.setAttribute('aria-pressed',String(state.dragMode===['pan','orbit'][i])));window.Plotly.relayout(el.chart,config().dimension==='3d'?{'scene.dragmode':state.dragMode}:{dragmode:state.dragMode}); }
  function zoomView(factor) { if(!window.Plotly||!state.data)return;const full=el.chart._fullLayout||el.chart.layout||{};if(config().dimension==='3d'){const camera=state.camera||full.scene?.camera||{eye:{x:1.5,y:1.5,z:1.2}};state.camera={...camera,eye:model.zoom3D(camera.eye,factor)};window.Plotly.relayout(el.chart,{'scene.camera':state.camera});}else{const ranges=model.zoom2D({xRange:full.xaxis?.range,yRange:full.yaxis?.range},factor);window.Plotly.relayout(el.chart,{'xaxis.range':ranges.xRange,'yaxis.range':ranges.yRange,'xaxis.autorange':false,'yaxis.autorange':false});} }

  function fallback2D(message) { config().dimension='2d';config().projection='xy';state.camera=null;syncControls();persist();status(message,true);queuePlot(true); }
  function webglAvailable() { if(webglSupport!==null)return webglSupport;const canvas=document.createElement('canvas');if(typeof canvas.getContext!=='function')return true;try{const context=canvas.getContext('webgl2')||canvas.getContext('webgl')||canvas.getContext('experimental-webgl');webglSupport=Boolean(context);if(context){const extension=context.getExtension('WEBGL_lose_context');if(extension)extension.loseContext();}return webglSupport;}catch(_){webglSupport=false;return false;} }
  function queuePlot(reset=false) {
    const revision=++state.plotRevision;if(!state.active)return;plotQueue=plotQueue.catch(()=>{}).then(async()=>{
      if(revision!==state.plotRevision||!state.active||!state.data)return;
      if(!window.Plotly){status('图表组件未加载，球员列表仍可查看。',true);el.chart.textContent='图表组件不可用。';return;}
      if(!state.points.length){purge();el.chart.textContent='当前筛选没有有效坐标。';return;}
      if(config().dimension==='3d'&&!webglAvailable()){fallback2D('当前浏览器不支持三维图形，已切换二维。');return;}
      try {
        await window.Plotly.react(el.chart,traces(),layout(reset),{responsive:false,scrollZoom:false,doubleClick:false,displaylogo:false,displayModeBar:false,showTips:false});
        if(revision!==state.plotRevision||!state.active){purge();return;}
        ['plotly_hover','plotly_unhover','plotly_click','plotly_selected','plotly_deselect','plotly_relayout','plotly_webglcontextlost'].forEach(name=>{if(el.chart.removeAllListeners)el.chart.removeAllListeners(name);});
        el.chart.on('plotly_hover',showHover);el.chart.on('plotly_unhover',hideHover);
        el.chart.on('plotly_click',event=>{const item=event.points&&event.points[0];if(item&&typeof item.customdata==='string')focus(item.customdata);});
        el.chart.on('plotly_relayout',event=>{if(event['scene.camera'])state.camera=event['scene.camera'];});
        el.chart.on('plotly_webglcontextlost',()=>{if(config().dimension==='3d')fallback2D('三维图形不可用，已切换二维。');});
      } catch(error) { if(revision!==state.plotRevision||!state.active)return;if(config().dimension==='3d')fallback2D('三维图形不可用，已切换二维。');else{purge();el.chart.textContent='散点图渲染失败，仍可使用下方列表。';status(failure(error),true);} }
    });
  }
  window.addEventListener('scroll',hideHover,true);
  mount();
  window.addEventListener('fc:navigate',event=>{const active=event.detail&&event.detail.view==='analytics';if(active){state.active=true;if(state.ready&&state.data)queuePlot(true);else initialize();}else if(state.active){state.active=false;closeDetail();structureGate.invalidate();dataGate.invalidate();state.plotRevision++;purge();}});
  window.addEventListener('fc:release',event=>{const id=event.detail&&event.detail.releaseId||null;if(id===state.releaseId)return;state.releaseId=id;invalidate();if(state.active)initialize();});
  window.addEventListener('fc:analysis-focus',event=>openAnalysisFocus(event.detail));
  window.addEventListener('resize',()=>{cancelAnimationFrame(resizeFrame);resizeFrame=requestAnimationFrame(()=>{if(state.active&&window.Plotly&&el.chart.data)window.Plotly.Plots.resize(el.chart);});});
  const themeObserver=new MutationObserver(()=>{if(state.active&&state.data)queuePlot();});themeObserver.observe(document.documentElement,{attributes:true,attributeFilter:['data-theme']});
  window.addEventListener('pagehide',()=>{state.active=false;state.plotRevision++;structureGate.invalidate();dataGate.invalidate();purge();themeObserver.disconnect();});
  if(['#analysis','#analytics'].includes(location.hash)||document.getElementById('analytics-view')&&!document.getElementById('analytics-view').hidden){state.active=true;initialize();}
})();
