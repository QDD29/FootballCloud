(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.fcAbilityChart=api;})(typeof window==='object'?window:this,function(){
 'use strict';
 function model({axes,series}){const valid=value=>typeof value==='number'&&Number.isFinite(value)&&value>=0&&value<=100?value:null;return {axes,series:series.map(s=>{const values=axes.map(a=>valid(s.values?.[a.code]));return {label:s.label,values,closed:values.length>=3&&values.every(v=>v!==null)};})};}
 function render(host,input){host.replaceChildren();const data=model(input),wrap=document.createElement('div');wrap.className='ability-chart';
  const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');svg.setAttribute('viewBox','0 0 400 300');svg.setAttribute('role','img');svg.setAttribute('aria-label','原始能力雷达图，数值详见下表');
  const point=(index,value)=>{const angle=index*2*Math.PI/data.axes.length-Math.PI/2;return [200+Math.cos(angle)*105*value/100,140+Math.sin(angle)*105*value/100];};
  function shape(tag,attrs,text){const n=document.createElementNS(svg.namespaceURI,tag);Object.entries(attrs).forEach(([k,v])=>n.setAttribute(k,v));if(text!==undefined)n.textContent=text;svg.append(n);return n;}
  if(data.axes.length>=3){[25,50,75,100].forEach(value=>shape('polygon',{points:data.axes.map((_,i)=>point(i,value).join(',')).join(' '),class:'ability-grid'}));data.axes.forEach((axis,i)=>{const p=point(i,100),label=point(i,122);shape('line',{x1:200,y1:140,x2:p[0],y2:p[1],class:'ability-grid'});shape('text',{x:label[0],y:label[1],'text-anchor':'middle','dominant-baseline':'middle'},axis.label);});
   data.series.forEach((s,index)=>{const attrs={class:'ability-series ability-series-'+index};if(s.closed)shape('polygon',{...attrs,points:s.values.map((v,i)=>point(i,v).join(',')).join(' ')});else{for(let i=0;i<s.values.length-1;i++)if(s.values[i]!==null&&s.values[i+1]!==null){const a=point(i,s.values[i]),b=point(i+1,s.values[i+1]);shape('line',{...attrs,x1:a[0],y1:a[1],x2:b[0],y2:b[1]});}}
    s.values.forEach((v,i)=>{if(v!==null){const p=point(i,v);shape('circle',{...attrs,cx:p[0],cy:p[1],r:3});}});
   });wrap.append(svg);
  }
  const legend=document.createElement('p');legend.className='ability-legend';legend.textContent=data.series.map((s,i)=>`${i?'虚线':'实线'}：${s.label}`).join('　');if(input.showLegend!==false)wrap.append(legend);
  const table=document.createElement('table');table.className='data-table ability-values';const header=document.createElement('tr');['原始属性',...data.series.map(s=>s.label)].forEach(text=>{const th=document.createElement('th');th.textContent=text;header.append(th);});const head=document.createElement('thead');head.append(header);table.append(head);const body=document.createElement('tbody');data.axes.forEach((a,i)=>{const row=document.createElement('tr');[a.label,...data.series.map(s=>s.values[i]===null?'未知':String(s.values[i]))].forEach(text=>{const cell=document.createElement('td');cell.textContent=text;row.append(cell);});body.append(row);});table.append(body);if(input.showTable!==false)wrap.append(table);host.append(wrap);
 }
 return {model,render};
});
