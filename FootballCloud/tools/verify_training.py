"""End-to-end acceptance on the dedicated local training test runtime only."""
import json
import re
import secrets
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET
from pathlib import Path
from urllib.parse import urlencode, urlsplit
from http_client import Client, ROOT

META_PATH = ROOT / '.local/training-test-runtime.json'
REPORT = ROOT / '.runtime/training-test/acceptance.json'


def validate_runtime(meta, dev):
    address = urlsplit(meta['url'])
    if meta['state'] != 'server-staged' or meta['host'] != '127.0.0.1' or address.hostname != '127.0.0.1':
        raise ValueError('Training test server is not isolated on localhost')
    if address.port != meta['tomcatHttpPort'] or address.port == int(dev['tomcatHttpPort']) or address.port == 18088:
        raise ValueError('Training test HTTP port overlaps development')
    if not re.fullmatch(r'football_training_test_[0-9]{14}', meta['schema']) or meta['schema'] == dev['database']:
        raise ValueError('Training test database is not isolated')
    if Path(meta['testRoot']).resolve() != (ROOT / '.runtime/training-test').resolve():
        raise ValueError('Training test files are outside approved E: runtime')
    for field, folder in (('wildflyBase', 'wildfly'), ('tomcatBase', 'tomcat')):
        if Path(meta[field]).resolve() != (Path(meta['testRoot']) / folder).resolve():
            raise ValueError('Training server base is outside the isolated runtime')
    configuration = ET.parse(Path(meta['wildflyBase']) / 'configuration/standalone.xml')
    urls = [n.text for n in configuration.iter() if n.tag.endswith('connection-url')]
    expected = 'jdbc:mysql://127.0.0.1:' + str(meta['mysqlPort']) + '/' + meta['schema']
    if not any(value and value.split('?')[0] == expected for value in urls):
        raise ValueError('The staged server datasource does not match the isolated schema')
    return meta, dev


def guard():
    return validate_runtime(json.loads(META_PATH.read_text(encoding='utf-8')),
                            json.loads((ROOT / '.local/runtime.json').read_text(encoding='utf-8-sig')))


def rows(data):
    return data if isinstance(data, list) else data.get('items', [])


def validate_identity_fixture(matches, mapping, game_id, real_id):
    current = [row for row in matches if row[0] == mapping]
    if not current:
        return False
    if len(current) != 1 or tuple(current[0][1:]) != ('CONFIRMED', game_id, real_id):
        raise AssertionError('Identity fixture is ambiguous')
    return True


