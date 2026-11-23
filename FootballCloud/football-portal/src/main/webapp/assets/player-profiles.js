// 用途：展示球员统一档案及现实和 FC26 来源。
(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else {root.fcPlayerProfiles=api;if(root.fcApp)api.mount(root.fcApp);}})(typeof window==='object'?window:this,function(){
 'use strict';
 function favorite(row,source,sources){const id=source==='GAME'?row.gamePlayerId:row.realPlayerId;return id?{type:source==='GAME'?'GAME_PLAYER':'PLAYER',subjectId:id,version:source==='GAME'?sources.gameSnapshotId:sources.catalogPublicationId}:null;}
 function createController({request,onList=()=>{},onDetail=()=>{},onError=()=>{}}){
  let listRevision=0,detailRevision=0,sources={};
  const params=value=>new URLSearchParams(Object.fromEntries(Object.entries(value).filter(([,v])=>v!==null&&v!==undefined&&v!==''))).toString();
  async function load(query){const revision=++listRevision;try{const result=await request('/player-profiles?'+params({...sources,...query}));if(revision!==listRevision)return;sources=result.data.sources||{};onList(result.data);}catch(e){if(revision===listRevision){onError(e,'list');throw e;}}}
  async function open({id,sources:fixed,seasonId}){const revision=++detailRevision;try{const result=await request('/player-profiles/'+encodeURIComponent(id)+'?'+params({...((fixed&&Object.keys(fixed).length)?fixed:sources),...(seasonId?{seasonId}:{})}));if(revision===detailRevision)onDetail(result.data);}catch(e){if(revision===detailRevision)onError(e,'detail');}}
  return {load,open,reset(){listRevision++;detailRevision++;sources={};},sources:()=>({...sources})};
 }
 const labels={finishing:'射门精度',shotpower:'射门力量',longshots:'远射',shortpassing:'短传',longpassing:'长传',vision:'视野',stamina:'耐力',acceleration:'加速',sprintspeed:'冲刺速度',standingtackle:'站立抢断',interceptions:'拦截',defensiveawareness:'防守意识',gkdiving:'门将鱼跃',gkhandling:'门将接球',gkreflexes:'门将反应',gkpositioning:'门将站位',gkkicking:'门将开球',overallrating:'总评',potential:'潜力'};
 const number=v=>v===null||v===undefined?'—':String(v);
 function mount(app){
  const coach=window.fcCoachFormatter;
  const host=document.querySelector('#players-view');if(!host)return;
  const node=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;};
  const button=(text,fn,cls='quiet-button')=>{const b=node('button',cls,text);b.type='button';b.addEventListener('click',fn);return b;};
  host.innerHTML='<div class="profiles-toolbar d-flex flex-wrap align-items-center"><h1>球员</h1><input id="profiles-search" type="search" aria-label="搜索球员姓名" placeholder="搜索球员姓名"><button id="profiles-filter" class="workspace-tool-button" type="button">筛选</button><label>排序 <select id="profiles-sort"><option value="name">姓名</option><option value="fc.overallrating">综合战力</option><option value="fc.potential">发展潜力</option></select></label><select id="profiles-order" aria-label="球员排序方向"><option value="asc">从低到高</option><option value="desc">从高到低</option></select><span id="profiles-summary"></span></div><div id="profiles-status" role="status"></div><div class="profiles-layout"><section class="profiles-directory d-flex flex-column"><div id="profiles-list" class="overflow-auto"></div><div class="profiles-pager d-flex justify-content-between align-items-center"><button id="profiles-prev" class="quiet-button" type="button">上一页</button><span id="profiles-page"></span><nav id="profiles-pages" class="coach-pages" aria-label="球员目录页码"></nav><button id="profiles-next" class="quiet-button" type="button">下一页</button></div></section><section id="profiles-detail" class="profiles-detail" hidden aria-label="球员完整资料"></section></div>';
  const el=id=>host.querySelector('#profiles-'+id);let page=1,total=0,applied={source:location.hash==='#game'?'GAME':'ALL'},currentDetail=null,definitions=[],fcDefinitions=[];const compared=new Map();
  const options=(select,items)=>{select.replaceChildren();items.forEach(([value,label])=>select.add(new Option(label,value)));};
  const drawer=window.fcWorkspaceControls.createDrawer({trigger:el('filter'),title:'筛选球员',readApplied:()=>applied,readDraft:()=>Object.fromEntries([...drawer.content.querySelectorAll('[data-profile-filter]')].map(c=>[c.dataset.profileFilter,c.value])),writeDraft:value=>{drawer.content.querySelectorAll('[data-profile-filter]').forEach(c=>{c.value=value[c.dataset.profileFilter]||'';});},applyDraft:async value=>{const previous=applied,previousPage=page;applied=value;page=1;try{await load();}catch(e){applied=previous;page=previousPage;throw e;}}});
  drawer.dialog.setAttribute('data-fc-bootstrap','');
  function filterField(key,label,tag='input',items){const field=node('label','',label),control=node(tag,'w-100');control.dataset.profileFilter=key;if(tag==='select')options(control,items);else control.type=key==='keyword'?'search':'text';field.append(control);drawer.content.append(field);return control;}
  filterField('source','资料来源','select',[['ALL','全部球员'],['REAL','有现实资料'],['GAME','有能力评估'],['LINKED','双来源已关联']]);const season=filterField('seasonId','比赛赛季','select',[['','当前赛季']]);filterField('position','位置','select',[['','全部'],...['GK','DEF','MID','FWD','ST','LW','RW','CAM','CM','CDM','CB','LB','RB'].map(x=>[x,coach.position(x)])]);const team=filterField('team','球队','select',[['','全部球队']]);
  const rangeCode=filterField('rangeCode','能力字段','select',[['','不筛选'],...Object.entries(labels).map(([k,v])=>[k,v])]),min=filterField('rangeMin','能力下限'),max=filterField('rangeMax','能力上限');min.type=max.type='number';min.min=max.min='0';min.max=max.max='100';
  function error(e,area){const target=area==='detail'?el('detail'):el('status');target.hidden=false;target.replaceChildren(node('p','error',app.failureMessage(e)),button('重试',()=>area==='detail'&&currentDetail?controller.open(currentDetail):load()));}
  const controller=createController({request:(...args)=>app.request(...args),onList:renderList,onDetail:renderDetail,onError:error});
  async function load(){el('status').replaceChildren(node('span','coach-data-skeleton'));const {rangeCode,rangeMin,rangeMax,team,...query}=applied;if(team){const selected=JSON.parse(team);query.teamId=selected.id;query.teamSource=selected.source;}if(rangeCode){if(rangeMin===''&&rangeMax==='')throw Error('请填写能力上下限之一。');query.ranges=JSON.stringify([{code:rangeCode,min:rangeMin===''?null:Number(rangeMin),max:rangeMax===''?null:Number(rangeMax)}]);}await controller.load({...query,keyword:el('search').value.trim(),sortBy:el('sort').value,sortDirection:el('order').value,page,pageSize:30});}
  function sourceErrors(target,data,retry){Object.entries(data.errors||{}).forEach(([source])=>{target.append(node('p','error',`${source==='REAL'?'赛季表现':'能力评估'}读取失败，当前仅显示可用资料。`),button('重试'+(source==='REAL'?'现实资料':'能力资料'),retry));});}
  function renderList(data){total=data.total;definitions=data.metricDefinitions||[];fcDefinitions=data.attributeDefinitions||[];el('status').textContent=total?'': '没有符合条件的球员。';sourceErrors(el('status'),data,()=>load().catch(e=>error(e,'list')));el('summary').textContent=`${total} 名 · ${applied.source==='LINKED'?'双来源已关联':applied.source==='GAME'?'含能力评估':applied.source==='REAL'?'含现实资料':'全部来源'}`;el('page').textContent=`${page} / ${Math.max(1,Math.ceil(total/30))}`;el('prev').disabled=page===1;el('next').disabled=page*30>=total;
   coach.pager(el('pages'),page,Math.max(1,Math.ceil(total/30)),target=>{page=target;load().catch(e=>error(e,'list'));});
   const previous=el('sort').value,order=[['name','姓名'],...fcDefinitions.map(d=>['fc.'+d.code,coach.metric(d.code,d.label)]),...definitions.map(d=>['real.'+d.code,coach.metric(d.code,d.label)])];if(fcDefinitions.length)options(el('sort'),order);el('sort').value=previous;
   const selectedTeam=team.value;options(team,[['','全部球队'],...(data.teams||[]).map(t=>[JSON.stringify({id:t.id,source:t.source}),`${coach.team(t.name)} · ${t.source==='GAME'?'能力档案':'赛季名册'}`])]);team.value=selectedTeam;
   const selectedSeason=season.value;options(season,[['','当前赛季'],...(data.seasons||[]).map(s=>[s.id,s.name])]);season.value=selectedSeason;
   const list=el('list');list.replaceChildren();
   (data.items||[]).forEach(row=>{
    const item=node('article','profiles-row');
    const open=button('',()=>api.open({id:row.id,sources:data.sources}),'profiles-name');
    open.setAttribute('aria-label','查看 '+row.name+' 的球员档案');
    const front=node('span','coach-face coach-front'),back=node('span','coach-face coach-back');
    if(window.fcMedia)front.append(window.fcMedia.image('player',row.gamePlayerId||row.realPlayerId,row.name,'profiles-portrait'));
    const clubs=row.realTeamNames?.length?row.realTeamNames.map(coach.team).join(' / '):coach.team(row.gameTeamName);
    const role=coach.position(row.position||row.positions?.join(' / '));
    const details=node('span','coach-player-copy');
    details.append(node('strong','',row.name),node('span','coach-role-chip',[clubs,role].filter(v=>v!=='—').join(' · ')||'位置待确认'));
    const rating=row.fcAttributes?.overallrating;
    if(rating!=null){
      const badge=node('span','coach-rating','综合战力 '+number(rating));
      badge.dataset.level=Number(rating)>=80?'high':Number(rating)>=65?'medium':'base';
      details.append(badge);
    }
    front.append(details);
    back.append(node('strong','',row.name));
    if(row.realPlayerId){
      back.append(node('span','', '预期进球 (xG)  '+number(row.realMetrics?.expectedGoals)),
        node('span','', '预期助攻 (xA)  '+number(row.realMetrics?.expectedAssists)));
    }else{
      const metrics=row.fcAttributes||{};
      back.append(node('span','', '耐力  '+number(metrics.stamina)),node('span','', '视野  '+number(metrics.vision)));
    }
    back.append(node('small','coach-open','查看完整档案 ↗'));
    const pivot=node('span','coach-pivot');pivot.append(front,back);open.append(pivot);item.append(open);
    if(row.gamePlayerId)item.append(button(compared.has(row.gamePlayerId)?'移出比较':'加入比较',()=>{if(compared.has(row.gamePlayerId))compared.delete(row.gamePlayerId);else if(compared.size<3)compared.set(row.gamePlayerId,row);else{app.notify('最多比较3人。');return;}renderList(data);}));list.append(item);});
   if(compared.size>=2)list.prepend(button('比较所选球员',()=>window.dispatchEvent(new CustomEvent('fc:analysis-compare-game',{detail:{ids:[...compared.keys()],snapshotId:data.sources.gameSnapshotId}}))));
  }
  function stats(target,title,entries){const section=node('section','profiles-data');section.append(node('h3','',title));const grid=node('dl','profiles-metrics');entries.forEach(([label,value])=>{const cell=node('div');cell.append(node('dt','',label),node('dd','',number(value)));grid.append(cell);});section.append(grid);target.append(section);}
  function renderDetail(data){definitions=data.metricDefinitions||definitions;fcDefinitions=data.attributeDefinitions||fcDefinitions;const target=el('detail');target.hidden=false;target.replaceChildren();const id=data.identity,title=node('div','profiles-detail-title');title.append(node('h2','',id.name),button('关闭',()=>{target.hidden=true;host.classList.remove('has-profile-detail');}));target.append(title);host.classList.add('has-profile-detail');sourceErrors(target,data,()=>controller.open(currentDetail));
   if(data.real){stats(target,'赛季表现',definitions.length?definitions.map(m=>[coach.metric(m.code,m.label),data.real.realMetrics?.[m.code]]):Object.entries(data.real.realMetrics||{}));target.append(button('收藏现实球员',()=>window.dispatchEvent(new CustomEvent('fc:add-favorite',{detail:favorite(id,'REAL',data.sources)}))));const matches=button('查看逐场表现',()=>window.dispatchEvent(new CustomEvent('fc:open-real-performance',{detail:{id:id.realPlayerId,seasonId:data.sources.seasonId,version:data.sources.realPublicationId}})));target.append(matches);}else target.append(node('p','','暂无赛季数据'));
   if(data.game){const values=data.game.fcAttributes||{};stats(target,'技战术评估',[['总评',values.overallrating],['潜力',values.potential]]);const codes=data.game.positions?.includes('GK')?['gkdiving','gkhandling','gkreflexes','gkpositioning','gkkicking']:['acceleration','sprintspeed','finishing','shortpassing','stamina','standingtackle'];const chart=node('div');target.append(chart);window.fcAbilityChart.render(chart,{axes:codes.map(code=>({code,label:labels[code]||code})),series:[{label:'能力基线',values}]});const detail=node('details');detail.append(node('summary','','全部能力属性'));stats(detail,'原始属性',(fcDefinitions.length?fcDefinitions.map(d=>[d.label,values[d.code]]):Object.entries(values)));target.append(detail,button('收藏能力档案',()=>window.dispatchEvent(new CustomEvent('fc:add-favorite',{detail:favorite(id,'GAME',data.sources)}))));}else target.append(node('p','','暂无能力评估'));
  }
  const api={open:async detail=>{currentDetail=detail;app.navigate('players','players');el('detail').hidden=false;el('detail').replaceChildren(node('div','coach-data-skeleton'));host.classList.add('has-profile-detail');await controller.open(detail);},load};
  Object.assign(window.fcPlayerProfiles,api);
  const bindControl = (control, type, handler) => {
    if (window.jQuery) window.jQuery(control).on(type, event => { handler.call(control, event.originalEvent || event); });
    else control.addEventListener(type, handler);
  };
  let searchTimer;bindControl(el('search'),'input',()=>{clearTimeout(searchTimer);searchTimer=setTimeout(()=>{page=1;load().catch(e=>error(e,'list'));},300);});['sort','order'].forEach(name=>bindControl(el(name),'change',()=>{page=1;load().catch(e=>error(e,'list'));}));el('prev').addEventListener('click',()=>{page=Math.max(1,page-1);load().catch(e=>error(e,'list'));});el('next').addEventListener('click',()=>{if(page*30<total){page++;load().catch(e=>error(e,'list'));}});
  window.addEventListener('fc:navigate',event=>{if(event.detail?.view==='players'){if(location.hash==='#game')applied.source='GAME';load().catch(e=>error(e,'list'));}});window.addEventListener('fc:release',()=>{controller.reset();compared.clear();el('detail').hidden=true;if(!host.hidden)load().catch(e=>error(e,'list'));});if(!host.hidden)load().catch(e=>error(e,'list'));
 }
 const api={createController,favorite,mount};return api;
});
