"""Workspace HTTP acceptance. All writes are guarded by the isolated training runtime."""
import json
import uuid
from pathlib import Path
from urllib.parse import urlencode
from http_client import Client, ROOT
from verify_training import guard, validate_runtime, rows


def profile_pages(read_page):
    """Read every page of a fixed release; a partial sample is not acceptance."""
    result, seen = [], set()
    for page in range(1, 101):
        response = read_page(page)
        batch = response['items']
        assert batch or len(result) == response['total'], 'Profile pagination ended early'
        for row in batch:
            assert row['id'] not in seen, 'Profile pagination repeated a player'
            seen.add(row['id'])
            result.append(row)
        if len(result) == response['total']:
            return result
    raise AssertionError('Profile pagination exceeded acceptance limit')


def main():
    meta, dev = guard()
    report = {'checks': [], 'port': meta['tomcatHttpPort'], 'visualAcceptance': 'NOT_EXECUTED'}
    output = ROOT / '.runtime/training-test/workspace-acceptance.json'

    class TestClient(Client):
        def __init__(self):
            super().__init__()
            self.base = meta['url'].rstrip('/') + '/api/v1'

        def call(self, method, path, body=None, expect=200):
            guard()
            return super().call(method, path, body, expect)

    public = TestClient()

    def data(client, path, body=None, method='GET'):
        return client.call(method, path, body)['data']

    def check(name, detail):
        report['checks'].append({'name': name, 'result': 'PASS', 'detail': detail})
        output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        print('PASS: ' + name, flush=True)

    for changes in ({'tomcatHttpPort': dev['tomcatHttpPort'],
                     'url': 'http://127.0.0.1:' + str(dev['tomcatHttpPort']) + '/football-portal/'},
                    {'schema': dev['database']}, {'host': '192.0.2.1'}, {'testRoot': str(ROOT)}):
        try:
            validate_runtime(dict(meta, **changes), dev)
        except ValueError:
            continue
        raise AssertionError('Development or non-isolated metadata was accepted')
    check('development port, database and path are rejected before writes', 4)

    first = data(public, '/player-profiles?sortBy=fc.overallrating&sortDirection=desc&pageSize=100')
    fixed = {k: v for k, v in first['sources'].items() if v is not None and k != 'version'}

    def directory(**query):
        return data(public, '/player-profiles?' + urlencode(dict(fixed, **query)))

    ratings = [r.get('fcAttributes', {}).get('overallrating') for r in first['items']]
    known = [v for v in ratings if v is not None]
    assert known == sorted(known, reverse=True)
    small = [r['id'] for page in range(1, 5) for r in directory(
        sortBy='fc.overallrating', sortDirection='desc', pageSize=25, page=page)['items']]
    assert small == [r['id'] for r in first['items']]
    assert directory(pageSize=1)['sources'] == first['sources']
    check('ability order is stable across pages and fixes one publication', {'total': first['total'], 'sample': 100})

    linked = directory(source='LINKED', pageSize=100)
    expected_real, expected_game = 'REAL:PL:PLAYER:116216', 'GAME:FC26:PLAYER:207421'
    linked_rows = profile_pages(lambda page: directory(source='LINKED', pageSize=100, page=page))
    pair = next(r for r in linked_rows if r.get('gamePlayerId') == expected_game)
    assert pair['id'] == pair['realPlayerId'] == expected_real
    detail = data(public, '/player-profiles/' + expected_game + '?' + urlencode(fixed))
    assert detail['real']['id'] == expected_real and detail['game']['id'] == expected_game
    game_rows = profile_pages(lambda page: directory(source='GAME', pageSize=100, page=page))
    standalone = next(r for r in game_rows if r['source'] == 'GAME')
    single_detail = data(public, '/player-profiles/' + standalone['id'] + '?' + urlencode(fixed))
    assert single_detail['real'] is None and single_detail['game'] is not None
    check('confirmed identity merges once and unmatched FC remains independent', {'linked': linked['total']})

    rejected = public.call('GET', '/player-profiles?' + urlencode(dict(fixed, gameSnapshotId='not-published')), expect=422)
    assert rejected['error']['code'] == 'DATASET_INVALID'
    public.call('POST', '/player-profiles', {}, expect=403)
    check('incompatible version tuple and public POST are rejected', True)

    # Existing isolated test user and save are produced by verify_training.py.
    fixture = json.loads((ROOT / '.runtime/training-test/restart-qa.json').read_text(encoding='utf-8'))
    owner = TestClient()
    owner.login(fixture['username'], fixture['password'])
    for kind, subject, version_key in (('PLAYER', expected_real, 'catalogPublicationId'),
                                      ('GAME_PLAYER', expected_game, 'gameSnapshotId')):
        saved = data(owner, '/me/favorites?' + urlencode({version_key: fixed[version_key]}),
                     {'type': kind, 'subjectId': subject}, 'POST')
        assert saved['type'] == kind and saved['subjectId'] == subject
        assert saved['dataVersion'] == fixed[version_key]
    favorites = rows(data(owner, '/me/favorites'))
    assert any(f['type'] == 'PLAYER' and f['subjectId'] == expected_real for f in favorites)
    assert any(f['type'] == 'GAME_PLAYER' and f['subjectId'] == expected_game for f in favorites)
    game_players = [r for r in first['items'] if r.get('gamePlayerId')][:11]
    assert len(game_players) == 11
    saved = data(owner, '/me/lineup-saves', {'name': 'Workspace acceptance', 'teamName': 'Workspace QA',
        'initialBudget': '500000000.00', 'sourceType': 'GAME', 'contextId': fixed['gameSnapshotId'],
        'formation': '4-2-3-1', 'slots': [{'slot': 'S' + str(i + 1), 'starter': True, 'playerId': r['gamePlayerId']}
                                      for i, r in enumerate(game_players)],
        'idempotencyKey': str(uuid.uuid4())}, 'POST')
    assert len(saved['slots']) == 11 and all(s['starter'] for s in saved['slots'])
    check('original source favorites and eleven starters with empty bench persist', {'favorites': len(favorites)})

    admin = TestClient()
    admin.login('admin', Path(meta['adminPasswordFile']).read_text(encoding='ascii').strip())
    partial = data(admin, '/admin/releases', {'realPublicationId': fixed['realPublicationId'],
                   'catalogPublicationId': fixed['catalogPublicationId'], 'identityMappingVersion': 'UNMATCHED_V1'}, 'POST')
    real_only = data(public, '/player-profiles?' + urlencode({'releaseId': partial['releaseId'], 'pageSize': 5}))
    assert real_only['availability']['GAME'] == 'UNAVAILABLE'
    assert all(r['source'] == 'REAL' and not r.get('gamePlayerId') for r in real_only['items'])
    assert data(public, '/releases/active')['releaseId'] == fixed['releaseId']
    check('explicit REAL-only release returns source availability without changing active release', True)
    real_players = data(public, '/player-profiles?' + urlencode({'releaseId': partial['releaseId'], 'pageSize': 20}))['items'][:11]
    unknown_save = data(owner, '/me/lineup-saves?' + urlencode({'releaseId': partial['releaseId']}),
        {'name': 'Unknown ability QA', 'teamName': 'REAL source QA', 'initialBudget': '100000000.00',
         'sourceType': 'REAL', 'contextId': fixed['catalogPublicationId'], 'formation': '4-2-3-1',
         'slots': [{'slot': 'S' + str(i + 1), 'starter': True, 'playerId': r['realPlayerId']}
                   for i, r in enumerate(real_players)], 'idempotencyKey': str(uuid.uuid4())}, 'POST')
    training = '/me/lineup-saves/' + unknown_save['id'] + '/training'
    unknown_player = rows(data(owner, training + '/players'))[0]['id']
    preview = data(owner, training + '/preview?' + urlencode({'playerId': unknown_player, 'direction': 'SHOOTING', 'tier': 'SHORT'}))
    assert all(not v['baselineKnown'] and v['currentValue'] is None and v['expectedValue'] is None
               and v['plannedGain'] == 1 for v in preview['attributes'].values())
    assert rows(data(owner, training + '?' + urlencode({'playerId': unknown_player}))) == []
    check('unknown REAL abilities remain unknown in a read-only training preview', True)
    report['result'] = 'PASS'
    output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


if __name__ == '__main__':
    main()
