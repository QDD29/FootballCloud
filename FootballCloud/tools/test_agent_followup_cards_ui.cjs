const assert=require('node:assert/strict');
const {fixture,data,deferred}=require('./test_agent_recovery_ui.cjs');
const row={kind:'OBLIGATION',id:'ob',playerId:'p',playerName:'<img src=x onerror=alert(1)>',type:'INSTALLMENT',sequenceNumber:2,status:'PENDING',statusLabel:'待支付',amount:'50.01',fingerprint:'fresh',nextActions:[{action:'pay_obligation',targetId:'ob',operation:'PAY_INSTALLMENT',paymentGBP:'50.01'}]};
const list=()=>({saveId:'save',filters:{targetKind:'ALL',status:'ALL'},total:1,page:1,totalPages:1,pendingAmountGBP:'50.01',pendingObligations:1,players:[{id:'p',name:row.playerName}],items:[structuredClone(row)]});
const setup=()=>{const f=fixture();f.t.followup.view=true;return f;};
const all=n=>[n,...(n.children||[]).flatMap(all)];
(async()=>{
 {
  const f=setup();f.t.followup.data=list();f.setRoute(c=>c.path==='/agent/settings'?{configured:true}:c.path==='/me/lineup-saves'?[{id:'save',name:'QA',teamName:'FC',saveManaged:true}]:c.path.startsWith('/agent/runs?')?[]:{...list(),total:0,items:[]});await f.t.open();assert.equal(f.t.followup.data.total,0,'Reopening task panel always reads current project facts');
 }
 {
  const f=setup();f.setRoute(async c=>{assert.equal(c.method,'GET');return list();});await f.t.loadTasks();
  assert.ok(all(f.t.taskPane).some(n=>n.tag==='h3'&&n.textContent===row.playerName),'Names render literally');assert.equal(all(f.t.taskPane).filter(n=>n.tag==='img').length,0);
  f.t.followup.filters.playerId='p';f.t.followup.filters.status='PENDING';await f.t.loadTasks();assert.match(f.calls.at(-1).path,/playerId=p/);assert.match(f.calls.at(-1).path,/status=PENDING/);
 }
 {
  const f=setup(),old=deferred();let calls=0;f.setRoute(async()=>++calls===1?old.promise:{...list(),total:0,items:[]});const first=f.t.loadTasks();f.t.followup.filters.status='SETTLED';await f.t.loadTasks();old.resolve(list());await first;assert.equal(f.t.followup.data.total,0,'Late filter response cannot replace newer empty result');
 }
 {
  const f=setup(),old=deferred();f.setRoute(()=>old.promise);const reading=f.t.taskDetail(row);f.t.state.selected='different-save';f.t.followup.revision++;old.resolve({...list(),explanation:'old'});await reading;assert.equal(f.t.followup.detail,null,'Late detail cannot cross saves');
 }
 {
  const f=setup(),pending=deferred();f.t.followup.detail=structuredClone(row);f.setRoute(c=>c.path==='/agent/followups/prepare'?pending.promise:c.path.startsWith('/agent/runs?')?[data('WAITING_CONFIRMATION')]:data('WAITING_CONFIRMATION'));
  const first=f.t.prepareTask(false,row.nextActions[0],'50.01');await f.t.prepareTask(false,row.nextActions[0],'50.01');assert.equal(f.calls.filter(c=>c.method==='POST').length,1,'Double click is single flight');assert.equal(f.calls[0].body.maxCashCommitment,'50.01');assert.equal(f.calls[0].body.fingerprint,'fresh');assert.equal(f.t.state.run,null,'No local success before server response');pending.resolve(data('WAITING_CONFIRMATION'));await first;assert.equal(f.t.state.run.status,'WAITING_CONFIRMATION');assert.equal(f.calls.filter(c=>/confirm|step/.test(c.path)).length,0,'Preparing never confirms or invokes a model');
 }
 {
  const f=setup();f.t.followup.detail=structuredClone(row);let failed=false;f.setRoute(c=>{if(c.path==='/agent/followups/prepare'&&!failed){failed=true;throw Error('response lost');}if(c.path==='/agent/followups/prepare')return data('WAITING_CONFIRMATION');return c.path.includes('?')?[data('WAITING_CONFIRMATION')]:data('WAITING_CONFIRMATION');});
  await assert.rejects(f.t.prepareTask(false,row.nextActions[0],'50.01'));const original=JSON.stringify(f.calls[0].body);assert.equal(f.t.state.needsSync,true);await assert.rejects(f.t.changeScope('other'),/恢复/);await f.t.recover();assert.equal(JSON.stringify(f.calls.findLast(c=>c.method==='POST').body),original,'Recovery reuses exact client ID, target, budget and fingerprint');assert.equal(f.t.followup.pending,null);assert.equal(f.t.state.needsSync,false);
 }
 {
  const f=setup();f.t.followup.detail=structuredClone(row);f.setRoute(()=>{throw Object.assign(Error('stale'),{status:409});});await assert.rejects(f.t.prepareTask(false,row.nextActions[0],'50.01'));assert.equal(f.t.followup.pending,null);assert.equal(f.t.followup.detail,null);assert.equal(f.t.state.needsSync,false,'Known rejection permits fresh read, never retries with expanded budget');
 }
 {
  const f=setup();f.t.followup.data=list();f.t.followup.detail={...structuredClone(row),explanation:'当前事实'};f.t.render();let budget=all(f.t.taskPane).find(n=>n.tag==='input');budget.value='75.09';budget.handlers.input();f.t.render();assert.equal(all(f.t.taskPane).find(n=>n.tag==='input').value,'75.09','Rerender preserves explicit budget');f.setRoute(async()=>({...list(),explanation:'重新读取'}));await f.t.loadTasks();await f.t.taskDetail(row);assert.equal(all(f.t.taskPane).find(n=>n.tag==='input').value,'75.09','Fresh facts do not replace user budget');f.t.root.hidden=true;f.emit('fc:session');assert.equal(f.t.followup.drafts.size,0,'Session change clears account-scoped drafts');
 }
 {
  const session={user:{id:'u'},revision:1},f=fixture({session});f.t.followup.view=true;f.t.followup.data=list();f.t.render();assert.ok(all(f.t.taskPane).some(n=>n.textContent===row.playerName));session.user=null;session.revision=2;f.t.root.hidden=true;f.emit('fc:session');assert.equal(f.t.followup.data,null);assert.equal(f.t.taskPane.children.length,0,'Logout immediately erases task DOM');
 }
 console.log('PASS: literal names; player/status filters; stale filter/save responses; single-flight prepare; final confirmation boundary; exact request recovery; stale rejection; logout clears task DOM');
})().catch(e=>{console.error(e);process.exitCode=1;});
