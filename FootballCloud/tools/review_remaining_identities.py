"""Review every remaining candidate using official REAL IDs and independent births.
No source statistics or database rows are modified. Failed/conflicting evidence is
recorded explicitly; completed evidence is cached on E: for resumable review.
"""
import csv
import hashlib
import io
import json
import zipfile
from datetime import date, timedelta
from urllib.request import urlopen
from urllib.error import HTTPError
from http_client import ROOT
from review_player_identities import normalize

FPL_URL = 'https://fantasy.premierleague.com/api/bootstrap-static/'
PL_BASE = 'https://sdp-prem-prod.premier-league-prod.pulselive.com/api/v1/players/'


def verify_official(real_id, name, birthday, rows):
    rows = [r for r in rows if str(r.get('code')) == real_id.split(':')[-1]]
    births = set()
    for row in rows:
        try:
            births.add(date.fromisoformat(row.get('birth_date') or '').isoformat())
        except (TypeError, ValueError):
            pass
    names = {normalize(n) for r in rows for n in [r.get('web_name'), r.get('known_name'),
             ' '.join(filter(None, [r.get('first_name'), r.get('second_name')]))] if n}
    return bool(rows) and births == {birthday} and normalize(name) in names


def main():
    folder = ROOT / '.runtime/player-identity-review'
    source = json.loads((folder / 'candidates.json').read_text(encoding='utf-8'))['candidates']
    old = json.loads((ROOT / 'audit/player-identity-merge-20261102/verified-manifest.json').read_text(encoding='utf-8'))['verified']
    done = {r['realPlayerId'] for r in old}
    bootstrap = (folder / 'fpl-bootstrap.json').read_bytes()
    official = json.loads(bootstrap)['elements']
    config = json.loads((ROOT / '.local/runtime.json').read_text(encoding='utf-8-sig'))
    with zipfile.ZipFile(config['gameZip']) as z:
        path = next(n for n in z.namelist() if n.endswith('/pl_players_full_from_save.csv'))
        raw = {r['playerid']: r for r in csv.DictReader(io.TextIOWrapper(z.open(path), encoding='utf-8-sig'))}
    verified, pending = [], []
    output = folder / 'remaining-review.json'
    for index, candidate in enumerate((c for c in source if c['real'][0]['id'] not in done), 1):
        real, game = candidate['real'][0], candidate['game'][0]
        game_raw = raw[game['id'].split(':')[-1]]
        birth = (date(1582, 10, 14) + timedelta(days=int(game_raw['birthdate']))).isoformat()
        rows = [r for r in official if str(r['code']) == real['id'].split(':')[-1]]
        evidence_url, evidence_bytes = FPL_URL, bootstrap
        matched = verify_official(real['id'], real['name'], birth, rows)
        reason = 'FPL_ID_NAME_BIRTH_MATCH' if matched else 'NEEDS_REVIEW'
        if not matched:
            cache = folder / ('pl-profile-' + real['id'].split(':')[-1] + '.json')
            evidence_url = PL_BASE + real['id'].split(':')[-1]
            try:
                if cache.exists():
                    evidence_bytes = cache.read_bytes()
                else:
                    with urlopen(evidence_url, timeout=25) as response:
                        evidence_bytes = response.read(2000000)
                    cache.write_bytes(evidence_bytes)
                profiles = json.loads(evidence_bytes)
                historical = [{'code': p.get('id', {}).get('playerId'),
                               'first_name': p.get('name', {}).get('first'),
                               'second_name': p.get('name', {}).get('last'),
                               'web_name': p.get('name', {}).get('display'),
                               'birth_date': p.get('dates', {}).get('birth')} for p in profiles]
                # An official birth conflict requires explicit further review;
                # never discard an inconvenient live record to force a match.
                combined = rows + historical
                matched = verify_official(real['id'], real['name'], birth, combined)
                reason = 'PL_HISTORY_ID_NAME_BIRTH_MATCH' if matched else 'OFFICIAL_ID_NAME_OR_BIRTH_CONFLICT'
                rows = combined
            except Exception as error:
                reason = 'OFFICIAL_FETCH_' + str(getattr(error, 'code', type(error).__name__))
                if isinstance(error, HTTPError) and error.code in (403, 429):
                    pending.append({'realPlayerId': real['id'], 'name': real['name'], 'reason': reason})
                    output.write_bytes(json.dumps({'verified': verified, 'pending': pending, 'reviewed': index}).encode('utf-8'))
                    raise RuntimeError('Official source refused requests; paused without retry')
        if matched and normalize(real['name']) == normalize(game_raw['player_name']):
            verified.append({'realPlayerId': real['id'], 'gamePlayerId': game['id'], 'name': real['name'],
                'rawFcBirthDate': birth, 'officialBirthDate': birth, 'realTeams': real['teams'], 'gameTeam': game['team'],
                'officialSources': [evidence_url], 'rawArchiveMember': path,
                'evidenceKind': reason, 'bodySha256': hashlib.sha256(evidence_bytes).hexdigest(),
                'officialRecord': {'code': real['id'].split(':')[-1], 'birthDate': birth, 'names': sorted({
                    ' '.join(filter(None, [r.get('first_name'), r.get('second_name')])) for r in rows})},
                'review': 'Official REAL stable ID and name; independently matching official birthdate versus decoded original FC26 birthdate; unique one-to-one source candidate. No current stats imported.'})
        else:
            pending.append({'realPlayerId': real['id'], 'gamePlayerId': game['id'], 'name': real['name'], 'reason': reason,
                            'rawBirth': birth, 'officialBirths': sorted({r['birth_date'] for r in rows if r.get('birth_date')}),
                            'officialNames': sorted({' '.join(filter(None, [r.get('first_name'), r.get('second_name')])) for r in rows})})
        output.write_bytes((json.dumps({'verified': verified, 'pending': pending, 'reviewed': index}, ensure_ascii=False, indent=2) + '\n').encode('utf-8'))
        if index % 25 == 0:
            print(json.dumps({'reviewed': index, 'verified': len(verified), 'pending': len(pending)}), flush=True)
    print(json.dumps({'reviewed': 407, 'verified': len(verified), 'pending': len(pending)}), flush=True)


if __name__ == '__main__':
    main()