def main():
    meta, dev = guard()
    base = meta['url'].rstrip('/') + '/api/v1'
    report = {'database': meta['schema'], 'port': meta['tomcatHttpPort'], 'checks': []}

    class TestClient(Client):
        def __init__(self):
            super().__init__(); self.base = base

        def call(self, method, path, body=None, expect=200):
            guard()
            return super().call(method, path, body, expect)

    def data(client, method, path, body=None, expect=200):
        return client.call(method, path, body, expect)['data']

    def check(name, fn):
        result = fn()
        report['checks'].append({'name': name, 'result': 'PASS', 'detail': result})
        REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        print('PASS: ' + name, flush=True)

    def key():
        return str(uuid.uuid4())

    def sql(statement):
        guard()
        mysql = Path(dev['mysqlHome']) / 'bin/mysql.exe'
        command = [str(mysql), '--defaults-extra-file=Q:/mysql-root.cnf', '--protocol=TCP', '--host=127.0.0.1',
                   '--port=' + str(meta['mysqlPort']), '--batch', '--skip-column-names', '--raw', meta['schema']]
        result = subprocess.run(command, input=statement, text=True, encoding='utf-8', capture_output=True)
        if result.returncode:
            raise RuntimeError('Isolated test SQL failed; inspect local MySQL log')
        return result.stdout.strip()

    check('test service health and fixed release', lambda: {'release': data(TestClient(), 'GET', '/health')['release'] is not None})
    admin = TestClient()
    password_file = Path(meta['adminPasswordFile'])
    admin_password = password_file.read_text(encoding='ascii').strip()
    account = admin.login('admin', admin_password)
    if account.get('mustChangePassword'):
        new_password = secrets.token_urlsafe(24)
        data(admin, 'POST', '/me/password', {'currentPassword': admin_password, 'newPassword': new_password})
        password_file.write_text(new_password, encoding='ascii')
        admin = TestClient(); admin.login('admin', new_password)
    stamp = str(int(time.time()))

    def create_user(label):
        initial, password = 'TrainInitial-1!' + secrets.token_hex(8), 'TrainFinal-2!' + secrets.token_hex(8)
        username = 'qa_train_' + label + '_' + stamp
        data(admin, 'POST', '/admin/users', {'username': username, 'password': initial, 'role': 'USER'})
        client = TestClient(); client.login(username, initial)
        data(client, 'POST', '/me/password', {'currentPassword': initial, 'newPassword': password})
        client = TestClient(); client.login(username, password)
        return client, username, password

    owner, owner_name, owner_password = create_user('owner')
    stranger, _, _ = create_user('stranger')
    release = data(owner, 'GET', '/releases/active')
    # Historical mappings are retained; only the fixed active release defines this fixture.
    game_id, real_id = 'GAME:FC26:PLAYER:207421', 'REAL:PL:PLAYER:116216'
    mapping = release['identityMappingVersion']
    if not re.fullmatch(r'[A-Za-z0-9_]{1,100}', mapping):
        raise AssertionError('Unexpected test mapping version')
    source_name = sql("SELECT JSON_UNQUOTE(JSON_EXTRACT(raw_json,'$.player_name')) FROM game_player_snapshot WHERE game_player_id='" + game_id + "' LIMIT 1;")
    real_name = sql("SELECT name FROM catalog_entry WHERE publicId='" + real_id + "' AND publicationId='" + release['catalogPublicationId'] + "' AND kind='PLAYER' LIMIT 1;")
    if source_name != 'Leandro Trossard' or source_name != real_name:
        raise AssertionError('Confirmed fixture identities do not match the fixed source')
    existing = sql("SELECT mapping_version,status,game_player_id,real_player_id FROM player_identity_match WHERE game_player_id='" + game_id + "' OR real_player_id='" + real_id + "';")
    matches = [line.split('\t') for line in existing.splitlines() if line]
    if not validate_identity_fixture(matches, mapping, game_id, real_id):
        raise AssertionError('Confirmed identity fixture is missing from the selected release; prepare it before acceptance')
    snapshot = release['gameSnapshotId']
    public_before = data(owner, 'GET', '/game/players/' + game_id + '/attributes?' + urlencode({'snapshotId': snapshot}))
    players = rows(data(owner, 'GET', '/game/players?' + urlencode({'snapshotId': snapshot, 'pageSize': 100})))
    if len(players) < 11:
        raise AssertionError('Published game snapshot has fewer than 11 players')
    slots = [{'slot': 'S' + str(i + 1), 'playerId': player.get('id') or player['gamePlayerId'], 'starter': True}
             for i, player in enumerate(players[:11])]
    if not any(slot['playerId'] == game_id for slot in slots):
        slots[0]['playerId'] = game_id

    def save(client, label):
        return data(client, 'POST', '/me/lineup-saves', {
            'name': label, 'teamName': 'Test ' + label, 'initialBudget': '500000000.00',
            'sourceType': 'GAME', 'contextId': snapshot, 'formation': '4-2-3-1',
            'slots': slots, 'note': 'Isolated training acceptance', 'idempotencyKey': key()})

    mine, other = save(owner, 'Training owner'), save(stranger, 'Training stranger')
    train = '/me/lineup-saves/' + mine['id'] + '/training'
    other_train = '/me/lineup-saves/' + other['id'] + '/training'
    mine_players = rows(data(owner, 'GET', train + '/players'))
    if len(mine_players) < 2:
        raise AssertionError('Created save has fewer than two own players')
    assert {row['subjectRef'] for row in mine_players} == {slot['playerId'] for slot in slots}, 'Training portraits must use the original selected source identities'
    player = next(row['id'] for row in mine_players if row['name'] == 'Leandro Trossard')
    check('save ownership and isolated rosters', lambda: {
        'mine': len(mine_players), 'other': len(rows(data(stranger, 'GET', other_train + '/players'))),
        'forbidden': owner.call('GET', other_train + '/players', expect=403)['error']['code']})

    def preview(direction='SHOOTING', tier='SHORT', player_id=player):
        return data(owner, 'GET', train + '/preview?' + urlencode({'playerId': player_id, 'direction': direction, 'tier': tier}))

    previews = {tier: preview(tier=tier) for tier in ('SHORT', 'MEDIUM', 'LONG')}
    check('short, medium and long previews are read-only', lambda: {
        'hours': [previews[tier]['hours'] for tier in ('SHORT', 'MEDIUM', 'LONG')],
        'history': len(rows(data(owner, 'GET', train + '?' + urlencode({'playerId': player}))))})
    assert [previews[tier]['hours'] for tier in ('SHORT', 'MEDIUM', 'LONG')] == [24, 72, 168]
    assert not rows(data(owner, 'GET', train + '?' + urlencode({'playerId': player})))
    recommendation = data(owner, 'GET', train + '/players/' + player + '/recommendations')
    check('recommendation handles fixed publication and identity evidence', lambda: {'source': recommendation['source']})
    assert recommendation['source'] == 'REAL_FIXED_PUBLICATION'
    assert len(recommendation['matches']) == 5

    start_body = {'playerId': player, 'direction': 'SHOOTING', 'tier': 'SHORT',
                  'previewHash': previews['SHORT']['previewHash'], 'idempotencyKey': key()}
    # Deliberately discard the first successful response, as after a lost connection.
    data(owner, 'POST', train, start_body)
    started = data(owner, 'POST', train, start_body)
    assert started['status'] == 'ACTIVE'
    check('start persists one active session and replays the same command', lambda: {
        'id': started['id'], 'replay': data(owner, 'POST', train, start_body)['id'] == started['id'],
        'history': len(rows(data(owner, 'GET', train + '?' + urlencode({'playerId': player}))))})
    owner.call('POST', train, dict(start_body, tier='MEDIUM'), expect=409)
    owner.call('POST', train, dict(start_body, idempotencyKey=key()), expect=409)
    owner.call('POST', train + '/' + started['id'] + '/complete', {'expectedVersion': started['version'], 'idempotencyKey': key()}, expect=422)
    copied = data(owner, 'POST', '/me/lineup-saves/' + mine['id'] + '/copy',
                  {'name': 'Active training copy', 'expectedVersion': mine['version'], 'idempotencyKey': key()})
    copy_train = '/me/lineup-saves/' + copied['id'] + '/training'
    copy_player = next(row['id'] for row in rows(data(owner, 'GET', copy_train + '/players')) if row['name'] == 'Leandro Trossard')
    copy_session = rows(data(owner, 'GET', copy_train + '?' + urlencode({'playerId': copy_player})))[0]
    assert copy_session['status'] == 'ACTIVE' and copy_session['id'] != started['id']
    assert copy_session['finishesAt'] == started['finishesAt']
    check('copy gives active training an independent ID and deadline', lambda: {'original': started['id'], 'copy': copy_session['id']})
    before = data(owner, 'GET', train + '/players/' + player + '/abilities')
    assert before['source'] == 'SIMULATED'
    assert before['attributes']['finishing']['baselineValue'] == before['attributes']['finishing']['value']
    check('early completion and conflicting repeat are rejected', lambda: {'active': started['id']})

    # This mutation is confined to the test schema and is never exposed as an HTTP command.
    if not re.fullmatch(r'training-[0-9a-f-]{36}', started['id']):
        raise AssertionError('Unexpected training ID')
    changed = sql("UPDATE sim_training_session SET finishesAt=startedAt WHERE id='" + started['id'] + "' AND status='ACTIVE'; SELECT ROW_COUNT();")
    if changed != '1':
        raise AssertionError('Test-only deadline fixture did not update exactly one row')
    finish_body = {'expectedVersion': started['version'], 'idempotencyKey': key()}
    completed = data(owner, 'POST', train + '/' + started['id'] + '/complete', finish_body)
    after = data(owner, 'GET', train + '/players/' + player + '/abilities')
    assert completed['status'] == 'COMPLETED'
    check('due completion applies simulated abilities once', lambda: {
        'replay': data(owner, 'POST', train + '/' + started['id'] + '/complete', finish_body)['id'] == started['id'],
        'before': before['attributes'].get('finishing'), 'after': after['attributes'].get('finishing')})
    trained_value = after['attributes']['finishing']['value']
    assert trained_value is not None
    assert after['attributes']['finishing']['baselineValue'] == before['attributes']['finishing']['baselineValue']
    assert after['attributes']['finishing']['simulationBonus'] == 1
    assert len(rows(data(owner, 'GET', train + '?' + urlencode({'playerId': player})))) == 1
    market = data(owner, 'GET', '/scenarios/' + mine['contextId'] + '/market?' + urlencode({
        'q': 'Leandro Trossard', 'attributeCode': 'finishing', 'minValue': trained_value,
        'maxValue': trained_value, 'pageSize': 100}))
    assert any(row['id'] == player and row['gameAttributes']['finishing'] == trained_value for row in rows(market))
    roster = data(owner, 'GET', '/scenarios/' + mine['contextId'] + '/roster?' + urlencode({'actingClub': mine['actingClub'], 'pageSize': 100}))
    assert any(row['id'] == player and row['simulatedAttributes']['finishing'] == trained_value for row in rows(roster))
    check('market filter and own roster display the same simulated ability', lambda: {'finishing': trained_value})
    assert data(owner, 'GET', '/game/players/' + game_id + '/attributes?' + urlencode({'snapshotId': snapshot})) == public_before
    check('public game snapshot remains unchanged after simulated gain', lambda: {'snapshot': snapshot})
    owner.call('POST', train + '/' + started['id'] + '/complete', dict(finish_body, idempotencyKey=key()), expect=409)
    assert rows(data(owner, 'GET', copy_train + '?' + urlencode({'playerId': copy_player})))[0]['status'] == 'ACTIVE'
    assert not data(owner, 'GET', copy_train + '/players/' + copy_player + '/abilities')['attributes']['finishing']['simulationBonus']
    if not re.fullmatch(r'copy-[0-9a-f-]{36}', copy_session['id']):
        raise AssertionError('Unexpected copied training ID')
    changed = sql("UPDATE sim_training_session SET finishesAt=startedAt WHERE id='" + copy_session['id'] + "' AND status='ACTIVE'; SELECT ROW_COUNT();")
    assert changed == '1'
    data(owner, 'POST', copy_train + '/' + copy_session['id'] + '/complete',
         {'expectedVersion': copy_session['version'], 'idempotencyKey': key()})
    assert data(owner, 'GET', copy_train + '/players/' + copy_player + '/abilities')['attributes']['finishing']['simulationBonus'] == 1
    check('copied save completes independently without double applying original gain', lambda: {'copySave': copied['id']})
    departing = next(row['id'] for row in mine_players if row['id'] != player)
    departure_preview = preview(direction='FITNESS', player_id=departing)
    departure_session = data(owner, 'POST', train, {'playerId': departing, 'direction': 'FITNESS', 'tier': 'SHORT',
                                                    'previewHash': departure_preview['previewHash'], 'idempotencyKey': key()})
    profile = data(owner, 'GET', '/scenarios/' + mine['contextId'] + '/profiles/' + departing)
    release_body = {'contractStatus': 'FREE_AGENT', 'releaseToFreeAgency': True,
                    'confirmSimulationOnly': True, 'reason': 'isolated training departure test', 'idempotencyKey': key()}
    if profile.get('version') is not None:
        release_body['expectedVersion'] = profile['version']
    data(owner, 'PUT', '/scenarios/' + mine['contextId'] + '/profiles/' + departing, release_body)
    status = sql("SELECT status,IFNULL(activeKey,'NULL') FROM sim_training_session WHERE id='" + departure_session['id'] + "';")
    assert status == 'INTERRUPTED\tNULL'
    owner.call('POST', train + '/' + departure_session['id'] + '/complete',
               {'expectedVersion': departure_session['version'], 'idempotencyKey': key()}, expect=403)
    check('free-agent departure interrupts active training in the same transaction', lambda: {'status': status})
    other_player = rows(data(stranger, 'GET', other_train + '/players'))[0]['id']
    assert not rows(data(stranger, 'GET', other_train + '?' + urlencode({'playerId': other_player})))
    check('another user and save retain independent training history', lambda: {'otherSave': other['id']})
    (ROOT / '.runtime/training-test/restart-qa.json').write_text(json.dumps({
        'username': owner_name, 'password': owner_password, 'saveId': mine['id'], 'playerId': player,
        'trainingId': started['id'], 'expectedBonus': 1}, ensure_ascii=False), encoding='utf-8')
    print('Training acceptance completed on isolated test runtime only.')


if __name__ == '__main__':
    main()
