(() => {
 'use strict';
 const node=(tag,cls,text)=>{const n=document.createElement(tag);n.className=cls||'';if(text!==undefined)n.textContent=text;return n;};
 const button=(text,cls,action)=>{const n=node('button',cls,text);n.type='button';n.addEventListener('click',action);return n;};
 function create(adapter){
  const {host,content,tabs,context,budget}=adapter;
  let view='hub',revision=0,ready=false;
  host.className+=' market-unified';tabs.hidden=true;
  const frame=node('header','market-task-heading'),title=node('h1','','模拟市场');
  const home=button('返回市场首页','quiet-button',()=>adapter.open('hub'));
  const back=button('返回我的谈判','quiet-button',()=>adapter.open('offers'));
  frame.append(home,title,back);context.before(frame);
  const hub=node('section','market-hub');hub.dataset.simSection='hub';
  const intro=node('div','market-hub-intro'),words=node('div');
  words.append(node('h2','','为你的球队，谈下一笔好交易。'),node('p','','选择球员、商谈合同，让每一笔预算都有去处。'));
  const art=node('img','market-hub-art');art.src='assets/artwork/football-workspace-tactics.png';art.alt='';art.width=art.height=180;intro.append(words,art);
  const grid=node('div','market-hub-grid');
  const choices=[['select','发起交易','挑选球员，制定报价'],['offers','我的谈判','继续报价与合同协商'],['pending','待办结算','处理到期付款与租借'],['history','转会记录','查看成交与财务流水']];
  const buttons=choices.map(([target,label,description])=>{
   const b=button('','market-hub-entry',()=>{if(ready)adapter.open(target);});b.dataset.marketTarget=target;
   const icon=node('span','market-hub-icon');icon.setAttribute('aria-hidden','true');
   const text=node('span','market-hub-entry-text');text.append(node('strong','',label),node('span','',description));
   const arrow=node('span','market-hub-arrow','↗');arrow.setAttribute('aria-hidden','true');b.append(icon,text,arrow);grid.append(b);return b;
  });hub.append(intro,grid);content.append(hub);
  const wallet=node('div','market-wallet'),amount=node('div');
  const balance=node('strong','','预算未就绪');amount.append(node('span','','可用预算'),balance);
  const dialog=node('dialog','market-finance-dialog');dialog.setAttribute('aria-label','存档财务明细');
  const heading=node('div','market-dialog-heading');heading.append(node('h2','','财务明细'),button('关闭','quiet-button',()=>dialog.close()));dialog.append(heading,budget);host.append(dialog);
  wallet.append(amount,button('财务明细','quiet-button',()=>dialog.showModal()));context.append(wallet);
  const titles={hub:'模拟市场',select:'挑选交易球员',desk:'制定报价',offers:'我的谈判',detail:'交易详情',pending:'待办结算',history:'转会记录'};
  function show(next){
   next=next==='market'?'hub':next;if(!Object.prototype.hasOwnProperty.call(titles,next))next='hub';
   revision++;view=next;adapter.leave?.(next);if(dialog.open)dialog.close();
   content.dataset.activeTab=next;host.dataset.marketPage=next;
   [...content.children].forEach(section=>{if(section.dataset.simSection)section.hidden=section.dataset.simSection!==next;});
   home.hidden=next==='hub';back.hidden=next!=='detail';title.textContent=titles[next];
   return revision;
  }
  function setReady(value){ready=Boolean(value);buttons.forEach(b=>b.disabled=!ready);}
  function setFinance(finance){balance.textContent=finance?.initialized&&finance.availableBudget!==null&&finance.availableBudget!==undefined?'GBP '+Number(finance.availableBudget).toLocaleString('zh-CN',{minimumFractionDigits:2,maximumFractionDigits:2}):'预算未就绪';}
  show('hub');setReady(false);
  return {show,setReady,setFinance,current:()=>view,version:()=>revision,isCurrent:token=>token===revision,buttons,back,balance,dialog};
 }
 function trackFullPayment(form){
  const {fee,upfrontAmount,installments}=form.elements;let previous=fee.value;
  fee.addEventListener('input',()=>{
   if(previous.trim()!==''&&Number.isFinite(Number(previous))&&upfrontAmount.value.trim()!==''&&!installments.value.trim()&&Number(upfrontAmount.value)===Number(previous))upfrontAmount.value=fee.value;
   previous=fee.value;
  });
 }
 function revealInvalidFields(details){details.addEventListener('invalid',()=>{details.open=true;},true);}
 window.fcMarketWorkspace=Object.freeze({create,trackFullPayment,revealInvalidFields});
})();
