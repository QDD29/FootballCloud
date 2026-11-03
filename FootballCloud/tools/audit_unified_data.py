"""Read-only cross-source audit. Outputs indexes, never rewrites source packages or identity state."""
from pathlib import Path
from collections import defaultdict, Counter
from zipfile import ZipFile
import csv, io, json, hashlib, re

project = Path(__file__).resolve().parents[1]
workspace = project.parent
real = workspace / '原始数据/英超现实数据/英超2025-26真实数据'
resources = workspace / '原始数据/FC数据'
out = project / 'audit/unified-data-20260928'
out.mkdir(parents=True, exist_ok=True)
def rows(path):
    with path.open(encoding='utf-8-sig', newline='') as f: return list(csv.DictReader(f))
def save(name, values):
    (out / name).write_text(json.dumps(values, ensure_ascii=False, indent=2), encoding='utf-8')
def table(name, values):
    if not values: return
    with (out / name).open('w', encoding='utf-8-sig', newline='') as f:
        w=csv.DictWriter(f, fieldnames=list(values[0])); w.writeheader(); w.writerows(values)
def number(value): return float(value) if value not in ('', None) else None
def js_object(text, name):
    return json.loads(re.search(r'const '+name+r' = (\{.*?\});', text, re.S).group(1))

fixtures = rows(real / 'fpl_scraper/fpl_stats/fixtures/2025-26_all_fixtures.csv')
fpl = rows(real / 'fpl_scraper/fpl_stats/_merged/players/2025-26_all_players_gw.csv')
fixture_index = {r['code']: r for r in fixtures}
events=[]; seasons=[]; players={}; teams={}; fixture_teams=defaultdict(dict); files=[]
for f in sorted(real.rglob('*')):
    if not f.is_file(): continue
    files.append({'path':str(f.relative_to(workspace)), 'bytes':f.stat().st_size, 'sha256':hashlib.sha256(f.read_bytes()).hexdigest()})
    if f.parent.name not in ('events_stats', 'players_stats'): continue
    for line,r in enumerate(rows(f),2):
        r['_source']=str(f.relative_to(real)); r['_row']=line
        if f.parent.name=='events_stats':
            events.append(r); fixture_teams[r['matchId']][r['venue'].lower()]=r['team_id']; teams[r['team_id']]=r.get('team')
        else:
            seasons.append(r); players.setdefault(r['playerId'],{'name':r['playerName']}); players[r['playerId']]['pl']=r
for r in fpl:
    p=players.setdefault(r['player_code'],{'name':r['first_name']+' '+r['second_name']})
    p.setdefault('fpl',[]).append(r)
for p in players.values(): p['totals']={k:sum(int(r[k]) for r in p.get('fpl',[]) if r[k]!='') if p.get('fpl') else None for k in ['goals_scored','assists','minutes','own_goals']}

