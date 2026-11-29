const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
class Node {
 constructor(tag='div'){this.tagName=tag;this.children=[];this.dataset={};this.attributes={};this.listeners={};this.hidden=false;this.className='';this.textContent='';}
 append(...nodes){nodes.forEach(n=>{n.remove();n.parentNode=this;this.children.push(n);});}
 prepend(n){n.remove();n.parentNode=this;this.children.unshift(n);}
 remove(){if(this.parentNode)this.parentNode.children.splice(this.parentNode.children.indexOf(this),1);}
 before(n){n.remove();n.parentNode=this.parentNode;this.parentNode.children.splice(this.parentNode.children.indexOf(this),0,n);}
 setAttribute(k,v){this.attributes[k]=String(v);}
 addEventListener(k,f){this.listeners[k]=f;}
 replaceChildren(...nodes){this.children.forEach(n=>n.parentNode=null);this.children=[];this.textContent='';this.append(...nodes);}
 showModal(){this.open=true;} close(){this.open=false;}
}
const window={};vm.runInNewContext(fs.readFileSync(require('node:path').join(__dirname,'../football-portal/src/main/webapp/assets/market-workspace.js'),'utf8'),{window,document:{createElement:t=>new Node(t)}});
const host=new Node(),content=new Node(),tabs=new Node(),context=new Node(),budget=new Node();
const sections=['desk','offers','detail','pending','history','structure','select'].map(view=>{const n=new Node();n.dataset.simSection=view;content.append(n);return n;});host.append(context,tabs,content);context.append(budget);
const routes=[],departures=[];
const app=window.fcMarketWorkspace.create({host,content,tabs,context,budget,open:v=>routes.push(v),leave:v=>departures.push(v)});
assert.equal(app.current(),'hub','fresh entry starts at the market home');
for(const view of ['offers','pending','history']){app.show(view);assert.equal(context.hidden,true,'list pages omit the budget and save controls');}
app.show('hub');assert.equal(context.hidden,false,'market home retains the save selector');
assert.ok(sections.every(n=>n.hidden),'no task screen leaks into the home');
assert.equal(tabs.hidden,true,'old persistent tabs are replaced by a single entrance');
const start=app.buttons.find(b=>b.dataset.marketTarget==='select'),structure=app.buttons.find(b=>b.dataset.marketTarget==='structure');
assert.ok(start&&structure,'hub exposes both the squad screen and the trading entry');
app.setReady(false);structure.listeners.click();assert.equal(routes.length,0,'loading a save blocks entering an old context');
app.setReady(true);app.buttons[0].listeners.click();assert.equal(routes.at(-1),'structure','the squad screen is the first entry');
app.show('structure');assert.equal(context.hidden,false,'squad structure keeps the save selector');
assert.equal(sections.find(n=>n.dataset.simSection==='structure').hidden,false,'squad structure renders as its own screen');
start.listeners.click();assert.equal(routes.at(-1),'select','start trading begins with player selection');
app.show('desk');const token=app.version();assert.equal(sections[0].hidden,false);
app.show('hub');assert.equal(app.isCurrent(token),false,'a late response cannot navigate back into a task after returning home');
assert.equal(sections[0].hidden,true);
app.show('detail');assert.equal(sections[2].hidden,false);assert.equal(sections[1].hidden,true,'quote detail and list are separate screens');
app.back.listeners.click();assert.equal(routes.at(-1),'offers');
app.show('market');assert.equal(app.current(),'hub','legacy entry aliases lead to the home');
app.setFinance({initialized:true,availableBudget:0});assert.match(app.balance.textContent,/0/,'zero budget is kept');
app.setFinance(null);assert.equal(app.balance.textContent,'预算未就绪','previous save budget is not retained while loading');
app.dialog.showModal();app.show('history');assert.equal(app.dialog.open,false,'route changes close old financial details');
assert.ok(departures.includes('hub'));
console.log('PASS: unified market entry, context loading, independent tasks, late-navigation tokens, finance and back routes');

const fee=new Node('input'),upfront=new Node('input'),installments=new Node('textarea');fee.value='100.00';upfront.value='100';installments.value='';
window.fcMarketWorkspace.trackFullPayment({elements:{fee,upfrontAmount:upfront,installments}});
fee.value='150';fee.listeners.input();assert.equal(upfront.value,'150','full payment follows total fee without a second input');
upfront.value='80';fee.value='160';fee.listeners.input();assert.equal(upfront.value,'80','explicit partial payment is retained');
upfront.value='160';installments.value='20';fee.value='180';fee.listeners.input();assert.equal(upfront.value,'160','an installment schedule is never silently rewritten');
const payment=new Node('details');payment.open=false;
window.fcMarketWorkspace.revealInvalidFields(payment);
payment.listeners.invalid();assert.equal(payment.open,true,'invalid payment fields are revealed before browser focus');

app.show('select');
const history=window.fcMarketWorkspace.createTableDialog(host,'归属历史',['日期','归属球队','效力球队','变动']);
const first=history.open('球员甲');const second=history.open('球员乙');
assert.equal(history.render(first,[['旧数据']]),false,'late player data cannot replace the newer player');
assert.equal(history.render(second,[['2026','球队甲','球队乙','租借']]),true);
assert.match(history.caption.textContent,/球员乙/);
assert.equal(history.body.children[0].tagName,'table','history contains one data table');
history.close();assert.equal(history.render(second,[['迟到']]),false,'a closed history cannot reopen on a late response');
assert.equal(app.current(),'select','history dialogs leave the underlying page unchanged');
