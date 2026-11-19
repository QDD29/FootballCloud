'use strict';
const assert=require('node:assert/strict');
const {attach}=require('../football-portal/src/main/webapp/assets/floating-launcher.js');
function setup(saved,options){
 const listeners={},windowListeners={},stored=new Map(saved?[['footballcloud-agent-position-v1',JSON.stringify(saved)]]:[]);
 const win={innerWidth:1000,innerHeight:800,addEventListener:(k,f)=>windowListeners[k]=f,localStorage:{getItem:k=>stored.get(k)||null,setItem:(k,v)=>stored.set(k,v)}};
 const button={style:{},setAttribute(){},addEventListener:(k,f)=>listeners[k]=f,setPointerCapture(){},releasePointerCapture(){},getBoundingClientRect(){return {left:Number.parseFloat(this.style.left)||850,top:Number.parseFloat(this.style.top)||650,width:130,height:48};}};
 attach(button,win,options);
 const send=(type,values={})=>{const event={pointerId:1,button:0,isPrimary:true,clientX:860,clientY:660,detail:1,preventDefault(){this.prevented=true;},stopImmediatePropagation(){this.stopped=true;},...values};listeners[type]?.(event);return event;};
 return {win,button,stored,send,resize:()=>windowListeners.resize()};
}
{
 const t=setup();t.send('pointerdown');t.send('pointermove',{clientX:862});t.send('pointerup',{clientX:862});assert.equal(t.send('click').stopped,undefined,'a normal click still opens the existing Agent');
 t.send('pointerdown');t.send('pointermove',{clientX:400,clientY:200});t.send('pointerup',{clientX:400,clientY:200});
 assert.equal(t.button.style.left,'390px');assert.equal(t.button.style.top,'190px');assert.equal(t.send('click').stopped,true,'drag release cannot trigger a trade Agent open');
 assert.equal(t.send('click',{detail:0}).stopped,undefined,'keyboard activation remains usable');
 const restored=setup(JSON.parse(t.stored.get('footballcloud-agent-position-v1')));assert.equal(restored.button.style.left,'390px');assert.equal(restored.button.style.top,'190px');
}
{
 const t=setup({x:99999,y:-20});assert.equal(t.button.style.left,'858px');assert.equal(t.button.style.top,'12px','restored position is constrained to the viewport');
 t.win.innerWidth=390;t.win.innerHeight=300;t.resize();assert.equal(t.button.style.left,'248px');
 t.send('pointerdown',{clientX:250,clientY:20});t.send('pointermove',{clientX:-999,clientY:999});t.send('pointerup',{clientX:-999,clientY:999});assert.equal(t.button.style.left,'12px');assert.equal(t.button.style.top,'240px');
}
{
 const t=setup();t.send('pointerdown');t.send('pointermove',{pointerId:2,clientX:100});assert.equal(t.button.style.left,undefined,'another pointer cannot move the launcher');
 t.send('pointermove',{clientX:400});t.send('pointercancel');assert.equal(t.button.style.left,'850px','cancel restores the original position');
 t.send('pointerdown');t.send('pointerup');assert.equal(t.send('click').stopped,undefined);
}
{const t=setup(null,{storageKey:'coach-only',label:'训练助理 Agent'});t.send('pointerdown');t.send('pointermove',{clientX:400,clientY:200});t.send('pointerup',{clientX:400,clientY:200});assert.ok(t.stored.has('coach-only'));assert.equal(t.stored.has('footballcloud-agent-position-v1'),false);}
{const t=setup(null,{canDrag:()=>false});t.send('pointerdown');t.send('pointermove',{clientX:400,clientY:200});t.send('pointerup');assert.equal(t.button.style.left,undefined,'flow-layout mobile launcher cannot be dragged over content');assert.equal(t.send('click').stopped,undefined);}
console.log('PASS Agent launcher drag, click threshold, keyboard, storage, resize, pointer ownership and cancellation');