mapping_text=(project/'football-portal/src/main/webapp/assets/media-display-map.js').read_text(encoding='utf-8')
player_map=js_object(mapping_text,'player'); team_map=js_object(mapping_text,'team'); league_map=js_object(mapping_text,'league')
archive=resources/'FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip'
with ZipFile(archive) as z:
    prefix='FC26_LiveStart_2026-05-25_PL_Data_2D/'
    def zr(name): return list(csv.DictReader(io.StringIO(z.read(prefix+name).decode('utf-8-sig'))))
    game_players=zr('data/offline/pl_players_full_from_save.csv')
    game_stats=zr('data/runtime/pl_stats_20260925_082335.csv')
    game_fixtures=zr('data/runtime/pl_fixtures_20260925_082335.csv')
    image_rows=zr('image_link_index.csv'); image_players={r['object_id']:r for r in image_rows if r['kind']=='player_portrait'}
    package_counts={n[len(prefix):]:len(list(csv.DictReader(io.StringIO(z.read(n).decode('utf-8-sig'))))) for n in z.namelist() if n.endswith('.csv')}
    readmes={n[len(prefix):]:z.read(n).decode('utf-8-sig') for n in z.namelist() if n.endswith(('PACKAGE_README_zh.md','prepare_summary.json'))}
    save('resource-package-notes.json',readmes)
    invalid_images=[r for r in image_rows if r['png_file'] and prefix+r['png_file'] not in z.namelist()]
    image_status=Counter(r['status'] for r in image_rows)
    extracted=rows(project/'audit/media/extraction_manifest.csv')
    image_checks=[]
    for r in extracted:
        asset=project/'football-portal/src/main/webapp/assets/media'/r['asset_path']
        member=prefix+r['source_png']
        local_hash=hashlib.sha256(asset.read_bytes()).hexdigest() if asset.is_file() else None
        zip_hash=hashlib.sha256(z.read(member)).hexdigest() if member in z.namelist() else None
        image_checks.append({'asset':r['asset_path'],'local_sha256':local_hash,'source_sha256':zip_hash,'manifest_sha256':r['sha256'],'matches':local_hash==zip_hash==r['sha256']})
    save('image-integrity.json',{'checked':len(image_checks),'failures':[r for r in image_checks if not r['matches']]})
    table('team_resource_links.csv',[{'real_team_id':rid,'fc_display_asset_id':gid,'real_team_name':teams.get(rid.rsplit(':',1)[-1],''),'image_files':';'.join(r['png_file'] for r in image_rows if r['object_id']==gid.rsplit(':',1)[-1] and r['kind']!='player_portrait' and r['png_file']),'relationship':'DISPLAY_ONLY'} for rid,gid in team_map.items()])
    table('league_resource_links.csv',[{'real_competition_id':rid,'fc_display_asset_id':gid,'relationship':'DISPLAY_ONLY'} for rid,gid in league_map.items()])
game_index={r['playerid']:r for r in game_players}
unified=[]; differences=[]
for pid,p in sorted(players.items()):
    pl=p.get('pl',{}); f=p.get('fpl',[]); rid='REAL:PL:PLAYER:'+pid; mapped=player_map.get(rid,''); gid=mapped.rsplit(':',1)[-1] if mapped else ''; im=image_players.get(gid,{})
    unified.append({'real_id':rid,'name':p['name'],'pl_source':pl.get('_source',''),'pl_logical_row':pl.get('_row',''),'pl_team_id':pl.get('team_id',''),'fpl_rows':len(f),'fpl_source':'fpl_scraper/fpl_stats/_merged/players/2025-26_all_players_gw.csv' if f else '', 'fpl_team_codes':';'.join(sorted({r['team_code'] for r in f})), 'fc_display_asset_id':mapped,'fc_name':game_index.get(gid,{}).get('player_name',im.get('player_name','')),'fc_attribute_record':gid in game_index,'portrait_file':im.get('png_file',''),'relationship':'REVIEWED_DISPLAY_ONLY' if mapped else 'UNMATCHED','business_identity':'NOT_CONFIRMED'})
    for plkey,fkey in [('goals','goals_scored'),('goalAssists','assists'),('timePlayed','minutes')]:
        v=number(pl.get(plkey)); fv=p['totals'][fkey]
        if pl and f and v!=fv: differences.append({'real_id':rid,'name':p['name'],'metric':plkey,'pl_value':v,'fpl_value':fv,'kind':'SOURCE_BLANK' if v is None else 'DEFINITION_OR_SOURCE_DIFFERENCE','pl_source':pl['_source'],'pl_row':pl['_row']})
table('player_resource_links.csv',unified); table('statistic_differences.csv',differences)
pending=[]; totals=defaultdict(lambda:defaultdict(int))
for line,r in enumerate(fpl,2):
    sides=fixture_teams.get(r['fixture_code'],{}); valid=r['team_code'] in sides.values()
    if not valid: pending.append({'logical_row':line,'player_code':r['player_code'],'name':players[r['player_code']]['name'],'fixture_code':r['fixture_code'],'source_team':r['team_code'],'home_team':sides.get('home',''),'away_team':sides.get('away',''),'minutes':r['minutes'],'goals':r['goals_scored']})
    elif r['goals_scored']!='': totals[r['team_code']][r['player_code']]+=int(r['goals_scored'])
