'use strict';
const assert = require('node:assert/strict');
const {fixture} = require('./test_training_ui.cjs');
const lessons = days => Array.from({length:days}, (_,i)=>({day:'第'+(i+1)+'天',theme:'传接球',content:'小组对抗后复盘',load:'中'}));
const plan = {
  summary:'当前基线专项报告', tactical_advice:'先评估球员恢复情况。',
  metrics_projection:[{dimension:'传球',currentValue:0,expectedValue:1},{dimension:'防守',currentValue:null,expectedValue:null}],
  weekly_schedule:lessons(1)
};
const session = {id:'training-1',playerId:'p1',direction:'PASSING',trainingDays:1,startedAt:Date.now(),report:plan,reportArchived:false};
const tick = () => new Promise(resolve => setImmediate(resolve));
function setup() {
  const f = fixture();
  const original = f.app.request, requests = [], saves = [];
  let history = [];
  f.app.request = async (url,options) => {
    if (url.endsWith('/assistant')) return new Promise(resolve => requests.push(resolve));
    if (url.endsWith('/archive-report')) {
      saves.push(JSON.parse(options.body).report);
      history=[{...session,reportArchived:true,report:saves.at(-1)}];
      return {data:history[0]};
    }
    if (url.endsWith('/training') && options?.method==='POST') { history=[{...session}]; return {data:history[0]}; }
    if (url.includes('/training?')) return {data:history};
    return original(url,options);
  };
  let printCount=0;
  f.window.print=()=>printCount++;
  const dialog=()=>f.body.children.find(n=>n.className==='coach-report');
  return {f, requests, saves, dialog, printCount:()=>printCount};
}

(async()=>{
  const {f,requests,saves,dialog,printCount}=setup();
  await f.open();
  await f.el('start').listeners.click();
  assert.equal(requests.length,1);
  const d=dialog(), article=d.querySelector('.coach-report-content');
  assert.equal(d.parent,f.body);
  assert.equal(d.open,true);
  assert.equal(article.children[1].textContent,plan.summary);
  assert.equal(article.children[3].children[1].children[0].children[1].textContent,0);
  assert.equal(article.children[3].children[1].children.length,1,'omit missing values without hiding zero');
  assert.equal(article.children[5].children.length,1);
  assert.equal(article.children[5].children[0].children[0].textContent,'第1天');
  d.querySelector('.coach-report-print').listeners.click();
  requests[0]({data:{sessionId:session.id,report:{...plan,summary:'延迟返回的另一版'}}});
  await tick();
  assert.equal(printCount(),1);
  assert.equal(article.children[1].textContent,plan.summary);
  await d.querySelector('.coach-report-archive').listeners.click();
  assert.equal(saves.length,1);
  assert.deepEqual(saves[0],plan);
  assert.equal(d.querySelector('.coach-report-archive').disabled,true);
  d.close();
  f.el('history').children[0].children.find(n=>n.textContent==='查看已归档报告').listeners.click();
  assert.equal(requests.length,1,'archived snapshot opens without regeneration');
  assert.equal(dialog().querySelector('.coach-report-content').children[1].textContent,plan.summary);
  f.el('close').listeners.click();
  assert.equal(dialog(),undefined,'leaving training removes body-mounted report');

  const late=setup();await late.f.open();await late.f.el('start').listeners.click();
  const stale=late.dialog();
  late.f.user.id='another-owner';late.f.handlers['fc:session']({detail:{user:late.f.user}});
  late.requests[0]({data:{sessionId:session.id,report:{...plan,summary:'旧账号内容'}}});
  await tick();assert.equal(stale.open,false);assert.equal(late.dialog(),undefined);

  const fresh=setup();await fresh.f.open();await fresh.f.el('start').listeners.click();
  const updated={...plan,summary:'结合位置的专项评估'};
  fresh.requests[0]({data:{sessionId:session.id,report:updated}});
  await tick();
  await fresh.dialog().querySelector('.coach-report-archive').listeners.click();
  assert.deepEqual(fresh.saves[0],updated);
  const noValues=setup();await noValues.f.open();await noValues.f.el('start').listeners.click();
  noValues.requests[0]({data:{sessionId:session.id,report:{...plan,metrics_projection:[plan.metrics_projection[1]]}}});
  await tick();
  const content=noValues.dialog().querySelector('.coach-report-content');
  assert.equal(content.children[2].textContent,'训练安排','hide the entire metric section when there are no values');
  assert.equal(content.children[3].children.length,1);
  for (const days of [2,3,5,7,10]) {
    const other=setup();await other.f.open();
    other.f.window.fcCoachReport.open({session:{...session,trainingDays:days,report:{...plan,weekly_schedule:lessons(days)}},
      name:'A', direction:'传球', stillCurrent:()=>true,
      request:async()=>({data:{sessionId:session.id,report:{...plan,summary:'错误的单日安排'}}})});
    await tick();
    const article=other.dialog().querySelector('.coach-report-content');
    assert.equal(article.children[5].children.length,days);
    assert.equal(article.children[5].children.at(-1).children[0].textContent,'第'+days+'天');
    assert.equal(article.children[1].textContent,plan.summary);
  }
  const malformed=setup();await malformed.f.open();await malformed.f.el('start').listeners.click();
  malformed.requests[0]({data:{sessionId:session.id,report:{summary:'缺失课表'}}});await tick();
  assert.equal(malformed.dialog().querySelector('.coach-report-content').children[1].textContent,plan.summary);
  assert.match(malformed.dialog().querySelector('.coach-report-status').textContent,/本次训练记录/);
  console.log('PASS training reports: confirmed start, dimensions, duration-based schedule, print snapshot, authorized archive, immutable reopen, stale and malformed responses');
})().catch(error=>{console.error(error);process.exitCode=1;});
