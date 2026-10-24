"""Read-only full real-data/API audit. No DB writes or source mutations.

Run: python tools/audit_integrity_20261009.py [--offline] [--refresh]
API responses are cached as gzip JSON under this run's own data directory.
--refresh is required after a deployment/database repair to discard API cache.
"""
from pathlib import Path
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from zipfile import ZipFile
import argparse, csv, gzip, hashlib, io, json, re, urllib.request, urllib.parse, urllib.error

PROJECT = Path(__file__).resolve().parents[1]
REAL = PROJECT.parent / '原始数据/英超现实数据' / '英超2025-26真实数据'
RESOURCES = PROJECT.parent / '原始数据/FC数据'
OUT = PROJECT / 'audit/integrity-20261009/data'
SEASON = 'REAL:PL:SEASON:2025-26'
COMP = 'REAL:PL:COMP:PL'
FPL_PATH = 'fpl_scraper/fpl_stats/_merged/players/2025-26_all_players_gw.csv'
FIX_PATH = 'fpl_scraper/fpl_stats/fixtures/2025-26_all_fixtures.csv'
METRICS = {'FPL_GOALS':'goals_scored', 'FPL_ASSISTS':'assists',
           'FPL_MINUTES':'minutes', 'FPL_STARTS':'starts',
           'FPL_YELLOW_CARDS':'yellow_cards', 'FPL_RED_CARDS':'red_cards',
           'FPL_SAVES':'saves', 'FPL_CLEAN_SHEETS':'clean_sheets',
           'PL_GOAL_ASSISTS':'goalAssists'}
API_FIELDS = {'minutes':'minutes','starts':'starts','goals':'goals_scored',
              'fplAssists':'assists','ownGoals':'own_goals','yellowCards':'yellow_cards',
              'redCards':'red_cards','saves':'saves','fplCleanSheets':'clean_sheets','fplElement':'element'}

def pid(code): return 'REAL:PL:PLAYER:'+str(code)
def tid(code): return 'REAL:PL:TEAM:'+str(code)
def mid(code): return 'REAL:PL:MATCH:'+str(code)
def num(value): return None if value in ('', None) else int(float(value))
def sha(path):
    digest=hashlib.sha256()
    with path.open('rb') as f:
        for block in iter(lambda:f.read(1024*1024),b''): digest.update(block)
    return digest.hexdigest()
def load_csv(path):
    with path.open(encoding='utf-8-sig', newline='') as f:
        return [dict(r, _path=path.relative_to(REAL).as_posix(), _row=i) for i,r in enumerate(csv.DictReader(f),2)]
def clean(row): return {k:v for k,v in row.items() if not k.startswith('_')}
def save(name,value):
    (OUT/name).write_text(json.dumps(value,ensure_ascii=False,indent=2),encoding='utf-8')
def table(name,values,fields=None):
    with (OUT/name).open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.DictWriter(f,fieldnames=fields or list(values[0]) if values else fields or ['no_records'])
        w.writeheader(); w.writerows(values)

