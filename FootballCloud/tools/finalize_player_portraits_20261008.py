"""Build auditable presentation-only portrait aliases, local assets first."""
import csv
import hashlib
import io
import json
import re
import unicodedata
import zipfile
from supplement_player_portraits_20261008 import ROOT, DATA, ASSETS, AUDIT, catalog

def norm(value):
    return ''.join(c for c in unicodedata.normalize('NFKD', value).lower() if c.isalnum())

def main():
    mapping_path = ASSETS / 'media-display-map.js'
    text = mapping_path.read_text(encoding='utf-8')
    # Idempotently remove this script's previous generated blocks.
    text = re.sub(r'\n  /\* 20261008 local portrait additions \*/.*?/\* end local additions \*/\n', '\n', text, flags=re.S)
    text = re.sub(r'\n  /\* 20261008 official portrait additions \*/.*?/\* end official additions \*/\n', '\n', text, flags=re.S)
    text = text.replace('    playerPortraits: Object.freeze(playerPortraits),\n', '')
    existing = set(re.findall(r'"REAL:PL:PLAYER:(\d+)": "GAME:FC26:PLAYER:\d+"', text))
    teams = dict(re.findall(r'"REAL:PL:TEAM:(\d+)": "GAME:FC26:TEAM:(\d+)"', text))
    people = catalog()
    real = {}
    for path in (DATA / 'pl_stats').glob('*/players_stats/*.csv'):
        for row in csv.DictReader(path.open(encoding='utf-8-sig')):
            real.setdefault(row['playerId'], set()).add((row['playerName'], teams.get(row['team_id'])))
    for row in csv.DictReader((DATA / 'fpl_scraper/fpl_stats/_merged/players/2025-26_all_players_gw.csv').open(encoding='utf-8-sig')):
        real.setdefault(row['player_code'], set()).add((row['first_name']+' '+row['second_name'], teams.get(row['team_code'])))
    archive = ROOT.parent / '球员球队联赛资源数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip'
    with zipfile.ZipFile(archive) as z:
        def rows(suffix):
            return list(csv.DictReader(io.StringIO(z.read(next(n for n in z.namelist() if n.endswith('/'+suffix))).decode('utf-8-sig'))))
        targets, stats = rows('player_targets.csv'), rows('stats_with_images.csv')
    local = []
    for target in targets:
        png = ASSETS / f"media/heads/p{target['playerid']}.png"
        if not png.exists():
            continue
        fc_teams = {row['teamid'] for row in stats if row['playerid'] == target['playerid']}
        fc_teams.add(target['current_teamid'])
        candidates = [(ident, name, team) for ident, values in real.items() for name, team in values if ident not in existing and norm(name) == norm(target['player_name']) and team and team in fc_teams]
        unique = {row[0] for row in candidates}
        if len(unique) == 1 and sum(norm(p['player_name']) == norm(target['player_name']) for p in targets) == 1:
            ident, name, team = candidates[0]
            local.append({'id':ident, 'name':name, 'fc_id': target['playerid'], 'fc_name':target['player_name'], 'same_team_fc_id':team, 'evidence':'Unique normalized full name and same reviewed team via FC stats_with_images.csv plus local PL/FPL season records; presentation only', 'local_path':png.relative_to(ASSETS.parent).as_posix(), 'sha256':hashlib.sha256(png.read_bytes()).hexdigest()})
    new_local = {row['id'] for row in local}
    downloaded = json.loads((AUDIT / 'download-audit.json').read_text(encoding='utf-8'))['results']
    remote = [row for row in downloaded if row['status'] == 'downloaded' and row['id'] not in new_local]
    aliases = {f"REAL:PL:PLAYER:{row['id']}":f"GAME:FC26:PLAYER:{row['fc_id']}" for row in local}
    block = '\n  /* 20261008 local portrait additions */\n  Object.assign(player, ' + json.dumps(aliases, ensure_ascii=False, indent=2) + ');\n  /* end local additions */\n'
    official = {f"REAL:PL:PLAYER:{row['id']}":row['local_path'] for row in remote}
    block += '\n  /* 20261008 official portrait additions */\n  const playerPortraits = ' + json.dumps(official, ensure_ascii=False, indent=2) + ';\n  /* end official additions */\n'
    text = text.replace('  global.fcMediaDisplayMap = Object.freeze({', block+'  global.fcMediaDisplayMap = Object.freeze({\n    playerPortraits: Object.freeze(playerPortraits),')
    mapping_path.write_text(text, encoding='utf-8')
    resolved = existing | new_local | {row['id'] for row in remote}
    unresolved = [row for row in downloaded if row['id'] not in resolved]
    for row in unresolved:
        row['reason_category'] = 'network_affected' if any('10054' in error or 'timed out' in error for error in row.get('errors',[])) else 'official_endpoint_unavailable'
    summary = {'universe':len(people), 'existing':len(existing), 'local_added':len(local), 'official_added':len(remote), 'total_with_portraits':len(resolved), 'remaining':len(set(people)-resolved), 'remaining_network_affected':sum(row['reason_category']=='network_affected' for row in unresolved), 'remaining_official_endpoint_unavailable':sum(row['reason_category']=='official_endpoint_unavailable' for row in unresolved), 'official_source_example':'https://www.premierleague.com/en/players/622758/aaron-anselmino/overview', 'local_additions':local, 'official_additions':remote, 'unresolved':unresolved}
    (AUDIT / 'final-coverage.json').write_text(json.dumps(summary, ensure_ascii=False, indent=2),encoding='utf-8')
    with (AUDIT / 'remaining-missing.csv').open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.writer(f);w.writerow(['source_id','player_name','reason_category','reason'])
        for row in unresolved: w.writerow([row['id'],row['name'],row['reason_category'],'; '.join(row.get('errors',[]))])
    print(json.dumps({k:v for k,v in summary.items() if k not in ('local_additions','official_additions','unresolved')},ensure_ascii=False))

if __name__ == '__main__':
    main()
