const assert=require('node:assert/strict');
const {fixture,data}=require('./test_agent_recovery_ui.cjs');
const all=n=>[n,...n.children.flatMap(all)];
const text=n=>all(n).map(x=>x.textContent).join('\n');
(async()=>{
 const f=fixture();const rows=Array.from({length:106},(_,i)=>({id:'p'+i,name:i===0?'<img src=x onerror=alert(1)>':'Player '+i,gameContractEndYear:2027,clubName:'FC',position:'ST'}));
 f.t.state.run={...data('WAITING_INPUT'),messages:[{role:'user',sequence:1,text:'两年以内'},{role:'assistant',sequence:2,text:'按系统日期查询：年份确定106人，边界待确认1人。',questionBasis:{latestUserSequence:1},contractSearch:{yearPlayers:rows,possiblePlayers:[{id:'boundary',name:'Boundary',gameContractEndYear:2028}]}}]};
 f.t.render();assert.match(text(f.t.messages),/按FC年份确定符合（106 人）/);assert.match(text(f.t.messages),/边界待确认，可能符合（1 人）/);assert.match(text(f.t.messages),/<img src=x onerror=alert\(1\)>/);assert.equal(all(f.t.messages).filter(n=>n.tag==='li').length,21);assert.equal(all(f.t.messages).filter(n=>n.tag==='img').length,0);
 const more=all(f.t.messages).find(n=>n.tag==='button'&&n.textContent.includes('还有 86 人'));assert.ok(more);await more.handlers.click();assert.equal(all(f.t.messages).filter(n=>n.tag==='li').length,41);assert.equal(f.calls.length,0,'Expanding a list never creates or confirms a trade');
 f.t.state.run.messages.push({role:'user',sequence:3,text:'改成一年以内'});f.t.render();assert.equal(all(f.t.messages).filter(n=>n.tag==='li').length,0,'Old lists cannot look like current filter results');
 console.log('PASS: contract precision groups, complete local paging, literal unsafe names, stale-query isolation, and no trade writes');
})().catch(e=>{console.error(e);process.exitCode=1;});
