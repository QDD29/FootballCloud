const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(require('node:path').join(__dirname, '../football-portal/src/main/webapp/assets/simulation.js'), 'utf8');
function section(a,b) { const start=source.indexOf(a),end=source.indexOf(b,start); assert.ok(start>=0 && end>start,a); return source.slice(start,end); }
function value(value) { return { value:String(value) }; }
function group(values,children=[]) { return {children, querySelector(selector) { return values[selector.match(/data-extra="([^"]+)"/)[1]]; }}; }
const statuses=[];
const state={selectedSave:{id:'save',saveManaged:true,contextId:'scene',actingClub:'buyer'},context:{lineupId:'save'},saveLoading:false,scenario:{id:'scene'},serial:1,tradeSerial:1,pendingSerial:0,commandKeys:new Map(),rules:{maxClubRounds:3,maxContractRounds:2,maxExchangePlayers:2,maxInstallments:4},dismissedSigningCards:new Set()};
let currentClub='buyer',requests=[],refreshed=0,confirmResult=true;
const context={ state,console,URLSearchParams,Map,Set,Number,Math,JSON,
  window:{crypto:{randomUUID:()=> 'stable-key'}},crypto:{randomUUID:()=> 'stable-key'},
  app:{confirm:async()=>confirmResult,failureMessage:error=>error.message},
  selectedClubId:()=>currentClub,currentScenarioPath:()=>`/scenarios/${state.scenario.id}`,
  $:()=>({}),showStatus:(target,text,error)=>statuses.push({text,error}),
  money:value=>`GBP ${value}`,playerName:id=>id,clubName:id=>id,
  api:async(path,options)=>{requests.push({path,options});return {data:[]};},
  array:data=>Array.isArray(data)?data:[],directoryTotal:(response,length)=>response.meta?.total??length,
  query:values=>new URLSearchParams(values).toString(),
  loadObligations:async()=>{refreshed++;},loadTradeContext:async()=>{},loadMarket:async()=>{},loadTransfers:async()=>{}
};
vm.createContext(context);
vm.runInContext(section('  const contractLabels =','  function clubName(')+section('  function formNumber(', '  function tradeUI(')+section('  const clauseLabels =','  function iso(')+section('  function randomKey(','  function api(')+section('  async function loadAllTradeRows(','  function renderSignedClauses(')+section('  async function executeExtra(','  async function settleObligation(')+section('  async function loadPlayerProfile(','  function renderHistoryFinance(')+section('  function tradePayload(','  function renderTradeWorkbench(')+section('  function parseInstallments(','  async function submitClubNegotiation('),context);
function extras({assets=[],clauses=[],payer='buyer',type='PERMANENT',share='0'}={}) {
 const assetRows=assets.map(asset=>group(Object.fromEntries(Object.entries({player:asset.playerId,salary:asset.annualSalary,years:asset.contractYears,role:asset.squadRole}).map(([key,v])=>[key,value(v)]))));
 const clauseRows=clauses.map(clause=>group(Object.fromEntries(Object.entries({'clause-type':clause.type,amount:clause.amount,percentage:clause.percentage,condition:clause.conditionType,threshold:clause.threshold,'buyout-type':clause.buyoutType}).map(([key,v])=>[key,value(v)]))));
 const host=group({assets:{children:assetRows},clauses:{children:clauseRows},payer:value(payer),'salary-share':value(share)});host.tradeOffer={type,toClub:'buyer',fromClub:'seller',playerId:'target'};return host;
}
const asset={playerId:'asset',annualSalary:'1000000.00',contractYears:3,squadRole:'STARTER'};
function read(options) { return context.readTradeExtras(extras(options),{}); }
(async()=>{
 assert.equal(read({assets:[asset]}).exchangeAssets[0].playerId,'asset');
 state.rules.maxExchangePlayers=0;assert.equal(read({assets:[asset]}),null);state.rules.maxExchangePlayers=2;
 assert.equal(context.tradeLimit('maxClubRounds',{terms:{engineConfig:{maxClubRounds:5}}}),5);
 state.rules.maxInstallments=1;assert.equal(context.parseInstallments('1\n2',{}),null);assert.equal(context.parseInstallments('1',{}).length,1);state.rules.maxInstallments=4;
 assert.match(context.revisionDifference({stage:'CLUB',payloadJson:'{"fee":"100"}'},{stage:'CLUB',payloadJson:'{"fee":"200"}'}),/100.*200/);
 assert.equal(context.revisionDifference({stage:'CLUB'},{stage:'PLAYER_CONTRACT'}),'');
 assert.equal(context.tradePayload('malformed').type,undefined);
 assert.equal(read({assets:[asset],payer:'seller'}).cashPayerClub,'seller');
 assert.equal(read({payer:'seller'}),null);
 assert.equal(read({assets:[asset,asset]}),null);
 assert.equal(read({assets:[asset,{...asset,playerId:'b'},{...asset,playerId:'c'}]}),null);
 assert.equal(read({assets:[{...asset,playerId:'target'}]}),null);
 assert.equal(read({assets:[{...asset,annualSalary:'-1'}]}),null);
 assert.equal(read({assets:[{...asset,contractYears:6}]}),null);
 assert.equal(read({type:'LOAN',assets:[asset]}),null);
 assert.equal(read({type:'LOAN',share:'100.01'}),null);
 assert.equal(read({type:'LOAN',share:'40.25'}).borrowerSalarySharePercent,'40.25');
 assert.equal(read({clauses:[{type:'SELL_ON',percentage:'40.01'}]}),null);
 // 未选择条款类型的空行在提交时被忽略，不再误报转售分成等错误。
 assert.equal(read({clauses:[{type:''}]}).clauses.length,0);
 assert.equal(read({clauses:[{type:'SELL_ON',percentage:'20'},{type:''}]}).clauses.length,1);
 assert.equal(read({clauses:[{type:'BONUS',amount:'100',conditionType:'GOALS',threshold:'1.5'}]}),null);
 assert.equal(read({clauses:[{type:'BUYBACK',amount:'0'}]}),null);
 assert.equal(read({clauses:[{type:'FIRST_REFUSAL'},{type:'FIRST_REFUSAL'}]}),null);
 assert.equal(read({clauses:[{type:'BONUS',amount:'100',conditionType:'GOALS',threshold:'1'},{type:'BONUS',amount:'100',conditionType:'ASSISTS',threshold:'2'}]}).clauses.length,2);
 assert.equal(read({type:'LOAN',clauses:[{type:'BUYOUT',amount:'2000',buyoutType:'OPTIONAL'}]}).clauses[0].buyoutType,'OPTIONAL');
 assert.equal(context.canQuotePlayer({id:'p',owningClub:null,contractStatus:'UNKNOWN',availability:'PENDING_REVIEW'}),false);
 assert.equal(context.canQuotePlayer({id:'p',owningClub:null,contractStatus:'FREE_AGENT',availability:'FREE_AGENT'}),true);
 assert.equal(context.explicitFreeAgent({owningClub:'buyer',contractStatus:'FREE_AGENT',availability:'FREE_AGENT'}),false);
 assert.equal(context.explicitFreeAgent({owningClub:null,contractStatus:'FREE_AGENT',availability:'AVAILABLE'}),false);
 assert.equal(context.explicitFreeAgent({owningClub:null,contractStatus:'CONTRACTED',availability:'FREE_AGENT'}),false);
 assert.equal(context.canQuotePlayer({id:'p',owningClub:null,contractStatus:'FREE_AGENT',availability:'UNAVAILABLE'}),false);
 // Server pagination is fully consumed, including a final short page.
 let page=0;context.api=async()=>({data:page++===0?[1,2]:[3],meta:{total:3}});
 assert.deepEqual(Array.from(await context.loadAllTradeRows('/clauses',{actingClub:'buyer'})),[1,2,3]);assert.equal(page,2);
 // Buyout uses clause version, not loan version. No optimistic client ownership change.
 context.api=async(path,options)=>{requests.push({path,options});return {data:{}};};
 const button={disabled:false},loan={id:'loan',playerId:'p',buyoutAmount:'1000',version:99},clause={id:'clause',version:7,amount:'1000'};
 await context.executeExtra('buyout',loan,clause,button);
 assert.equal(requests.at(-1).path,'/scenarios/scene/extras/loans/loan/buyout');assert.equal(JSON.parse(requests.at(-1).options.body).expectedVersion,7);assert.equal(refreshed,1);
 // Retrying a failed financial command reuses its key and reports the real error.
 let firstKey;context.api=async(path,options)=>{requests.push({path,options});firstKey??=JSON.parse(options.body).idempotencyKey;throw new Error('INSUFFICIENT_BUDGET');};
 await context.executeExtra('clause-settle',{},clause,button);await context.executeExtra('clause-settle',{},clause,button);
 assert.equal(JSON.parse(requests.at(-1).options.body).idempotencyKey,firstKey);assert.equal(button.disabled,false);assert.equal(statuses.at(-1).text,'INSUFFICIENT_BUDGET');
 // A changed context while the confirmation is open must not send a mutation.
 const before=requests.length;context.app.confirm=async()=>{currentClub='other';return true;};await context.executeExtra('exercise',{},clause,button);assert.equal(requests.length,before);currentClub='buyer';
 // Profile editing is owner-only; release requires an explicit accepted confirmation.
 class Element {
   constructor(tag){this.tag=tag;this.children=[];this.dataset={};this.listeners={};this.value='';}
   get options(){return this.children.filter(node=>node.tag==='option');} get selectedOptions(){return this.options.filter(node=>node.selected);}
   append(...nodes){this.children.push(...nodes);} add(node){this.children.push(node);if(!this.value)this.value=node.value;}
   insertBefore(node,before){const index=this.children.indexOf(before);this.children.splice(index<0?this.children.length:index,0,node);}
   addEventListener(name,fn){this.listeners[name]=fn;} reset(){} removeAttribute(name){delete this[name];} setAttribute(name,v){this[name]=v;} remove(){this.removed=true;} replaceChildren(...nodes){this.children=[...nodes];this.textContent='';}
 }
 const walk=node=>[node,...(node.children||[]).flatMap(walk)];
 context.document={createElement:tag=>new Element(tag)};
 context.Option=function(label,id){const option=new Element('option');option.textContent=label;option.value=id;return option;};
 state.scenario.ownerId='owner';state.user={id:'reader'};
 const profile={contractStatus:'CONTRACTED',version:3,annualSalary:null,simulatedValue:null,releaseClauseAmount:null};
 let writes=[];context.api=async(path,options)=>{if(options){writes.push(JSON.parse(options.body));return {data:{...profile,...JSON.parse(options.body),version:4}};}return {data:profile};};
 let root=new Element('div');root.dataset.playerId='p';await context.loadPlayerProfile(root,{id:'p',name:'Player',owningClub:'seller'},{});assert.equal(walk(root).some(node=>node.tag==='form'),false);
 state.user={id:'owner'};root=new Element('div');root.dataset.playerId='p';const player={id:'p',name:'Player',owningClub:'seller'};await context.loadPlayerProfile(root,player,{});
 const form=walk(root).find(node=>node.tag==='form'),inputs=Object.fromEntries(walk(form).filter(node=>node.name).map(node=>[node.name,node]));
 inputs.contractStatus.value='FREE_AGENT';inputs.reason.value='Explicit simulation setup';context.app.confirm=async()=>false;
 await form.listeners.submit({preventDefault(){}});assert.equal(writes.length,0);
 context.app.confirm=async()=>true;await form.listeners.submit({preventDefault(){}});
 assert.equal(writes.length,1);assert.equal(writes[0].confirmSimulationOnly,true);assert.equal(writes[0].releaseToFreeAgency,true);assert.equal(writes[0].expectedVersion,3);assert.ok(writes[0].idempotencyKey);assert.equal(player.owningClub,null);
 // Local storage carries selection IDs only and is isolated by authenticated user.
 const storage=new Map();context.window.localStorage={getItem:key=>storage.get(key),setItem:(key,value)=>storage.set(key,value),removeItem:key=>storage.delete(key)};
 state.selectedOffer={id:'offer',status:'COMPLETED',fee:'999'};context.persistTradeSelection();
 assert.deepEqual(JSON.parse(storage.get('fc-trade-save-v2:owner')),{lineupId:'save'});
 state.user={id:'other'};assert.equal(context.readTradeSelection(),null);state.user={id:'owner'};
 storage.set('fc-trade-save-v2:owner','broken');assert.equal(context.readTradeSelection(),null);
 storage.set('fc-trade-save-v2:owner',JSON.stringify({lineupId:'save',scenarioId:'spoof',clubId:'spoof',offerId:'offer',status:'COMPLETED',cashBalance:999}));
 assert.deepEqual(JSON.parse(JSON.stringify(context.readTradeSelection())),{lineupId:'save'});
 // Restoring an ID requires a fresh server response in the current scenario and club.
 const rendered=[];context.renderTradeWorkbench=offer=>rendered.push(offer);
 context.api=async()=>({data:{id:'offer',scenarioId:'other-scene',fromClub:'seller',toClub:'buyer',status:'COMPLETED'}});
 await context.refreshSelectedOffer('offer');assert.equal(rendered.length,0);
 context.api=async()=>({data:{id:'offer',scenarioId:'scene',fromClub:'seller',toClub:'buyer',status:'DRAFT'}});
 await context.refreshSelectedOffer('offer');assert.equal(rendered.at(-1).status,'DRAFT');
 const restoredBefore=rendered.length;let resolveRestore;context.api=()=>new Promise(resolve=>{resolveRestore=resolve;});
 const restoring=context.refreshSelectedOffer('offer');state.offerSelectionSerial=(state.offerSelectionSerial||0)+1;
 resolveRestore({data:{id:'offer',scenarioId:'scene',fromClub:'seller',toClub:'buyer',status:'COMPLETED'}});await restoring;assert.equal(rendered.length,restoredBefore);
 // Event generation is once per offer, retries reuse the key, and no client money changes occur.
 const eventOffer={id:'event-offer',status:'COUNTERED',marketEvents:[]},eventButton={disabled:false};state.selectedOffer=eventOffer;state.finance={availableBudget:'500'};
 requests=[];context.api=async(path,options)=>{requests.push({path,options});throw new Error('NETWORK_FAILURE');};
 await context.generateMarketEvent(eventOffer,eventButton);await context.generateMarketEvent(eventOffer,eventButton);
 assert.equal(requests.length,2);assert.equal(JSON.parse(requests[0].options.body).idempotencyKey,JSON.parse(requests[1].options.body).idempotencyKey);assert.equal(eventButton.disabled,false);
 assert.equal(state.finance.availableBudget,'500');assert.equal(eventOffer.status,'COUNTERED');
 const eventBefore=requests.length;await context.generateMarketEvent({...eventOffer,marketEvents:[{id:'prior'}]},eventButton);await context.generateMarketEvent({...eventOffer,status:'COMPLETED'},eventButton);assert.equal(requests.length,eventBefore);
 let refreshCount=0;const realRefresh=context.refreshSelectedOffer;context.refreshSelectedOffer=async()=>{refreshCount++;};
 context.api=async()=>{currentClub='other';return {data:{simulation:{explanation:'server event'}}};};
 await context.generateMarketEvent(eventOffer,eventButton);assert.equal(refreshCount,0);currentClub='buyer';context.refreshSelectedOffer=realRefresh;
 // The signing card appears only for server-confirmed COMPLETED offers, and can close.
 context.clubName=id=>id;context.typeLabels={PERMANENT:'永久转会'};root=new Element('div');
 context.renderSigningCard(root,{id:'card',status:'READY_TO_SETTLE'});assert.equal(root.children.length,0);
 context.renderSigningCard(root,{id:'card',status:'COMPLETED',playerId:'p',toClub:'buyer',type:'PERMANENT',fee:'100'});assert.equal(root.children.length,1);
 const card=root.children[0];card.children.find(node=>node.tag==='button').listeners.click();assert.equal(card.removed,true);assert.equal(state.dismissedSigningCards.has('card'),true);
 context.renderSigningCard(root,{id:'card',status:'COMPLETED'});assert.equal(root.children.length,1);
 const navigation=[];state.context={lineupId:'bound-lineup'};context.app.navigate=(...args)=>navigation.push(args);
 context.CustomEvent=function(type,options){this.type=type;this.detail=options.detail;};context.window.dispatchEvent=event=>navigation.push(event);
 card.children.find(node=>node.tag==='a').listeners.click({preventDefault(){}});
 assert.deepEqual(Array.from(navigation[0]),['personal','workspace']);assert.equal(navigation[1].type,'fc:open-lineup');assert.equal(navigation[1].detail.lineupId,'bound-lineup');
 // Simulated profile filters are distinct from approved FC ranges; blank inputs stay blank.
 const profileFilters=new Element('div');context.mountSimulationProfileFilters(profileFilters);
 const marketNodes=new Map(walk(profileFilters).filter(node=>node.id).map(node=>[`#${node.id}`,node]));
 assert.equal(marketNodes.get('#trade-age-min').value,'');assert.equal(marketNodes.get('#trade-value-min').value,'');assert.equal(marketNodes.get('#trade-contract-status').selectedOptions.length,0);
 context.$=selector=>{if(!marketNodes.has(selector))marketNodes.set(selector,new Element(selector==='\u0023market-position'?'select':'input'));return marketNodes.get(selector);};
 context.els={marketKeyword:value(''),marketLeague:value(''),marketClub:value(''),marketOrigin:value(''),marketAttribute:value(''),marketStatus:{}};
 state.attributeRanges=[{code:'acceleration',min:70}];state.marketPageSize=25;
 vm.runInContext(section('  function query(','  function money(')+section('  function marketOptions(','  async function loadMarketDefinitions('),context);
 marketNodes.get('#trade-age-min').value='18';marketNodes.get('#trade-age-max').value='30';marketNodes.get('#trade-value-min').value='1000000';marketNodes.get('#trade-value-max').value='2000000';
 marketNodes.get('#trade-salary-min').value='50000';marketNodes.get('#trade-salary-max').value='100000';
 marketNodes.get('#trade-contract-status').options.filter(node=>['CONTRACTED','EXPIRING'].includes(node.value)).forEach(node=>node.selected=true);
 context.$('#trade-market-sort').value='salary:desc';
 let marketQuery=new URLSearchParams(context.marketOptions(2));
 assert.equal(marketQuery.get('ageMin'),'18');assert.equal(marketQuery.get('ageMax'),'30');assert.equal(marketQuery.get('simulatedValueMin'),'1000000');assert.equal(marketQuery.get('simulatedValueMax'),'2000000');
 assert.equal(marketQuery.get('salaryMin'),'50000');assert.equal(marketQuery.get('salaryMax'),'100000');assert.equal(marketQuery.get('contractStatus'),'CONTRACTED,EXPIRING');assert.equal(marketQuery.get('sortBy'),'salary');assert.equal(marketQuery.get('sortDirection'),'desc');assert.match(marketQuery.get('ranges'),/acceleration/);
 assert.equal(context.validMarketRanges(),true);marketNodes.get('#trade-age-min').value='31';assert.equal(context.validMarketRanges(),false);
 marketNodes.get('#trade-age-min').value='18.5';assert.equal(context.validMarketRanges(),false);marketNodes.get('#trade-age-min').value='18';
 marketNodes.get('#trade-salary-min').value='-1';assert.equal(context.validMarketRanges(),false);marketNodes.get('#trade-salary-min').value='50000';
 marketNodes.get('#trade-value-min').value='3000000';assert.equal(context.validMarketRanges(),false);
 context.renderRangeChips=()=>{};context.clearMarketFilters();marketQuery=new URLSearchParams(context.marketOptions(1));
 for(const key of ['ageMin','ageMax','simulatedValueMin','simulatedValueMax','salaryMin','salaryMax','contractStatus','ranges'])assert.equal(marketQuery.has(key),false,key);
 assert.equal(marketQuery.get('sortBy'),'name');assert.equal(state.attributeRanges.length,0);
 // Pending refreshes are independent of a simultaneous finance/context refresh;
 // only the latest pending request can write, and stale failures stay silent.
 const roots=new Map();context.$=selector=>{if(!roots.has(selector))roots.set(selector,{replaceChildren(){this.textContent='';}});return roots.get(selector);};
 context.renderSignedClauses=()=>{};context.renderPerformanceSimulator=()=>{};
 const pending=[];context.api=url=>new Promise((resolve,reject)=>pending.push({url,resolve,reject}));
 vm.runInContext(section('  async function loadObligations(','  async function loadAllTradeRows('),context);
 const old=context.loadObligations();state.tradeSerial++;const latest=context.loadObligations();
 pending.slice(4).forEach(item=>item.resolve({data:[],meta:{total:0}}));await latest;
 assert.equal(statuses.at(-1).text,'','successful list loading does not add a duplicate status strip');
 const count=statuses.length;pending[0].reject(new Error('stale failure'));pending.slice(1,4).forEach(item=>item.resolve({data:[],meta:{total:0}}));await old;assert.equal(statuses.length,count);
 // Exercise the actual command functions with delayed network/confirmation results.
 function raceHarness() {
   const pending=[],writes=[],feedback=[],renders=[],loads=[],nodes=new Map();let club='buyer',keySequence=0;
   const offer={id:'offer',scenarioId:'scene',version:4,fee:'100',status:'COUNTERED',fromClub:'seller',toClub:'buyer'};
   const raceState={selectedSave:{id:'save',saveManaged:true,contextId:'scene',actingClub:'buyer'},context:{lineupId:'save'},saveLoading:false,scenario:{id:'scene'},clubs:[{id:'buyer',canManage:true}],serial:1,selectedOffer:offer,offerSelectionSerial:1,commandKeys:new Map(),membershipSerial:0};
   const button={disabled:false},form={elements:Object.fromEntries(Object.entries({fee:'100',upfrontAmount:'100',installments:'',annualSalary:'100',contractYears:'3',squadRole:'STARTER',signingFee:'0',agentFee:'0'}).map(([key,val])=>[key,value(val)])),querySelector:()=>button,tradeExtrasHost:{}};
   const ui={offersStatus:new Element('p'),transferStatus:new Element('p'),transfers:new Element('tbody'),membershipHistory:new Element('div'),transferClub:value(''),transferType:value(''),transferPlayer:value('')};
   const crypto={randomUUID:()=>`command-${++keySequence}`};
   const sandbox={state:raceState,console,JSON,Math,Number,Map,Set,Date,URLSearchParams,window:{crypto},crypto,els:ui,
     selectedClubId:()=>club, $:selector=>{if(!nodes.has(selector))nodes.set(selector,new Element('p'));return nodes.get(selector);},
     app:{confirm:async()=>true,prompt:async()=>'reason',failureMessage:error=>error.message},
     showStatus:(root,text,error)=>feedback.push({root,text,error}),display:value=>String(value),money:value=>`GBP ${value}`,
     statusLabels:{COUNTERED:'对方还价',ACCEPTED:'已接受',COMPLETED:'已成交'},typeLabels:{PERMANENT:'永久转会'},
     readTradeExtras:()=>({}),parseInstallments:()=>[],
     FormData:class {constructor(form){this.form=form;}get(key){return this.form.elements[key].value;}},
     api:(path,options)=>new Promise((resolve,reject)=>{pending.push({resolve,reject});writes.push({path,options,body:options&&JSON.parse(options.body)});}),
     renderTradeWorkbench:latest=>{renders.push(latest);raceState.selectedOffer=latest;raceState.offerSelectionSerial++;},
     loadOffers:async()=>{loads.push('offers');},loadMarket:async()=>{loads.push('market');},loadTradeContext:async()=>{loads.push('context');},loadObligations:async()=>{loads.push('pending');},renderHistoryFinance:()=>{loads.push('finance');},
     playerName:id=>id,clubName:id=>id,timestamp:value=>String(value),cell:text=>{const node=new Element('td');node.textContent=text;return node;},
     document:{createElement:tag=>new Element(tag)},loadMembershipHistory:()=>{},editOffer:()=>{loads.push('edit');}
   };
   vm.createContext(sandbox);
   vm.runInContext(section('  function formNumber(','  const profileRangeFilters =')+section('  function randomKey(','  function api(')+section('  function tradeOperationContext(','  function showLoginState(')+section('  function query(','  function money(')+section('  async function submitClubNegotiation(','  function renderSavePicker(')+section('  function offerRowActions(','  async function loadOffers(')+section('  async function actOnOffer(','  async function advanceClock(')+section('  function renderWorkbenchFinance(','  function renderTradeFinance('),sandbox);
   return {ctx:sandbox,state:raceState,offer,button,pending,writes,feedback,renders,loads,ui,nodes,
     invoke:kind=>kind==='club'?sandbox.submitClubNegotiation({preventDefault(){},currentTarget:form},offer):kind==='player'?sandbox.submitPlayerContract({preventDefault(){},currentTarget:form},offer):kind==='settle'?sandbox.settleOffer(offer,button):sandbox.actOnOffer(offer,kind),
     change:kind=>{if(kind==='scene'){raceState.serial++;raceState.scenario={id:'other'};}else if(kind==='club')club='other';else if(kind==='lineup'){raceState.selectedSave={...raceState.selectedSave,id:'other-save'};raceState.context={lineupId:'other-save'};}else {raceState.offerSelectionSerial++;raceState.selectedOffer={id:kind==='offerRoundTrip'?'offer':'other'};}}
   };
 }
 for(const kind of ['club','player','settle','withdraw'])for(const changed of ['scene','club','lineup','offer','offerRoundTrip'])for(const outcome of ['success','failure']){
   const h=raceHarness(),running=h.invoke(kind);await new Promise(setImmediate);assert.equal(h.pending.length,1,kind);
   const feedbackBefore=h.feedback.length;h.change(changed);
   if(outcome==='success')h.pending[0].resolve({data:{...h.offer,status:'COMPLETED'}});else h.pending[0].reject(new Error('OLD_RESPONSE'));
   await running;assert.equal(h.renders.length,0,`${kind}/${changed}/${outcome}`);assert.equal(h.feedback.length,feedbackBefore);assert.equal(h.loads.length,0);
   assert.equal(h.writes[0].body.actingClub,'buyer');assert.equal(h.state.commandKeys.size,outcome==='success'?0:1);
 }
 for(const kind of ['settle','complete','reject','cancel'])for(const changed of ['scene','club','lineup','offer']){
   const h=raceHarness();let answer;const modal=()=>new Promise(resolve=>{answer=resolve;});h.ctx.app.confirm=modal;h.ctx.app.prompt=modal;
   const running=h.invoke(kind);h.change(changed);answer(kind==='reject'||kind==='cancel'?'reason':true);await running;
   assert.equal(h.writes.length,0,`modal ${kind}/${changed}`);assert.equal(h.feedback.length,0);assert.equal(h.state.commandKeys.size,0);
 }
 for(const kind of ['club','player','settle','withdraw','delete','reject']){
   const h=raceHarness();h.ctx.loadTransfers=async()=>{h.loads.push('transfers');};
   for(let attempt=0;attempt<2;attempt++){
     const running=h.invoke(kind);await new Promise(setImmediate);h.pending[attempt].reject(new Error('RETRYABLE'));await running;
     assert.equal(h.feedback.at(-1).text,'RETRYABLE');assert.equal(h.state.commandKeys.size,1);
   }
   assert.equal(h.writes[0].body.idempotencyKey,h.writes[1].body.idempotencyKey,kind);
   const finalTry=h.invoke(kind);await new Promise(setImmediate);h.pending[2].resolve({data:{...h.offer,status:'COMPLETED'}});await finalTry;assert.equal(h.state.commandKeys.size,0,kind);
 }
 {
   const h=raceHarness(),allowed=h.ctx.offerRowActions({...h.offer,allowedActions:['edit','delete','negotiate','contract','settle','submit','accept','complete','unknown']});
   assert.deepEqual(Array.from(allowed),['edit','delete']);await h.invoke('negotiate');assert.equal(h.writes.length,0);
   assert.ok(!source.includes('场景设置与管理'));assert.ok(!source.includes('function assignManager'));assert.ok(!source.includes('function saveInitialBudget'));
   const budget=h.ctx.$('#trade-workbench-aside .trade-current-budget');h.state.finance={initialized:true,availableBudget:'97485000'};h.ctx.renderWorkbenchFinance();assert.match(budget.textContent,/97485000/);
   h.state.finance.availableBudget='97000000';h.ctx.renderWorkbenchFinance();assert.match(budget.textContent,/97000000/);
   h.state.saveLoading=true;assert.equal(h.ctx.tradeOperationContext(h.offer,true),null);h.state.saveLoading=false;h.state.selectedSave.saveManaged=false;assert.equal(h.ctx.tradeOperationContext(h.offer,true),null);
 }
 {
   const h=raceHarness(),old=h.ctx.loadTransfers();h.ui.transferPlayer.value='new';const latest=h.ctx.loadTransfers();
   h.pending[1].resolve({data:{transfers:[{playerId:'new-player',fromClub:'seller',toClub:'buyer',type:'PERMANENT',completedAt:1,fee:'100'}]}});await latest;
   const text=h.feedback.at(-1).text,rows=h.ui.transfers.children.length;h.pending[0].reject(new Error('STALE_HISTORY'));await old;
   assert.equal(h.feedback.at(-1).text,text);assert.equal(h.ui.transfers.children.length,rows);assert.equal(text,'');assert.equal(rows,1,'the latest transfer is still rendered');
   const staleSuccess=h.ctx.loadTransfers();h.change('club');h.pending[2].resolve({data:{transfers:[]}});await staleSuccess;assert.equal(h.ui.transfers.children.length,rows);
   const staleScene=h.ctx.loadTransfers();h.change('scene');h.pending[3].reject(new Error('OLD_SCENE'));await staleScene;assert.notEqual(h.feedback.at(-1).text,'OLD_SCENE');
   const currentFailure=h.ctx.loadTransfers();h.pending[4].reject(new Error('CURRENT_HISTORY'));await currentFailure;assert.equal(h.feedback.at(-1).text,'CURRENT_HISTORY');
 }
 // A personal SIMULATION lineup enters through the real scenario/context/binding functions.
 function lineupHarness() {
   const sceneList=[{id:'scene-a',name:'A',simulationClock:1},{id:'scene-b',name:'B',simulationClock:1}];
   const ownLineups=[{id:'lineup-a',saveManaged:true,contextType:'SIMULATION',contextId:'scene-a',actingClub:'club-a',name:'A',formation:'4-2-3-1'},{id:'lineup-a2',saveManaged:true,contextType:'SIMULATION',contextId:'scene-a',actingClub:'club-a',name:'A2',formation:'4-2-3-1'},{id:'lineup-b',saveManaged:true,contextType:'SIMULATION',contextId:'scene-b',actingClub:'club-b',name:'B',formation:'4-2-3-1'}];
   const entryState={user:{id:'owner'},serial:0,tradeSerial:0,saves:[],selectedSave:null,saveLoading:false,scenario:null,clubs:[],playerCandidates:new Map(),playerNames:new Map(),clubNames:new Map(),commandKeys:new Map(),membershipSerial:0,selectedOffer:null};
   const calls=[],pending=[],feedback=[],tabs=[],saved=[],serverContexts=new Map(),nodes=new Map();let hold=null,lineupReads=0;
   const node=selector=>{if(!nodes.has(selector))nodes.set(selector,new Element(selector==='#trade-lineup'?'select':'div'));return nodes.get(selector);};
   const ui={};for(const name of ['scenarioSelect','offerPlayer','targetClub','shortlistClub','actingClub'])ui[name]=new Element('select');for(const name of ['scenarioStatus','marketStatus','offersStatus','marketRows','offerRows','transfers','shortlistPlayer','shortlistContent','membershipHistory','clockTime','clockStatus','clockPreview','marketKeyword','marketClub','offerForm'])ui[name]=new Element('div');
   const h={state:entryState,calls,pending,feedback,tabs,saved,ui,lineups:ownLineups,canManage:true};
   const sandbox={state:entryState,els:ui,Map,Set,Number,Math,JSON,console,URLSearchParams,
     CustomEvent:function(type,options){this.type=type;this.detail=options.detail;},window:{dispatchEvent(){}},
     selectedClubId:()=>entryState.selectedSave?.saveManaged===true?entryState.selectedSave.actingClub:'',currentScenarioPath:()=>`/scenarios/${entryState.scenario.id}`,
     $:node,array:data=>Array.isArray(data)?data:[],app:{failureMessage:error=>error.message},
     showStatus:(root,text,error)=>{root.textContent=text;feedback.push({text,error});},
     document:{createElement:tag=>new Element(tag)},Option:function(label,id){const option=new Element('option');option.value=id;option.textContent=label;return option;},
     api:(path,options)=>{
       const call={path,options,body:options&&JSON.parse(options.body)};calls.push(call);
       const respond=()=>{
         if(path==='/me/lineup-saves'){lineupReads++;return {data:h.lineupProvider?h.lineupProvider(lineupReads):h.lineups};}
         if(path==='/scenarios')return {data:sceneList};
         const match=path.match(/^\/scenarios\/([^/?]+)(?:\/([^?]+))?/);assert.ok(match,path);const [,scene,route]=match,club=`club-${scene.slice(-1)}`;
         if(!route)return {data:sceneList.find(item=>item.id===scene)};
         if(route==='clubs')return {data:[{id:club,name:club,canManage:h.canManage}]};
         if(route==='clock')return {data:{}};if(route==='rules')return {data:{maxClubRounds:3,maxContractRounds:2,maxExchangePlayers:2,maxInstallments:4}};
         const acting=new URLSearchParams(path.split('?')[1]).get('actingClub'),key=`${scene}|${options?call.body.actingClub:acting}`;
         if(route==='context'){
           const previous=serverContexts.get(key)||{selected:false,version:0};
           if(options){if(Number(call.body.expectedVersion||0)!==previous.version)throw new Error('VERSION_CONFLICT');const updated={selected:true,lineupId:call.body.lineupId,version:previous.version+1};serverContexts.set(key,updated);return {data:updated};}
           return {data:previous};
         }
         if(route==='finance')return {data:{initialized:true,availableBudget:'100'}};if(route==='roster')return {data:[],meta:{total:0}};
         throw new Error(`Unexpected route ${path}`);
       };
       if(hold&&hold(call)){hold=null;return new Promise((resolve,reject)=>pending.push({call,complete(){try{resolve(respond());}catch(error){reject(error);}},reject}));}
       try{return Promise.resolve(respond());}catch(error){return Promise.reject(error);}
     },
     renderClubs:()=>{ui.actingClub.replaceChildren();ui.actingClub.value='';entryState.clubs.filter(club=>club.canManage).forEach(club=>ui.actingClub.add({tag:'option',value:club.id}));},
     renderTradeWorkbench:offer=>{entryState.selectedOffer=offer;entryState.offerSelectionSerial=(entryState.offerSelectionSerial||0)+1;},
     renderTradeFinance(){},renderTradeRoster(){},renderScenarioSummary(){},renderHistoryFinance(){},resetDraftExtras(){},refreshOfferButton(){},invalidateDirectories(){},syncTradeDesk(){},
     loadScenarioNames:async()=>{},loadMarketDefinitions:async()=>{},loadMarket:async()=>{},loadOffers:async()=>{},loadTransfers:async()=>{},loadShortlist:async()=>{},restoreSelectedOffer:async()=>{},
     persistTradeSelection:()=>saved.push({lineupId:entryState.selectedSave&&entryState.selectedSave.id}),showSimTab:tab=>tabs.push(tab)
   };
   vm.createContext(sandbox);
   vm.runInContext(section('  function query(','  function money(')+section('  function cancelTradeEntry(','  function showLoginState(')+section('  async function loadTradeContext(','  function showPlayerDetail(')+section('  function renderSavePicker(','  async function loadScenarioNames('),sandbox);
   h.ctx=sandbox;h.hold=predicate=>{hold=predicate;};h.detail=which=>({scenarioId:`scene-${which}`,clubId:`club-${which}`,lineupId:`lineup-${which}`});return h;
 }
 {
   const h=lineupHarness();assert.equal(await h.ctx.openTradeLineup(h.detail('b')),true);assert.equal(h.state.context.lineupId,'lineup-b');assert.equal(h.ui.actingClub.value,'club-b');assert.equal(h.tabs.at(-1),'market');
   const binding=h.calls.find(call=>call.options);assert.equal(binding.path,'/scenarios/scene-b/context');assert.equal(binding.body.lineupId,'lineup-b');assert.equal(binding.body.actingClub,'club-b');assert.equal(binding.body.expectedVersion,0);
 }
 for(const altered of [{lineupId:'absent'},{lineupId:''},{lineupId:42}]){
   const h=lineupHarness();assert.equal(await h.ctx.openTradeLineup({...h.detail('a'),...altered}),false);assert.equal(h.calls.some(call=>call.options),false);assert.equal(h.feedback.at(-1).error,true);
 }
 for(const altered of [{scenarioId:'scene-b'},{clubId:'club-b'}]){
   const h=lineupHarness();assert.equal(await h.ctx.openTradeLineup({...h.detail('a'),...altered}),true);
   const binding=h.calls.find(call=>call.options);assert.equal(binding.path,'/scenarios/scene-a/context');assert.equal(binding.body.actingClub,'club-a');assert.equal(binding.body.lineupId,'lineup-a');
 }
 {
   const h=lineupHarness();h.state.user=null;assert.equal(await h.ctx.openTradeLineup(h.detail('a')),false);assert.equal(h.calls.length,0);
   h.state.user={id:'owner'};h.canManage=false;assert.equal(await h.ctx.openTradeLineup(h.detail('a')),false);assert.equal(h.calls.some(call=>call.options),false);assert.match(h.feedback.at(-1).text,/操作权限|无法读取/);
 }
 {
   const h=lineupHarness();h.lineupProvider=()=>[];assert.equal(await h.ctx.openTradeLineup(h.detail('a')),false);assert.equal(h.calls.some(call=>call.options),false);assert.match(h.feedback.at(-1).text,/不可访问/);
 }
 for(const phase of ['lineups','scenario','binding']){
   const h=lineupHarness();h.hold(call=>phase==='lineups'?call.path==='/me/lineup-saves':phase==='scenario'?call.path==='/scenarios/scene-a':Boolean(call.options));
   const older=h.ctx.openTradeLineup(h.detail('a'));await new Promise(setImmediate);assert.equal(h.pending.length,1,phase);
   assert.equal(await h.ctx.openTradeLineup(h.detail('b')),true);const feedbackBefore=h.feedback.length;h.pending[0].complete();assert.equal(await older,false);
   assert.equal(h.state.scenario.id,'scene-b',phase);assert.equal(h.ui.actingClub.value,'club-b');assert.equal(h.state.context.lineupId,'lineup-b');assert.equal(h.feedback.length,feedbackBefore);assert.equal(h.tabs.at(-1),'market');
 }
 for(const changed of ['user','clear-save','another-save']){
   const h=lineupHarness();h.hold(call=>call.path==='/me/lineup-saves');const older=h.ctx.openTradeLineup(h.detail('a'));await new Promise(setImmediate);
   if(changed==='user')h.state.user={id:'someone-else'};else if(changed==='clear-save')await h.ctx.loadLineupSaves('');else await h.ctx.loadLineupSaves('lineup-b');
   const feedbackBefore=h.feedback.length;h.pending[0].complete();assert.equal(await older,false);assert.equal(h.calls.filter(call=>call.options).length,changed==='another-save'?1:0);assert.equal(h.feedback.length,feedbackBefore);
 }
 {
   const h=lineupHarness();h.hold(call=>Boolean(call.options));const older=h.ctx.openTradeLineup(h.detail('a'));await new Promise(setImmediate);
   assert.equal(await h.ctx.loadLineupSaves('lineup-a2'),true);const feedbackBefore=h.feedback.length;
   h.pending[0].complete();assert.equal(await older,false);assert.equal(h.state.context.lineupId,'lineup-a2');assert.equal(h.feedback.length,feedbackBefore);
 }
 console.log('PASS: trade/filter/financial races, managed save gates, personal-save validation, server binding and overlapping save/user/selection races');
})().catch(error=>{console.error(error);process.exitCode=1;});
