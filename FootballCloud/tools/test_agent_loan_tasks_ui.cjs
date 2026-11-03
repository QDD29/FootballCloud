const assert=require('node:assert/strict');
const {fixture,data,deferred}=require('./test_agent_recovery_ui.cjs');
const all=n=>[n,...(n.children||[]).flatMap(all)];
const effect={summary:'归还不付款、不退款；既有付款义务保留。',restoreMode:'RESTORE_PARENT_CONTRACT',parentContract:{annualSalary:'123456.78',years:3}};
const returning={action:'return',operation:'RETURN',targetId:'loan',paymentGBP:'0',returnEffect:effect};
const loan={kind:'LOAN',id:'loan',playerName:'Test Player',playerId:'p',type:'LOAN',status:'ACTIVE',statusLabel:'租借进行中',amount:'50000.01',fingerprint:'current',dueStatus:'UPCOMING',dueStatusLabel:'尚未到期',dueAt:'2027-06-30T00:00:00Z',nextActions:[{action:'buyout',operation:'BUYOUT',targetId:'loan',paymentGBP:'50000.01',retainedAnnualSalary:'10000',retainedContractYears:2},returning]};
const listing=()=>({items:[structuredClone(loan)],players:[{id:'p',name:'Test Player'}],total:1,page:1,totalPages:1,simulationClock:'2026-09-01T00:00:00Z',pendingAmountGBP:'20',pendingObligations:1});
const setup=()=>{const f=fixture();f.t.followup.view=true;f.t.followup.data=listing();f.t.followup.detail={...structuredClone(loan),explanation:'项目资料'};return f;};
(async()=>{
 {
  const f=setup();f.t.followup.view=false;f.t.state.run={...data('WAITING_CONFIRMATION'),approval:{id:'return-card',status:'PENDING',expiresAt:Date.now()+60000,snapshot:{action:'return',payment:'0',target:{endsAt:1790812800000,buyoutAmount:'50000.01'},returnEffect:effect,player:{displayName:'Test Player'}}}};f.t.render();assert.equal(all(f.t.root).filter(n=>n.textContent==='买断费用').length,0,'Return confirmation must not present buyout price as its fee');assert.ok(all(f.t.root).some(n=>n.textContent==='本次付款'));
 }
 {
  const f=setup();f.t.render();assert.equal(all(f.t.taskPane).filter(n=>n.tag==='form').length,2);assert.equal(all(f.t.taskPane).filter(n=>n.tag==='input').length,1,'Return does not ask for a payment budget');assert.ok(all(f.t.taskPane).some(n=>n.textContent==='准备归还确认'));assert.ok(all(f.t.taskPane).some(n=>n.textContent.includes('£123,456.78')));assert.ok(all(f.t.taskPane).some(n=>n.textContent.includes('2026-09-01 00:00:00 UTC')));
 }
 {
  const f=setup(),wait=deferred();f.setRoute(c=>c.path==='/agent/followups/prepare'?wait.promise:c.path.includes('?')?[data('WAITING_CONFIRMATION')]:data('WAITING_CONFIRMATION'));f.t.render();const form=all(f.t.taskPane).filter(n=>n.tag==='form').find(n=>all(n).some(c=>c.textContent==='准备归还确认'));form.handlers.submit({preventDefault(){}});await new Promise(r=>setImmediate(r));assert.equal(f.calls.length,1);assert.equal(f.calls[0].body.action,'return');assert.equal(f.calls[0].body.maxCashCommitment,'0');assert.equal(f.calls[0].body.targetId,'loan');wait.resolve(data('WAITING_CONFIRMATION'));await new Promise(r=>setImmediate(r));assert.equal(f.t.state.run.status,'WAITING_CONFIRMATION');assert.equal(f.calls.filter(c=>/\/confirm|\/step/.test(c.path)).length,0,'No final execution and no model call');
 }
 {
  const f=setup();f.t.followup.filters.dueStatus='DUE';f.setRoute(async c=>{assert.match(c.path,/dueStatus=DUE/);return {...listing(),items:[],total:0};});await f.t.loadTasks();assert.equal(f.t.followup.data.total,0);assert.ok(all(f.t.taskPane).some(n=>n.textContent==='没有符合当前筛选的事项。'));
 }
 {
  const f=setup(),wait=deferred();let requests=0;f.setRoute(async()=>++requests===1?wait.promise:{...listing(),items:[],total:0});f.t.followup.filters.dueStatus='DUE';const old=f.t.loadTasks();f.t.followup.filters.dueStatus='UNKNOWN';await f.t.loadTasks();wait.resolve(listing());await old;assert.equal(f.t.followup.data.total,0);assert.equal(f.t.followup.filters.dueStatus,'UNKNOWN');
 }
 {
  const f=setup();f.t.followup.detail.nextActions=[];f.t.followup.detail.status='RETURNED';f.t.render();assert.equal(all(f.t.taskPane).filter(n=>n.tag==='form').length,0,'Terminal loans cannot prepare a new action');
 }
 {
  const f=setup();f.t.followup.data.simulationClock=null;f.t.render();assert.ok(all(f.t.taskPane).some(n=>n.textContent.includes('电脑系统时间：待核对')));assert.equal(f.calls.length,0,'Rendering never executes an action');
 }
 console.log('PASS: independent return/buyout forms, zero-payment return, exact parent contract preview, system clock, due-filter queries and stale results, terminal actions');
})().catch(e=>{console.error(e);process.exitCode=1;});
