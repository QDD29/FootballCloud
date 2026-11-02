(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.fcWorkspaceControls=api;})(typeof window==='object'?window:this,function(){
 'use strict';let serial=0;
 const copy=value=>JSON.parse(JSON.stringify(value||{}));
 function node(tag,cls,text){const el=document.createElement(tag);if(cls)el.className=cls;if(text!==undefined)el.textContent=text;return el;}
 function createDrawer({trigger,title,readApplied,applyDraft,readDraft,writeDraft}){
  const dialog=node('dialog','workspace-drawer'),heading=node('h2','',title),content=node('div','workspace-drawer-content'),actions=node('div','workspace-drawer-actions'),error=node('p','workspace-drawer-error'),cancel=node('button','quiet-button','取消'),applyButton=node('button','primary-button','应用条件');
  heading.id='workspace-drawer-'+(++serial);dialog.setAttribute('aria-labelledby',heading.id);error.setAttribute('role','status');cancel.type=applyButton.type='button';actions.append(cancel,applyButton);dialog.append(heading,content,error,actions);document.body.append(dialog);
  let draft={},busy=false,revision=0;
  function close(){if(busy)return;revision++;writeDraft?.(copy(readApplied()));dialog.close();trigger?.setAttribute('aria-expanded','false');trigger?.focus();}
  function open(){draft=copy(readApplied());writeDraft?.(draft);error.textContent='';dialog.showModal();trigger?.setAttribute('aria-expanded','true');}
  async function apply(){if(busy)return;const captured=++revision;busy=true;applyButton.disabled=cancel.disabled=true;error.textContent='';try{await applyDraft(copy(readDraft?readDraft():draft));if(captured===revision){busy=false;close();}}catch(e){if(captured===revision)error.textContent=e.message||'条件应用失败，请重试。';}finally{busy=false;applyButton.disabled=cancel.disabled=false;}}
  cancel.addEventListener('click',close);applyButton.addEventListener('click',apply);dialog.addEventListener('cancel',event=>{event.preventDefault();close();});dialog.addEventListener('close',()=>{trigger?.setAttribute('aria-expanded','false');trigger?.focus();});trigger?.setAttribute('aria-expanded','false');trigger?.addEventListener('click',open);
  return {open,close,apply,dialog,content,destroy(){revision++;dialog.remove();}};
 }
 function mountFilters(panel,{title='筛选条件',apply,contextControls=[],readExtra,writeExtra}={}){
  if(!panel||panel.dataset.drawerMounted)return null;panel.dataset.drawerMounted='true';
  const parent=panel.parentNode,tools=node('div','workspace-tools'),trigger=node('button','workspace-tool-button','筛选'),summary=node('span','workspace-filter-summary'),clear=node('button','quiet-button','清除条件');trigger.type=clear.type='button';trigger.setAttribute('aria-label',title);tools.append(trigger,summary,clear);parent.insertBefore(tools,panel);
  [...contextControls].reverse().forEach(control=>{if(control)tools.prepend(control.closest('label')||control);});
  const controls=()=>[...panel.querySelectorAll('input,select,textarea')];
  const read=()=>[...controls().map(c=>({id:c.id,value:c.value,checked:c.checked,values:c.multiple?[...c.selectedOptions].map(o=>o.value):null})),{id:'$extra',extra:readExtra?.()}];
  const write=values=>values.forEach(v=>{if(v.id==='$extra'){writeExtra?.(v.extra);return;}const c=controls().find(c=>c.id===v.id);if(c){c.value=v.value;if(v.values)for(const o of c.options)o.selected=v.values.includes(o.value);if(typeof v.checked==='boolean')c.checked=v.checked;}});
  let applied=null,replaying=false;
  contextControls.forEach(c=>c?.addEventListener('change',()=>{applied=null;}));
  function updateSummary(){summary.textContent=controls().filter(c=>!c.hidden&&!c.closest('[hidden]')&&c.value&&c.value!=='ALL').map(c=>{const label=c.closest('label')?.querySelector('span')?.textContent||'';return label+' '+(c.tagName==='SELECT'?c.selectedOptions[0]?.textContent:c.value);}).filter(Boolean).join(' · ')||'全部条件';}
  const drawer=createDrawer({trigger,title,readApplied:()=>{if(!applied)applied=copy(read());return applied;},readDraft:read,writeDraft:write,applyDraft:async values=>{if(controls().some(c=>c.checkValidity&&!c.checkValidity()))throw Error('请检查筛选条件中的数值或日期。');replaying=true;try{await apply?.();applied=copy(values);updateSummary();}finally{replaying=false;}}});
  drawer.content.append(panel);panel.classList.add('workspace-filter-content');
  ['input','change','keydown'].forEach(type=>drawer.content.addEventListener(type,event=>{if(!replaying&&drawer.dialog.open){if(type==='keydown'&&event.key==='Enter'){event.preventDefault();drawer.apply();}event.stopPropagation();}},true));
  panel.querySelectorAll('button').forEach(button=>{if(['real-apply','market-search'].includes(button.id))button.hidden=true;});
  clear.addEventListener('click',async()=>{controls().forEach(c=>{if(c.tagName==='SELECT')c.selectedIndex=0;else c.value='';});await apply?.();applied=read();updateSummary();});
  const observer=typeof MutationObserver==='function'?new MutationObserver(updateSummary):null;observer?.observe(panel,{attributes:true,attributeFilter:['hidden'],subtree:true});
  const destroy=drawer.destroy;drawer.destroy=()=>{observer?.disconnect();destroy();};updateSummary();return drawer;
 }
 return {createDrawer,mountFilters};
});
