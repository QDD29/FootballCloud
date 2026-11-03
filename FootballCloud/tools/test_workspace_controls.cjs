const assert=require('node:assert/strict');
class El { constructor(tag){this.tagName=tag;this.children=[];this.listeners={};this.attrs={};this.open=false;} append(...n){this.children.push(...n)} setAttribute(k,v){this.attrs[k]=v} addEventListener(k,f){this.listeners[k]=f} showModal(){this.open=true} close(){this.open=false;this.listeners.close?.()} focus(){this.focused=true} remove(){} }
global.document={createElement:t=>new El(t),body:new El('body')};
const controls=require('../football-portal/src/main/webapp/assets/workspace-controls.js');
const field={id:'keyword',value:'old',tagName:'INPUT',closest:()=>null};
const hiddenField={id:'hidden-sort',value:'goals',tagName:'SELECT',selectedOptions:[{textContent:'hidden player sorting'}],closest:selector=>selector==='[hidden]'?{}:null};let mountedTools;
const panel={dataset:{},parentNode:{insertBefore(tools){mountedTools=tools}},classList:{add(){}},querySelectorAll:selector=>selector==='input,select,textarea'?[field,hiddenField]:[]};
controls.mountFilters(panel);assert.equal(mountedTools.children[1].textContent.includes('hidden player sorting'),false,'hidden controls from another page must not appear in the summary');delete panel.dataset.drawerMounted;
const adapter=controls.mountFilters(panel);adapter.open();field.value='draft';adapter.close();assert.equal(field.value,'old','first cancellation must restore the initial applied filters');
(async()=>{let applied={q:'old'},draft={},count=0,fail=false;const trigger=new El('button');const drawer=controls.createDrawer({trigger,title:'筛选',readApplied:()=>applied,readDraft:()=>draft,writeDraft:v=>{draft=v},applyDraft:async v=>{if(fail)throw Error('offline');applied=v;count++}});
drawer.open();draft.q='new';drawer.close();assert.equal(count,0);assert.equal(applied.q,'old');assert.equal(draft.q,'old');assert.equal(trigger.focused,true);
drawer.open();draft.q='new';fail=true;await drawer.apply();assert.equal(drawer.dialog.open,true);assert.equal(count,0);fail=false;await drawer.apply();assert.equal(applied.q,'new');assert.equal(drawer.dialog.open,false);console.log('PASS drawer cancel/apply failure/focus');})().catch(e=>{console.error(e);process.exitCode=1});
