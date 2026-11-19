'use strict';
const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict'),path=require('node:path');
class Node {constructor(){this.children=[];this.hidden=false;this.disabled=false;this.listeners={};}append(...nodes){this.children.push(...nodes);}prepend(...nodes){this.children.unshift(...nodes);}setAttribute(){}addEventListener(name,fn){this.listeners[name]=fn;}}
const settle=()=>new Promise(resolve=>setImmediate(resolve));
function fixture({online=true,data={enabled:true,autoPublish:true,lastStatus:'NO_CHANGE'},fail=false}={}){
 const host=new Node(),handlers={},calls=[],timers=[];let refreshed=0;
 const app={getRelease:()=>({releaseId:'old'}),refreshRelease:async()=>{refreshed++;},request:async(url,options)=>{calls.push({url,options});if(fail)throw Error('network');return {data,meta:{csrfToken:'visit-csrf'}};}};
 const window={fcApp:app,navigator:{onLine:online},addEventListener(name,fn){handlers[name]=fn;},setTimeout(fn){timers.push(fn);return timers.length;},clearTimeout(){}};
 vm.runInNewContext(fs.readFileSync(path.join(__dirname,'../football-portal/src/main/webapp/assets/data-update.js'),'utf8'),{window,document:{querySelector:()=>host,createElement:()=>new Node()},JSON});
 return {host,handlers,calls,timers,window,refreshed:()=>refreshed,banner:()=>host.children[0],retry:()=>host.children[0].children[1]};
}
(async()=>{
 const f=fixture();await settle();assert.equal(f.calls.length,2);assert.equal(f.calls[1].url,'/data-status/check');assert.equal(f.calls[1].options.method,'POST');assert.equal(f.calls[1].options.headers['X-CSRF-Token'],'visit-csrf');assert.equal(f.banner().hidden,true);
 const offline=fixture({online:false});await settle();assert.equal(offline.calls.length,0);assert.equal(offline.retry().hidden,false);assert.match(offline.banner().children[0].textContent,/未连接网络/);offline.window.navigator.onLine=true;offline.handlers.online();await settle();assert.equal(offline.calls.length,2);assert.equal(JSON.parse(offline.calls[1].options.body).retry,true);
 const running=fixture({data:{running:true,activeReleaseId:'old'}});await settle();assert.match(running.banner().children[0].textContent,/当前页面可继续使用/);assert.equal(running.timers.length,1);
 const changed=fixture({data:{lastStatus:'PUBLISHED',activeReleaseId:'new'}});await settle();assert.equal(changed.refreshed(),1);
 const failure=fixture({fail:true});await settle();assert.equal(failure.retry().disabled,false);assert.equal(failure.retry().hidden,false);assert.match(failure.banner().children[0].textContent,/已有数据仍可使用/);
 const held=fixture({data:{enabled:true,autoPublish:true,lastStatus:'READY',publicationHeld:true}});await settle();assert.match(held.banner().children[0].textContent,/等待管理员/);assert.equal(held.timers.length,0);
 console.log('PASS website-open sync: CSRF, offline recovery, polling, publication refresh, failure recovery and held batches');
})().catch(error=>{console.error(error);process.exitCode=1;});
