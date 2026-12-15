'use strict';
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const model=require('../football-portal/src/main/webapp/assets/analytics-model.js');
const source=fs.readFileSync(path.join(__dirname,'../football-portal/src/main/webapp/assets/analytics.js'),'utf8');
const metrics=[{code:'expectedGoals',label:'预期进球',source:'FPL',per90:true},{code:'expectedAssists',label:'预期助攻',source:'FPL',per90:true},{code:'goals',label:'进球',source:'FPL',per90:true},{code:'minutes',label:'分钟',source:'FPL',per90:false}];
const gameMetrics=[{code:'acceleration',label:'加速',source:'FC26',per90:false},{code:'finishing',label:'终结',source:'FC26',per90:false},{code:'stamina',label:'耐力',source:'FC26',per90:false},{code:'reactions',label:'反应',source:'FC26',per90:false},{code:'gkreflexes',label:'反应',source:'FC26',per90:false}];
const points=[{id:'REAL:PL:PLAYER:a',name:'Álvaro Alpha',position:'MID',teamIds:['t'],teamNames:['Club'],x:0,y:0,z:10,percentileX:0,percentileY:25,minutes:1200},{id:'REAL:PL:PLAYER:b',name:'Beta',position:'FWD',teamIds:['t'],teamNames:['Club'],x:0,y:0,z:20,minutes:1000},{id:'REAL:PL:PLAYER:c',name:'Charlie',position:'GKP',teamIds:['t'],teamNames:['Club'],x:3,y:4,z:30,minutes:1100}];
const cfg={domain:'REAL',seasonId:'season-a',snapshotId:'',x:'expectedGoals',y:'expectedAssists',z:'goals',valueMode:'total',minMinutes:'900',dimension:'2d',projection:'xy'};
// Numeric zero remains data; null, empty text, NaN and infinity never become zero.
assert.equal(model.finite(0),0);for(const value of [null,undefined,'',NaN,Infinity,'0'])assert.equal(model.finite(value),null);
assert.equal(model.points({points:[...points,{id:'missing',name:'Missing',x:null,y:0}]},'2d').valid.length,3);
assert.throws(()=>model.points({points:[points[0],points[0]]},'2d'),/重复/);
assert.deepEqual(model.coordinates(points,'3d','xy'),{x:[0,0,3],y:[0,0,4],z:[10,20,30]});
assert.deepEqual(model.coordinates(points,'2d','xz'),{x:[0,0,3],y:[10,20,30]});
assert.deepEqual(model.coordinates(points,'2d','yz'),{x:[0,0,4],y:[10,20,30]});
assert.equal(model.overlapping(points,points[0],'2d','xy').length,2);assert.equal(model.overlapping(points,points[0],'3d','xy').length,1);
assert.equal(model.matches(points[0],'ALPHA alvaro'),true);assert.equal(model.matches(points[0],'Beta'),false);
assert.equal(model.median([null,0,0,3]),0);assert.equal(model.page('2',21,20),2);for(const input of ['0','3','1.5','1e0',''])assert.equal(model.page(input,21,20),null);
assert.equal(model.sorted([{...points[0],x:null},points[1]],'x','desc')[1].x,null);
assert.throws(()=>model.validate({...cfg,y:'expectedGoals'},metrics),/不同/);assert.throws(()=>model.validate({...cfg,x:'minutes',valueMode:'per90'},metrics),/不支持/);for(const value of ['NaN','1.5','-1'])assert.throws(()=>model.validate({...cfg,minMinutes:value},metrics));
assert.throws(()=>model.validate({...cfg,minMinutes:'20001'},metrics),/20000/);
const gate=model.createGate(),old=gate.begin('season-a'),latest=gate.begin('season-b');assert.equal(gate.accepts(old),false);assert.equal(gate.accepts(latest),true);gate.invalidate();assert.equal(gate.accepts(latest),false);
let locks=[];for(const point of points)locks=model.toggleLock(locks,point,cfg);assert.equal(locks.length,3);assert.throws(()=>model.toggleLock(locks,{id:'four',name:'Four'},cfg),/最多/);locks=model.toggleLock(locks,points[0],cfg);assert.equal(locks.length,2);
assert.equal(model.fingerprint({...cfg,search:'one'},'r'),model.fingerprint({...cfg,search:'two'},'r'));assert.notEqual(model.fingerprint(cfg,'r1'),model.fingerprint(cfg,'r2'));

