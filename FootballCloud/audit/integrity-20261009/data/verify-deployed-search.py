"""GET-only deployed name aliases and team-filter pagination checks."""
from pathlib import Path
from datetime import datetime, timezone
import csv,json,urllib.request,urllib.parse,unicodedata
OUT=Path(__file__).resolve().parent; PROJECT=OUT.parents[2]
BASE='http://127.0.0.1:8088/football-portal/api/v1'
checks=[]; failures=[]; responses=[]
def get(path,**params):
    url=BASE+path+('?' + urllib.parse.urlencode(params) if params else '')
    with urllib.request.urlopen(url,timeout=45) as r: result=json.load(r)
    responses.append(dict(url=url,response=result)); return result
release=get('/health')['data']['release']; pin=dict(releaseId=release['releaseId'])
SEASON='REAL:PL:SEASON:2025-26'
def check(kind,obj,actual,expected):
    row=dict(kind=kind,object=obj,actual=actual,expected=expected,passed=actual==expected)
    checks.append(row)
    if not row['passed']: failures.append(row)
def collect(path,**filters):
    rows=[]; page=1; previous_total=None
    while True:
        r=get(path,page=page,pageSize=7,**pin,**filters); total=r['meta']['total']; part=r['data']
        check('PAGE_TOTAL_STABLE',path+str(filters),total,total if previous_total is None else previous_total)
        check('PAGE_SIZE',path+str(page),len(part),min(7,max(0,total-len(rows))))
        rows+=part; previous_total=total
        if len(rows)>=total: break
        if not part: raise RuntimeError('Early empty page')
        page+=1
    check('PAGINATION_COUNT',path+str(filters),len(rows),total)
    ids=[r['player']['id'] if 'player' in r else r['id'] for r in rows]
    check('PAGINATION_DEDUP',path+str(filters),len(set(ids)),len(ids))
    return ids
for keyword,code in [('Casemiro','61256'),('Morato','485047'),('Beto','486385'),('Savinho','510281'),('Savio','510281'),('Sávio','510281'),('CASEMIRO','61256')]:
    check('COMMON_NAME_SEARCH',keyword,collect('/players',keyword=keyword),['REAL:PL:PLAYER:'+code])
aliases={}
for line in (PROJECT/'football-persistence/src/main/resources/catalog/player-search-names.tsv').read_text(encoding='utf-8').splitlines():
    if line and not line.startswith('#'):
        key,names=line.split('\t',1); aliases[key]=names.split('|')
def norm(s): return ''.join(c for c in unicodedata.normalize('NFKD',s).casefold() if c.isalnum())
coverage=list(csv.DictReader((OUT/'catalog-season-roster-coverage.csv').open(encoding='utf-8-sig')))
for row in coverage:
    team=row['teamId']; roster=collect('/teams/'+team+'/players',seasonId=SEASON,associationType='SEASON_ROSTER')
    actual=collect('/players',teamId=team,seasonId=SEASON)
    check('TEAM_FILTER_ROSTER_SET',team,sorted(actual),sorted(roster))
    for keyword in ['a','o','Casemiro','Morato','Beto','Savinho']:
        expected=sorted(p for p in roster if any(norm(keyword) in norm(n) for n in aliases[p]))
        actual=collect('/players',teamId=team,seasonId=SEASON,keyword=keyword)
        check('TEAM_FILTER_KEYWORD_SET',team+' '+keyword,sorted(actual),expected)
end=get('/health')['data']['release']; check('RELEASE_STABILITY','release',end,release)
result=dict(observedUtc=datetime.now(timezone.utc).isoformat(),readOnly=True,pageSize=7,teams=len(coverage),requests=len(responses),checks=len(checks),failureCount=len(failures),release=release,failures=failures,results=checks)
(OUT/'deployed-search-verification.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
(OUT/'deployed-search-responses.json').write_text(json.dumps(responses,ensure_ascii=False),encoding='utf-8')
print(json.dumps({k:v for k,v in result.items() if k!='results'},ensure_ascii=False,indent=2))
raise SystemExit(bool(failures))
