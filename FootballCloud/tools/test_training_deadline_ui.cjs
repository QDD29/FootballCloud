const assert=require('node:assert/strict');const {fixture}=require('./test_training_ui.cjs');
const startedAt=Date.parse('2026-11-05T22:08:32+08:00'),finishesAt=startedAt+86400000;
const active={id:'fixed-session',playerId:'p1',status:'ACTIVE',direction:'GOALKEEPING',tier:'SHORT',startedAt,finishesAt,version:0,planned:{gkdiving:{baselineKnown:true,currentValue:77,expectedValue:78,plannedGain:1}}};
const row=(f,label)=>f.el('preview').children.find(n=>n.children[0]?.textContent===label)?.children[1].textContent;
(async()=>{
 const clock={now:Date.parse('2026-11-09T15:00:00+08:00')};
 for(const previewFailure of [false,true]){
  const f=fixture({clock,history:[active],previewFailure});await f.open();
  assert.equal(row(f,'原定结束'),new Date(finishesAt).toLocaleString('zh-CN'));assert.equal(row(f,'开始时间'),new Date(startedAt).toLocaleString('zh-CN'));assert.equal(row(f,'若现在开始，预计结束'),undefined);
  assert.equal(f.el('preview-title').textContent,'当前训练记录');assert.equal(f.el('target-state').textContent,'待确认完成');assert.match(row(f,'训练状态'),/已到期/);assert.equal(f.el('start').hidden,true);assert.equal(f.el('direction').disabled,true);assert.equal(f.el('tier').disabled,true);
  assert.equal(f.el('active-open').hidden,false);f.el('active-open').listeners.click();assert.equal(f.el('history-dialog').open,true);const complete=f.el('history').children[0].children.find(n=>n.tagName==='button');assert.equal(complete.disabled,false,'expired persisted session can be completed');
  await f.el('start').listeners.click();assert.equal(f.calls.filter(c=>c.options?.method==='POST').length,0,'opening or attempting restart never creates/settles training');
  const chart=f.charts.at(-1);assert.equal(chart.axes[0].code,'gkdiving');assert.equal(chart.series[1].values.gkdiving,78,'chart uses the persisted plan, even if fresh preview differs or fails');
  clock.now+=86400000;await f.open();assert.equal(row(f,'原定结束'),new Date(finishesAt).toLocaleString('zh-CN'),'reopen a day later does not move the deadline');
 }
 const ongoing=fixture({clock:{now:startedAt+3600000},history:[active]});await ongoing.open();assert.equal(ongoing.el('target-state').textContent,'训练中');assert.match(row(ongoing,'训练状态'),/进行中/);assert.equal(ongoing.el('history').children[0].children.find(n=>n.tagName==='button').disabled,true);
 const finished=fixture({clock,history:[{...active,status:'COMPLETED',actual:{}}]});await finished.open();assert.equal(finished.el('start').hidden,false);assert.equal(finished.el('direction').disabled,false);assert.equal(finished.el('active-open').hidden,true);assert.ok(row(finished,'若现在开始，预计结束'));
 console.log('PASS persisted training deadlines: expired/running/completed, reopen after days, no writes, active plan/chart and preview failure');
})().catch(e=>{console.error(e);process.exitCode=1});
