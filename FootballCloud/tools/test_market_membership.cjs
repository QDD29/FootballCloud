'use strict';
const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
const source=fs.readFileSync(path.join(__dirname,'../football-portal/src/main/webapp/assets/simulation.js'),'utf8');
const requests=[],routes=[],renders=[];let token=0;
const membership={open:()=>++token,render:(t,rows)=>renders.push({token:t,rows}),fail(){}};
const state={scenario:{id:'save-a'},membershipSerial:0,workspace:{membership}};
const context={state,els:{membershipHistory:{}},showSimTab:view=>routes.push(view),display:(v,f='—')=>v??f,clubName:id=>id||'—',api:()=>new Promise(resolve=>requests.push(resolve)),app:{failureMessage:e=>e.message}};
vm.createContext(context);vm.runInContext(source.slice(source.indexOf('  function timestamp('),source.indexOf('  async function loadShortlist(')),context);
(async()=>{
 const pending=context.loadMembershipHistory({id:'one',name:'球员甲'});
 assert.equal(routes.length,0,'ownership history keeps the player list and its filters in place');
 requests.shift()({data:{registration:{owningClub:'extra'},history:[{validFrom:1,owningClub:'球队甲',playingClub:'球队乙',reason:'LOAN',initializationEvidence:'internal evidence'}]}});
 await pending;assert.equal(renders.length,1);assert.equal(renders[0].rows[0].length,4);
 assert.equal(renders[0].rows[0][1],'球队甲');assert.equal(renders[0].rows[0][3],'租借');assert.equal(JSON.stringify(renders).includes('internal evidence'),false);
 const stale=context.loadMembershipHistory({id:'two',name:'球员乙'});state.scenario={id:'save-b'};
 requests.shift()({data:{history:[{owningClub:'stale'}]}});await stale;assert.equal(renders.length,1,'switching saves rejects old history data');
 console.log('PASS: isolated membership history, minimal rows and save scope');
})().catch(e=>{console.error(e);process.exitCode=1;});
