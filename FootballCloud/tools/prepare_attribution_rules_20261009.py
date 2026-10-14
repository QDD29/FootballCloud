"""Publish reviewed attribution decisions for repeat imports of the exact source package."""
import json
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
changes=[]
for name in ['historical-repair-applied.json','same-day-repair-applied.json']:
    path=ROOT/'audit/integrity-20261009'/name
    if path.exists():changes.extend(json.loads(path.read_text(encoding='utf-8'))['changes'])
dest=ROOT/'football-services/src/main/resources/real/historical-attribution.tsv'
dest.parent.mkdir(parents=True,exist_ok=True)
lines=['# Exact-package, search-independent historical corrections. Evidence: audit/integrity-20261009/historical-repair-applied.json']
for row in changes:
    b=row['before'];a=row['after'];e=row['evidence']
    fields=[b['packageHash'],b['playerId'],b['matchId'],b['sourceGroupingTeamId'],b['matchTeamId'] or '',b['quality'],a['matchTeamId'] or '',a['quality'],e['sourceUrl']]
    assert all('\t' not in f and '\n' not in f for f in fields)
    lines.append('\t'.join(fields))
dest.write_text('\n'.join(lines)+'\n',encoding='utf-8')
print('Repeat-import rules:',len(lines)-1)
