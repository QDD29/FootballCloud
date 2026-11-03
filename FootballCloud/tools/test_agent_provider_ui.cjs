const assert=require('node:assert/strict');
const {fixture,data}=require('./test_agent_recovery_ui.cjs');
(async()=>{
 const timers=[];const f=fixture({window:{setTimeout(fn,ms){timers.push({fn,ms});return timers.length;},clearTimeout(){}}});
 f.t.state.run={...data('ERROR'),providerFailure:{code:'AGENT_PROVIDER_RATE_LIMITED',message:'供应商限流',retryAt:Date.now()+30000}};f.t.render();assert.ok(timers.length);f.setRoute(async()=>({...data('ERROR'),providerFailure:{code:'AGENT_PROVIDER_RATE_LIMITED',message:'供应商限流',retryAt:Date.now()+30000}}));await assert.rejects(f.t.continueRun());assert.equal(f.calls.filter(c=>c.method==='POST').length,0,'cooldown recovery must be read-only');
 const g=fixture();g.t.state.run=data('READY');let count=0;g.setRoute(async()=>{count++;return {...data('ERROR'),providerFailure:{code:'AGENT_PROVIDER_BALANCE',message:'供应商余额不足',retryAt:0}};});await g.t.pump();assert.equal(count,1,'quota or malformed replies must stop automatic progression');assert.equal(g.t.state.run.status,'ERROR');assert.equal(g.t.state.run.requirements.maxCashCommitment,'3000000');
 console.log('PASS: provider failures stop pumping, preserve terms and enforce read-only cooldown recovery');
})().catch(e=>{console.error(e);process.exitCode=1;});
