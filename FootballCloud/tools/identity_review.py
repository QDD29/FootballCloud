"""Read-only final evidence extraction. Title matches alone never confirm identity."""
import csv
import hashlib
import io
import json
import re
import zipfile
from datetime import datetime, date, timedelta
from urllib.request import Request, urlopen
from http_client import ROOT
from review_player_identities import normalize


def corroborate(game_id, name, birthdate, official):
    try:
        full_name = official.get('commonName') or ' '.join(filter(None, [official.get('firstName'), official.get('lastName')]))
        actual_birth = datetime.strptime(official['birthdate'], '%m/%d/%Y %H:%M').date().isoformat()
        return (str(official['id']) == game_id.split(':')[-1]
                and normalize(name) == normalize(full_name)
                and birthdate == actual_birth)
    except (ValueError, KeyError, TypeError):
        return False


def main():
    folder = ROOT / '.runtime/player-identity-review'
    config = json.loads((ROOT / '.local/runtime.json').read_text(encoding='utf-8-sig'))
    with zipfile.ZipFile(config['gameZip']) as archive:
        path = next(n for n in archive.namelist() if n.endswith('/pl_players_full_from_save.csv'))
        raw = {r['playerid']: r for r in csv.DictReader(io.TextIOWrapper(archive.open(path), encoding='utf-8-sig'))}
    items = json.loads((folder / 'official-review.json').read_text(encoding='utf-8'))['items']
    with (ROOT / 'audit/media/display_mapping_review.csv').open(encoding='utf-8-sig') as stream:
        # Club-name aliases are used only to compare historical club labels.
        # The old player portrait mapping never confirms a player identity.
        team_aliases = {normalize(r['real_team_name']): normalize(r['fc_team_name'])
                        for r in csv.DictReader(stream) if r['record_type'] == 'TEAM'}
    verified, pending = [], []
    for item in items:
        if 'officialEvidence' not in item:
            continue
        game = item['game'][0]
        url = item['officialEvidence'][1]['url']
        cache = folder / (item['name'].replace(' ', '-') + '-ea.html')
        try:
            real = item['real'][0]
            name = normalize(game['name'])
            if normalize(real['name']) != name or not normalize(item['officialEvidence'][0]['title']).startswith(name + ' '):
                raise ValueError('Official REAL identity name differs')
            if not any(team_aliases.get(normalize(t), normalize(t)) == normalize(game['team']) for t in real['teams']):
                raise ValueError('Historical club membership differs without transfer evidence')
            if cache.exists():
                body = cache.read_bytes()
            else:
                with urlopen(Request(url, headers={'User-Agent': 'FootballCloud academic identity review'}), timeout=25) as response:
                    body = response.read(2000000)
                cache.write_bytes(body)
            match = re.search(r'<script[^>]+id="__NEXT_DATA__"[^>]*>(.*?)</script>', body.decode('utf-8'), re.S)
            if not match:
                raise ValueError('Structured player record absent')
            data = json.loads(match.group(1))['props']['pageProps']['ratingsEntries']['items']
            official = next(p for p in data if str(p['id']) == game['id'].split(':')[-1])
            birthday = (date(1582, 10, 14) + timedelta(days=int(raw[game['id'].split(':')[-1]]['birthdate']))).isoformat()
            if not corroborate(game['id'], game['name'], birthday, official):
                raise ValueError('Official record ID/name/birthday differs from raw FC snapshot')
            verified.append({'realPlayerId': item['real'][0]['id'], 'gamePlayerId': game['id'],
                'name': game['name'], 'rawFcBirthDate': birthday, 'officialBirthDate': birthday,
                'realTeams': item['real'][0]['teams'], 'gameTeam': game['team'],
                'officialSources': [e['url'] for e in item['officialEvidence']],
                'officialTitles': [e['title'] for e in item['officialEvidence']],
                'bodySha256': hashlib.sha256(body).hexdigest(),
                'review': 'Author reviewed: unique full name, historical club, PL official ID page, EA structured ID/name and independently matching FC birthdate. No new ratings imported.'})
        except Exception as error:
            pending.append({'gamePlayerId': game['id'], 'reason': type(error).__name__, 'httpStatus': getattr(error, 'code', None)})
            if getattr(error, 'code', None) in (403, 429):
                break
    report = {'verified': verified, 'pending': pending, 'notVerifiedByNameAlone': True,
              'note': 'No database writes. REAL birthdate is absent; birthday check is FC snapshot versus EA official record.'}
    (folder / 'verified-manifest.json').write_bytes((json.dumps(report, ensure_ascii=False, indent=2) + '\n').encode('utf-8'))
    print(json.dumps({'verified': len(verified), 'pending': len(pending)}), flush=True)


if __name__ == '__main__':
    main()
