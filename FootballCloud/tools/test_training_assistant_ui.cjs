'use strict';
const assert = require('node:assert/strict');
const { fixture } = require('./test_training_ui.cjs');
function coach(f) { return f.body.children.find(n=>n.id==='training-assistant-launch'); }
function dialog(f) { return f.body.children.find(n => n.className?.includes('training-assistant-panel')); }
(async () => {
  const f = fixture();assert.equal(coach(f).hidden,true); await f.open();assert.equal(coach(f).hidden,false); coach(f).listeners.click(); const d = dialog(f), original = f.app.request;
  d.querySelector('textarea').value = '**改善传球**，安排三天';
  f.app.request = async (url, options) => url.endsWith('/assistant') ? { data: { answer: '### 训练建议\n\n根据当前能力安排**传球训练**。', preview: { direction: 'PASSING', tier: 'MEDIUM' } } } : original(url, options);
  await d.querySelector('form').listeners.submit({ preventDefault() {} });
  assert.equal(d.querySelector('[data-coach="apply"]').disabled, false);
  const messages=d.querySelector('[data-coach="log"]').children;assert.ok(messages[0].children.find(n=>n.className==='training-coach-user-text').textContent.includes('**改善传球**'),'user text remains literal');const rendered=messages[1].children.find(n=>n.className==='chat-markdown');assert.ok(rendered.children.some(n=>n.tagName==='h4'),'assistant uses rich Markdown renderer');
  const userAvatar=messages[0].children[0].children[0],coachAvatar=messages[1].children[0].children[0];assert.match(userAvatar.src,/user-default\.svg$/);assert.match(coachAvatar.src,/guardiola-coach-ai\.png$/);assert.equal(coachAvatar.alt,'');assert.match(coachAvatar.title,/AI生成/);
  coachAvatar.listeners.error();assert.equal(coachAvatar.hidden,true,'failed decorative images disappear while the speaker label remains');assert.equal(messages[1].children[0].children[1].textContent,'训练助理');
  assert.equal(d.querySelector('[data-coach="avatar"]').children[0].src,coachAvatar.src,'header uses the same approved portrait');
  assert.equal(f.calls.filter(c => c.options?.method === 'POST').length, 0, 'requesting a plan never starts training');
  await d.querySelector('[data-coach="apply"]').listeners.click();
  assert.equal(f.el('direction').value, 'PASSING'); assert.equal(f.el('tier').value, 'MEDIUM');
  assert.ok(f.calls.some(c => c.url.includes('direction=PASSING&tier=MEDIUM'))); assert.equal(d.open, false);assert.equal(coach(f).hidden,false);assert.match(d.className,/training-assistant-panel/);f.handlers['fc:navigate']({detail:{view:'personal'}});assert.equal(coach(f).hidden,true,'leaving training removes its floating launcher');
  const late = fixture(); await late.open(); coach(late).listeners.click(); const ld = dialog(late); let reply;
  late.app.request = () => new Promise(resolve => { reply = resolve; }); ld.querySelector('textarea').value = '制定计划';
  const pending = ld.querySelector('form').listeners.submit({ preventDefault() {} });
  late.user.id = 'bob'; late.handlers['fc:session']({ detail: { user: late.user } });
  reply({ data: { answer: '旧账号回答', preview: { direction: 'SHOOTING', tier: 'SHORT' } } }); await pending;
  assert.equal(ld.open, false); assert.equal(ld.querySelector('[data-coach="log"]').children.length, 0, 'stale account response is discarded');
  const failure = fixture(); await failure.open(); coach(failure).listeners.click(); const fd = dialog(failure);
  failure.app.request = async () => { throw Error('请先保存个人模型配置'); }; fd.querySelector('textarea').value = '制定计划'; await fd.querySelector('form').listeners.submit({ preventDefault() {} });
  assert.match(fd.querySelector('[data-coach="status"]').textContent, /个人模型配置/); assert.equal(fd.querySelector('button[type="submit"]').disabled, false);
  console.log('PASS training assistant: read-only proposal, apply preview, stale-session rejection and recoverable provider errors');
})().catch(error => { console.error(error); process.exitCode = 1; });
