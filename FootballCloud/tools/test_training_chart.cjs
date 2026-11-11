const assert = require('node:assert/strict');
const chart = require('../football-portal/src/main/webapp/assets/ability-chart.js');
const { fixture } = require('./test_training_ui.cjs');
class Node {
 constructor(tag) { this.tag=tag;this.children=[];this.attributes={};this.dataset={};this.events={};this.textContent=''; }
 append(...nodes) { this.children.push(...nodes); }
 replaceChildren(...nodes) { this.children=nodes; }
 setAttribute(key,value) { this.attributes[key]=String(value); }
 addEventListener(type,fn) { this.events[type]=fn; }
 focus() { this.focused=true; }
 querySelector(selector) { return all(this,n=>n.dataset.scaleMode===selector.match(/"([^"]+)"/)[1])[0]; }
}
function all(node,predicate) { return [node,...node.children.flatMap(c=>all(c,()=>true))].filter(predicate); }
const axes=[{code:'a',label:'耐力'},{code:'b',label:'冲刺速度'},{code:'c',label:'加速'}];
const input={comparison:true,showTable:false,axes,series:[{label:'当前模拟能力',values:{a:77,b:76,c:79}},{label:'本次训练后预计',values:{a:78,b:77,c:80}}]};
(async()=>{
 const raw=JSON.stringify(input),data=chart.model({...input,focusRange:true});assert.equal(data.min,70);assert.equal(data.max,85);
 assert.deepEqual(data.series[0].values,[77,76,79]);assert.deepEqual(data.series[1].values,[78,77,80]);
 for(const values of [{a:0,b:1,c:2},{a:98,b:99,c:100},{a:79,b:79,c:79},{a:0,b:50,c:100}]){
  const result=chart.model({axes,focusRange:true,series:[{values}]});assert.ok(result.min>=0&&result.max<=100&&result.max-result.min>=10);assert.ok(Object.values(values).every(v=>v>=result.min&&v<=result.max));
 }
 const unknown=chart.model({axes,focusRange:true,series:[{values:{a:null,b:undefined,c:'79'}}]});assert.deepEqual(unknown.series[0].values,[null,null,null]);assert.equal(unknown.series[0].closed,false);assert.equal(unknown.min,0);assert.equal(unknown.max,100);
 const previous=global.document;global.document={createElement:tag=>new Node(tag),createElementNS:(_,tag)=>new Node(tag)};
 try {
  const host=new Node('div');chart.render(host,input);
  const svg=()=>all(host,n=>n.tag==='svg')[0];assert.equal(svg().attributes['data-scale-min'],'70');assert.match(svg().attributes['aria-label'],/中心代表70/);
  const gap=()=>{const circle=all(host,n=>n.tag==='circle')[0],square=all(host,n=>n.tag==='rect')[0];return Math.hypot(Number(circle.attributes.cx)-Number(square.attributes.x)-3.5,Number(circle.attributes.cy)-Number(square.attributes.y)-3.5);};
  const focusedGap=gap();assert.ok(focusedGap>=7,'one point gains are visibly separated on the shared focused scale');
  assert.equal(all(host,n=>n.className==='ability-gain').length,3);assert.deepEqual(all(host,n=>n.className==='ability-gain-change').map(n=>n.textContent),['+1','+1','+1']);
  assert.ok(all(host,n=>n.className==='ability-scale-note')[0].textContent.includes('70–85'));
  const full=all(host,n=>n.dataset.scaleMode==='full')[0];full.events.click();assert.equal(svg().attributes['data-scale-min'],'0');assert.equal(svg().attributes['data-scale-max'],'100');assert.ok(Math.abs(gap()-1.2)<.001);assert.equal(host.querySelector('[data-scale-mode="full"]').focused,true);
  assert.deepEqual(all(host,n=>n.className==='ability-gain-change').map(n=>n.textContent),['+1','+1','+1'],'changing view never changes the gains');
  const capped={...input,series:[{label:'当前',values:{a:100,b:0,c:null}},{label:'预计',values:{a:100,b:1,c:null}}]};chart.render(host,capped);
  assert.ok(all(host,n=>n.className==='ability-gain-change unchanged').some(n=>n.textContent==='+0'));assert.equal(all(host,n=>n.tag==='polygon'&&String(n.attributes.class).includes('ability-series')).length,0,'unknown axes never become zero or a closed polygon');
  assert.equal(all(host,n=>n.className==='ability-gain-change').length,1,'unknown data never receives a made up gain');
  chart.render(host,{...input,comparison:false});assert.equal(all(host,n=>n.className==='ability-gains').length,0);assert.equal(svg().attributes['data-scale-min'],'0');assert.equal(svg().attributes['data-scale-max'],'100');assert.equal(JSON.stringify(input),raw);
 } finally {global.document=previous;}
 const t=fixture();await t.open();assert.equal(t.charts.at(-1).comparison,true);assert.equal(t.charts.at(-1).showLegend,true);
 console.log('Training radar: honest common scale, visible small gains, full range toggle, cap/zero/unknown and training integration passed');
})().catch(error=>{console.error(error);process.exitCode=1;});
