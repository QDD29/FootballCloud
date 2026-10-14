const fs = require('fs');
const path = require('path');
const vm = require('vm');
const root = path.resolve(__dirname, '..');
const reportName = process.argv[2] || 'baseline';
if (!/^[a-z0-9-]+$/.test(reportName)) throw new Error('Invalid report name');
const out = path.join(root, 'audit/integrity-20261009');
fs.mkdirSync(out, {recursive:true});
const context = {window:{}};
vm.createContext(context);
for (const name of ['media-index.js','media-display-map.js','portrait-crops.js','media.js']) vm.runInContext(fs.readFileSync(path.join(root,'football-portal/src/main/webapp/assets',name),'utf8'),context);
const base = 'http://127.0.0.1:8088/football-portal/api/v1';
async function get(p){ const r=await fetch(base+p); if(!r.ok)throw new Error(p+' HTTP '+r.status); return r.json(); }
async function all(p){let rows=[];for(let page=1;page<100;page++){let r=await get(p+(p.includes('?')?'&':'?')+'page='+page+'&pageSize=100');let list=Array.isArray(r.data)?r.data:r.data.items; if(!Array.isArray(list))throw new Error(JSON.stringify(r).slice(0,500));rows.push(...list);if(list.length<100)break;}return rows;}
(async()=>{
const health=await get('/health');
const snapshots=await get('/game/snapshots?product=FC26');
const snap=(Array.isArray(snapshots.data)?snapshots.data:snapshots.data.items)[0];
fs.writeFileSync(path.join(out,'runtime-'+reportName+'.json'),JSON.stringify({health,snapshots},null,2));
const competitions=await all('/competitions');
const seasons=await all('/seasons?competitionId='+encodeURIComponent(competitions[0].id));
const season='seasonId='+encodeURIComponent(seasons[0].id);
const [players,game,teams,matches]=await Promise.all([all('/players?'+season),all('/game/players?snapshotId='+encodeURIComponent(snap.id||snap.snapshotId)),all('/teams?'+season),all('/matches?'+season)]);
const resolve=(p,kind)=>{const portrait=context.window.fcMedia.url(kind,p.id||p.gamePlayerId);return {...p,portrait,exists:!!portrait&&fs.existsSync(path.join(root,'football-portal/src/main/webapp',portrait))};};
const real=players.map(p=>resolve(p,'player'));const ability=game.map(p=>resolve(p,'player'));
const data={health,snapshots,seasons,real,ability,teams,matches,displayMap:context.window.fcMediaDisplayMap,crops:context.window.fcPortraitCrops};
fs.writeFileSync(path.join(out,reportName+'.json'),JSON.stringify(data,null,2));
console.log(JSON.stringify({real:real.length,ability:ability.length,teams:teams.length,matches:matches.length,realMissing:real.filter(p=>!p.exists).length,abilityMissing:ability.filter(p=>!p.exists).length,firstReal:real[0],firstGame:ability[0]},null,2));
})().catch(e=>{console.error(e);process.exitCode=1;});