table('unresolved_match_memberships.csv',pending)
leaders=[]
for tid,rank in sorted(totals.items(),key=lambda x:int(x[0])):
    maximum=max(rank.values()); tied=sorted([p for p,v in rank.items() if v==maximum],key=lambda x:'REAL:PL:PLAYER:'+x); pid=tied[0]
    leaders.append({'real_team_id':'REAL:PL:TEAM:'+tid,'team_name':teams[tid],'fc_team_asset_id':team_map.get('REAL:PL:TEAM:'+tid,''),'player_id':'REAL:PL:PLAYER:'+pid,'player_name':players[pid]['name'],'goals':maximum,'ties':';'.join(tied),'portrait_asset_id':player_map.get('REAL:PL:PLAYER:'+pid,''),'rule':'FPL_GOALS_VALID_MATCH_TEAM'})
table('team_top_scorers.csv',leaders)
fixture_gaps=[r['fixture_code'] for r in fpl if r['fixture_code'] not in fixture_index]
duplicate_keys=sum(n-1 for n in Counter((r['player_code'],r['fixture_code']) for r in fpl).values() if n>1)
zip_comparison={'missingInZip':[],'different':[],'extraInZip':[]}
with ZipFile(real.parent/'英超2025-26真实数据.zip') as z:
    names=[n for n in z.namelist() if not n.endswith('/')]; prefix=names[0].split('/')[0]+'/'
    for f in files:
        rel=Path(f['path']).relative_to(Path('原始数据/英超现实数据/英超2025-26真实数据')).as_posix(); member=prefix+rel
        if member not in names: zip_comparison['missingInZip'].append(rel)
        elif hashlib.sha256(z.read(member)).hexdigest()!=f['sha256']: zip_comparison['different'].append(rel)
    expected={prefix+Path(f['path']).relative_to(Path('原始数据/英超现实数据/英超2025-26真实数据')).as_posix() for f in files}
    zip_comparison['extraInZip']=sorted(set(names)-expected)
for f in sorted(resources.iterdir()):
    if f.is_file(): files.append({'path':str(f.relative_to(workspace)),'bytes':f.stat().st_size,'sha256':hashlib.sha256(f.read_bytes()).hexdigest()})
table('input_manifest.csv',files)
runtime_pl=[r for r in game_stats if r.get('competition_name')=='Premier League']
result={'realFiles':len(list(real.rglob('*.csv'))),'fixtures':len(fixtures),'fplRows':len(fpl),'plTeamMatchRows':len(events),'plSeasonRows':len(seasons),'uniquePlayers':len(players),'fplPlayers':sum('fpl' in p for p in players.values()),'plPlayers':sum('pl' in p for p in players.values()),'sharedPlayers':sum('pl' in p and 'fpl' in p for p in players.values()),'duplicatePlayerFixtureRows':duplicate_keys,'unmatchedFixtures':len(fixture_gaps),'unresolvedMembershipRows':len(pending),'plBlanks':{k:sum(r.get(k,'')=='' for r in seasons) for k in ['goals','goalAssists','appearances','timePlayed']},'differencesByMetricAndKind':dict(Counter(r['metric']+':'+r['kind'] for r in differences)),'fplTotals':{k:sum(int(r[k]) for r in fpl if r[k]!='') for k in ['goals_scored','assists','minutes','own_goals']},'fixtureGoals':sum(int(r['team_h_score'])+int(r['team_a_score']) for r in fixtures),'plKnownTotals':{k:sum(number(r.get(k)) or 0 for r in seasons) for k in ['goals','goalAssists','timePlayed']},'fcPackageTables':package_counts,'fcImagesByStatus':dict(image_status),'fcBrokenIndexedPaths':len(invalid_images),'existingPortraitLinks':len(player_map),'unmappedRealPlayers':len(players)-len(player_map),'unmappedTopScorers':[r for r in leaders if not r['portrait_asset_id']],'realZipVsDirectory':zip_comparison,'aaronHickey':{'pl':{k:players['472713']['pl'].get(k) for k in ['goals','goalAssists','appearances','timePlayed']},'fpl':players['472713']['totals'],'positiveMinuteAppearances':sum(int(r['minutes'])>0 for r in players['472713']['fpl'])},'boundaries':['Shared PL/FPL IDs are verified by source keys; FC IDs are separate.','Existing FC links select display assets only, not verified business identity.','FC fixtures/standings/statistics are game data, never fill real metrics.','No original scripts executed, no source files modified.']}
save('summary.json',result)
print(json.dumps(result,ensure_ascii=False,indent=2))