class Element {
 constructor(tag,registry){this.tagName=tag;this.registry=registry;this.children=[];this.listeners={};this.handlers={};this.attributes={};this.style={};this.dataset={};this._text='';this._value='';this.classList={toggle(){},add(){}};}
 set id(value){this._id=value;this.registry.set(value,this);}get id(){return this._id;}
 set textContent(value){this._text=String(value);this.children=[];}get textContent(){return this._text+this.children.map(node=>node.textContent).join('');}
 querySelector(selector){return this.children.find(c=>c.tagName===selector)||null;}
 get firstChild(){return this.children[0]||null;}get options(){return this.children;}
 set value(value){this._value=String(value);}get value(){return this._value;}
 append(...children){for(const child of children){this.children.push(child);if(this.tagName==='select'&&this.children.length===1)this.value=child.value;}}
 add(option){this.append(option);}replaceChildren(...children){this.children=[];this._text='';this._value='';this.append(...children);}
 setAttribute(name,value){this.attributes[name]=String(value);}addEventListener(name,listener){(this.listeners[name]||=[]).push(listener);}
 dispatch(name,event={}){for(const listener of this.listeners[name]||[])listener(event);}
 on(name,handler){this.handlers[name]=handler;}removeAllListeners(name){delete this.handlers[name];}
 showModal(){this.open=true;}close(){this.open=false;this.dispatch('close');}
}
const tick=()=>new Promise(resolve=>setImmediate(resolve));
async function until(predicate,label){for(let i=0;i<60;i++){if(predicate())return;await tick();}throw new Error('Timed out: '+label);}
function setup(preferences){
 const registry=new Map(),events={},requests=[],pending=[],plots=[],storage=new Map();let release={releaseId:'release-1',realPublicationId:'real-v1',gameSnapshotId:'game-v1'};
 const document={createElement:tag=>new Element(tag,registry),getElementById:id=>registry.get(id),documentElement:new Element('html',registry)};
 const root=new Element('div',registry);root.id='analytics-root';
 const Plotly={react:async(chart,data,layout,config)=>{assert.equal(config.scrollZoom,false);assert.equal(config.doubleClick,false);if(layout.scene)assert.equal(layout.scene.dragmode,'orbit','3D scene supports mouse orbit by default');chart.data=data;chart.layout=layout;plots.push({data,layout});},purge(chart){chart.data=null;chart.handlers={};},relayout:async(chart,patch)=>{chart.relayoutPatch=patch;},Plots:{resize(){}}};
 const window={fcAnalyticsModel:model,Plotly,fcApp:{getRelease:()=>release,positionLabel:value=>value,failureMessage:error=>error.message,navigate(){},request:async url=>{
   requests.push(url);const parsed=new URL(url,'http://local');let data;
   if(parsed.pathname==='/competitions')data=[{id:'REAL:PL:COMP:PL',name:'Premier League'}];
   else if(parsed.pathname==='/seasons')data=[{id:'season-a',name:'Season A'},{id:'season-b',name:'Season B'}];
   else if(parsed.pathname==='/teams')data=[{id:'t',name:'Club'}];
   else if(parsed.pathname==='/game/snapshots')data=[{snapshotId:'game-v1',gameDate:'2026-05-25'},{snapshotId:'game-v2',gameDate:'2026-06-01'}];
   else if(parsed.pathname==='/game/teams')data=[{gameTeamId:'GAME:FC26:TEAM:t',name:'Game club'}];
   else if(parsed.pathname==='/analytics/metrics')data={metrics:parsed.searchParams.get('domain')==='GAME'?gameMetrics:metrics};
   else if(parsed.pathname==='/analytics/players')return new Promise((resolve,reject)=>pending.push({url,resolve,reject}));
   else throw new Error('Unexpected URL '+url);
   return {data};
 }},addEventListener(name,listener){(events[name]||=[]).push(listener);},dispatchEvent(event){for(const listener of events[event.type]||[])listener(event);}};
 if(preferences)storage.set('football-cloud.analytics.v1',JSON.stringify(preferences));
 const context={window,document,localStorage:{getItem:k=>storage.get(k)||null,setItem:(k,v)=>storage.set(k,v)},location:{hash:''},URLSearchParams,Intl,console,setTimeout,clearTimeout,
   requestAnimationFrame:fn=>{fn();return 1;},cancelAnimationFrame(){},getComputedStyle:()=>({getPropertyValue:()=>''}),MutationObserver:class{observe(){}disconnect(){}},
   CustomEvent:class{constructor(type,init){this.type=type;this.detail=init.detail;}},Option:function(label,value){const option=new Element('option',registry);option.textContent=label;option.value=value;return option;}};
 vm.createContext(context);vm.runInContext(fs.readFileSync(path.join(__dirname,'../football-portal/src/main/webapp/assets/coach-formatter.js'),'utf8'),context);vm.runInContext(source,context);
 const emit=(name,detail)=>window.dispatchEvent({type:name,detail});
 function all(node=root){return [node,...node.children.flatMap(child=>all(child))];}
 return {registry,requests,pending,plots,root,emit,all,release:value=>{release=value;},Plotly};
}
const response=(name='Álvaro Alpha')=>({data:{domain:'REAL',version:'real-v1',metrics,points:points.map((point,index)=>index?point:{...point,name}),excluded:[{id:'REAL:PL:PLAYER:d',name:'Under limit',reason:'BELOW_MIN_MINUTES'}],representativeIds:[points[0].id,points[1].id],summary:{eligible:3,total:4,valid:3}}});
(async()=>{
 // Migrate the old implicit threshold once; preserve explicit choices saved by the new UI.
 for(const [preferences,expected] of [[{REAL:{minMinutes:'900'}},'1'],[{REAL:{minMinutes:'300'}},'300'],[{preferencesVersion:2,REAL:{minMinutes:'900'}},'900']]){
   const migrated=setup(preferences);migrated.emit('fc:navigate',{view:'analytics'});await until(()=>migrated.pending.length===1,'preferences request');
   assert.equal(new URL(migrated.pending[0].url,'http://local').searchParams.get('minMinutes'),expected);
   const empty=response();empty.data.points=[];migrated.pending[0].resolve(empty);await until(()=>migrated.root.textContent.includes('分钟下限'),'explain minute exclusion');
 }
 const t=setup();assert.equal(t.requests.length,0,'inactive analysis performs no requests');t.emit('fc:navigate',{view:'analytics'});await until(()=>t.pending.length===1,'initial request');
 assert.equal(new URL(t.pending[0].url,'http://local').searchParams.get('minMinutes'),'1','early-season players must not all be excluded by a 900-minute default');
 assert.ok(t.requests.every(url=>new URL(url,'http://local').searchParams.get('releaseId')==='release-1'));
 t.pending[0].resolve(response());await until(()=>t.plots.length===1,'initial plot');const chart=t.registry.get('analysis-plot');
 assert.deepEqual(Array.from(chart.data[0].x),[0,0,3]);assert.deepEqual(Array.from(chart.data[0].y),[0,0,4]);assert.equal(chart.data[0].type,'scatter');
 // Search changes highlights without issuing a new request or altering coordinates/cohort.
 const beforeSearch=t.requests.length,search=t.registry.get('analysis-search');search.value='ALPHA';search.dispatch('input');await new Promise(resolve=>setTimeout(resolve,160));await until(()=>t.plots.length>=2,'search render');assert.equal(t.requests.length,beforeSearch);assert.deepEqual(Array.from(chart.data[0].x),[0,0,3]);
 const visibleLabels=chart.data.flatMap(trace=>Array.from(trace.text).filter(Boolean));assert.equal(visibleLabels.filter(name=>name==='Álvaro Alpha').length,1,'highlighting a representative must not duplicate its label');
 // Exact overlaps can be inspected individually; percentile zero remains visible.
 chart.handlers.plotly_click({points:[{customdata:points[0].id}]});await tick();assert.ok(t.root.textContent.includes('相同坐标 2 人'));assert.ok(t.root.textContent.includes('0%'));
 assert.equal(t.all().some(n=>n.tagName==='button'&&['框选','套索','清除选择'].includes(n.textContent)),false,'obsolete selection controls are removed');
 assert.equal(chart.handlers.plotly_selected,undefined,'dragging no longer selects or filters the player list');
 assert.ok(t.root.textContent.includes('球员列表 · 3'));
 const detail=t.all().find(n=>n.tagName==='dialog'&&n.attributes['aria-label']==='球员分析详情');
 assert.ok(detail?.open,'point details open as a modal isolated from the table');
 t.all().find(n=>n.tagName==='button'&&n.textContent==='关闭详情').dispatch('click');assert.equal(detail.open,false);
 chart.handlers.plotly_click({points:[{customdata:points[0].id}]});assert.equal(detail.open,true);
 detail.dispatch('cancel',{preventDefault(){}});assert.equal(detail.open,false,'Escape dismisses details');
 // The 3D view and projection use original z values, never jitter.
 t.all().find(node=>node.tagName==='button'&&node.textContent==='三维').dispatch('click');await until(()=>t.pending.length===2,'3d request');assert.equal(new URL(t.pending[1].url,'http://local').searchParams.get('z'),'goals');t.pending[1].resolve(response());await until(()=>chart.data&&chart.data[0].type==='scatter3d','3d plot');assert.deepEqual(Array.from(chart.data[0].z),[10,20,30]);const pan=t.all().find(n=>n.tagName==='button'&&n.textContent==='平移');assert.equal(pan.disabled,false);pan.dispatch('click');assert.equal(chart.relayoutPatch['scene.dragmode'],'pan');t.all().find(n=>n.tagName==='button'&&n.textContent==='旋转').dispatch('click');assert.equal(chart.relayoutPatch['scene.dragmode'],'orbit');
 t.all().find(node=>node.tagName==='button'&&node.textContent==='XZ').dispatch('click');await until(()=>t.pending.length===3,'xz request');t.pending[2].resolve(response());await until(()=>chart.data&&chart.data[0].type==='scatter','xz plot');assert.deepEqual(Array.from(chart.data[0].y),[10,20,30]);
 // A context switch excludes late success and errors from the old season.
 const context=t.registry.get('analysis-context');context.value='season-a';context.dispatch('change');await until(()=>t.pending.length===4,'old season request');context.value='season-b';context.dispatch('change');await until(()=>t.pending.length===5,'new season request');t.pending[4].resolve(response('Current season'));await until(()=>chart.data&&chart.data[0].hovertext[0].includes('Current season'),'new season plot');t.pending[3].reject(new Error('obsolete season'));await tick();assert.equal(t.root.textContent.includes('obsolete season'),false);
 // Opening an excluded player reports the actual reason rather than inserting a synthetic point.
 t.emit('fc:analysis-focus',{domain:'REAL',id:'REAL:PL:PLAYER:d',name:'Under limit',seasonId:'season-b'});await until(()=>t.pending.length===6,'focus request');t.pending[5].resolve(response());await until(()=>t.root.textContent.includes('Under limit：低于出场分钟下限'),'excluded focus');assert.deepEqual(Array.from(chart.data[0].x),[0,0,3]);
 // Failed WebGL must show an explicit fallback and preserve the 2D data.
 const originalReact=t.Plotly.react;t.Plotly.react=async(chart,data,layout,config)=>{if(data[0].type==='scatter3d')throw new Error('WebGL unavailable');return originalReact(chart,data,layout,config);};
 t.all().find(node=>node.tagName==='button'&&node.textContent==='三维').dispatch('click');await until(()=>t.pending.length===7,'webgl request');t.pending[6].resolve(response());await until(()=>t.root.textContent.includes('已切换二维')&&chart.data&&chart.data[0].type==='scatter','webgl fallback');
 chart.handlers.plotly_click({points:[{customdata:points[0].id}]});assert.equal(detail.open,true);
 t.emit('fc:navigate',{view:'real'});assert.equal(chart.data,null,'navigation purges plot resources');assert.equal(detail.open,false,'navigation closes the modal so the next page stays usable');
 // FC switches retain independent filters and every 2D/3D ability axis spans 0..100.
 {
   const game=setup();game.emit('fc:navigate',{view:'analytics'});await until(()=>game.pending.length===1,'real before game');
   game.all().find(node=>node.tagName==='button'&&node.textContent==='FC 26 能力').dispatch('click');await until(()=>game.pending.length===2,'game metadata');
   const initial=new URL(game.pending[1].url,'http://local');assert.equal(initial.searchParams.get('domain'),'GAME');assert.equal(initial.searchParams.get('minMinutes'),'0');assert.equal(initial.searchParams.get('x'),'acceleration');assert.equal(game.registry.get('analysis-mode'),undefined);
   const gameResponse=version=>({data:{domain:'GAME',version,metrics:gameMetrics,points:[{id:'GAME:FC26:PLAYER:a',name:'Game player',teamIds:[],teamNames:[],x:0,y:70,z:90}],excluded:[],representativeIds:['GAME:FC26:PLAYER:a'],summary:{eligible:1,total:1,valid:1}}});
   game.pending[1].resolve(gameResponse('game-v1'));await until(()=>game.plots.length===1,'game plot');const gameChart=game.registry.get('analysis-plot');assert.deepEqual(Array.from(gameChart.layout.xaxis.range),[0,100]);assert.deepEqual(Array.from(gameChart.layout.yaxis.range),[0,100]);
   const options=game.registry.get('analysis-x').options.map(option=>option.textContent);assert.ok(options.includes('反应'));assert.ok(options.includes('门将反应'));assert.notEqual(game.registry.get('analysis-x').options.find(option=>option.value==='reactions').textContent,game.registry.get('analysis-x').options.find(option=>option.value==='gkreflexes').textContent);
   const context=game.registry.get('analysis-context');context.value='game-v2';context.dispatch('change');await until(()=>game.pending.length===3,'new snapshot');game.pending[2].resolve(gameResponse('game-v2'));await until(()=>game.plots.length>=2,'new snapshot plot');game.pending[0].resolve(response('Stale real'));await tick();assert.equal(gameChart.data[0].hovertext[0].includes('Stale real'),false);
   game.all().find(node=>node.tagName==='button'&&node.textContent==='三维').dispatch('click');await until(()=>game.pending.length===4,'game 3d');game.pending[3].resolve(gameResponse('game-v2'));await until(()=>gameChart.data&&gameChart.data[0].type==='scatter3d','game 3d plot');for(const axis of ['xaxis','yaxis','zaxis'])assert.deepEqual(Array.from(gameChart.layout.scene[axis].range),[0,100]);
   const count=game.requests.length;game.all().find(node=>node.tagName==='button'&&node.textContent==='锁定').dispatch('click');assert.equal(game.requests.length,count);assert.ok(game.root.textContent.includes('已锁定'));
 }
 // A publish switch cannot revive the old release even when its request finishes last.
 {
   const release=setup();release.emit('fc:navigate',{view:'analytics'});await until(()=>release.pending.length===1,'old release');release.release({releaseId:'release-2',realPublicationId:'real-v2',gameSnapshotId:'game-v1'});release.emit('fc:release',{releaseId:'release-2'});await until(()=>release.pending.length===2,'new release');assert.equal(new URL(release.pending[1].url,'http://local').searchParams.get('releaseId'),'release-2');const current=response('New release');current.data.version='real-v2';release.pending[1].resolve(current);await until(()=>release.plots.length===1,'release render');release.pending[0].resolve(response('Old release'));await tick();assert.ok(release.registry.get('analysis-plot').data[0].hovertext[0].includes('New release'));
 }
 console.log('PASS: analytics projections, modal details and dismissal/navigation, removed selection, locks, filters, release/season gates and WebGL fallback');
})().catch(error=>{console.error(error);process.exitCode=1;});
