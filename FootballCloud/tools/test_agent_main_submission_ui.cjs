const assert = require('node:assert/strict');
const {fixture,data,deferred} = require('./test_agent_recovery_ui.cjs');
(async()=>{
 const f=fixture(); f.t.state.run=data('WAITING_INPUT');const post=deferred();
 f.setRoute(c=>post.promise);f.t.input.value='你来拟定合理方案';
 const first=f.t.submitMessage('你来拟定合理方案');await Promise.resolve();
 assert.ok(f.t.state.submitting);assert.equal(f.buttons.find(b=>b.textContent==='发送').disabled,true);
 await f.t.submitMessage('你来拟定合理方案');assert.equal(f.calls.length,1);
 post.resolve({...data('WAITING_INPUT'),messages:[{role:'user',text:'你来拟定合理方案'}]});await first;assert.equal(f.t.state.submitting,null);
 f.t.state.run={...data('RUNNING'),messages:[{role:'user',text:'你来拟定合理方案'}]};
 await f.t.submitMessage('你来拟定合理方案');assert.equal(f.calls.length,1);
 f.setRoute(async()=>data('WAITING_INPUT'));await f.t.submitMessage('预算改成五千万');assert.equal(f.calls.length,2);
 const g=fixture();g.t.state.run=data('WAITING_INPUT');const old=deferred(),fresh=deferred();g.setRoute(c=>g.calls.length===1?old.promise:fresh.promise);
 const pending=g.t.submitMessage('旧存档消息');g.t.state.generation++;g.t.state.selected='new-save';g.t.state.run={...data('WAITING_INPUT'),id:'new-run',lineupId:'new-save'};g.t.state.submitting=null;
 const next=g.t.submitMessage('新存档消息');const fence=g.t.state.submitting;old.resolve(data('WAITING_INPUT'));await pending;assert.equal(g.t.state.submitting,fence);
 fresh.resolve({...data('WAITING_INPUT'),id:'new-run',lineupId:'new-save'});await next;assert.equal(g.t.state.run.id,'new-run');assert.equal(g.t.state.submitting,null);
 console.log('PASS: main chat single-flight POST, pending-text deduplication, revisions and cross-save late-response fences');
})().catch(e=>{console.error(e);process.exitCode=1});
