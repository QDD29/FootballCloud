/* Pointer movement only; the Agent's existing click and task handlers remain its own. */
(function(root,factory){
 'use strict';
 if(typeof module==='object'&&module.exports)module.exports=factory();
 else root.fcFloatingLauncher=factory();
})(typeof window!=='undefined'?window:this,function(){
 'use strict';
 function attach(button,win,options={}){
  const toolbar=win.document?.querySelector('.workspace-toolbar');
  const compact=toolbar && win.matchMedia('(max-width: 700px)');
  if(compact){
   const mount=()=>{(compact.matches ? toolbar : win.document.body).append(button);};
   compact.addEventListener('change',mount);
   mount();
  }
  const key=options.storageKey||'footballcloud-agent-position-v1';
  let pointer=null,ignoreClick=false,width=0,height=0,position=null;
  const bounds=()=>{const rect=button.getBoundingClientRect();width=rect.width||width;height=rect.height||height;return rect;};
  function place(x,y){
   bounds();
   position={x:Math.max(12,Math.min(x,win.innerWidth-width-12)),y:Math.max(12,Math.min(y,win.innerHeight-height-12))};
   Object.assign(button.style,{left:position.x+'px',top:position.y+'px',right:'auto',bottom:'auto'});
  }
  function save(){try{win.localStorage.setItem(key,JSON.stringify(position));}catch(_){/* Storage may be unavailable. */}}
  try{const saved=JSON.parse(win.localStorage.getItem(key));if(saved&&Number.isFinite(saved.x)&&Number.isFinite(saved.y))place(saved.x,saved.y);}catch(_){}
  button.setAttribute('title',options.title||'点击打开'+(options.label||'交易 Agent')+'；按住可拖动位置');
  button.addEventListener('pointerdown',event=>{
   if(compact?.matches||event.button!==0||event.isPrimary===false||options.canDrag&&!options.canDrag())return;
   const rect=bounds();ignoreClick=false;
   pointer={id:event.pointerId,x:event.clientX,y:event.clientY,left:rect.left,top:rect.top,moved:false};
   button.setPointerCapture(event.pointerId);
  });
  button.addEventListener('pointermove',event=>{
   if(!pointer||pointer.id!==event.pointerId)return;
   const dx=event.clientX-pointer.x,dy=event.clientY-pointer.y;
   if(!pointer.moved&&Math.hypot(dx,dy)<6)return;
   pointer.moved=true;event.preventDefault();place(pointer.left+dx,pointer.top+dy);
  });
  function finish(event,cancelled){
   if(!pointer||pointer.id!==event.pointerId)return;
   const current=pointer;pointer=null;
   if(current.moved){
    if(cancelled)place(current.left,current.top);else save();
    ignoreClick=!cancelled;
   }
   try{button.releasePointerCapture(event.pointerId);}catch(_){}
  }
  button.addEventListener('pointerup',event=>finish(event,false));
  button.addEventListener('pointercancel',event=>finish(event,true));
  button.addEventListener('lostpointercapture',event=>finish(event,true));
  button.addEventListener('click',event=>{
   if(ignoreClick&&event.detail!==0){event.preventDefault();event.stopImmediatePropagation();}
   ignoreClick=false;
  },true);
  win.addEventListener('resize',()=>{if(position&&!compact?.matches){place(position.x,position.y);save();}});
 }
 return {attach};
});
