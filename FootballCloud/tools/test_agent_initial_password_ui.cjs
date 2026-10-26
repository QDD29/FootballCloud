const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
const {fixture}=require('./test_agent_recovery_ui.cjs');
const flush=()=>new Promise(resolve=>setImmediate(resolve));
const text=node=>[node.textContent,...node.children.map(text)].join(' ');
(async()=>{
 const session={user:{id:'u',role:'ADMIN',mustChangePassword:true},revision:1},f=fixture({session});
 await f.t.open();assert.match(text(f.t.root),/请先修改初始密码/);assert.equal(f.calls.length,0);assert.equal(f.t.settingsPane.hidden,true);assert.equal(f.t.composer.hidden,true);
 await f.t.showSettings();assert.equal(f.calls.length,0,'initial-password accounts must not open a key entry form');
 await assert.rejects(f.t.api('/settings/test','POST',{apiKey:'synthetic-key'}),e=>e.code==='PASSWORD_CHANGE_REQUIRED');
 await assert.rejects(f.t.api('/settings','PUT',{apiKey:'synthetic-key'}),e=>e.code==='PASSWORD_CHANGE_REQUIRED');assert.equal(f.calls.length,0);assert.equal(f.t.state.localCommands,0);assert.equal(f.t.state.needsSync,false);
 f.buttons.find(b=>b.textContent==='前往修改密码').handlers.click();await flush();assert.ok(f.events.some(e=>e.type==='navigate'&&e.args[0]==='users'));assert.equal(f.t.root.hidden,true);assert.equal(f.calls.length,0,'navigation cannot change credentials or account flags');
 const source=fs.readFileSync(path.join(__dirname,'../football-portal/src/main/webapp/assets/app.js'),'utf8');
 const sandbox={TypeError};vm.createContext(sandbox);vm.runInContext(source.slice(source.indexOf('  function failureMessage('),source.indexOf('\n  async function api('))+'\nglobalThis.format=failureMessage;',sandbox);
 assert.match(sandbox.format({status:403,code:'FORBIDDEN',message:'初始密码须先修改',requestId:'request-1'}),/修改初始密码/);assert.match(sandbox.format({code:'PASSWORD_CHANGE_REQUIRED'}),/修改初始密码/);
 assert.match(sandbox.format({status:403,code:'FORBIDDEN',message:'当前密码不正确'}),/没有权限/);assert.match(sandbox.format({status:403,code:'FORBIDDEN',message:'无此空间权限'}),/没有权限/);
 session.user={id:'u',mustChangePassword:false};session.revision++;f.emit('fc:session');f.setRoute(async()=>({configured:true}));await f.t.api('/settings/test','POST',{});assert.equal(f.calls.at(-1).method,'POST','normal sessions retain the original API path and server checks');
 console.log('PASS: first-login guidance, no key/config/model write before password change, credential-entry handoff, precise 403 message and ordinary-session behavior');
})().catch(e=>{console.error(e);process.exitCode=1;});
