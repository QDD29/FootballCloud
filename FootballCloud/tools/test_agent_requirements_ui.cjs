const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/agent.js'), 'utf8');
class Element { constructor(tag, text) { this.tag = tag; this.text = text || ''; this.children = []; } append(...nodes) { this.children.push(...nodes); } }
const context = { toolLabels: { prepare_trade: '推进报价与谈判' }, el: (tag, text) => new Element(tag, text), details: title => new Element('details', title), facts(parent, rows) { parent.append(new Element('dl', rows.map(row => row.join(':')).join('|'))); } };
vm.createContext(context);
vm.runInContext(source.match(/ const conditionLabels=([^;]+);/)[0],context);
vm.runInContext(source.slice(source.indexOf(' function money('), source.indexOf(' function approvalCard(')), context);
const text = node => [node.text, ...node.children.map(text)].join(' ');
const run = { status: 'WAITING_INPUT', messages: [{ role: 'user', sequence: 5 }], requirements: { summary: '预算300，单位未确认', latestUserSequence: 5, maxCashCommitment: '300', maxAnnualSalary: '', minIncome: '0', unresolved: ['金额单位', '年薪上限'] } };
let result = text(context.requirementCard(run));
assert.match(result, /交易条件/); assert.match(result, /还需补充：金额单位、年薪上限/); assert.doesNotMatch(result, /£300|£0/);
run.requirements.unresolved=['signingFee','agentFee']; const named=text(context.requirementCard(run));assert.match(named,/签字费/);assert.match(named,/经纪费/);assert.doesNotMatch(named,/signingFee|agentFee/);
run.requirements.unresolved=['maxContractYears'];const ceiling=text(context.requirementCard(run));assert.match(ceiling,/合同期限上限/);assert.doesNotMatch(ceiling,/maxContractYears/);
run.messages.push({ role: 'user', sequence: 9 });
result = text(context.requirementCard(run)); assert.match(result, /已记录条件，等待重新核对/); assert.doesNotMatch(result, /条件已修改|支出上限|£300|£0/);
run.requirements.latestUserSequence = 9; run.requirements.unresolved = []; run.requirements.maxCashCommitment = '3000000'; run.requirements.maxAnnualSalary = '300000';
result = text(context.requirementCard(run)); assert.match(result, /交易条件/); assert.match(result, /£3,000,000/); assert.match(result, /£300,000/); assert.match(result, /最低收入:£0/);
for (const value of [null, undefined, '', ' ', 'not-a-number']) assert.equal(context.money(value), '未提供');
assert.equal(context.money('0'), '£0');
assert.equal(context.conversationText({role:'assistant',toolName:'prepare_trade',text:'已经买到错误球员'}), '', 'Tool requests are not user-facing results');
assert.equal(context.conversationText({role:'assistant',text:'请明确预算单位'}), '请明确预算单位');
run.status = 'COMPLETED'; run.messages.push({ role: 'user', sequence: 20 }); assert.match(text(context.requirementCard(run)), /交易条件/);
console.log('PASS: unresolved and superseded requirements cannot look like current numeric authority; missing money differs from explicit zero');

run.requirements.operation="PAY_CLAUSE";run.requirements.summary="期限字段仅为工具必填占位";result=text(context.requirementCard(run));assert.match(result,/任务：结算条款/);assert.doesNotMatch(result,/占位|年薪上限|最低收入/);assert.match(result,/最终确认卡/);
run.requirements.operation='RETURN';result=text(context.requirementCard(run));assert.match(result,/恢复出借前合同或结束租借合同/);assert.match(result,/付款义务保留/);assert.doesNotMatch(result,/现有合同保持不变/);
