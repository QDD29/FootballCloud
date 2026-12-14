(() => {
 'use strict';
 const node=(tag,cls,text)=>{const n=document.createElement(tag);n.className=cls||'';if(text!==undefined)n.textContent=text;return n;};
 const button=(text,cls,action)=>{const n=node('button',cls,text);n.type='button';n.addEventListener('click',action);return n;};
 function createTableDialog(host,title,columns){
  const dialog=node('dialog','market-data-dialog'),heading=node('header','market-dialog-heading'),caption=node('h2','',title),body=node('div','market-data-body');let revision=0;
  dialog.setAttribute('aria-label',title);
  function close(){revision++;if(dialog.open)dialog.close();}
  heading.append(caption,button('关闭','quiet-button',close));dialog.append(heading,body);document.body.append(dialog);
  dialog.addEventListener('cancel',event=>{event.preventDefault();close();});
  const current=token=>dialog.open&&token===revision;
  return {dialog,caption,body,close,open(name){const token=++revision;caption.textContent=name||title;body.replaceChildren(node('p','','加载中…'));if(!dialog.open)dialog.showModal();return token;},
   render(token,rows){if(!current(token))return false;body.replaceChildren();if(!rows.length){body.append(node('p','','暂无记录'));return true;}
    const table=node('table','data-table'),head=node('thead'),header=node('tr');columns.forEach(value=>header.append(node('th','',value)));head.append(header);table.append(head);const tbody=node('tbody');
    rows.forEach(values=>{const row=node('tr');columns.forEach((_,i)=>row.append(node('td','',values[i]??'—')));tbody.append(row);});table.append(tbody);body.append(table);return true;},
   fail(token,message){if(current(token))body.replaceChildren(node('p','error',message));}};
 }
 function create(adapter){
  const {host,content,tabs,context,budget}=adapter;
  let view='hub',revision=0,ready=false;
  host.className+=' market-unified';tabs.hidden=true;
  const frame=node('header','market-task-heading'),title=node('h1','','引援评估');
  const home=button('返回引援评估','quiet-button',()=>adapter.open('hub'));
  const back=button('返回目标跟进','quiet-button',()=>adapter.open('offers'));
  const saveName=node('span','market-save-name');frame.append(home,title,saveName,back);context.before(frame);
  const membership=createTableDialog(host,'归属历史',['日期','归属球队','效力球队','变动']);
  const ledger=createTableDialog(host,'财务流水',['日期','项目','金额']);
  const performance=createTableDialog(host,'表现事件',[]);
  const hub=node('section','market-hub');hub.dataset.simSection='hub';
  const intro=node('div','market-hub-intro'),words=node('div');
  words.append(node('h2','','引援决策室'));
  const art=node('img','market-hub-art');art.src='assets/artwork/tactical-board.png';art.alt='';art.width=480;art.height=250;intro.append(words,art);
  const grid=node('div','market-hub-grid');
  const choices=[['select','引援提案','研判球员特点，拟定引援条件'],['offers','目标跟进','查看目标进展与薪资协商'],['pending','预算审计','核对到期付款与租借承诺'],['history','阵容变动记录','追踪合同与人员归属变化'],['structure','阵容结构','查看年龄、合同与位置深度']];
  const buttons=choices.map(([target,label,description])=>{
   const b=button('','market-hub-entry',()=>{if(ready)adapter.open(target);});b.dataset.marketTarget=target;
   const icon=node('span','market-hub-icon');icon.setAttribute('aria-hidden','true');
   const text=node('span','market-hub-entry-text');text.append(node('strong','',label),node('small','',description));
   const arrow=node('span','market-hub-arrow','↗');arrow.setAttribute('aria-hidden','true');b.append(icon,text,arrow);grid.append(b);return b;
  });hub.append(intro,grid);content.append(hub);
  const wallet=node('div','market-wallet'),amount=node('div');
  const balance=node('strong','','预算未就绪');amount.append(node('span','','可用预算'),balance);
  const dialog=node('dialog','market-finance-dialog');dialog.setAttribute('aria-label','备战方案财务明细');
  const heading=node('div','market-dialog-heading');heading.append(node('h2','','财务明细'),button('关闭','quiet-button',()=>dialog.close()));dialog.append(heading,budget);document.body.append(dialog);
  wallet.append(amount,button('财务明细','quiet-button',()=>dialog.showModal()));context.append(wallet);
  const titles={structure:'阵容结构',hub:'引援评估',select:'筛选引援目标',desk:'引援提案',offers:'目标跟进',detail:'提案详情',pending:'预算审计',history:'阵容变动记录'};
  function show(next){
   next=next==='market'?'hub':next;if(!Object.prototype.hasOwnProperty.call(titles,next))next='hub';
   revision++;view=next;adapter.leave?.(next);if(dialog.open)dialog.close();membership.close();ledger.close();performance.close();
   content.scrollTop=0;
   content.dataset.activeTab=next;host.dataset.marketPage=next;
   [...content.children].forEach(section=>{if(section.dataset.simSection)section.hidden=section.dataset.simSection!==next;});
   const list=['offers','pending','history'].includes(next);context.hidden=list;saveName.hidden=!['offers','pending','history','structure'].includes(next);
   home.hidden=next==='hub';back.hidden=next!=='detail';title.textContent=titles[next];
   return revision;
  }
  function setReady(value){ready=Boolean(value);buttons.forEach(b=>b.disabled=!ready);}
  function setFinance(finance){balance.textContent=finance?.initialized&&finance.availableBudget!==null&&finance.availableBudget!==undefined?'GBP '+Number(finance.availableBudget).toLocaleString('zh-CN',{minimumFractionDigits:2,maximumFractionDigits:2}):'预算未就绪';}
  show('hub');setReady(false);
  return {show,setReady,setFinance,setSaveName:name=>{saveName.textContent=name||'';},membership,ledger,performance,current:()=>view,version:()=>revision,isCurrent:token=>token===revision,buttons,back,balance,dialog};
 }
 function trackFullPayment(form){
  const {fee,upfrontAmount,installments}=form.elements;let previous=fee.value;
  fee.addEventListener('input',()=>{
   if(previous.trim()!==''&&Number.isFinite(Number(previous))&&upfrontAmount.value.trim()!==''&&!installments.value.trim()&&Number(upfrontAmount.value)===Number(previous))upfrontAmount.value=fee.value;
   previous=fee.value;
  });
 }
 function revealInvalidFields(details){details.addEventListener('invalid',()=>{details.open=true;},true);}
 window.fcMarketWorkspace=Object.freeze({create,trackFullPayment,revealInvalidFields,createTableDialog});
})();
