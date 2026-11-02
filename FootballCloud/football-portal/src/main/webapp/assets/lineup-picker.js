(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.fcLineupPicker=api;})(typeof window==='object'?window:this,function(){
 'use strict';
 const positions=[...Array.from({length:11},(_,i)=>'S'+(i+1)),...Array.from({length:14},(_,i)=>'B'+(i+1))];
 function createModel(){const values=new Map(),people=new Map();return {
  add(player){if([...values.values()].includes(player.id))throw Error('这名球员已经加入阵容。');const slot=positions.find(s=>!values.has(s));if(!slot)throw Error('阵容最多25人。');people.set(player.id,player);values.set(slot,player.id);},
  remove(slot){values.delete(slot);},move(from,to){if(!positions.includes(to)||!values.has(from))return;const id=values.get(from),other=values.get(to);values.set(to,id);if(other)values.set(from,other);else values.delete(from);},
  slots(){return positions.filter(s=>values.has(s)).map(slot=>({slot,playerId:values.get(slot),starter:slot.startsWith('S')}));},
  people(){return people;},set(slots){values.clear();const ids=new Set();for(const s of slots){if(!positions.includes(s.slot)||values.has(s.slot)||ids.has(s.playerId))throw Error('阵容球员或位置重复。');values.set(s.slot,s.playerId);ids.add(s.playerId);if(s.name)people.set(s.playerId,{id:s.playerId,name:s.name});}},clear(){values.clear();people.clear();}
 };}
 function create({host,source,sources,onChange,request=(...args)=>window.fcApp.request(...args)}){
  const model=createModel();let contextKey='',revision=0,page=1,total=0,currentSource=source,currentSources=sources||{},teams=[],allOwned=null;
  const node=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;},button=(label,fn)=>{const b=node('button','quiet-button',label);b.type='button';b.addEventListener('click',fn);return b;};
  host.innerHTML='<div class="lineup-pick-tools"><input data-pick="search" type="search" aria-label="搜索可选球员" placeholder="搜索可选球员"><select data-pick="position" aria-label="可选球员位置"><option value="">全部位置</option><option>GK</option><option>DEF</option><option>MID</option><option>FWD</option><option>ST</option><option>CM</option><option>CB</option></select><select data-pick="team" aria-label="可选球员球队"><option value="">全部球队</option></select><label>总评下限 <input data-pick="rating" type="number" min="0" max="100" placeholder="不限"></label><button data-pick="search-button" class="workspace-tool-button" type="button">筛选候选</button></div><p data-pick="status" role="status"></p><div class="lineup-pick-columns"><section><h3>可选球员</h3><div data-pick="candidates" class="lineup-candidates"></div><div data-pick="pager" class="profiles-pager"></div></section><section><h3 data-pick="count">已选阵容</h3><p>首发需11人；替补可留空。更换位置时自动与该位置球员交换。</p><div data-pick="selected" class="lineup-selected"></div></section></div>';
  const el=name=>host.querySelector('[data-pick="'+name+'"]');
  function changed(){renderSelected();host.querySelectorAll('[data-player-id]').forEach(b=>{b.disabled=model.slots().some(s=>s.playerId===b.dataset.playerId);});onChange?.(model.slots(),model.people());}
  function renderSelected(){el('count').textContent=`已选 ${model.slots().length} / 25 人 · 首发 ${model.slots().filter(s=>s.starter).length} / 11`;el('selected').replaceChildren();for(const slot of model.slots()){const row=node('div','lineup-selected-row'),name=model.people().get(slot.playerId)?.name||slot.playerId,select=node('select');select.setAttribute('aria-label',name+'的阵容位置');positions.forEach(p=>select.add(new Option((p.startsWith('S')?'首发 ':'替补 ')+Number(p.slice(1)),p)));select.value=slot.slot;select.addEventListener('change',()=>{model.move(slot.slot,select.value);changed();});row.append(node('strong','',name),select,button('移除',()=>{model.remove(slot.slot);changed();}));el('selected').append(row);}if(!model.slots().length)el('selected').textContent='从左侧添加球员，先安排11名首发。';}
  async function load(){const captured=++revision;el('status').textContent='正在读取可选球员…';try{
    let rows,metadata;
    if(currentSource==='SIMULATION'){
      if(!allOwned){const owned=[];let p=1,more=true;while(more){const r=await request(`/scenarios/${encodeURIComponent(currentSources.scenarioId)}/roster?actingClub=${encodeURIComponent(currentSources.clubId)}&page=${p}&pageSize=100`);if(captured!==revision)return;owned.push(...(r.data||[]));more=owned.length<Number(r.meta?.total||0);if(++p>100)throw Error('本队名单过大，请先缩小范围。');}allOwned=owned;}
      const keyword=el('search').value.trim().toLocaleLowerCase();let filtered=allOwned.filter(r=>!keyword||r.name.toLocaleLowerCase().includes(keyword));if(el('rating').value!=='')filtered=filtered.filter(r=>typeof r.simulatedAttributes?.overallrating==='number'&&r.simulatedAttributes.overallrating>=Number(el('rating').value));total=filtered.length;rows=filtered.slice((page-1)*20,page*20);
    }else{
      const params={...currentSources,source:currentSource,keyword:el('search').value.trim(),position:el('position').value,page,pageSize:20};
      if(el('team').value){const t=JSON.parse(el('team').value);params.teamId=t.id;params.teamSource=t.source;}
      if(el('rating').value!==''){const n=Number(el('rating').value);if(!Number.isFinite(n)||n<0||n>100)throw Error('总评下限须在0至100之间。');params.ranges=JSON.stringify([{code:'overallrating',min:n}]);}
      const r=await request('/player-profiles?'+new URLSearchParams(Object.fromEntries(Object.entries(params).filter(([,v])=>v!==null&&v!==undefined&&v!==''))));if(captured!==revision)return;rows=r.data.items;total=r.data.total;metadata=r.data;currentSources={...r.data.sources};
    }
    if(captured!==revision)return;el('status').textContent=`可选 ${total} 人`;el('candidates').replaceChildren();
    for(const row of rows){const id=currentSource==='REAL'?row.realPlayerId:currentSource==='GAME'?row.gamePlayerId:row.id,entry=node('div','lineup-candidate-row');entry.append(node('strong','',row.name),node('small','',row.position||row.positions?.join(' / ')||'位置未提供'));const add=button('添加',()=>{try{model.add({id,name:row.name});changed();add.disabled=true;}catch(e){el('status').textContent=e.message;}});add.dataset.playerId=id||'';add.disabled=!id||model.slots().some(s=>s.playerId===id);entry.append(add);el('candidates').append(entry);}
    const current=el('team').value;if(metadata){teams=metadata.teams||[];el('team').replaceChildren(new Option('全部球队',''));teams.filter(t=>t.source===currentSource).forEach(t=>el('team').add(new Option(t.name||'球队名未提供',JSON.stringify({id:t.id,source:t.source}))));el('team').value=current;}
    el('pager').replaceChildren();const previous=button('上一页',()=>{page--;load();}),next=button('下一页',()=>{page++;load();});previous.disabled=page===1;next.disabled=page*20>=total;el('pager').append(previous,node('span','',`${page} / ${Math.max(1,Math.ceil(total/20))}`),next);
   }catch(e){if(captured===revision)el('status').textContent=e.message;}}
  el('search-button').addEventListener('click',()=>{page=1;load();});el('search').addEventListener('keydown',e=>{if(e.key==='Enter'){e.preventDefault();page=1;load();}});
  function setContext(nextSource,nextSources){const key=JSON.stringify([nextSource,nextSources]);if(key===contextKey)return;contextKey=key;currentSource=nextSource;currentSources={...nextSources};page=1;allOwned=null;el('position').disabled=el('team').disabled=nextSource==='SIMULATION';load();}
  setContext(source,sources);renderSelected();return {setContext,setSlots(slots){model.set(slots);renderSelected();},getSlots:()=>model.slots(),destroy(){revision++;host.replaceChildren();model.clear();}};
 }
 return {createModel,create};
});
