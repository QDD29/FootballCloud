const assert = require('node:assert/strict');
const fs = require('node:fs'), vm = require('node:vm');
const { fixture, data, deferred } = require('./test_agent_recovery_ui.cjs');
const flush = () => new Promise(r => setImmediate(r));
(async () => {
 {
  const session = { user: {id:'u'}, revision:1 }, f = fixture({session}); f.t.root.hidden = true; f.emit('fc:session');
  f.t.state.saves = [{id:'save',name:'A private'}]; f.t.state.selected='save'; f.t.state.run=data('WAITING_CONFIRMATION'); f.t.input.value='A draft'; f.t.saveSelect.add({textContent:'A private'}); f.t.historySelect.add({textContent:'A private conversation'});
  const pending=deferred(); f.setRoute(() => pending.promise); const old=f.t.api('/settings'); session.user={id:'b'}; session.revision++; f.emit('fc:session'); pending.resolve({configured:true,modelName:'A private model'}); await assert.rejects(old,e=>e.stale);
  assert.equal(f.t.state.run,null); assert.equal(f.t.state.saves.length,0); assert.equal(f.t.input.value,''); assert.equal(f.t.saveSelect.children.length,1); assert.equal(f.t.historySelect.children.length,1); assert.equal(f.t.settingsPane.hidden,true);
 }
 {
  const session={user:{id:'u'},revision:1},f=fixture({session}); f.t.root.hidden=true; f.emit('fc:session');
  f.setRoute(async()=>({configured:true,provider:'DEEPSEEK',modelName:'test',baseUrl:'https://api.deepseek.com',maxSteps:24,version:0,providers:[{id:'DEEPSEEK',name:'DeepSeek'}]}));
  await f.t.showSettings(); const oldSubmit=f.t.settingsPane.onsubmit, oldTest=f.buttons.find(b=>b.textContent==='测试当前配置');
  f.t.settingsPane.querySelectorAll('input').find(n=>n.type==='password').value='synthetic-draft-key'; session.user={id:'b'};session.revision++;f.emit('fc:session');
  oldSubmit({preventDefault(){}}); oldTest.handlers.click(); await flush(); assert.equal(f.calls.filter(c=>c.method!=='GET').length,0,'detached A forms must never post a key using B session');
 }
 {
  const session={user:{id:'u'},revision:1},f=fixture({session}); f.t.root.hidden=true;f.emit('fc:session');f.t.state.selected='save';f.t.state.run=data('READY');const old=deferred();f.setRoute(()=>old.promise);const action=f.t.control('pause');
  assert.equal(f.t.state.localCommands,1); session.user=null;session.revision++;f.emit('fc:session'); old.resolve(data('PAUSED'));await assert.rejects(action,e=>e.stale);assert.equal(f.t.state.localCommands,0,'old completion cannot decrement new account counter');
 }
 {
  const f=fixture();f.t.state.run=data('WAITING_CONFIRMATION');const original=JSON.stringify(f.t.state.run.requirements);f.setRoute(async()=>{throw Object.assign(Error('permission denied'),{status:403,code:'FORBIDDEN'});});await assert.rejects(f.t.approve('card','confirm'));assert.equal(f.t.state.needsSync,false,'explicit 403 is a known rejection, not a lost response');assert.equal(JSON.stringify(f.t.state.run.requirements),original);
 }
 // Exercise the real shared API/session implementation with controlled HTTP replies.
 const source=fs.readFileSync(require('node:path').join(__dirname,'../football-portal/src/main/webapp/assets/app.js'),'utf8');
 const elements=new Map(), listeners={}, channels=[]; let responder; const sent=[],events=[];
 const sandbox={console,JSON,Promise,FormData:class{},CustomEvent:function(type,o){this.type=type;this.detail=o.detail;},API_BASE:'/api',ApiFailure:class extends Error {constructor(m,status,code){super(m);this.status=status;this.code=code;}},safeText:(s,d)=>s||d,setConnection(){},els:{userLabel:{}},$:key=>{if(!elements.has(key))elements.set(key,{});return elements.get(key);},window:{addEventListener:(n,f)=>listeners[n]=f,dispatchEvent:e=>events.push(e),BroadcastChannel:class {constructor(){channels.push(this);}postMessage(m){this.message=m;}}},fetch:async(path,options)=>{sent.push({path,options});return responder(path,options);}};
 vm.createContext(sandbox);
  // Init is delimited explicitly to avoid including unrelated page setup.
 vm.runInContext(source.slice(source.indexOf('  const session ='),source.indexOf("window.addEventListener('focus', () => loadUser());")+"window.addEventListener('focus', () => loadUser());".length)+source.slice(source.indexOf('  async function api('),source.indexOf('\n  function updateWarnings'))+source.slice(source.indexOf('  async function loadUser('),source.indexOf('\n  async function refreshRelease'))+'\nglobalThis.test={session,applySession,clearSession,api,loadUser};',sandbox);
 const t=sandbox.test, ok=data=>({ok:true,status:200,json:async()=>({data})}), fail=(status,code)=>({ok:false,status,json:async()=>({error:{code,message:code}})});
 t.applySession({id:'a'},'csrf-a',[]);const revision=t.session.revision;t.applySession({id:'a'},'csrf-a',[]);assert.equal(t.session.revision,revision,'unchanged session refresh must preserve draft generation');const a=deferred();responder=()=>a.promise;const late=t.api('/agent/settings');t.applySession({id:'b'},'csrf-b',[]);a.resolve(ok({modelName:'A model'}));await assert.rejects(late,e=>e.stale);assert.equal(t.session.user.id,'b');
 assert.equal(sent.at(-1).options.headers['X-Actor-Id'],'a');
 const health=deferred();responder=()=>health.promise;const publicRead=t.api('/health');t.applySession({id:'c'},'csrf-c',[]);health.resolve(ok({status:'UP'}));assert.equal((await publicRead).data.status,'UP','login discovery cannot turn public health into a failure');t.applySession({id:'b'},'csrf-b',[]);
 const me=deferred();responder=()=>me.promise;const oldMe=t.loadUser();t.clearSession();t.applySession({id:'b'},'csrf-b',[]);me.resolve(ok({id:'a',csrfToken:'old'}));await oldMe;assert.equal(t.session.user.id,'b','late /me cannot restore A');
 responder=async()=>fail(403,'FORBIDDEN');await assert.rejects(t.api('/agent/runs/a/step',{method:'POST'}));assert.equal(t.session.user.id,'b','ordinary permission failure keeps correct account');
 responder=async path=>path.endsWith('/me')?fail(401,'UNAUTHENTICATED'):fail(403,'CSRF_MISMATCH');await assert.rejects(t.api('/agent/runs/a/step',{method:'POST'}));await flush();assert.equal(t.session.user,null);
 t.applySession({id:'a'},'csrf-a',[]);responder=async path=>path.endsWith('/me')?ok({id:'b',csrfToken:'csrf-b'}):ok({});channels[0].onmessage({data:{changed:true}});assert.equal(t.session.user,null);await flush();assert.equal(t.session.user.id,'b');
 assert.equal(sent.filter(c=>c.options.method==='POST').length,2,'session repair must never replay commands');
 console.log('PASS: identity response fencing, private selector/draft clearing, stale model form rejection, auth refresh without write replay and permission failure isolation');
})().catch(e=>{console.error(e);process.exitCode=1;});
