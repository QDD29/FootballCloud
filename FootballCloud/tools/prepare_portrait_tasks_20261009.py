"""Create stable-ID ownership and source-backed search cards from the live baseline."""
import csv, json, io, unicodedata, zipfile
from pathlib import Path
root=Path(__file__).resolve().parents[1]
out=root/'audit/integrity-20261009'
b=json.loads((out/'baseline.json').read_text(encoding='utf-8'))
links={r['real_id']:r for r in csv.DictReader((root/'audit/unified-data-20260928/player_resource_links.csv').open(encoding='utf-8-sig'))}
teams={r['id']:r['name'] for r in b['teams']}
game_teams={v:teams.get(k,k) for k,v in b['displayMap']['team'].items()}
with zipfile.ZipFile(root.parent/'球员球队联赛资源数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip') as z:
    member=next(n for n in z.namelist() if n.endswith('data/offline/pl_players_full_from_save.csv'))
    game={r['playerid']:r for r in csv.DictReader(io.StringIO(z.read(member).decode('utf-8-sig')))}
tasks=[]
for p in b['real']+b['ability']:
    if p['exists']:continue
    ident=p.get('id') or p['gamePlayerId']; link=links.get(ident,{})
    teamids=set(filter(None,(link.get('fpl_team_codes','')+';'+link.get('pl_team_id','')).split(';')))
    names=sorted({p['name'],link.get('name',p['name']),unicodedata.normalize('NFKD',p['name']).encode('ascii','ignore').decode()})
    tasks.append({'system_id':ident,'source_id':ident.rsplit(':',1)[-1],'name':p['name'],'name_variants':names,'position':p.get('position'),'birth_date':None,'nationality':p.get('nationality'),'source_team_names':[teams.get('REAL:PL:TEAM:'+t,t) for t in sorted(teamids)] if ident.startswith('REAL:') else [game_teams.get(p.get('gameTeamId'),p.get('gameTeamId'))],'source_links':link,'game_raw':game.get(ident.rsplit(':',1)[-1],{}) if ident.startswith('GAME:') else {},'search_log':[],'identity_status':'pending','next_search':'Local archives/index first, then exact source-ID league profile, club/academy/historical official profile and captioned news.'})
tasks.sort(key=lambda x:x['system_id'])
mid=(len(tasks)+1)//2
for i,t in enumerate(tasks):t['owner']='portraits_a' if i<mid else 'portraits_b'
for owner in ['portraits_a','portraits_b']:
    d=out/owner;d.mkdir(parents=True,exist_ok=True)
    (d/'tasks.json').write_text(json.dumps([t for t in tasks if t['owner']==owner],ensure_ascii=False,indent=2),encoding='utf-8')
(out/'portrait-ownership.json').write_text(json.dumps(tasks,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'tasks':len(tasks),'A':mid,'B':len(tasks)-mid,'real_missing':sum(t['system_id'].startswith('REAL:') for t in tasks),'game_missing':sum(t['system_id'].startswith('GAME:') for t in tasks)},ensure_ascii=False))
