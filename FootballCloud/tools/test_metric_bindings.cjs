const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/real.js'), 'utf8');
const fragment = source.slice(source.indexOf('  const matchMetric'), source.indexOf('\n', source.indexOf('  const matchMetric')))
  + source.slice(source.indexOf('  const previewRawFields'), source.indexOf('  function action('));
const calls = [];
const context = { window: {fcMetricPreview: {attach(element, options) { calls.push(options); }}},
  detailField: (label,value) => ({label,value}), metricText: value => String(value) };
vm.createContext(context); vm.runInContext(fragment, context);
const settings = {id:'REAL:PL:PLAYER:1', name:'Player', version:'real-source', catalogPublicationId:'catalog-source', seasonId:'season', position:'FWD', statistics:{playerMatches:[
  {gameweek:2,kickoffUtc:'2026-08-02',minutes:30,goals:0,rawFields:{expected_goals:'0',total_points:'-2'}},
  {gameweek:1,kickoffUtc:'2026-08-01',minutes:null,goals:null,rawFields:{expected_goals:'',total_points:''}}
]}};
context.playerMetricField('进球',0,'goals',settings);
const goals = calls.at(-1);
assert.equal(goals.value,0);
assert.equal(goals.version,'real-source'); assert.equal(goals.catalogPublicationId,'catalog-source');
assert.equal(goals.source,'FPL_R2'); assert.equal(goals.series[0].value,null); assert.equal(goals.series[0].reference,null);
assert.equal(goals.series[1].value,0); assert.equal(goals.series[1].reference,0);
assert.equal(goals.series[0].label,'第 1 轮');
context.playerMetricField('FPL积分',-2,'totalPoints',settings);
assert.equal(calls.at(-1).series[1].value,-2); assert.equal(calls.at(-1).series[0].value,null);
context.playerMetricField('PL归档助攻',8,'plGoalAssists',settings);
assert.equal(calls.at(-1).source,'PL_R4'); assert.equal(calls.at(-1).series.length,0);
context.playerMetricField('出场',1,'appearancesMinutesPositive',settings);
assert.equal(calls.at(-1).series[0].value,null); assert.equal(calls.at(-1).series[1].value,1);
context.window.fcMetricPreview = null;
assert.equal(context.playerMetricField('PL归档进球',null,'plGoals',settings,'没有本赛季归档记录').value,'没有本赛季归档记录');
console.log('PASS: metric bindings keep real/catalog versions separate, sort matches, preserve null/zero/negative, pair same-source references and never invent archive trends');