def audit_game(get,query,release,args,compare,issue):
    """All FC raw fields remain separate from real identities and real statistics."""
    archive=next(p for p in RESOURCES.glob('*.zip') if 'FC26' in p.name)
    with ZipFile(archive) as z:
        source_path=next(n for n in z.namelist() if n.endswith('data/offline/pl_players_full_from_save.csv'))
        rows=list(csv.DictReader(io.StringIO(z.read(source_path).decode('utf-8-sig'))))
        roster_path=next(n for n in z.namelist() if '/data/runtime/pl_roster_' in n and n.endswith('.csv'))
        roster=list(csv.DictReader(io.StringIO(z.read(roster_path).decode('utf-8-sig'))))
    dictionary=(PROJECT/'football-ingestion/src/main/java/cloud/football/ingestion/game/GameFieldDictionary.java').read_text(encoding='utf-8')
    approved={}
    for group,values in re.findall(r'add\(m,"([^"]+)",(.*?)\);',dictionary):
        parts=json.loads('['+values+']')
        approved.update({parts[i]:dict(label=parts[i+1],group=group) for i in range(0,len(parts),2)})
    source={r['playerid']:r for r in rows}; lines={r['playerid']:i for i,r in enumerate(rows,2)}
    roster_index={r['playerid']:r for r in roster}; snapshot=release['gameSnapshotId']; pinned={'snapshotId':snapshot,'releaseId':release['releaseId']}
    def gid(code): return 'GAME:FC26:PLAYER:'+str(code)
    def collect(**filters):
        output=[]; page=1
        while True:
            data=get(query('/game/players',page=page,pageSize=100,**pinned,**filters))['data']
            output.extend(data['items'])
            if len(output)>=data['total']: return output
            if not data['items']: raise RuntimeError('Empty game page before total')
            page+=1
    catalog=collect(); compare('GAME_PLAYER_IDS','FC26','IDs',sorted(r['gamePlayerId'] for r in catalog),sorted(gid(c) for c in source),'FC ZIP G1')
    for row in catalog:
        raw=source[row['gamePlayerId'].rsplit(':',1)[-1]]
        for field,value in dict(name=raw['player_name'],gameTeamId='GAME:FC26:TEAM:'+roster_index[raw['playerid']]['teamid'],overallrating=num(raw['overallrating']),potential=num(raw['potential']),matchStatus='UNMATCHED',snapshotId=snapshot).items():
            compare('GAME_CATALOG',row['gamePlayerId'],field,row.get(field),value,source_path)
    definitions=get(query('/game/attribute-definitions',**pinned))['data']['items']
    compare('GAME_DEFINITION_KEYS','FC26','columns',sorted(r['rawCode'] for r in definitions),sorted(rows[0]),source_path)
    for d in definitions:
        code=d['rawCode']; definition=approved.get(code)
        compare('GAME_DEFINITION',code,'interpretationStatus',d['interpretationStatus'],'APPROVED' if definition else 'PENDING',dictionary)
        compare('GAME_DEFINITION',code,'label',d['label'],definition['label'] if definition else code,'GameFieldDictionary')
    tasks={}
    with ThreadPoolExecutor(max_workers=max(1,min(args.workers,8))) as pool:
        futures={pool.submit(get,query('/game/players/'+gid(c)+'/attributes',**pinned)):c for c in source}
        for i,future in enumerate(as_completed(futures),1):
            code=futures[future]; tasks[code]=future.result()['data']
            if i%100==0: print(f'FC full fields {i}/{len(source)}',flush=True)
    table('game-field-audit.csv',[dict(rawCode=code,sourcePlayers=len(rows),approved=code in approved,sourceBlankRows=sum(r[code]=='' for r in rows),sourceDistinctValues=len({r[code] for r in rows}),label=approved.get(code,{}).get('label',code)) for code in rows[0]])
    positions=[]
    for code,data in tasks.items():
        raw=source[code]; values={v['rawCode']:v for v in data['attributes']}
        compare('GAME_ATTRIBUTE_KEYS',gid(code),'all149',sorted(values),sorted(raw),source_path)
        for field,value in raw.items():
            expected=dict(rawValue=value,numericValue=num(value) if field in approved else None,quality='MISSING' if value=='' else 'PRESENT' if field in approved else 'UNINTERPRETED',interpretationStatus='APPROVED' if field in approved else 'PENDING',sourcePath=source_path,sourceRowNumber=lines[code],dictionaryVersion='FC26-DIRECT-1')
            for key,wanted in expected.items(): compare('GAME_ATTRIBUTE_VALUE',gid(code),field+'.'+key,values.get(field,{}).get(key),wanted,source_path+f'#row={lines[code]}')
        positions.append(dict(gamePlayerId=gid(code),name=raw['player_name'],**{k:raw[k] for k in raw if k.startswith('preferredposition')},status='UNINTERPRETED_NUMERIC_CODE_NOT_REAL_POSITION'))
    table('game-position-evidence.csv',positions)
    for filters in [dict(minOverall=80),dict(attributeCode='standingtackle',minValue=75),dict(minPotential=85,maxPotential=90)]:
        expected=[]
        for c,row in source.items():
            if 'minOverall' in filters and num(row['overallrating'])<filters['minOverall']: continue
            if 'attributeCode' in filters and num(row[filters['attributeCode']])<filters['minValue']: continue
            if 'minPotential' in filters and not filters['minPotential']<=num(row['potential'])<=filters['maxPotential']: continue
            expected.append(gid(c))
        compare('GAME_FILTER','FC26',str(filters),sorted(r['gamePlayerId'] for r in collect(**filters)),sorted(expected),source_path)
    # These POST endpoints only compute a read model; no state is created.
    def post(body):
        path='/game/player-comparisons'; key='POST:'+path+':'+json.dumps(body,sort_keys=True)
        cache=OUT/'api-cache'/(hashlib.sha256(key.encode()).hexdigest()+'.json.gz')
        if cache.exists() and not args.refresh:
            with gzip.open(cache,'rt',encoding='utf-8') as f: return json.load(f)['response']
        request=urllib.request.Request(args.base_url.rstrip('/')+query(path,releaseId=release['releaseId']),data=json.dumps(body).encode(),headers={'Content-Type':'application/json'},method='POST')
        try:
            with urllib.request.urlopen(request,timeout=60) as response: response_body=json.load(response)
        except urllib.error.HTTPError as exc: response_body=json.load(exc)
        with gzip.open(cache,'wt',encoding='utf-8') as f: json.dump(dict(path=key,observedUtc=datetime.now(timezone.utc).isoformat(),response=response_body),f,ensure_ascii=False)
        return response_body
    codes=sorted(source,key=int); comparisons=0
    for offset in range(0,len(codes),3):
        group=codes[offset:offset+3]
        if len(group)==1: group=[codes[0]]+group
        result=post(dict(snapshotId=snapshot,gamePlayerIds=[gid(c) for c in group],attributeCodes=list(approved)))
        data=result.get('data',{}); compare('GAME_COMPARE',str(group),'seriesCodes',[s['rawCode'] for s in data.get('series',[])],list(approved),'source approved attribute whitelist')
        for series in data.get('series',[]):
            field=series['rawCode']; expected=[dict(gamePlayerId=gid(c),rawValue=source[c][field],numericValue=num(source[c][field]),quality='PRESENT' if source[c][field]!='' else 'MISSING') for c in group]
            compare('GAME_COMPARE',str(group),field,series['values'],expected,source_path)
        comparisons+=1
        if comparisons%50==0: print(f'FC comparisons {comparisons}',flush=True)
    two=post(dict(snapshotId=snapshot,gamePlayerIds=[gid(c) for c in codes[:2]]))
    compare('GAME_COMPARE_DEFAULT','FC26','radarCodes',[s['rawCode'] for s in two.get('data',{}).get('series',[])],['acceleration','finishing','shortpassing','dribbling','standingtackle','stamina'],'GameServiceBean RADAR')
    negatives=[(dict(snapshotId=snapshot,gamePlayerIds=[gid(codes[0])]*2),'INVALID_INPUT'),(dict(snapshotId=snapshot,gamePlayerIds=[gid(c) for c in codes[:4]]),'INVALID_INPUT'),(dict(snapshotId=snapshot,gamePlayerIds=[gid(c) for c in codes[:2]],attributeCodes=['preferredposition1']),'ATTRIBUTE_UNINTERPRETED'),(dict(snapshotId=snapshot,gamePlayerIds=[pid(c) for c in codes[:2]]),'NOT_FOUND')]
    for body,error in negatives:
        result=post(body); compare('GAME_COMPARE_BOUNDARY','FC26',error,result.get('error',{}).get('code'),error,'namespace/count/unknown-code request boundary')
    result=dict(players=len(rows),columns=len(rows[0]),approvedColumns=len(approved),uninterpretedColumns=len(rows[0])-len(approved),sourceAttributeCells=len(rows)*len(rows[0]),apiAttributePlayers=len(tasks),comparisonRequests=comparisons+1+len(negatives),comparisonPlayerCoverage=len(source),gameDate=roster[0]['game_date'],exportBatch=roster_path.rsplit('/',1)[-1],packageHash=sha(archive),sourcePaths=[source_path,roster_path],positionSourceRule='Unknown FC numeric position codes remain uninterpreted; do not infer from PL/FPL or media mappings')
    save('game-audit-summary.json',result)
    return result

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--offline',action='store_true')
    parser.add_argument('--refresh',action='store_true')
    parser.add_argument('--fetch-evidence',action='store_true',help='Save reviewed public official source pages as inert gzip bytes')
    parser.add_argument('--game-audit',action='store_true',help='Verify all 546 FC player rows and 149 fields plus read-only comparison POSTs')
    parser.add_argument('--catalog-audit',action='store_true',help='Require the complete MATCH_APPEARANCE set and validate SEASON_ROSTER deduplicated API')
    parser.add_argument('--refresh-catalog',action='store_true',help='Refresh catalog team-membership responses and health only; reuse other previously checked API caches')
    parser.add_argument('--applied-manifest',action='append',default=[],help='Additional applied repair JSON; original primary ledger is detected automatically')
    parser.add_argument('--base-url',default='http://127.0.0.1:8088/football-portal/api/v1')
    parser.add_argument('--workers',type=int,default=4)
    args=parser.parse_args(); OUT.mkdir(parents=True,exist_ok=True)
    issues=[]; checks=Counter(); api_errors=[]
    def issue(kind,obj,field,actual,expected,evidence,root,repair,severity='P2'):
        issues.append(dict(issueId=f'DATA-{len(issues)+1:05}',severity=severity,kind=kind,objectId=obj,
                           field=field,actual=json.dumps(actual,ensure_ascii=False),expected=json.dumps(expected,ensure_ascii=False),
                           evidence=evidence,rootCause=root,repairStrategy=repair))
    def compare(kind,obj,field,actual,expected,evidence):
        checks[kind]+=1
        if actual!=expected:
            issue(kind,obj,field,actual,expected,evidence,'API result differs from same-definition source calculation',
                  'Inspect immutable published row and importer; correct only with source provenance')
    fixtures=load_csv(REAL/FIX_PATH); fpl=load_csv(REAL/FPL_PATH)
    events=[]; seasons=[]
    for path in sorted(REAL.rglob('*.csv')):
        if path.parent.name=='events_stats': events.extend(load_csv(path))
        elif path.parent.name=='players_stats': seasons.extend(load_csv(path))
    fi={r['code']:r for r in fixtures}; side=defaultdict(dict); names={}; fpl_to_pl=defaultdict(set)
    for row in events:
        code=row['matchId']; venue=row['venue'].lower(); side[code][venue]=row['team_id']; names[row['team_id']]=row['team']
        fpl_to_pl[fi[code]['team_h' if venue=='home' else 'team_a']].add(row['team_id'])
    by_player=defaultdict(list); by_match=defaultdict(list); pl={r['playerId']:r for r in seasons}
    for row in fpl: by_player[row['player_code']].append(row); by_match[row['fixture_code']].append(row)
    all_players=set(by_player)|set(pl)
    canonical={code:(by_player[code][0]['first_name']+' '+by_player[code][0]['second_name']).strip() if code in by_player else pl[code]['playerName'] for code in all_players}
    manifests=[dict(path=str(p.relative_to(PROJECT.parent)),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(REAL.rglob('*')) if p.is_file()]
    archives=[REAL.parent/'英超2025-26真实数据.zip',*sorted(RESOURCES.glob('*.zip'))]
    manifests.extend(dict(path=str(p.relative_to(PROJECT.parent)),bytes=p.stat().st_size,sha256=sha(p)) for p in archives)
    table('source-manifest.csv',manifests)
    zip_diff=[]
    with ZipFile(archives[0]) as z:
        prefix=next(n for n in z.namelist() if not n.endswith('/')).split('/')[0]+'/'
        expected=set()
        for p in sorted(REAL.rglob('*')):
            if not p.is_file(): continue
            member=prefix+p.relative_to(REAL).as_posix(); expected.add(member)
            if member not in z.namelist() or hashlib.sha256(z.read(member)).hexdigest()!=sha(p): zip_diff.append(member)
        zip_diff.extend(sorted({n for n in z.namelist() if not n.endswith('/')}-expected))
    table('team-crosswalk.csv',[dict(fplTeamId=k,plTeamCode=';'.join(sorted(v)),oneToOne=len(v)==1) for k,v in sorted(fpl_to_pl.items(),key=lambda x:int(x[0]))])
    source_keys={'fixtures':Counter(r['code'] for r in fixtures), 'teamMatches':Counter((r['matchId'],r['team_id']) for r in events),
                 'playerMatches':Counter((r['player_code'],r['fixture_code']) for r in fpl), 'playerSeasons':Counter(r['playerId'] for r in seasons)}
    duplicates={k:[str(key) for key,n in values.items() if n>1] for k,values in source_keys.items()}
    pairing=Counter((side[r['code']]['home'],side[r['code']]['away']) for r in fixtures)
    schedule=[]; standings={code:dict(teamId=tid(code),played=0,wins=0,draws=0,losses=0,goalsFor=0,goalsAgainst=0,goalDifference=0,points=0) for code in names}
    for code in names:
        home=sum(side[r['code']]['home']==code for r in fixtures); away=sum(side[r['code']]['away']==code for r in fixtures)
        schedule.append(dict(teamId=tid(code),name=names[code],home=home,away=away,total=home+away,distinctOpponents=len({s for pair in pairing if code in pair for s in pair if s!=code})))
        if (home,away)!=(19,19): issue('SCHEDULE',tid(code),'home/away',(home,away),(19,19),FIX_PATH,'Missing or duplicate fixtures','Inspect fixture source')
    for row in fixtures:
        code=row['code']; hg=num(row['team_h_score']); ag=num(row['team_a_score']); h=standings[side[code]['home']]; a=standings[side[code]['away']]
        if row['finished'].lower()!='true': continue
        for own,other,gf,ga in [(h,a,hg,ag),(a,h,ag,hg)]:
            own['played']+=1; own['goalsFor']+=gf; own['goalsAgainst']+=ga
            if gf>ga: own['wins']+=1; own['points']+=3
            elif gf==ga: own['draws']+=1; own['points']+=1
            else: own['losses']+=1
    standings=list(standings.values())
    for row in standings: row['goalDifference']=row['goalsFor']-row['goalsAgainst']
    standings.sort(key=lambda r:(-r['points'],-r['goalDifference'],-r['goalsFor']))
    for i,row in enumerate(standings):
        row['rank']=i+1; row['tied']=False
        if i and tuple(row[k] for k in ['points','goalDifference','goalsFor'])==tuple(standings[i-1][k] for k in ['points','goalDifference','goalsFor']):
            row['rank']=standings[i-1]['rank']; row['tied']=True; standings[i-1]['tied']=True
    table('schedule-coverage.csv',schedule); table('independent-standings.csv',standings)
    pending=[]; anomaly_groups=defaultdict(list); global_totals={}; team_totals=defaultdict(lambda:defaultdict(int)); differences=[]; identities=[]
    for code in sorted(all_players,key=int):
        rows=by_player.get(code,[]); season=pl.get(code)
        vals={k:sum(num(r[k]) or 0 for r in rows) if rows else None for k in set(METRICS.values())-{'goalAssists'}}
        vals['appearancesMinutesPositive']=sum((num(r['minutes']) or 0)>0 for r in rows) if rows else None
        global_totals[code]=vals
        identities.append(dict(playerId=pid(code),fplName=canonical[code] if rows else '',plName=season['playerName'] if season else '',fplElementCodes=';'.join(sorted({r['element'] for r in rows})),fplRows=len(rows),plRows=int(bool(season)),sourceGroupingTeams=';'.join(sorted({r['team_code'] for r in rows})),plGroupingTeam=season['team_id'] if season else '',positionFpl=rows[0]['position'] if rows else '',positionPl=season['position'] if season else ''))
        if season and rows:
            for a,b in [('goals','goals_scored'),('goalAssists','assists'),('appearances','appearancesMinutesPositive'),('timePlayed','minutes')]:
                if num(season[a])!=vals[b]: differences.append(dict(playerId=pid(code),name=canonical[code],field=a,plValue=num(season[a]),fplValue=vals[b],classification='SOURCE_BLANK' if num(season[a]) is None else 'SOURCE_OR_DEFINITION_DIFFERENCE',evidence=f"{season['_path']}#row={season['_row']}"))
        for row in rows:
            s=side[row['fixture_code']]; valid=row['team_code'] in s.values()
            if valid: team_totals[row['team_code']][code]+=num(row['goals_scored']) or 0
            else:
                item=dict(playerId=pid(code),name=canonical[code],matchId=mid(row['fixture_code']),logicalRow=row['_row'],sourceGroupingTeamId=tid(row['team_code']),homeTeamId=tid(s['home']),awayTeamId=tid(s['away']),minutes=num(row['minutes']),goals=num(row['goals_scored']),assists=num(row['assists']),starts=num(row['starts']),wasHomePresent='was_home' in row,opponentTeamPresent='opponent_team' in row,repairConfidence='UNRESOLVED_NO_EXPLICIT_SIDE',expectedMatchTeamId=None)
                pending.append(item); anomaly_groups[code].append(item)
                issue('SOURCE_MEMBERSHIP',pid(code)+'/'+mid(row['fixture_code']),'matchTeamId',None,[tid(s['home']),tid(s['away'])],FPL_PATH+f"#row={row['_row']}; sourceGroupingTeamId={tid(row['team_code'])}",'team_code is a source grouping/snapshot association; exact historical side was omitted','Keep raw grouping, quarantine attribution; restore only from same-season per-match evidence; do not delete player totals',severity='P1')
    table('player-identities.csv',identities); table('source-definition-differences.csv',differences); table('pending-attribution.csv',pending)
    anomaly_summary=[]
    for code,items in anomaly_groups.items():
        intersections=set([items[0]['homeTeamId'],items[0]['awayTeamId']])
        for item in items[1:]: intersections&={item['homeTeamId'],item['awayTeamId']}
        anomaly_summary.append(dict(playerId=pid(code),name=canonical[code],rows=len(items),positiveMinutes=sum(r['minutes']>0 for r in items),goals=sum(r['goals'] for r in items),assists=sum(r['assists'] for r in items),candidateCommonTeams=';'.join(sorted(intersections)),candidateStatus='HYPOTHESIS_REQUIRES_NO_TRANSFER_ASSUMPTION',plGroupingTeamId=tid(pl[code]['team_id']) if code in pl else '',fixtureCodes=';'.join(r['matchId'] for r in items)))
    table('pending-attribution-players.csv',anomaly_summary)
    conservation=[]
    for code,fixture in fi.items():
        rows=by_match[code]; valid={s:sum((num(r['goals_scored']) or 0) for r in rows if r['team_code']==side[code][s]) for s in ['home','away']}
        own={s:sum((num(r['own_goals']) or 0) for r in rows if r['team_code']==side[code][s]) for s in ['home','away']}
        total=sum((num(r['goals_scored']) or 0)+(num(r['own_goals']) or 0) for r in rows); expected=num(fixture['team_h_score'])+num(fixture['team_a_score'])
        hg=valid['home']+own['away']; ag=valid['away']+own['home']
        conservation.append(dict(matchId=mid(code),fixtureGoals=expected,playerGoalsPlusOwnGoals=total,totalMatches=total==expected,knownAttributedHomeGoals=hg,knownAttributedAwayGoals=ag,homeScore=num(fixture['team_h_score']),awayScore=num(fixture['team_a_score']),attributedSideMatches=hg==num(fixture['team_h_score']) and ag==num(fixture['team_a_score']),pendingRows=sum(r['team_code'] not in side[code].values() for r in rows)))
        if total!=expected: issue('GOAL_CONSERVATION',mid(code),'goals+ownGoals',total,expected,FPL_PATH+' + '+FIX_PATH,'Source fact totals differ','Inspect source; retain both values')
    table('fixture-goal-conservation.csv',conservation)
    expected_leaders=[]
    media=(PROJECT/'football-portal/src/main/webapp/assets/media-display-map.js').read_text(encoding='utf-8')
    portrait=json.loads(re.search(r'const player = (\{.*?\});',media,re.S).group(1))
    for code,scores in sorted(team_totals.items(),key=lambda x:int(x[0])):
        ranked=sorted(scores,key=lambda p:(-scores[p],pid(p))); top=ranked[0]
        expected_leaders.append(dict(teamId=tid(code),teamName=names[code],playerId=pid(top),playerName=canonical[top],goals=scores[top],ties=';'.join(pid(p) for p in ranked if scores[p]==scores[top]),portraitDisplayId=portrait.get(pid(top)),rule='FPL_GOALS_CONFIRMED_PARTICIPANT_ID_STABLE_TIE'))
    table('team-cover-leaders.csv',expected_leaders)
    table('player-derived-totals.csv',[dict(playerId=pid(code),**v) for code,v in sorted(global_totals.items(),key=lambda x:int(x[0]))])
    evidence_path=OUT/'reviewed-transfer-evidence.json'; suggestions=[]; corrected_scores=defaultdict(lambda:defaultdict(int)); official_fetch=[]
    match_evidence_path=OUT/'reviewed-match-evidence.json'
    match_evidence=json.loads(match_evidence_path.read_text(encoding='utf-8'))['observations'] if match_evidence_path.is_file() else []
    match_evidence_index={(r['playerCode'],r['fixtureCode']):r for r in match_evidence}
    proposal_name='historical-attribution-repair-proposals-reviewed.csv' if match_evidence else 'historical-attribution-repair-proposals.csv'
    if evidence_path.is_file():
        evidence=json.loads(evidence_path.read_text(encoding='utf-8')); edges=defaultdict(list)
        for edge in evidence['transfers']: edges[edge['playerCode']].append(edge)
        for sequence in edges.values(): sequence.sort(key=lambda e:e['date'])
        for row in fpl:
            code=row['player_code']; sequence=edges.get(code,[]); match=row['fixture_code']; date=fi[match]['kickoff_time'][:10]
            existing=tid(row['team_code']) if row['team_code'] in side[match].values() else None
            proposed=existing; status='UNCHANGED'; used=[]
            if sequence:
                earlier=[e for e in sequence if e['date']<date]; same=[e for e in sequence if e['date']==date]
                transition=earlier[-1] if earlier else sequence[0]
                expected_code=transition['toTeam'] if earlier else transition['fromTeam']
                used=[transition['url']]+([transition['supportUrl']] if transition.get('supportUrl') else [])
                if same:
                    proposed=None; status='SAME_DAY_NEEDS_MATCH_EVIDENCE'
                    reviewed=match_evidence_index.get((code,match))
                    if reviewed:
                        if reviewed['minutes']!=(num(row['minutes']) or 0) or reviewed['inOfficialMatchSquad'] or any(num(row[k]) for k in ['minutes','goals_scored','assists','own_goals']):
                            raise ValueError('Match evidence does not support a zero-stat squad absence: '+code+'/'+match)
                        status=reviewed['status']; used+=[reviewed['url'],reviewed['supportUrl']]
                elif not transition['dateVerified']: proposed=None; status='DATE_REQUIRES_PRIMARY_CONFIRMATION'
                elif expected_code not in side[match].values():
                    proposed=None; status='ZERO_MINUTE_OBSOLETE_FIXTURE_OBSERVATION' if (num(row['minutes']) or 0)==0 else 'CONFLICT_REQUIRES_MATCH_EVIDENCE'
                else:
                    proposed=tid(expected_code); status='OFFICIAL_TRANSFER_WINDOW_CONFIRMED'
                if proposed!=existing or existing is None:
                    item=dict(playerId=pid(code),name=canonical[code],matchId=mid(match),kickoffUtc=fi[match]['kickoff_time'],logicalRow=row['_row'],sourceGroupingTeamId=tid(row['team_code']),actualMatchTeamId=existing,expectedMatchTeamId=proposed,actualAttributionQuality='CONFIRMED_PARTICIPANT' if existing else 'PENDING_REVIEW',proposedAttributionQuality='CONFIRMED_TRANSFER_WINDOW' if proposed else 'NOT_APPLICABLE' if status=='ZERO_MINUTE_OBSOLETE_FIXTURE_OBSERVATION' else 'PENDING_REVIEW',minutes=num(row['minutes']),goals=num(row['goals_scored']),assists=num(row['assists']),homeTeamId=tid(side[match]['home']),awayTeamId=tid(side[match]['away']),status=status,hiddenValidButWrong=existing is not None and proposed is not None and existing!=proposed,transferDate=transition['date'],transferFromTeam=transition['fromTeam'],transferToTeam=transition['toTeam'],dateEvidence=transition['summary'],sourceUrl=';'.join(used),reason='Inferred from official dated transfer and fixture date; raw source association remains immutable')
                    suggestions.append(item)
                    if same and (code,match) in match_evidence_index:
                        item['dateEvidence']+='; '+match_evidence_index[(code,match)]['summary']
                    obj=pid(code)+'/'+mid(match)
                    if existing is not None and proposed is not None and existing!=proposed:
                        issue('HIDDEN_WRONG_ATTRIBUTION',obj,'matchTeamId',existing,proposed,FPL_PATH+f"#row={row['_row']}; "+';'.join(used),'Current source grouping is the opponent/new club; participant membership alone falsely confirms historical side','Incremental provenance-backed matchTeamId correction; preserve rawJson/sourceGroupingTeamId and all metrics',severity='P1')
                    elif existing is None:
                        found=next((i for i in issues if i['objectId']==obj and i['kind']=='SOURCE_MEMBERSHIP'),None)
                        if found:
                            found['expected']=json.dumps(proposed); found['evidence']+='; '+';'.join(used)
                            found['repairStrategy']='Incremental historical matchTeamId restoration justified by official transfer date + fixture date; retain raw source grouping and all metrics' if proposed else 'Preserve the zero-minute source observation with null matchTeamId and NOT_APPLICABLE quality; do not invent an appearance' if status=='ZERO_MINUTE_OBSOLETE_FIXTURE_OBSERVATION' else 'Retain PENDING_REVIEW pending dated match evidence; preserve all source fields'
            # Unverified windows retain the old confirmed side in this diagnostic projection.
            effective=proposed if status=='OFFICIAL_TRANSFER_WINDOW_CONFIRMED' else existing
            if effective: corrected_scores[effective][code]+=num(row['goals_scored']) or 0
        table(proposal_name,suggestions)
        impact=[]
        for team,scores in sorted(corrected_scores.items()):
            maximum=max(scores.values()); winner=sorted((c for c,v in scores.items() if v==maximum),key=pid)[0]
            old=next(r for r in expected_leaders if r['teamId']==team)
            impact.append(dict(teamId=team,teamName=names[team.rsplit(':',1)[-1]],beforePlayerId=old['playerId'],beforeGoals=old['goals'],projectedPlayerId=pid(winner),projectedPlayerName=canonical[winner],projectedGoals=maximum,coverChanges=old['playerId']!=pid(winner),projectionStatus='PARTIAL_CONFIRMED_WINDOWS_ONLY'))
        table('team-cover-repair-impact.csv',impact)
        if args.fetch_evidence:
            source_dir=OUT/'official-source-pages'; source_dir.mkdir(exist_ok=True)
            urls=sorted({e[k] for e in evidence['transfers']+match_evidence for k in ['url','supportUrl'] if e.get(k)})
            def fetch_official(url):
                dest=source_dir/(hashlib.sha256(url.encode()).hexdigest()+'.bin.gz')
                try:
                    if dest.exists():
                        with gzip.open(dest,'rb') as f: body=f.read()
                    else:
                        request=urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0 FootballCloud read-only source audit'})
                        with urllib.request.urlopen(request,timeout=25) as response: body=response.read(20*1024*1024)
                        with gzip.open(dest,'wb') as f: f.write(body)
                    return dict(url=url,file=dest.relative_to(OUT).as_posix(),bytes=len(body),sha256=hashlib.sha256(body).hexdigest(),status='SAVED')
                except Exception as exc: return dict(url=url,status='FETCH_FAILED',error=str(exc))
            with ThreadPoolExecutor(max_workers=4) as pool:
                for result in pool.map(fetch_official,urls):
                    official_fetch.append(result)
                    print(f"Official source saved/reported: {len(official_fetch)}/{len(urls)} {result['status']}",flush=True)
            save('official-source-fetch.json',official_fetch)
    element_to_code=defaultdict(set)
    for row in fpl: element_to_code[row['element']].add(row['player_code'])
    summary=dict(runUtc=datetime.now(timezone.utc).isoformat(),readOnly=True,realSource=str(REAL),resourceSource=str(RESOURCES),fixtures=len(fixtures),fplRows=len(fpl),teamMatchRows=len(events),plSeasonRows=len(seasons),players=len(all_players),sharedPlayers=len(set(pl)&set(by_player)),teams=len(names),duplicateSourceKeys=duplicates,zipDifferences=zip_diff,orphanPlayerMatchRows=sum(r['fixture_code'] not in fi for r in fpl),fplTeamCrosswalkOneToOne=all(len(v)==1 for v in fpl_to_pl.values()) and len({next(iter(v)) for v in fpl_to_pl.values()})==20,orderedPairs=len(pairing),nonUnitOrderedPairs={str(k):v for k,v in pairing.items() if v!=1},pendingRows=len(pending),pendingPlayers=len(anomaly_groups),pendingPositiveMinuteRows=sum(r['minutes']>0 for r in pending),pendingGoals=sum(r['goals'] for r in pending),pendingAssists=sum(r['assists'] for r in pending),wasHomePresent='was_home' in fpl[0],opponentTeamPresent='opponent_team' in fpl[0],elementCollisions={k:sorted(v) for k,v in element_to_code.items() if len(v)>1},fixtureGoalTotal=sum(num(r['team_h_score'])+num(r['team_a_score']) for r in fixtures),fplGoalTotal=sum(num(r['goals_scored']) for r in fpl),fplOwnGoalTotal=sum(num(r['own_goals']) for r in fpl),fixtureTotalConservationFailures=sum(not r['totalMatches'] for r in conservation),fixtureAttributedConservationFailures=sum(not r['attributedSideMatches'] for r in conservation),sourceDifferences=dict(Counter(r['field']+':'+r['classification'] for r in differences)),sourceFplColumns=list(clean(fpl[0])),apiMode='OFFLINE' if args.offline else ('REFRESH' if args.refresh else 'CACHED_WHERE_AVAILABLE'))
    if not args.offline:
        cache=OUT/'api-cache'; cache.mkdir(exist_ok=True)
        def get(path):
            destination=cache/(hashlib.sha256(path.encode()).hexdigest()+'.json.gz')
            refresh_path=args.refresh or path.startswith('/health') or (args.refresh_catalog and re.match(r'/teams/[^/]+/players',path))
            if destination.exists() and not refresh_path:
                with gzip.open(destination,'rt',encoding='utf-8') as f: return json.load(f)['response']
            try:
                with urllib.request.urlopen(args.base_url.rstrip('/')+path,timeout=60) as response: body=json.load(response)
                with gzip.open(destination,'wt',encoding='utf-8') as f: json.dump(dict(path=path,observedUtc=datetime.now(timezone.utc).isoformat(),response=body),f,ensure_ascii=False)
                return body
            except Exception as exc:
                api_errors.append(dict(path=path,error=str(exc))); raise
        def query(path,**kw): return path+'?'+urllib.parse.urlencode(kw)
        def pages(path,entry_key=None,**kw):
            rows=[]; page=1
            while True:
                result=get(query(path,page=page,pageSize=100,**kw)); data=result['data']; part=data[entry_key] if entry_key else data
                rows.extend(part)
                if len(rows)>=result['meta']['total']: return rows
                if not part: raise RuntimeError('Empty page before total: '+path)
                page+=1
        health=get('/health'); save('health-start.json',health)
        release=health['data']['release']; pinned={'releaseId':release['releaseId']}
        for item in suggestions:
            item['publicationId']=release['realPublicationId']
            item['rowId']=release['realPublicationId']+'|'+item['playerId']+':'+item['matchId']
        table(proposal_name,suggestions)
        table('same-day-attribution-repair-proposals.csv',[i for i in suggestions if (i['playerId'].rsplit(':',1)[-1],i['matchId'].rsplit(':',1)[-1]) in match_evidence_index])
        applied={}; ledger_paths=[PROJECT/'audit/integrity-20261009/historical-repair-applied.json']+[Path(p) for p in args.applied_manifest]; real_package_hash=sha(archives[0])
        applied_provenance=[]
        for ledger_path in ledger_paths:
            if not ledger_path.is_file(): continue
            ledger=json.loads(ledger_path.read_text(encoding='utf-8'))
            if ledger.get('mode')!='apply' or ledger['publicationId']!=release['realPublicationId']:
                raise ValueError('Applied manifest mode/publication does not match audited release: '+str(ledger_path))
            for change in ledger['changes']:
                before=change['before']; after=change['after']; key=(before['playerId'].rsplit(':',1)[-1],before['matchId'].rsplit(':',1)[-1])
                raw=next(r for r in by_player[key[0]] if r['fixture_code']==key[1])
                original=tid(raw['team_code']) if raw['team_code'] in side[key[1]].values() else None
                expected_before=dict(id=release['realPublicationId']+'|'+before['playerId']+':'+before['matchId'],publicationId=release['realPublicationId'],sourceGroupingTeamId=tid(raw['team_code']),packageHash=real_package_hash,rawHash=hashlib.sha256(json.dumps(clean(raw),ensure_ascii=False,separators=(',',':')).encode('utf-8')).hexdigest(),minutes=num(raw['minutes']),goals=num(raw['goals_scored']),assists=num(raw['assists']),ownGoals=num(raw['own_goals']))
                for field,value in expected_before.items(): compare('APPLIED_SOURCE_GUARD',before['id'],field,before.get(field),value,str(ledger_path)+' + raw CSV')
                if key not in applied:
                    compare('APPLIED_SOURCE_GUARD',before['id'],'originalMatchTeamId',before['matchTeamId'],original,str(ledger_path))
                    compare('APPLIED_SOURCE_GUARD',before['id'],'originalQuality',before['quality'],'CONFIRMED_PARTICIPANT' if original else 'PENDING_REVIEW',str(ledger_path))
                else:
                    compare('APPLIED_CHAIN_GUARD',before['id'],'before',dict(matchTeamId=before['matchTeamId'],quality=before['quality']),applied[key],str(ledger_path))
                if after['matchTeamId'] and after['matchTeamId'] not in [tid(v) for v in side[key[1]].values()]: raise ValueError('Applied team outside fixture: '+before['id'])
                applied[key]=dict(matchTeamId=after['matchTeamId'],quality=after['quality'])
                applied_provenance.append(dict(rowId=before['id'],ledger=str(ledger_path),rawHash=before['rawHash'],matchTeamId=after['matchTeamId'],attributionQuality=after['quality']))
        table('applied-attribution-readback.csv',applied_provenance)
        def attribution(row):
            key=(row['player_code'],row['fixture_code'])
            if key in applied: return applied[key]['matchTeamId'],applied[key]['quality']
            valid=row['team_code'] in side[row['fixture_code']].values()
            return (tid(row['team_code']),'CONFIRMED_PARTICIPANT') if valid else (None,'PENDING_REVIEW')
        audited_team_totals=defaultdict(lambda:defaultdict(int)); audited_team_counts=defaultdict(lambda:defaultdict(int)); audited_sides={c:{tid(v):0 for v in s.values()} for c,s in side.items()}
        for row in fpl:
            team,quality=attribution(row); code=row['player_code']; match=row['fixture_code']
            if team:
                audited_team_totals[team][code]+=num(row['goals_scored']) or 0; audited_team_counts[team][code]+=1
                audited_sides[match][team]+=num(row['goals_scored']) or 0
                opponent=next(t for t in audited_sides[match] if t!=team); audited_sides[match][opponent]+=num(row['own_goals']) or 0
        current_conservation=[]
        for code,fixture in fi.items():
            expected={tid(side[code]['home']):num(fixture['team_h_score']),tid(side[code]['away']):num(fixture['team_a_score'])}
            compare('APPLIED_FIXTURE_GOALS',mid(code),'sides',audited_sides[code],expected,'Applied ledgers + raw player metrics, own-goal credited to opponent')
            current_conservation.append(dict(matchId=mid(code),homeGoals=audited_sides[code][tid(side[code]['home'])],awayGoals=audited_sides[code][tid(side[code]['away'])],sidesMatch=audited_sides[code]==expected))
        table('fixture-goal-conservation-after-repair.csv',current_conservation)
        source_issues=[dict(i,resolutionStatus='APPLIED' if tuple(part.rsplit(':',1)[-1] for part in i['objectId'].split('/')) in applied else 'PENDING') for i in issues if i['kind'] in ('SOURCE_MEMBERSHIP','HIDDEN_WRONG_ATTRIBUTION')]
        table('issues-source-baseline.csv',source_issues)
        issues[:]=[i for i in issues if i['kind'] not in ('SOURCE_MEMBERSHIP','HIDDEN_WRONG_ATTRIBUTION') or tuple(part.rsplit(':',1)[-1] for part in i['objectId'].split('/')) not in applied]
        summary.update(appliedAttributionRows=len(applied),appliedManifestPaths=[str(p) for p in ledger_paths if p.is_file()],currentFixtureAttributedConservationFailures=sum(not r['sidesMatch'] for r in current_conservation),remainingPendingAttributionRows=sum(attribution(r)[1]=='PENDING_REVIEW' for r in fpl),notApplicableAttributionRows=sum(attribution(r)[1]=='NOT_APPLICABLE' for r in fpl))
        source_associations=set()
        for code,rows in by_player.items():
            source_associations.update((pid(code),tid(r['team_code']),'SOURCE_GROUPING') for r in rows)
        source_associations.update((pid(code),tid(r['team_id']),'SEASON_ASSOCIATION') for code,r in pl.items())
        source_pairs={(p,t) for p,t,kind in source_associations}; appearance_rows=defaultdict(list)
        for raw in fpl:
            team,quality=attribution(raw)
            if team and (num(raw['minutes']) or 0)>0 and quality.startswith('CONFIRMED'):
                appearance_rows[(pid(raw['player_code']),team)].append(raw)
        appearance_proposals=[]
        for (player,team),rows in sorted(appearance_rows.items()):
            rows.sort(key=lambda r:fi[r['fixture_code']]['kickoff_time']); first=rows[0]; last=rows[-1]
            player_code=player.rsplit(':',1)[-1]
            urls=sorted({s['sourceUrl'] for s in suggestions if s['playerId']==player and s['expectedMatchTeamId']==team})
            appearance_proposals.append(dict(publicationId=release['catalogPublicationId'],membershipId=release['catalogPublicationId']+'|MEMBER:MATCH_APPEARANCE:'+player+':'+team.rsplit(':',1)[-1],playerId=player,playerName=canonical[player_code],teamId=team,teamName=names[team.rsplit(':',1)[-1]],seasonId=SEASON,associationType='MATCH_APPEARANCE',positiveMinuteAppearances=len(rows),minutes=sum(num(r['minutes']) or 0 for r in rows),goals=sum(num(r['goals_scored']) or 0 for r in rows),fplAssists=sum(num(r['assists']) or 0 for r in rows),firstMatchId=mid(first['fixture_code']),firstKickoffUtc=fi[first['fixture_code']]['kickoff_time'],lastMatchId=mid(last['fixture_code']),lastKickoffUtc=fi[last['fixture_code']]['kickoff_time'],sourcePath=first['_path'],logicalRow=first['_row'],packageHash=real_package_hash,evidenceRef=first['_path']+'#row='+str(first['_row'])+';'+mid(first['fixture_code']),officialUrls=';'.join(urls),missingFromSourceAssociations=(player,team) not in source_pairs,sourceGroupingTeamIds=';'.join(sorted({tid(r['team_code']) for r in by_player[player_code]})),plGroupingTeamId=tid(pl[player_code]['team_id']) if player_code in pl else ''))
        table('catalog-match-appearance-proposals.csv',appearance_proposals)
        appearance_teams=defaultdict(set)
        for player,team in appearance_rows: appearance_teams[player].add(team)
        multi_players=[dict(playerId=p,name=canonical[p.rsplit(':',1)[-1]],appearanceTeams=';'.join(sorted(teams)),sourceAssociationTeams=';'.join(sorted(t for q,t in source_pairs if q==p)),missingTeams=';'.join(sorted(t for t in teams if (p,t) not in source_pairs))) for p,teams in sorted(appearance_teams.items()) if len(teams)>1]
        table('catalog-multi-team-season-evidence.csv',multi_players)
        online_associations=set(); catalog_team_rows=[]
        for code in sorted(names,key=int):
            rows=pages('/teams/'+tid(code)+'/players',seasonId=SEASON,**pinned)
            catalog_team_rows.extend(dict(teamId=tid(code),playerId=r['player']['id'],associationType=r['associationType'],evidenceRef=r.get('evidenceRef')) for r in rows)
            online_associations.update((r['player']['id'],tid(code),r['associationType']) for r in rows)
        compare('CATALOG_SOURCE_ASSOCIATIONS','SEASON','allOriginalAssociations',sorted(r for r in online_associations if r[2] in ('SOURCE_GROUPING','SEASON_ASSOCIATION')),sorted(source_associations),'Raw R2/R4 association types remain immutable after attribution correction')
        missing_live=[]
        live_pairs={(p,t) for p,t,kind in online_associations}
        for item in appearance_proposals:
            pair=(item['playerId'],item['teamId'])
            if pair not in live_pairs:
                missing_live.append(item)
                issue('CATALOG_HISTORICAL_APPEARANCE_MISSING',item['playerId'],'seasonTeamIds',sorted(t for p,t in live_pairs if p==item['playerId']),item['teamId'],item['evidenceRef']+';'+item['officialUrls'],'Catalog derives only SOURCE_GROUPING/SEASON_ASSOCIATION; source snapshot team hides historical positive-minute appearances','Add distinct MATCH_APPEARANCE membership from confirmed positive-minute rows; retain both original association types and exclude zero-minute observations',severity='P2')
        for player,team,kind in online_associations:
            if kind=='MATCH_APPEARANCE': compare('CATALOG_MATCH_APPEARANCE_VALID',player,'team',True,(player,team) in appearance_rows,'Confirmed positive-minute appearance pair')
        table('catalog-team-api-associations.csv',catalog_team_rows); table('catalog-missing-historical-team-proposals.csv',missing_live)
        actual_appearance={(p,t) for p,t,kind in online_associations if kind=='MATCH_APPEARANCE'}
        summary.update(catalogSourceAssociationCount=len(source_associations),catalogPositiveMinutePlayerTeamPairs=len(appearance_rows),catalogApiMatchAppearancePairs=len(actual_appearance),catalogMultiTeamPlayers=len(multi_players),catalogAppearancePairsMissingFromSourceAssociations=sum(r['missingFromSourceAssociations'] for r in appearance_proposals),catalogAppearancePairsMissingFromApi=len(missing_live))
        if actual_appearance and not args.catalog_audit:
            compare('CATALOG_MATCH_APPEARANCE_SET','SEASON','playerTeamPairs',sorted(actual_appearance),sorted(appearance_rows),'Complete post-migration confirmed positive-minute pair set')
        if args.catalog_audit:
            compare('CATALOG_MATCH_APPEARANCE_SET','SEASON','playerTeamPairs',sorted(actual_appearance),sorted(appearance_rows),'All confirmed positive-minute pairs, zero-minute rows excluded')
            expected_pairs=source_pairs|set(appearance_rows); roster_rows=[]; seen_players=set()
            for code in sorted(names,key=int):
                team=tid(code); rows=pages('/teams/'+team+'/players',seasonId=SEASON,associationType='SEASON_ROSTER',**pinned)
                actual=[r['player']['id'] for r in rows]; expected=sorted(p for p,t in expected_pairs if t==team)
                compare('SEASON_ROSTER',team,'playerIdSet',sorted(actual),expected,'Union of same-publication/season SOURCE_GROUPING, SEASON_ASSOCIATION and MATCH_APPEARANCE')
                compare('SEASON_ROSTER_DEDUP',team,'duplicates',len(actual)-len(set(actual)),0,'Virtual roster pagination and count must both use DISTINCT player')
                roster_rows.append(dict(teamId=team,count=len(actual),distinctCount=len(set(actual)),expectedCount=len(expected))); seen_players.update(actual)
            compare('SEASON_ROSTER_PLAYER_COVERAGE','SEASON','allPlayers',sorted(seen_players),sorted(pid(c) for c in all_players),'Includes 219 FPL-only players without a PL season row')
            table('catalog-season-roster-coverage.csv',roster_rows); summary['catalogSeasonRosterPlayers']=len(seen_players)
        api_matches=pages('/matches',seasonId=SEASON,**pinned); compare('FIXTURE_COUNT','SEASON','count',len(api_matches),len(fixtures),'API /matches')
        compare('FIXTURE_ID_SET','SEASON','IDs',sorted(r['id'] for r in api_matches),sorted(mid(c) for c in fi),'API /matches vs fixture code')
        for row in api_matches:
            code=row['id'].rsplit(':',1)[-1]
            if code not in fi: continue
            raw=fi[code]; expectation=dict(homeTeamId=tid(side[code]['home']),awayTeamId=tid(side[code]['away']),kickoffUtc=raw['kickoff_time'],sourceGameweek=num(raw['event']),homeGoals=num(raw['team_h_score']),awayGoals=num(raw['team_a_score']),finished=raw['finished'].lower()=='true',rawFields=clean(raw))
            for field,value in expectation.items(): compare('FIXTURE_VALUE',row['id'],field,row.get(field),value,FIX_PATH+f"#row={raw['_row']}")
        online_standings=get(query('/standings',seasonId=SEASON,**pinned))['data']['entries']
        compare('STANDINGS','SEASON','allEntries',online_standings,standings,'independent-standings.csv; 3/1/0; GD/GF; same rule')
        api_teams=pages('/teams',seasonId=SEASON,**pinned); api_players=pages('/players',competitionId=COMP,seasonId=SEASON,**pinned)
        compare('TEAM_ID_SET','SEASON','IDs',sorted(r['id'] for r in api_teams),sorted(tid(c) for c in names),'API /teams vs R3')
        compare('PLAYER_ID_SET','SEASON','IDs',sorted(r['id'] for r in api_players),sorted(pid(c) for c in all_players),'API /players vs PL/FPL union')
        for row in api_teams: compare('TEAM_IDENTITY',row['id'],'name',row['name'],names.get(row['sourceId']),'R3 name')
        position_records=[]
        source_to_chinese={'GKP':'门将','GK':'门将','Goalkeeper':'门将','DEF':'后卫','Defender':'后卫','MID':'中场','Midfielder':'中场','FWD':'前锋','Forward':'前锋'}
        for row in api_players:
            code=row['sourceId']; compare('PLAYER_IDENTITY',row['id'],'name',row['name'],canonical.get(code),'FPL-first canonical code/name; PL-only fallback')
            expected=by_player[code][0]['position'] if code in by_player else pl[code]['position']
            compare('PLAYER_POSITION',row['id'],'position',row.get('position'),expected,'Source observation position; FPL-first canonical identity')
            position_records.append(dict(playerId=row['id'],sourcePosition=expected,apiPosition=row.get('position'),expectedChineseLabel=source_to_chinese.get(expected,'未标注'),source=FPL_PATH if code in by_player else pl[code]['_path']))
        table('real-position-source-api-evidence.csv',position_records)
        summary['realPositionChineseCoverage']=dict(Counter(r['expectedChineseLabel'] for r in position_records))
        tasks=[('match',c,query('/matches/'+mid(c),**pinned)) for c in fi]+[('player',c,query('/players/'+pid(c)+'/statistics',seasonId=SEASON,**pinned)) for c in all_players]
        responses={}; done=0
        print(f'Full API audit: {len(tasks)} fixture/player detail requests',flush=True)
        with ThreadPoolExecutor(max_workers=max(1,min(args.workers,8))) as pool:
            futures={pool.submit(get,path):(kind,code) for kind,code,path in tasks}
            for future in as_completed(futures):
                key=futures[future]
                try: responses[key]=future.result()['data']
                except Exception as exc:
                    issue('API_FETCH_FAILURE',str(key),'response',str(exc),'Complete response',tasks[0][2] if not key else str(key),'The full API audit could not read this object','Resolve the endpoint/cache error and rerun with --refresh',severity='P1')
                done+=1
                if done%100==0: print(f'API details {done}/{len(tasks)}',flush=True)
        matched_row_keys=set(); match_route_rows=0; player_route_rows=0
        def check_player_match(row,origin):
            code=row['playerId'].rsplit(':',1)[-1]; match=row['matchId'].rsplit(':',1)[-1]
            candidates=[r for r in by_player.get(code,[]) if r['fixture_code']==match]
            if not candidates:
                issue('API_ORPHAN',row['playerId']+'/'+row['matchId'],'record',origin,'source record',origin,'Unknown published key','Inspect publication'); return
            raw=candidates[0]; key=(code,match); matched_row_keys.add(key); expected_team,expected_quality=attribution(raw); valid=expected_team is not None
            expectation={field:raw[source] if field=='fplElement' else num(raw[source]) for field,source in API_FIELDS.items()}
            expectation.update(sourceGroupingTeamId=tid(raw['team_code']),matchTeamId=expected_team,attributionQuality=expected_quality,rawFields=clean(raw),sourcePath=raw['_path'],logicalRow=raw['_row'])
            if origin.startswith('/players/'):
                fixture=fi[match]; is_home=expected_team==tid(side[match]['home'])
                expectation.update(kickoffUtc=fixture['kickoff_time'],gameweek=num(fixture['event']),homeTeamId=tid(side[match]['home']),awayTeamId=tid(side[match]['away']),homeGoals=num(fixture['team_h_score']),awayGoals=num(fixture['team_a_score']),finished=fixture['finished'].lower()=='true',opponentTeamId=tid(side[match]['away'] if is_home else side[match]['home']) if valid else None,venue=('HOME' if is_home else 'AWAY') if valid else None)
            for field,value in expectation.items(): compare('PLAYER_MATCH_VALUE',row['playerId']+'/'+row['matchId'],field,row.get(field),value,origin+f" sourceRow={raw['_row']}")
        for (kind,code),data in responses.items():
            if kind=='match':
                raw_events=[r for r in events if r['matchId']==code]
                compare('TEAM_MATCH_COUNT',mid(code),'count',len(data['teamStatistics']),2,'API match detail')
                for row in data['teamStatistics']:
                    matches=[r for r in raw_events if tid(r['team_id'])==row['teamId']]
                    if matches: compare('TEAM_MATCH_RAW',mid(code)+'/'+row['teamId'],'rawFields',row['rawFields'],clean(matches[0]),matches[0]['_path']+f"#row={matches[0]['_row']}")
                compare('MATCH_PLAYER_COUNT',mid(code),'count',len(data['playerStatistics']),len(by_match[code]),'API match detail vs source')
                compare('MATCH_PLAYER_KEY_SET',mid(code),'keys',sorted(r['playerId'] for r in data['playerStatistics']),sorted(pid(r['player_code']) for r in by_match[code]),'API match detail vs source')
                for row in data['playerStatistics']: check_player_match(row,'/matches/'+mid(code)); match_route_rows+=1
            else:
                rows=data.get('playerMatches',[]); player_route_rows+=len(rows)
                compare('PLAYER_MATCH_COUNT',pid(code),'count',len(rows),len(by_player.get(code,[])),'API statistics')
                compare('PLAYER_MATCH_KEY_SET',pid(code),'keys',sorted(r['matchId'] for r in rows),sorted(mid(r['fixture_code']) for r in by_player.get(code,[])),'API statistics vs source')
                expected={field:global_totals[code][source] for field,source in [('appearancesMinutesPositive','appearancesMinutesPositive'),('minutes','minutes'),('goals','goals_scored'),('fplAssists','assists')]}
                expected.update(observedRows=len(by_player.get(code,[])),minutesKnownRows=sum(num(r['minutes']) is not None for r in by_player.get(code,[])),goalsKnownRows=sum(num(r['goals_scored']) is not None for r in by_player.get(code,[])),assistsKnownRows=sum(num(r['assists']) is not None for r in by_player.get(code,[])),definitionVersion='real-pl-definitions-v1')
                compare('PLAYER_TOTALS',pid(code),'fplDerived',data.get('fplDerived'),expected,'FPL individual source rows')
                compare('PLAYER_SEASON_COUNT',pid(code),'count',len(data['plSeasonObservations']),int(code in pl),'PL season union')
                for row in data['plSeasonObservations']:
                    raw=pl[code]
                    compare('PLAYER_SEASON_RAW',pid(code),'rawFields',row['rawFields'],clean(raw),raw['_path']+f"#row={raw['_row']}")
                    for field,source in [('plGoals','goals'),('plGoalAssists','goalAssists'),('appearances','appearances'),('timePlayed','timePlayed')]: compare('PLAYER_SEASON_VALUE',pid(code),field,row[field],num(raw[source]),raw['_path'])
                for row in rows: check_player_match(row,'/players/'+pid(code)+'/statistics')
        leaderboard_counts={}
        for metric,source in METRICS.items():
            source_totals={c:num(r[source]) for c,r in pl.items() if num(r[source]) is not None} if metric=='PL_GOAL_ASSISTS' else {c:v[source] for c,v in global_totals.items() if v.get(source) is not None}
            expected=[dict(rank=i+1,playerId=pid(c),value=source_totals[c],observedRows=1 if metric=='PL_GOAL_ASSISTS' else len(by_player[c])) for i,c in enumerate(sorted(source_totals,key=lambda c:(-source_totals[c],pid(c))))]
            online=pages('/leaderboards',entry_key='entries',seasonId=SEASON,metricDefinitionId=metric,**pinned)
            compare('GLOBAL_LEADERBOARD',metric,'allEntries',online,expected,'Same definition source totals, ID stable ties')
            leaderboard_counts[metric]=len(online)
            print(f'Leaderboard checked: {metric} ({len(online)} entries)',flush=True)
        after_leaders=[]
        for row in expected_leaders:
            code=row['teamId'].rsplit(':',1)[-1]; scores=audited_team_totals[row['teamId']]
            expected=[dict(rank=i+1,playerId=pid(c),value=scores[c],observedRows=audited_team_counts[row['teamId']][c]) for i,c in enumerate(sorted(scores,key=lambda c:(-scores[c],pid(c))))]
            online=pages('/leaderboards',entry_key='entries',seasonId=SEASON,metricDefinitionId='FPL_GOALS',teamId=tid(code),**pinned)
            compare('TEAM_GOALS_LEADERBOARD',tid(code),'allEntries',online,expected,'Source FPL goals + applied attribution; independent audited totals')
            leader=expected[0]; after_leaders.append(dict(teamId=tid(code),teamName=names[code],playerId=leader['playerId'],playerName=canonical[leader['playerId'].rsplit(':',1)[-1]],goals=leader['value'],coverChanges=row['playerId']!=leader['playerId'],portraitDisplayId=portrait.get(leader['playerId'])))
        table('team-cover-leaders-after-repair.csv',after_leaders)
        if args.game_audit:
            summary['gameAudit']=audit_game(get,query,release,args,compare,issue)
        end=get('/health') if args.refresh else get(query('/health',auditPhase='end'))
        save('health-end.json',end)
        compare('RELEASE_STABILITY','RELEASE','release',end['data']['release'],release,'health at start/end')
        summary.update(apiFixtureDetailCount=sum(k[0]=='match' for k in responses),apiPlayerStatisticsCount=sum(k[0]=='player' for k in responses),apiMatchRoutePlayerRows=match_route_rows,apiPlayerRoutePlayerRows=player_route_rows,apiUniquePlayerMatchKeys=len(matched_row_keys),apiLeaderboardCounts=leaderboard_counts,release=release,apiErrors=api_errors)
    table('issues.csv',issues); summary.update(checks=dict(checks),issueCounts=dict(Counter(r['kind'] for r in issues)),totalIssues=len(issues),historicalProposals=len(suggestions),historicalProposalStatuses=dict(Counter(r['status'] for r in suggestions)),hiddenWrongRows=sum(r['hiddenValidButWrong'] for r in suggestions),restorablePendingRows=sum(r['actualMatchTeamId'] is None and r['expectedMatchTeamId'] is not None for r in suggestions),sameDefinitionApiComparisonFailures=sum(i['kind'] not in ('SOURCE_MEMBERSHIP','HIDDEN_WRONG_ATTRIBUTION','CATALOG_HISTORICAL_APPEARANCE_MISSING') for i in issues))
    save('summary.json',summary)
    print(json.dumps({k:v for k,v in summary.items() if k not in ['sourceFplColumns']},ensure_ascii=False,indent=2),flush=True)

if __name__=='__main__': main()
