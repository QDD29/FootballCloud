const assert=require('node:assert/strict');
const {fixture,data,deferred}=require('./test_agent_recovery_ui.cjs');
const all=n=>[n,...(n.children||[]).flatMap(all)];
const row={kind:'CLAUSE',id:'right',type:'BUYBACK',status:'EXERCISE_REQUESTED',playerName:'Player',fingerprint:'fresh',nextActions:[],purchaseContinuation:{available:true,notice:'新购买预算另行明确，成交前确认',fixedFeeGBP:'125000.01'}};
const setup=()=>{const f=fixture();f.t.followup.view=true;f.t.followup.data={items:[row],players:[],page:1,total:1,totalPages:1};f.t.followup.detail=structuredClone(row);return f;};
(async()=>{
 {
  const f=setup();f.t.render();assert.ok(all(f.t.taskPane).some(n=>n.tag==='button'&&n.textContent==='继续买入谈判'));assert.equal(all(f.t.taskPane).filter(n=>n.tag==='input').length,0,'No old zero-payment or purchase budget field');assert.ok(all(f.t.taskPane).some(n=>n.textContent.includes('£125,000.01')));
 }
 {
  const f=setup(),wait=deferred();f.setRoute(c=>c.path==='/agent/followups/purchase'?wait.promise:c.path.includes('?')?[data('WAITING_INPUT')]:data('WAITING_INPUT'));const starting=f.t.startPurchase();await assert.rejects(f.t.startPurchase());assert.equal(f.calls.length,1);assert.equal(f.calls[0].path,'/agent/followups/purchase');assert.equal(f.calls[0].body.targetId,'right');assert.equal(f.calls[0].body.fingerprint,'fresh');assert.equal(f.calls[0].body.maxCashCommitment,undefined);assert.equal(f.calls[0].body.action,undefined);wait.resolve(data('WAITING_INPUT'));await starting;assert.equal(f.t.state.run.status,'WAITING_INPUT');assert.equal(f.calls.filter(c=>/\/step|\/confirm/.test(c.path)).length,0);
 }
 {
  const f=setup();let lost=true;f.setRoute(c=>{if(c.path==='/agent/followups/purchase'){if(lost){lost=false;throw Error('response lost');}return data('WAITING_INPUT');}return c.path.includes('?')?[data('WAITING_INPUT')]:data('WAITING_INPUT');});await assert.rejects(f.t.startPurchase());const original=JSON.stringify(f.calls[0].body);await f.t.recover();const posts=f.calls.filter(c=>c.method==='POST');assert.equal(posts.length,2);assert.equal(posts[1].path,'/agent/followups/purchase');assert.equal(JSON.stringify(posts[1].body),original,'Exact endpoint and payload survive recovery');assert.equal(f.t.followup.pendingRoute,null);
 }
 {
  const f=setup();f.t.followup.detail.purchaseContinuation.available=false;f.t.followup.detail.purchaseContinuation.reason='权利已变化';f.t.render();assert.equal(all(f.t.taskPane).filter(n=>n.tag==='button'&&n.textContent==='继续买入谈判').length,0);await assert.rejects(f.t.startPurchase());assert.equal(f.calls.length,0);
 }
 {
  const f=setup(),wait=deferred();f.setRoute(()=>wait.promise);const starting=f.t.startPurchase();f.t.state.identityEpoch++;f.t.state.selected='different-save';wait.resolve(data('WAITING_INPUT'));await assert.rejects(starting);assert.equal(f.t.state.run,null,'Old account response cannot select a task for a new account');
 }
 console.log('PASS: identity-only right handoff, no budget inheritance, single flight, exact route recovery, stale/disabled action and account response fencing');
})().catch(e=>{console.error(e);process.exitCode=1;});
