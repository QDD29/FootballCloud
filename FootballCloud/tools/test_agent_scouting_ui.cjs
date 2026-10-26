const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/agent.js'), 'utf8');
class Element { constructor(tag, value) { this.tag = tag; this.text = value == null ? '' : String(value); this.children = []; } append(...items) { this.children.push(...items); } }
function text(node) { return node.text + node.children.map(text).join('|'); }
const context = { el: (tag, value) => new Element(tag, value), document:{createTextNode:value=>new Element('text',value)}, conversationText:m=>m.text, facts(parent, rows) { parent.append(new Element('dl', rows.map(row => row.join(':')).join('|'))); }, money: value => value == null ? '未知' : '£' + Number(value).toLocaleString('en-GB') };
vm.createContext(context);vm.runInContext(source.slice(source.indexOf(' function scoutingCards('), source.indexOf(' async function approve(')), context);
const report = {reportType:'candidates',saveId:'save-A',latestUserSequence:1,scope:'当前存档可交易球员',note:'模拟估值不是成交价',meta:{total:21,page:2,sortBy:'potential',sortDirection:'desc'},missingCounts:{position:1,age:1,annualSalary:1},players:[{id:'p',name:'<img onerror=alert(1)>',position:null,age:null,annualSalary:null,simulatedValuation:'1000.00',gameAttributes:{overallrating:0,potential:90},availability:'AVAILABLE',valuationSource:'SIMULATED_FROM_GAME_RATING'}]};
const step = value => ({toolName:'trade_read',status:'SUCCEEDED',resultJson:JSON.stringify(value)});
const run = {lineupId:'save-A',messages:[{role:'user',sequence:1}],steps:[step(report)]};
let cards = context.scoutingCards(run);assert.equal(cards.length,1);let view = text(cards[0]);assert.match(view,/21 人/);assert.match(view,/第 2 页/);assert.match(view,/0 \/ 90/);assert.match(view,/位置:未知/);assert.match(view,/未知，需协商/);assert.match(view,/不是成交价/);
assert.match(view,/<img onerror=alert\(1\)>/);function tags(node){return [node.tag,...node.children.flatMap(tags)];}assert.ok(!tags(cards[0]).includes('img'));assert.ok(!tags(cards[0]).includes('button'));
view=text(context.scoutingCard({...report,criteria:{actingClub:'private-scope',simulatedValueMax:'500000',overallMin:'60'},meta:{...report.meta,remainingAfterPage:9,totalPages:3},players:[{...report.players[0],ratingGap:0}]},true));assert.match(view,/还剩 9 人/);assert.match(view,/模拟估值上限（GBP）:500000/);assert.match(view,/最低 FC 总评:60/);assert.match(view,/潜力减总评：0/);assert.doesNotMatch(view,/private-scope/);
run.messages.push({role:'user',sequence:10});assert.match(text(context.scoutingCards(run)[0]),/旧条件下的结果，仅供回看/);
assert.equal(context.scoutingCards(run)[0].tag,'details');assert.match(text(context.scoutingCards(run)[0]),/历史报告/);
run.lineupId='save-B';assert.equal(context.scoutingCards(run).length,0);
run.lineupId='save-A';run.steps.push(step({...report,latestUserSequence:10,players:[]}));view=text(context.scoutingCards(run)[0]);assert.match(view,/展示 0 人/);assert.doesNotMatch(view,/<img/);assert.doesNotMatch(view,/上次候选/);
const unknown = {...report,reportType:'squad_analysis',summary:{totalPlayers:3,observedPlayers:1,knownOverallCount:0,meanKnownOverall:null,knownPositions:{},complete:false},finance:{availableBudget:'0',reservedObligations:'100'}};view=text(context.scoutingCard(unknown,true));assert.match(view,/不能判断哪个位置最薄弱/);assert.match(view,/未全部读取/);assert.match(view,/已知总评均值:未知/);
run.steps.push({toolName:'trade_read',status:'SUCCEEDED',resultJson:'broken-json'});assert.equal(context.scoutingCards(run).length,1);
run.steps.push(step({...report,reportType:'comparison',latestUserSequence:1}));cards=context.scoutingCards(run);assert.equal(cards[0].tag,'details');assert.equal(cards[1].tag,'section');assert.match(text(cards[1]),/展示 0 人/);
let bubble=context.messageBubble({role:'assistant',text:'本轮总评60',scoutingBasis:{latestUserSequence:10}},10);assert.equal(bubble.tag,'div');assert.match(text(bubble),/交易 Agent/);
bubble=context.messageBubble({role:'assistant',text:'旧总评99',scoutingBasis:{latestUserSequence:1}},10);assert.equal(bubble.tag,'details');assert.match(text(bubble),/条件或交易状态已更新/);
assert.equal(context.messageBubble({role:'assistant',text:'旧操作',toolName:'trade_read',scoutingHistorical:true},10),null);
assert.equal(context.messageBubble({role:'assistant',text:'历史未核验解释',scoutingHistorical:true},10).tag,'details');
run.steps.push({...step({...report,latestUserSequence:10,verifiedExplanation:{version:'SCOUTING_FACTS_V1'},players:[]}),toolName:'verified_scouting_read'});cards=context.scoutingCards(run);assert.match(text(cards[1]),/依据项目数据生成/);
run.scoutingCurrentReportId=null;cards=context.scoutingCards(run);assert.equal(cards[1].tag,'details');
assert.equal(context.messageBubble({role:'assistant',text:'本轮旧解释',scoutingBasis:{latestUserSequence:10,reportId:'old'}},10,null).tag,'details');
const detailed={...report,verifiedExplanation:{version:'SCOUTING_FACTS_V2'},metricDefinitions:[{code:'acceleration',label:'加速',focused:true},{code:'gkreflexes',label:'门将反应',focused:true}],metricMissingCounts:{acceleration:0,gkreflexes:1},meta:{total:2,page:1,sortBy:'acceleration',sortDirection:'desc'},criteria:{ranges:'[{"code":"acceleration","min":0,"max":90}]'},players:[{...report.players[0],gameAttributes:{overallrating:60,potential:70,acceleration:0,gkreflexes:null}}]};view=text(context.scoutingCard(detailed,true));assert.match(view,/加速，从高到低/);assert.match(view,/加速:0/);assert.match(view,/门将反应:未知/);assert.match(view,/至少 0，至多 90/);assert.doesNotMatch(view,/"code"/);assert.match(view,/依据项目数据生成/);
bubble=context.messageBubble({role:'assistant',text:'支出655650',tradeFactsBasis:{latestUserSequence:10,version:'TRADE_FACTS_V1'}},10);assert.equal(bubble.tag,'div');assert.match(text(bubble),/交易 Agent/);
bubble=context.messageBubble({role:'assistant',text:'旧预算999',tradeFactsBasis:{latestUserSequence:1}},10);assert.equal(bubble.tag,'details');assert.match(text(bubble),/条件或交易状态已更新/);
bubble=context.messageBubble({role:'assistant',text:'<img onerror=alert(1)>',tradeFactsBasis:{latestUserSequence:10}},10);assert.ok(!tags(bubble).includes('img'));
console.log('PASS: scoped scouting and trade facts, latest criteria, paging, unknown versus zero, no implicit trading, and literal unsafe names');

