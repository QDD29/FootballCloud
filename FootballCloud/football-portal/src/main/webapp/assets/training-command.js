(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.fcTrainingCommand=api;})(typeof window==='object'?window:this,function(){
 'use strict';const prefix='fc.training.pending.v1:';
 function create({storage,ownerId,saveId}){
  const key=prefix+encodeURIComponent(ownerId)+':'+encodeURIComponent(saveId),path='/me/lineup-saves/'+encodeURIComponent(saveId)+'/training';let memory=null,persistent=!!storage;
  const clone=value=>value===null?null:JSON.parse(JSON.stringify(value));
  function validate(v){
   if(!v||v.ownerId!==ownerId||v.saveId!==saveId||typeof v.url!=='string'||typeof v.body!=='string'||v.body.length>16000)throw Error('本地训练恢复信息无效，请退出账号后重新登录核实训练记录。');
   const [base,query]=v.url.split('?');if(!(base===path||base.startsWith(path+'/')&&base.endsWith('/complete')&&!base.slice(path.length+1,-9).includes('/')))throw Error('本地训练请求路径无效。');
   if(query)for(const [name] of new URLSearchParams(query))if(!['releaseId','realPublicationId','catalogPublicationId','gameSnapshotId','mappingVersion','identityMappingVersion','snapshotId'].includes(name))throw Error('训练请求参数无效。');
   if(v.sources&&Object.keys(v.sources).some(k=>!['releaseId','realPublicationId','catalogPublicationId','gameSnapshotId','mappingVersion','identityMappingVersion','snapshotId'].includes(k)))throw Error('训练来源参数无效。');
   const b=JSON.parse(v.body),allowed=base===path?['playerId','direction','tier','previewHash','idempotencyKey']:['expectedVersion','idempotencyKey'];
   if(!b||typeof b!=='object'||Object.keys(b).some(k=>!allowed.includes(k))||typeof b.idempotencyKey!=='string'||!b.idempotencyKey||b.idempotencyKey.length>80)throw Error('本地训练请求内容无效。');
   if(base===path&&(!b.playerId||!['SHOOTING','PASSING','FITNESS','DEFENDING','GOALKEEPING'].includes(b.direction)||!['SHORT','MEDIUM','LONG'].includes(b.tier)||typeof b.previewHash!=='string'))throw Error('本地训练请求内容无效。');
   if(base!==path&&(!Number.isSafeInteger(b.expectedVersion)||b.expectedVersion<0))throw Error('训练版本无效。');
   return v;
  }
  function pending(){if(memory)return clone(validate(memory));if(!storage)return null;let encoded;try{encoded=storage.getItem(key);}catch(_){persistent=false;return null;}if(!encoded)return null;try{if(encoded.length>20000)throw Error();memory=validate(JSON.parse(encoded));return clone(memory);}catch(_){throw Error('本地训练恢复信息无效，请退出账号后重新登录核实训练记录。');}}
  function clear(){memory=null;try{storage?.removeItem(key);}catch(_){persistent=false;}}
  function resolve(){const owned=memory;memory=null;try{const encoded=storage?.getItem(key);if(!encoded||!owned)return;const stored=JSON.parse(encoded);if(stored.body===owned.body&&stored.url===owned.url)storage.removeItem(key);}catch(_){persistent=false;}}
  return {pending,begin({url,body,sources={},playerId}){if(pending())throw Error('已有结果待核实的训练请求，请先核实或重试原请求。');const value=validate({ownerId,saveId,url,body:typeof body==='string'?body:JSON.stringify(body),sources,playerId});memory=clone(value);try{storage?.setItem(key,JSON.stringify(memory));}catch(_){persistent=false;}return clone(memory);},resolve,clear,get persistent(){return persistent;}};
 }
 function clearOwner(storage,ownerId){if(!storage||!ownerId)return;try{const keys=[];for(let i=0;i<storage.length;i++){const k=storage.key(i);if(k?.startsWith(prefix+encodeURIComponent(ownerId)+':'))keys.push(k);}keys.forEach(k=>storage.removeItem(k));}catch(_){}}
 return {create,clearOwner};
});
