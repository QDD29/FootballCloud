const assert=require('node:assert/strict');
const {fixture,data,deferred}=require('./test_agent_recovery_ui.cjs');
const all=n=>[n,...n.children.flatMap(all)];
const text=n=>all(n).map(x=>x.textContent).join('\n');
const flush=()=>new Promise(resolve=>setImmediate(resolve));
const outgoing=()=>({...data('WAITING_INPUT'),recruitment:{playerId:'p',playerName:'Harrison Jones',direction:'OUTGOING',phase:'NEEDS_TERMS'},requirements:{latestUserSequence:1,operation:'UNSPECIFIED',unresolved:['operation','minIncome']}});
(async()=>{
 {const f=fixture();f.t.state.run={...data('WAITING_INPUT'),recruitment:{playerId:'b',playerName:'Ben',phase:'NEEDS_TERMS'},messages:[{role:'user',sequence:9,text:'他们都在我的球队里吗'}],requirements:{operation:'BUY',latestUserSequence:1,unresolved:[]},transferQueue:{entries:[{playerId:'a',playerName:'Alice',status:'COMPLETED'},{playerId:'b',playerName:'Ben',status:'COMPLETED'}],remainingCashLimitGBP:'0'}};f.t.render();assert.match(text(f.t.tradePanel),/本次操作已完成/);assert.doesNotMatch(text(f.t.tradePanel),/等待重新核对|在对话中补充或修改条件/);assert.equal(f.t.state.run.status,'WAITING_INPUT','Display completion must not change conversation state');assert.equal(f.calls.length,0);f.t.state.run.requirements.operation='SELL';f.t.render();assert.doesNotMatch(text(f.t.tradePanel),/本次操作已完成/);}
 {const f=fixture();f.t.state.run={...data('WAITING_INPUT'),recruitment:{playerName:'Alice',phase:'NEEDS_TERMS'},transferQueue:{entries:[{playerName:'Alice',status:'COMPLETED'},{playerName:'Ben',status:'PENDING'}],remainingCashLimitGBP:'125'}};f.t.render();assert.match(text(f.t.tradePanel),/交易清单/);assert.match(text(f.t.tradePanel),/Alice · 已成交/);assert.match(text(f.t.tradePanel),/Ben · 待处理/);assert.match(text(f.t.tradePanel),/£125/);assert.equal(f.calls.length,0);}

 {
  const f=fixture();f.t.state.run={...outgoing(),messages:[{role:'user',sequence:1,text:'看看球队'},{role:'assistant',sequence:2,toolName:'trade_read',text:'未核验结果'},{role:'tool',sequence:3,text:'internal payload'},{role:'assistant',sequence:4,text:'你想卖出还是租出？'}],steps:[{toolName:'trade_read',status:'SUCCEEDED',argumentsJson:'{}',resultJson:'{}'}]};f.t.render();
  assert.match(text(f.t.messages),/你想卖出还是租出/);assert.doesNotMatch(text(f.t.messages),/操作请求|未核验结果|internal payload|交易条件/);
  assert.match(text(f.t.tradePanel),/Harrison Jones/);assert.equal(all(f.t.root).filter(x=>x.textContent==='交易条件').length,1);
  assert.ok(all(f.t.tradePanel).some(x=>x.tag==='details'&&text(x).includes('查看执行记录')));
  const choice=all(f.t.messages).find(x=>x.tag==='button'&&x.textContent==='租出');assert.ok(choice);
  f.setRoute(async c=>({...outgoing(),messages:[{role:'user',sequence:2,text:c.body.text}]}));await choice.handlers.click();await flush();
  assert.equal(f.calls.length,1);assert.match(f.calls[0].body.text,/我要租出/);assert.ok(!f.calls.some(c=>c.path.includes('/confirm')));
 }
 {
  const f=fixture();f.t.state.run=outgoing();const old=f.t.state.run;f.t.input.value='预算还没写完';await assert.rejects(f.t.answerDirection(old,'SELL'));assert.equal(f.t.input.value,'预算还没写完');assert.equal(f.calls.length,0);
  f.t.input.value='';f.t.state.run={...outgoing(),messages:[{role:'user',sequence:9,text:'改为租出'}]};await assert.rejects(f.t.answerDirection(old,'SELL'));assert.equal(f.calls.length,0);
 }
 {
  const f=fixture();f.t.state.run={...data('WAITING_INPUT'),recruitment:{playerName:'A',phase:'NEEDS_TERMS'},requirements:{latestUserSequence:1,operation:'BUY',maxCashCommitment:'3000000',maxAnnualSalary:'50000',signingFee:'0',allowInstallments:false,unresolved:['contractYears']}};f.t.render();
  assert.match(text(f.t.tradePanel),/£3,000,000/);assert.match(text(f.t.tradePanel),/不允许/);assert.match(text(f.t.tradePanel),/£0/);
  f.t.state.run.messages.push({role:'user',sequence:9,text:'改为租入，预算100万'});f.t.render();assert.doesNotMatch(text(f.t.tradePanel),/£3,000,000|买入/);assert.match(text(f.t.tradePanel),/等待重新核对/);
  f.t.state.selected='other-save';f.t.render();assert.doesNotMatch(text(f.t.tradePanel),/A|£3,000,000/);
 }
 {
  const f=fixture();f.t.state.run=data('WAITING_INPUT');f.t.input.value='中文输入';f.t.render();let prevented=0;const event={key:'Enter',preventDefault(){prevented++;}};
  f.t.input.handlers.keydown({...event,isComposing:true});f.t.input.handlers.keydown({...event,keyCode:229});f.t.input.handlers.keydown({...event,shiftKey:true});assert.equal(f.calls.length,0);assert.equal(prevented,0);
  const response=deferred();f.setRoute(()=>response.promise);f.t.input.handlers.keydown(event);f.t.input.handlers.keydown(event);await flush();assert.equal(f.calls.length,1,'Enter double press cannot send twice while message is pending');response.resolve(data('WAITING_INPUT'));await flush();
 }
 {
  const f=fixture();f.t.state.run={...data('WAITING_CONFIRMATION'),approval:{id:'a',status:'PENDING',expiresAt:Date.now()+60000,snapshot:{action:'settle',target:{type:'PERMANENT',playerName:'A',fee:'200',terms:{upfrontAmount:'100',installments:[{sequenceNumber:1,amount:'100'}],clauses:[{type:'SELL_ON',percentage:10}],annualSalary:'50',contractYears:2}}}}};f.t.render();
  assert.match(text(f.t.messages),/第 1 期：£100/);assert.match(text(f.t.messages),/10%/);assert.ok(all(f.t.messages).some(n=>n.tag==='button'&&n.textContent==='确认成交'));assert.equal(f.calls.length,0,'Rendering final terms never performs a trade');
  f.t.state.needsSync=true;f.t.render();assert.ok(!all(f.t.messages).some(n=>n.tag==='button'&&n.textContent==='确认成交'));
 }
 {
  const f=fixture();f.t.state.run={...data('WAITING_CONFIRMATION'),approval:{id:'old',status:'PENDING',expiresAt:Date.now()+60000,snapshot:{action:'settle',target:{}}}};f.t.render();f.t.input.value='修改预算为100万';
  await assert.rejects(f.t.approve('old','confirm'));assert.equal(f.calls.length,0,'An unsent condition draft blocks button confirmation');
  const reply=deferred();f.setRoute(()=>reply.promise);const sent=f.t.submitMessage(f.t.input.value);await flush();
  assert.ok(!all(f.t.messages).some(n=>n.tag==='button'&&n.textContent==='确认成交'),'Old card disappears before message acknowledgement');assert.doesNotMatch(text(f.t.tradePanel),/£3,000,000/);
  await assert.rejects(f.t.approve('old','confirm'));assert.equal(f.calls.length,1,'In-flight condition change cannot race a settlement');reply.resolve({...data('WAITING_INPUT'),messages:[{role:'user',sequence:2,text:'修改预算为100万'}]});await sent;
 }
 console.log('PASS: chat-only results, one persistent condition panel, explicit direction with draft/stale guards, current budget, IME-safe single send, and complete final terms without implicit confirmation');
})().catch(e=>{console.error(e);process.exitCode=1;});
