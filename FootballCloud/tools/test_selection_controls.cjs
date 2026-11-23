'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
class Element {
  constructor(tag) { this.tagName=tag; this.children=[]; this.listeners={}; this.attributes={}; this.value=''; this.disabled=false; this.open=false; }
  append(...children) { this.children.push(...children); }
  replaceChildren(...children) { this.children=children; }
  setAttribute(key,value) { this.attributes[key]=String(value); }
  addEventListener(type,fn) { (this.listeners[type] ||= []).push(fn); }
  dispatchEvent(event) { for(const fn of this.listeners[event.type]||[])fn(event); }
  showModal() { this.open=true; }
  close() { this.open=false; this.dispatchEvent({type:'close'}); }
  focus() { this.focused=true; }
  fire(type) { this.dispatchEvent({type}); }
}
const window={},document={body:new Element("body"),createElement:tag=>new Element(tag)};
const file=require('node:path').join(__dirname,'../football-portal/src/main/webapp/assets/selection-controls.js');
// Missing the shipped controller must fail the feature assertion, not a module-loader error.
if(fs.existsSync(file))vm.runInNewContext(fs.readFileSync(file,'utf8'),{window,document,Event:class{constructor(type){this.type=type;}}});
assert.ok(window.fcSelectionControls,'button and player selection controller is available');
const select=new Element('select'),host=new Element('div');select.value='SHORT';let changes=0;
select.addEventListener('change',()=>changes++);
const group=window.fcSelectionControls.group({host,select,choices:[['SHORT','1 天'],['MEDIUM','3 天'],['LONG','7 天']]});
host.children[1].fire('click');assert.equal(select.value,'MEDIUM');assert.equal(changes,1);
assert.equal(host.children[1].attributes['aria-pressed'],'true');
select.disabled=true;group.sync();host.children[2].fire('click');assert.equal(select.value,'MEDIUM');assert.equal(changes,1);
select.disabled=false;select.value='LONG';group.sync();assert.equal(host.children[2].attributes['aria-pressed'],'true');
const players=new Element('select'),pickerHost=new Element('div');let selected=0;
players.children=Array.from({length:15},(_,i)=>({value:'p'+i,textContent:i===14?'长姓名球员 · 门将':'球员 '+i}));players.value='p0';players.addEventListener('change',()=>selected++);
const picker=window.fcSelectionControls.player({host:pickerHost,select:players,pageSize:12});
assert.ok(document.body.children.includes(picker.dialog),'player dialog mounts directly on body');
assert.equal(picker.trigger.textContent,'更换球员','the change action is its own button');
picker.trigger.fire('click');assert.equal(picker.dialog.open,true);assert.equal(picker.list.children.length,12);
picker.next.fire('click');assert.equal(picker.list.children.length,3);
picker.search.value='长姓名';picker.search.fire('input');assert.equal(picker.list.children.length,1);
picker.list.children[0].fire('click');assert.equal(players.value,'p14');assert.equal(selected,1);assert.equal(picker.dialog.open,false);
players.disabled=true;picker.sync();assert.equal(picker.trigger.disabled,true);
players.disabled=false;picker.sync();picker.trigger.fire('click');picker.close();assert.equal(picker.dialog.open,false);
console.log('PASS selection buttons, disabled state, searchable player paging and canonical selection');
