/* Small Markdown read view. Model text never enters an HTML parser. */
(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.fcChatMarkdown=api;})(typeof window==='object'?window:this,function(){
 'use strict';
 function render(host,value,doc=document){
  const text=String(value==null?'':value).slice(0,16000).replace(/\r\n?/g,'\n'),lines=text.split('\n');host.replaceChildren();
  const node=(tag,text)=>{const n=doc.createElement(tag);if(text!==undefined)n.textContent=text;return n;};
  function inline(target,text,depth=0){
   if(depth>4){target.append(node('span',text));return;}
   const tokens=/\\[\\`*_{}\[\]()#+.!>|~-]|`[^`\n]+`|\*\*[^*\n]+\*\*|__[^_\n]+__|~~[^~\n]+~~|\*[^*\n]+\*|_[^_\n]+_|!?\[[^\]\n]+\]\([^\s)]+\)/g;let last=0,match;
   while((match=tokens.exec(text))){if(match.index>last)target.append(node('span',text.slice(last,match.index)));const token=match[0];let element,content;
    if(token[0]==='\\'){element=node('span',token.slice(1));}
    else if(token[0]==='`'){element=node('code',token.slice(1,-1));}
    else if(token[0]==='['||token.startsWith('![')){const link=/^!?\[([^\]]+)\]\((.+)\)$/.exec(token);let safe=false;try{safe=['https:','http:'].includes(new URL(link[2]).protocol);}catch(_){}element=node(safe?'a':'span');if(safe){element.setAttribute('href',link[2]);element.setAttribute('target','_blank');element.setAttribute('rel','noopener noreferrer');}inline(element,link[1],depth+1);}
    else {const size=/^(\*\*|__|~~)/.test(token)?2:1;content=token.slice(size,-size);const wordUnderscore=token[0]==='_'&&(/[\p{L}\p{N}]/u.test(text[match.index-1]||'')||/[\p{L}\p{N}]/u.test(text[match.index+token.length]||''));if(content.trim()!==content||wordUnderscore){element=node('span',token);}else{element=node(size===1?'em':token.startsWith('~~')?'s':'strong');inline(element,content,depth+1);}}
    target.append(element);last=tokens.lastIndex;
   }if(last<text.length)target.append(node('span',text.slice(last)));
  }
  const cells=line=>line.trim().replace(/^\|/,'').replace(/\|$/,'').split('|').map(s=>s.trim());
  const tableDivider=line=>line.includes('|')&&cells(line).every(c=>/^:?-{3,}:?$/.test(c));
  const listItem=line=>/^(\s*)([-+*]|\d{1,4}[.)])\s+(.+)$/.exec(line);
  let i=0;
  while(i<lines.length){const line=lines[i];if(!line.trim()){i++;continue;}
   const fence=/^\s{0,3}(`{3,}|~{3,})[^`]*$/.exec(line);
   if(fence){const pre=node('pre'),code=node('code'),body=[];i++;while(i<lines.length&&!new RegExp('^\\s{0,3}'+fence[1][0]+'{'+fence[1].length+',}\\s*$').test(lines[i]))body.push(lines[i++]);if(i<lines.length)i++;code.textContent=body.join('\n');pre.append(code);host.append(pre);continue;}
   if(i+1<lines.length&&line.includes('|')&&tableDivider(lines[i+1])){const wrap=node('div'),table=node('table'),head=node('thead'),tr=node('tr'),body=node('tbody');wrap.className='chat-markdown-table';const headers=cells(line);headers.forEach(c=>{const cell=node('th');inline(cell,c);tr.append(cell);});head.append(tr);i+=2;while(i<lines.length&&lines[i].trim()&&lines[i].includes('|')){const row=node('tr'),values=cells(lines[i++]);headers.forEach((_,index)=>{const cell=node('td');inline(cell,values[index]||'');row.append(cell);});body.append(row);}table.append(head,body);wrap.append(table);host.append(wrap);continue;}
   const heading=/^\s{0,3}#{1,6}\s+(.+?)\s*#*\s*$/.exec(line);if(heading){const h=node('h4');inline(h,heading[1]);host.append(h);i++;continue;}
   if(/^\s{0,3}([-*_])(?:\s*\1){2,}\s*$/.test(line)){host.append(node('hr'));i++;continue;}
   if(/^\s*>\s?/.test(line)){const quote=node('blockquote');while(i<lines.length&&/^\s*>/.test(lines[i])){const p=node('p');inline(p,lines[i++].replace(/^\s*>\s?/,''));quote.append(p);}host.append(quote);continue;}
   const first=listItem(line);if(first){const stack=[];while(i<lines.length){const item=listItem(lines[i]);if(!item)break;const indent=Math.min(item[1].replace(/\t/g,'  ').length,12),type=/\d/.test(item[2][0])?'ol':'ul';while(stack.length&&stack[stack.length-1].indent>indent)stack.pop();let level=stack[stack.length-1];if(!level||level.indent!==indent||level.type!==type){if(level&&level.indent===indent){stack.pop();level=stack[stack.length-1];}const list=node(type);if(type==='ol')list.setAttribute('start',String(parseInt(item[2],10)));(level&&level.last?level.last:host).append(list);level={list,indent,type,last:null};stack.push(level);}const li=node('li');inline(li,item[3]);level.list.append(li);level.last=li;i++;}continue;}
   const p=node('p');inline(p,line);i++;while(i<lines.length&&lines[i].trim()&&!/^\s*(?:#{1,6}\s|>|`{3,}|~{3,})/.test(lines[i])&&!listItem(lines[i])&&!(i+1<lines.length&&tableDivider(lines[i+1]))){p.append(node('br'));inline(p,lines[i++]);}host.append(p);
  }
 }
 return {render};
});
