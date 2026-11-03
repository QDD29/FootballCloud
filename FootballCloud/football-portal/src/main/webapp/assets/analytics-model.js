(function(root, factory) {
  'use strict';
  const model = factory();
  if (typeof module === 'object' && module.exports) module.exports = model;
  else root.fcAnalyticsModel = model;
})(typeof window === 'object' ? window : this, function() {
  'use strict';
  const finite = value => typeof value === 'number' && Number.isFinite(value) ? value : null;
  const text = value => value === null || value === undefined ? '' : String(value);
  function normalize(value) { return text(value).normalize('NFD').replace(/\p{M}+/gu, '').toLocaleLowerCase().replace(/[ø]/g,'o').replace(/[ł]/g,'l').replace(/ß/g,'ss').replace(/[^\p{L}\p{N}]+/gu,' ').trim(); }
  function matches(point, keyword) { const tokens = normalize(keyword).split(' ').filter(Boolean), name = normalize(point.name); return tokens.every(token => name.includes(token)); }
  function points(data, dimension) {
    const seen = new Set(), valid = [], invalid = [];
    for (const source of Array.isArray(data.points) ? data.points : []) {
      const id = text(source.id);
      if (!id || seen.has(id)) throw new Error('分析结果包含缺失或重复的球员 ID。');
      seen.add(id);
      const point = { ...source, id, name: text(source.name) || id, x: finite(source.x), y: finite(source.y), z: finite(source.z),
        percentileX: finite(source.percentileX), percentileY: finite(source.percentileY), percentileZ: finite(source.percentileZ),
        teamIds: Array.isArray(source.teamIds) ? source.teamIds.map(text) : [], teamNames: Array.isArray(source.teamNames) ? source.teamNames.map(text) : [],
        reasons: Array.isArray(source.reasons) ? source.reasons.map(text) : source.reasons ? [text(source.reasons)] : [] };
      if (point.x === null || point.y === null || (dimension === '3d' && point.z === null)) invalid.push({id, name:point.name, reason:'当前坐标缺失或无效'});
      else valid.push(point);
    }
    return {valid, invalid};
  }
  function axes(dimension, projection) { return dimension === '3d' ? ['x','y','z'] : projection === 'xz' ? ['x','z'] : projection === 'yz' ? ['y','z'] : ['x','y']; }
  function coordinates(rows, dimension, projection) { const fields=axes(dimension,projection), out={}; fields.forEach((field,index)=>{out[['x','y','z'][index]]=rows.map(row=>row[field]);}); return out; }
  function overlapping(rows, point, dimension, projection) { const fields=axes(dimension,projection); return rows.filter(row=>fields.every(field=>row[field] === point[field])); }
  function sorted(rows, key='y', direction='desc') {
    const sign=direction==='asc'?1:-1;
    return [...rows].sort((a,b)=>{let left,right;if(key==='name'||key==='team'){left=normalize(key==='name'?a.name:a.teamNames.join(' '));right=normalize(key==='name'?b.name:b.teamNames.join(' '));}else{left=finite(a[key]);right=finite(b[key]);}
      if(left===null||right===null)return left===null?(right===null?a.id.localeCompare(b.id):1):-1;
      const comparison=typeof left==='string'?left.localeCompare(right):left-right;return comparison?comparison*sign:a.id.localeCompare(b.id);});
  }
  const pages = (total,size) => Math.max(1,Math.ceil(total/size));
  function page(value,total,size) { const input=text(value).trim(); if(!/^\d+$/.test(input))return null; const number=Number(input);return Number.isSafeInteger(number)&&number>=1&&number<=pages(total,size)?number:null; }
  function median(values) { const numbers=values.map(finite).filter(value=>value!==null).sort((a,b)=>a-b);if(!numbers.length)return null;const middle=Math.floor(numbers.length/2);return numbers.length%2?numbers[middle]:(numbers[middle-1]+numbers[middle])/2; }
  function fingerprint(config,releaseId) { return JSON.stringify([releaseId||null,config.domain,config.seasonId||'',config.snapshotId||'',config.x,config.y,config.dimension==='3d'||config.projection!=='xy'?config.z||'':'',config.valueMode,config.minMinutes,config.position||'',config.teamId||'']); }
  function createGate() { let revision=0,current='';return {begin(key){current=key;return {revision:++revision,key};},accepts(ticket,key=current){return ticket.revision===revision&&ticket.key===current&&ticket.key===key;},invalidate(){revision++;current='';}}; }
  function toggleLock(locks,point,config) {
    const same=lock=>lock.domain===config.domain&&lock.id===point.id;
    if(locks.some(same))return locks.filter(lock=>!same(lock));
    if(locks.length>=3)throw new Error('最多锁定 3 名球员，请先移除一名。');
    return [...locks,{id:point.id,name:point.name,domain:config.domain,snapshotId:config.snapshotId||'',seasonId:config.seasonId||''}];
  }
  function metricAllowed(metric,mode) { return Boolean(metric)&&metric.availability!=='UNAVAILABLE'&&metric.availability!=='NOT_PROVIDED'&&(mode!=='per90'||metric.per90===true); }
  function validate(config,metrics) {
    const numeric=Number(config.minMinutes);
    if(!/^\d+$/.test(text(config.minMinutes))||!Number.isSafeInteger(numeric)||numeric<0||numeric>20000)throw new Error('出场分钟下限必须为 0 到 20000 的整数。');
    const fields=config.dimension==='3d'||config.projection!=='xy'?['x','y','z']:['x','y'];
    if(new Set(fields.map(field=>config[field])).size!==fields.length)throw new Error('坐标轴请选择不同的指标。');
    fields.forEach(field=>{const metric=metrics.find(item=>item.code===config[field]);if(!metricAllowed(metric,config.valueMode))throw new Error(`${field.toUpperCase()} 轴指标不支持当前统计方式或暂无数据。`);});
    if(config.domain==='REAL'&&!config.seasonId)throw new Error('请选择现实赛季。');
    if(config.domain==='GAME'&&!config.snapshotId)throw new Error('请选择 FC 快照。');
  }
  function zoom2D({xRange,yRange},factor) { const range=v=>{const [a,b]=Array.isArray(v)&&v.length===2&&v.every(x=>finite(x)!==null)?v:[-1,1],center=(a+b)/2,half=Math.max(Math.abs(b-a)/2,0.000001)*factor;return [center-half,center+half];};return {xRange:range(xRange),yRange:range(yRange)}; }
  function zoom3D(eye,factor) { let v=eye&&['x','y','z'].every(k=>finite(eye[k])!==null)?{...eye}:{x:1.5,y:1.5,z:1.2};let length=Math.hypot(v.x,v.y,v.z);if(length===0){v={x:1.5,y:1.5,z:1.2};length=Math.hypot(v.x,v.y,v.z);}const scale=Math.min(10,Math.max(0.2,length*factor))/length;return {x:v.x*scale,y:v.y*scale,z:v.z*scale}; }
  function formulaText(meta,axes,valueMode) { const source=axes.map(a=>`${a.label}（${a.source||'来源未提供'}）`).join('，');return (meta.domain==='GAME'?'FC 原始快照直接读取，不合成新评分。':valueMode==='per90'?'每90分钟 = 同来源且指标与分钟均已知记录的指标总量 × 90 ÷ 对应分钟总量；分母未知或不为正时不计算。':'累计值 = 所选来源中已知指标之和；未知不补0，须同时查看覆盖率。')+'\n'+source+'\n分位数 = 100 ×（小于该值的样本数 + 相等样本数 ÷ 2）÷ 完整有效样本数。LOW指标的低数值可能更优，数值分位不等于能力评价。'; }
  return Object.freeze({zoom2D,zoom3D,formulaText,finite,normalize,matches,points,axes,coordinates,overlapping,sorted,pages,page,median,fingerprint,createGate,toggleLock,metricAllowed,validate});
});
