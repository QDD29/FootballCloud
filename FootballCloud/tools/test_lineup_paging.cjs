const assert=require('node:assert/strict');const {create}=require('../football-portal/src/main/webapp/assets/lineup-picker.js');
class N{constructor(){this.children=[];this.value='';this.dataset={};this.listeners={};this.nodes={};}append(...v){this.children.push(...v);}replaceChildren(...v){this.children=v;}add(v){this.append(v);}setAttribute(){}addEventListener(k,f){this.listeners[k]=f;}querySelector(k){return this.nodes[k] ||= new N();}querySelectorAll(){return [];} }
global.document={createElement:()=>new N()};global.Option=function(t,v){const n=new N();n.textContent=t;n.value=v;return n;};global.window={fcApp:{positionLabel:v=>v}};
const tick=()=>new Promise(r=>setImmediate(r));
(async()=>{
 const host=new N(),pending=[],calls=[];let slots=[];
 const picker=create({host,source:'GAME',sources:{gameSnapshotId:'fixed'},onChange:s=>slots=s,request:async url=>{const u=new URL(url,'http://local');calls.push(u);if(u.pathname==='/game/teams')return {data:{items:[{gameTeamId:'club',name:'Club'}]}};return new Promise((resolve,reject)=>pending.push({u,resolve,reject}));}});
 const el=k=>host.querySelector('[data-pick="'+k+'"]');
 const answer=(i,total=60)=>pending[i].resolve({data:{items:Array.from({length:20},(_,n)=>({gamePlayerId:'p'+(Number(pending[i].u.searchParams.get('page'))*20+n),name:'Player '+n,position:'CB'})),total}});
 assert.ok(el('pager').children[2].disabled);answer(0);await tick();
 for(let i=0;i<6;i++){el('choice').value='p'+(20+i);el('choice').listeners.change();}assert.equal(slots.length,6);
 el('pager').children[2].listeners.click();assert.equal(pending[1].u.searchParams.get('page'),'2');assert.ok(el('pager').children[2].disabled);el('pager').children[2].listeners.click();assert.equal(pending.length,2,'double click cannot skip a page');answer(1);await tick();assert.equal(el('pager').children[1].textContent,'2 / 3');
 for(let i=0;i<5;i++){el('choice').value='p'+(40+i);el('choice').listeners.change();}assert.equal(slots.filter(s=>s.starter).length,11,'starters selected across pages survive');assert.equal(new Set(slots.map(s=>s.playerId)).size,11);
 el('position').value='CB';el('position').listeners.change();assert.equal(pending[2].u.searchParams.get('position'),'CB');assert.equal(pending[2].u.searchParams.get('page'),'1');answer(2,20);await tick();assert.ok(el('pager').children[2].disabled);
 el('team').value=JSON.stringify({id:'club',source:'GAME'});el('rating').value='80';el('rating').listeners.change();assert.equal(pending[3].u.searchParams.get('teamId'),'club');assert.equal(pending[3].u.searchParams.get('minRating'),'80');assert.equal(pending[3].u.searchParams.has('ranges'),false);pending[3].reject(Error('offline'));await tick();assert.match(el('status').textContent,/offline/);el('search-button').listeners.click();answer(4);await tick();assert.equal(picker.getSlots().length,11);
 // Late filter responses must not replace the newest result.
 el('position').listeners.change();el('search').value='Haaland';el('search-button').listeners.click();assert.equal(pending[6].u.searchParams.get('keyword'),'Haaland');answer(6,0);await tick();answer(5,60);await tick();assert.match(el('status').textContent,/没有符合/);assert.ok(el('pager').children[2].disabled);
 picker.setContext('REAL',{catalogPublicationId:'catalog',releaseId:'release'});assert.ok(el('rating').disabled);assert.ok(el('position').children.some(o=>o.value==='GKP'));assert.equal(pending[7].u.pathname,'/player-profiles');assert.equal(picker.getSlots().length,11);
 picker.destroy();console.log('PASS candidate paging, rapid clicks, cross-page 11 starters, immediate filters, retry, stale response and source positions');
})().catch(e=>{console.error(e);process.exitCode=1});
