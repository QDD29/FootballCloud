(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.fcAbilityChart=api;})(typeof window==='object'?window:this,function(){
 'use strict';
 function model({axes,series,focusRange=false,trainingScale=false}){
  const valid=value=>typeof value==='number'&&Number.isFinite(value)&&value>=0&&value<=100?value:null;
  const rows=series.map(s=>{const values=axes.map(a=>valid(s.values?.[a.code]));return {label:s.label,values,closed:values.length>=3&&values.every(v=>v!==null)};});
  const values=rows.reduce((all,s)=>all.concat(s.values.filter(v=>v!==null)),[]);let min=0,max=100;
  // One shared linear scale for every axis and both series; no invented gains or axis offsets.
  if(focusRange&&trainingScale&&values.length){
   const low=Math.floor(Math.min(...values)),high=Math.ceil(Math.max(...values));
   const span=Math.min(100,Math.max(6,Math.ceil((high-low+2)/2)*2));
   min=Math.max(0,Math.min(100-span,Math.floor((low+high-span)/2)));
   max=min+span;
  }else if(focusRange&&values.length){min=Math.max(0,Math.floor((Math.min(...values)-2)/5)*5);max=Math.min(100,Math.ceil((Math.max(...values)+2)/5)*5);if(max-min<10){min=Math.max(0,max-10);max=Math.min(100,min+10);}}
  return {axes,series:rows,min,max};
 }
 function render(host,input){host.replaceChildren();const focused=input.comparison&&input.scaleMode!=='full';const data=model({...input,focusRange:focused}),wrap=document.createElement('div');wrap.className='ability-chart'+(input.comparison?' ability-chart-comparison':'');
  if(input.comparison){
   const controls=document.createElement('div');controls.className='ability-scale-controls';controls.setAttribute('role','group');controls.setAttribute('aria-label','雷达图量程');
   [['focus','差异对比'],['full','完整量程 0–100']].forEach(([mode,label])=>{const button=document.createElement('button');button.type='button';button.className='quiet-button';button.textContent=label;button.setAttribute('aria-pressed',String((mode==='focus')===Boolean(focused)));button.addEventListener('click',()=>{render(host,{...input,scaleMode:mode});host.querySelector(`[data-scale-mode="${mode}"]`).focus({preventScroll:true});});button.dataset.scaleMode=mode;controls.append(button);});wrap.append(controls);
   const note=document.createElement('p');note.className='ability-scale-note';note.textContent=data.min===0&&data.max===100?'完整量程 0–100 · 中心为 0':`局部量程 ${data.min}–${data.max}，中心代表 ${data.min}。`;wrap.append(note);
  }
  const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');svg.setAttribute('viewBox','0 0 400 300');svg.setAttribute('role','img');svg.setAttribute('aria-label',`能力雷达图，量程${data.min}至${data.max}，中心代表${data.min}，数值详见下方`);svg.setAttribute('data-scale-min',data.min);svg.setAttribute('data-scale-max',data.max);
  const centerY=input.comparison?155:140,outerRadius=input.comparison?120:105;
  const point=(index,value)=>{const angle=index*2*Math.PI/data.axes.length-Math.PI/2,radius=outerRadius*(value-data.min)/(data.max-data.min);return [200+Math.cos(angle)*radius,centerY+Math.sin(angle)*radius];};
  function shape(tag,attrs,text){const n=document.createElementNS(svg.namespaceURI,tag);Object.entries(attrs).forEach(([k,v])=>n.setAttribute(k,v));if(text!==undefined)n.textContent=text;svg.append(n);return n;}
  if(data.axes.length>=3){
   const rings=input.trainingScale&&focused?(data.max-data.min<=6?6:4):4;
   Array.from({length:rings},(_,i)=>(i+1)/rings).forEach(fraction=>{const value=data.min+(data.max-data.min)*fraction;shape('polygon',{points:data.axes.map((_,i)=>point(i,value).join(',')).join(' '),class:'ability-grid'});if(input.comparison)shape('text',{x:208,y:point(0,value)[1]+4,class:'ability-tick'},String(Number(value.toFixed(2))));});if(input.comparison)shape('text',{x:208,y:centerY+13,class:'ability-tick'},String(data.min));data.axes.forEach((axis,i)=>{const p=point(i,data.max),label=point(i,data.max+(data.max-data.min)*.22);shape('line',{x1:200,y1:centerY,x2:p[0],y2:p[1],class:'ability-grid'});shape('text',{x:label[0],y:label[1],'text-anchor':'middle','dominant-baseline':'middle'},axis.label);});
   data.series.forEach((s,index)=>{const attrs={class:'ability-series ability-series-'+index};if(s.closed)shape('polygon',{...attrs,points:s.values.map((v,i)=>point(i,v).join(',')).join(' ')});else{for(let i=0;i<s.values.length-1;i++)if(s.values[i]!==null&&s.values[i+1]!==null){const a=point(i,s.values[i]),b=point(i+1,s.values[i+1]);shape('line',{...attrs,x1:a[0],y1:a[1],x2:b[0],y2:b[1]});}}
    s.values.forEach((v,i)=>{if(v!==null){const p=point(i,v);if(input.comparison&&index===1)shape('rect',{class:'ability-point-expected',x:p[0]-3.5,y:p[1]-3.5,width:7,height:7,rx:1});else shape('circle',{...attrs,cx:p[0],cy:p[1],r:3});}});
   });wrap.append(svg);
  }
  const legend=document.createElement('p');legend.className='ability-legend';data.series.forEach((s,i)=>{const key=document.createElement('span');key.className='ability-key ability-key-'+i;key.textContent=(i&&!input.comparison?'　':'')+`${i?'虚线'+(input.comparison?' / 方点':''):'实线'+(input.comparison?' / 圆点':'')}：${s.label}`;legend.append(key);});if(input.showLegend!==false)wrap.append(legend);
  if(input.comparison&&data.series.length>=2){const gains=document.createElement('div');gains.className='ability-gains';data.axes.forEach((axis,i)=>{const card=document.createElement('div');card.className='ability-gain';const label=document.createElement('span');label.textContent=axis.label;const values=document.createElement('strong');const before=data.series[0].values[i],after=data.series[1].values[i];values.textContent=before===null||after===null?'暂无可比较数值':`${before} → ${after}`;card.append(label,values);if(before!==null&&after!==null){const change=document.createElement('b');const gain=Number((after-before).toFixed(4));change.className='ability-gain-change'+(gain===0?' unchanged':'');change.textContent=`${gain>=0?'+':''}${gain}`;change.setAttribute('aria-label',`本次训练预计变化${gain>=0?'增加':'减少'}${Math.abs(gain)}点`);card.append(change);}gains.append(card);});wrap.append(gains);}
  const table=document.createElement('table');table.className='data-table ability-values';const header=document.createElement('tr');['原始属性',...data.series.map(s=>s.label)].forEach(text=>{const th=document.createElement('th');th.textContent=text;header.append(th);});const head=document.createElement('thead');head.append(header);table.append(head);const body=document.createElement('tbody');data.axes.forEach((a,i)=>{const row=document.createElement('tr');[a.label,...data.series.map(s=>s.values[i]===null?'—':String(s.values[i]))].forEach(text=>{const cell=document.createElement('td');cell.textContent=text;row.append(cell);});body.append(row);});table.append(body);if(input.showTable!==false)wrap.append(table);host.append(wrap);
 }
 return {model,render};
});
