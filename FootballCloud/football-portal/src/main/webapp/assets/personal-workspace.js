(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.fcPersonalWorkspace=api;})(typeof window==='object'?window:this,function(){
 'use strict';
 const favoriteGroup=type=>['PLAYER','GAME_PLAYER'].includes(type)?'players':type==='TEAM'?'teams':'other';
 function createNavigator({isDirty,confirm,show}){let current='home',serial=0;return {async open(page,force=false){const captured=++serial;if(!force&&current==='create'&&page!=='create'&&isDirty()&&!await confirm('离开当前编辑页面？未保存的阵容草稿会保留。'))return false;if(captured!==serial)return false;current=page;show(page);return true;},current:()=>current,reset(){serial++;current='home';show('home');}};}
 function mount({host,form,lineupsPanel,favoritesPanel,isDirty,confirm,onCreate,onEdit}){
  const node=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;},wrapper=node('div','personal-workspace'),home=node('section','personal-home'),create=node('section','personal-create');const pages={home,create,lineups:lineupsPanel,favorites:favoritesPanel,clubs:node('section','club-space')};
  const clubs=window.fcClubs.mount(pages.clubs);
  const intro=node('div','personal-intro'),copy=node('div','personal-intro-copy'),art=node('img','personal-tactics-art');
  copy.append(node('h1','','我的空间'));
  art.src='assets/artwork/football-workspace-tactics.png';art.alt='';art.width=240;art.height=240;art.setAttribute('aria-hidden','true');intro.append(copy,art);home.append(intro);
  const entrances=node('div','personal-entrances');home.append(entrances);
  const nav=createNavigator({isDirty,confirm,show:page=>{wrapper.dataset.page=page;clubs.setVisible(page==='clubs');Object.entries(pages).forEach(([key,el])=>{el.hidden=key!==page;});}});
  [['create','新建阵容','选择球员','＋'],['lineups','我的阵容','交易与训练','≋'],['favorites','阵容收藏','球员与球队','☆'],['clubs','我的俱乐部','成员与引援推荐','⚑']].forEach(([key,title,description,symbol])=>{const b=node('button','personal-entrance');b.type='button';const motif=node('span','personal-entrance-motif',symbol);motif.setAttribute('aria-hidden','true');b.append(motif,node('strong','',title),node('span','personal-entrance-description',description));b.addEventListener('click',async()=>{if(key==='create'&&onCreate&&await onCreate()===false)return;nav.open(key);});entrances.append(b);});
  const selectors=[];let lineups=[],selectedId='';
  function existingSelector(){const label=node('label','lineup-existing-selector','编辑已有阵容');const select=node('select');select.setAttribute('aria-label','选择已有阵容进行编辑');select.addEventListener('change',async()=>{const item=lineups.find(v=>v.id===select.value);if(!item)return;selectors.forEach(s=>s.disabled=true);try{await onEdit?.(item);}finally{refreshSelectors();}});label.append(select);selectors.push(select);return label;}
  function refreshSelectors(){selectors.forEach(select=>{select.replaceChildren(new Option('请选择已有阵容',''));lineups.forEach(item=>select.add(new Option(item.name,item.id)));select.value=selectedId;select.disabled=!lineups.length;});}
  nav.setLineups=(items,id)=>{lineups=items||[];selectedId=id||'';refreshSelectors();};
  const createHead=node('div','personal-editor-head');createHead.append(node('h2','','新建或编辑阵容'),existingSelector());lineupsPanel.querySelector('.panel-heading').append(existingSelector());
  const fields=node('div','lineup-basic-fields'),actions=node('div','lineup-editor-actions');
  ['name','teamName','initialBudget'].forEach(name=>{const input=form.elements.namedItem(name);if(input)fields.append(input.closest('label'));});form.prepend(fields);const options=node('div','lineup-options-row');const sourceOptions=form.querySelector('#lineup-source-options'),formation=form.elements.namedItem('formation'),note=form.elements.namedItem('note');[sourceOptions,formation?.closest('label'),note?.closest('label')].filter(Boolean).forEach(el=>options.append(el));fields.after(options);
  const save=form.querySelector('#lineup-save-button'),cancel=form.querySelector('#lineup-cancel-edit'),status=form.querySelector('#lineup-status');[save,cancel,status].filter(Boolean).forEach(el=>actions.append(el));form.append(actions);
  create.append(createHead,form);Object.entries(pages).forEach(([key,page])=>{if(key!=='home'){const back=node('button','quiet-button personal-back-button','返回我的空间');back.type='button';back.addEventListener('click',()=>nav.open('home'));page.prepend(back);}wrapper.append(page);});host.querySelector('.personal-grid').replaceWith(wrapper);nav.reset();return nav;
 }
 return {favoriteGroup,createNavigator,mount};
});
