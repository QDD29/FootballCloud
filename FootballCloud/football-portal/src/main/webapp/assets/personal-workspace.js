(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.fcPersonalWorkspace=api;})(typeof window==='object'?window:this,function(){
 'use strict';
 const favoriteGroup=type=>['PLAYER','GAME_PLAYER'].includes(type)?'players':type==='TEAM'?'teams':'other';
 function createNavigator({isDirty,confirm,show}){let current='home',serial=0;return {async open(page,force=false){const captured=++serial;if(!force&&current==='create'&&page!=='create'&&isDirty()&&!await confirm('离开当前编辑页面？未保存的阵容草稿会保留。'))return false;if(captured!==serial)return false;current=page;show(page);return true;},current:()=>current,reset(){serial++;current='home';show('home');}};}
 function mount({host,form,lineupsPanel,favoritesPanel,isDirty,confirm,onCreate}){
  const node=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;},wrapper=node('div','personal-workspace'),home=node('section','personal-home'),create=node('section','personal-create');const pages={home,create,lineups:lineupsPanel,favorites:favoritesPanel};home.append(node('h1','','我的空间'),node('p','','创建球队阵容，继续模拟存档，或回到收藏的球员与球队。'));
  const nav=createNavigator({isDirty,confirm,show:page=>Object.entries(pages).forEach(([key,el])=>{el.hidden=key!==page;})});
  [['create','新建阵容','搜索、筛选并添加你的球员'],['lineups','我的阵容','继续存档、模拟市场与球员训练'],['favorites','阵容收藏','已收藏的球员、球队和其他记录']].forEach(([key,title,description])=>{const b=node('button','personal-entrance');b.type='button';b.append(node('strong','',title),node('span','',description));b.addEventListener('click',async()=>{if(key==='create'&&onCreate&&await onCreate()===false)return;nav.open(key);});home.append(b);});
  create.append(node('h2','','新建或编辑阵容'),form);Object.entries(pages).forEach(([key,page])=>{if(key!=='home'){const back=node('button','quiet-button','返回我的空间');back.type='button';back.addEventListener('click',()=>nav.open('home'));page.prepend(back);}wrapper.append(page);});host.querySelector('.personal-grid').replaceWith(wrapper);nav.reset();return nav;
 }
 return {favoriteGroup,createNavigator,mount};
});