bubble=context.messageBubble({role:'assistant',text:'已变更的同轮现金',tradeFactsBasis:{latestUserSequence:10},tradeFactsHistorical:true},10);assert.equal(bubble.tag,'details');assert.match(text(bubble),/交易状态已更新/);

const concise={...detailed,reportId:'concise',latestUserSequence:10,reportType:'comparison',players:[{id:'a',name:'A'},{id:'b',name:'B'}],verifiedExplanation:{version:'SCOUTING_FACTS_V2',claims:[{kind:'comparison',field:'acceleration',leftPlayerId:'a',rightPlayerId:'b',leftValue:0,rightValue:79,difference:79,relation:'LT'},{kind:'comparison',field:'simulatedValuation',leftPlayerId:'a',rightPlayerId:'b',leftValue:100,rightValue:200,difference:100,relation:'LT'}]}};
assert.match(context.scoutingBrief(concise),/B 的加速高 79（A 0 \/ B 79）/);assert.match(context.scoutingBrief(concise),/A £100，B £200/);
bubble=context.messageBubble({role:'assistant',text:'完整解释',scoutingBasis:{latestUserSequence:10,reportId:'concise'}},10,'concise',concise);assert.match(text(bubble),/B 的加速高 79/);assert.ok(bubble.children.some(n=>n.tag==='details'&&text(n).includes('完整解释')));
bubble=context.messageBubble({role:'assistant',text:'旧解释',scoutingBasis:{latestUserSequence:1,reportId:'concise'}},10,'concise',concise);assert.doesNotMatch(text(bubble),/加速高 79/);assert.equal(bubble.tag,'details');
assert.equal(context.scoutingBrief({...concise,verifiedExplanation:{version:'UNKNOWN'}}),null);
assert.equal(context.reportForMessage({lineupId:'another-save',steps:[step(concise)]},{scoutingBasis:{reportId:'concise',latestUserSequence:10}}),null);
