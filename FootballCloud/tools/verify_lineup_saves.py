"""Exercise private save creation and complete-progress branching on port 8098 only."""
import concurrent.futures
import hashlib
import json
import secrets
import time
import uuid
from decimal import Decimal as D
from urllib.parse import urlencode, urlsplit
from http_client import Client, ROOT

BASE = 'http://127.0.0.1:8098/football-portal/api/v1'
REPORT = ROOT / 'audit/lineup-saves-20261022/api-acceptance.json'
report = {'startedAt': time.strftime('%Y-%m-%dT%H:%M:%S'), 'checks': []}


class TestClient(Client):
    def __init__(self):
        super().__init__()
        self.base = BASE

    def call(self, method, path, body=None, expect=200):
        address = urlsplit(self.base)
        assert address.hostname == '127.0.0.1' and address.port == 8098
        return super().call(method, path, body, expect)


def key():
    return str(uuid.uuid4())


def data(client, method, path, body=None, expect=200):
    return client.call(method, path, body, expect)['data']


def check(name, action):
    try:
        detail = action()
        report['checks'].append({'name': name, 'result': 'PASS', 'detail': detail})
        print('PASS: ' + name, flush=True)
    except Exception as error:
        report['checks'].append({'name': name, 'result': 'FAIL', 'error': str(error)})
        report['result'] = 'FAIL'
        raise
    finally:
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')


def run():
    admin = TestClient()
    admin.login()
    stamp = str(int(time.time()))

    def user(label):
        username = 'qa_save_' + label + '_' + stamp
        initial, password = 'Initial-7!' + secrets.token_hex(8), 'Save-8!' + secrets.token_hex(8)
        account = data(admin, 'POST', '/admin/users', {'username': username, 'password': initial, 'role': 'USER'})
        client = TestClient()
        client.login(username, initial)
        data(client, 'POST', '/me/password', {'currentPassword': initial, 'newPassword': password})
        client.login(username, password)
        return client, account, username, password

    owner, account, username, password = user('owner')
    stranger, _, _, _ = user('stranger')
    release = data(owner, 'GET', '/releases/active')
    players = data(owner, 'GET', '/game/players?' + urlencode({'snapshotId': release['gameSnapshotId'], 'pageSize': 100}))
    if isinstance(players, dict):
        players = players['items']
    slots = [{'slot': 'S' + str(i + 1), 'playerId': p.get('id') or p['gamePlayerId'], 'starter': True}
             for i, p in enumerate(players[:11])]
    body = {'name': 'QA original save', 'teamName': 'QA Football Club', 'initialBudget': '500000000.00',
            'sourceType': 'GAME', 'contextId': release['gameSnapshotId'], 'formation': '4-2-3-1',
            'slots': slots, 'note': 'Dedicated acceptance only', 'idempotencyKey': key()}
    saved = data(owner, 'POST', '/me/lineup-saves', body)
    (ROOT / '.local/lineup-saves-qa.json').write_text(json.dumps({'username': username, 'password': password,
        'lineupId': saved['id']}), encoding='utf-8')
    root = '/scenarios/' + saved['contextId']
    club = saved['actingClub']

    def original():
        assert saved['saveManaged'] is True and len(saved['slots']) == 11
        assert saved['teamName'] == body['teamName'] and D(str(saved['cashBalance'])) == D(body['initialBudget'])
        assert all(s['playerId'].startswith('sim-player-') for s in saved['slots'])
        clubs = data(owner, 'GET', root + '/clubs')
        assert len([c for c in clubs if c['canManage']]) == 1
        assert data(owner, 'GET', root + '/context?' + urlencode({'actingClub': club}))['lineupId'] == saved['id']
        return {'id': saved['id'], 'scenarioId': saved['contextId'], 'sourceSlots': len(slots)}

    check('Atomic named save includes private team, eleven mapped starters, fixed budget and context', original)

    def replay():
        assert data(owner, 'POST', '/me/lineup-saves', body)['id'] == saved['id']
        owner.call('POST', '/me/lineup-saves', dict(body, teamName='different'), 409)
        return {'sameId': True}

    check('Create retry is idempotent and altered payload conflicts', replay)

    def guards():
        stranger.call('GET', '/me/lineup-saves/' + saved['id'], expect=404)
        stranger.call('GET', root, expect=403)
        owner.call('POST', root + '/finance', {'actingClub': club, 'initialBudget': '999.00', 'idempotencyKey': key()}, 409)
        owner.call('POST', root + '/managers', {'clubId': club, 'userId': account['id']}, 403)
        owner.call('POST', '/me/lineups/' + saved['id'] + '/copy', {'name': 'bypass'}, 422)
        owner.call('PUT', '/me/lineup-saves/' + saved['id'], {'initialBudget': '999', 'expectedVersion': saved['version']}, 400)
        return {'ownerOnly': True, 'budgetFixed': True, 'genericCopyBlocked': True}

    check('Ownership, immutable initial budget and legacy endpoint bypass guards', guards)

    def invalid_create():
        before = len(data(owner, 'GET', '/scenarios'))
        bad = dict(body, idempotencyKey=key(), slots=slots[:-1])
        owner.call('POST', '/me/lineup-saves', bad, 400)
        assert len(data(owner, 'GET', '/scenarios')) == before
        assert len(data(owner, 'GET', '/me/lineup-saves')) == 1
        return {'partialScenarios': 0}

    check('Invalid formation request leaves no partial scene or save', invalid_create)

    def finance(scene=root, acting=club):
        return data(owner, 'GET', scene + '/finance?' + urlencode({'actingClub': acting}))

    market = []
    for page in range(1, 20):
        result = owner.call('GET', root + '/market?' + urlencode({'page': page, 'pageSize': 100}))
        market.extend(result['data'])
        if len(market) >= result['meta']['total']:
            break
    foreign = sorted((p for p in market if p['owningClub'] and p['owningClub'] != club),
                     key=lambda p: D(p['simulatedValuation']))

    def command(offer, action, **extra):
        payload = {'actingClub': club, 'expectedVersion': offer['version'], 'idempotencyKey': key(), **extra}
        return data(owner, 'POST', '/offers/' + offer['id'] + '/' + action, payload)

    def buy(player, loan=False):
        fee = (D(player['simulatedValuation']) * D('3')).quantize(D('.01'))
        future = min(D('10000'), fee / 2)
        current = data(owner, 'GET', root)
        from datetime import datetime, timezone, timedelta
        clock = datetime.fromtimestamp(current['simulationClock'] / 1000, timezone.utc) if isinstance(current['simulationClock'], int) else datetime.fromisoformat(current['simulationClock'].replace('Z', '+00:00'))
        offer_body = {'actingClub': club, 'playerId': player['id'], 'fromClub': player['owningClub'], 'toClub': club,
                      'type': 'LOAN' if loan else 'PERMANENT', 'fee': str(fee), 'currency': 'GBP',
                      'expiresAt': (clock + timedelta(days=30)).isoformat().replace('+00:00', 'Z')}
        if loan:
            offer_body.update(loanEndAt=(clock + timedelta(days=180)).isoformat().replace('+00:00', 'Z'), borrowerSalarySharePercent='50.00')
        else:
            offer_body.update(upfrontAmount=str(fee - future), installments=[str(future)],
                              clauses=[{'type': 'BONUS', 'amount': '1000.00', 'conditionType': 'GOALS', 'threshold': '2'}])
        offer = data(owner, 'POST', root + '/offers', offer_body)
        offer = command(offer, 'negotiate')['offer']
        assert offer['status'] == 'ACCEPTED', offer['status']
        offer = command(offer, 'contract', annualSalary='20000000.00', contractYears=3,
                        squadRole='CORE', signingFee='0.00', agentFee='0.00')['offer']
        assert offer['status'] == 'READY_TO_SETTLE'
        return command(offer, 'settle')

    check('Seed completed transfer with contract, installment and bonus clause', lambda: {'offerId': buy(foreign[0])['offer']['id']})
    check('Seed active loan with wage sharing and manual return date', lambda: {'offerId': buy(foreign[1], True)['offer']['id']})
    data(owner, 'POST', root + '/shortlist', {'actingClub': club, 'playerId': foreign[2]['id'], 'note': 'Branch shortlist'})
    before_finance = finance()
    before_pending = data(owner, 'GET', root + '/obligations?' + urlencode({'actingClub': club}))
    current = data(owner, 'GET', '/me/lineup-saves/' + saved['id'])
    copy_body = {'name': 'QA complete progress branch', 'teamName': 'QA Branch Club',
                 'expectedVersion': current['version'], 'idempotencyKey': key()}
    branch = data(owner, 'POST', '/me/lineup-saves/' + saved['id'] + '/copy', copy_body)
    branch_root, branch_club = '/scenarios/' + branch['contextId'], branch['actingClub']

    def cloned():
        assert branch['id'] != saved['id'] and branch['contextId'] != saved['contextId'] and branch_club != club
        after = finance(branch_root, branch_club)
        for field in ['cashBalance', 'reservedObligations', 'availableBudget', 'annualSalaryCommitment', 'initialBalance']:
            assert D(after[field]) == D(before_finance[field]), field
        assert len(after['entries']) == len(before_finance['entries'])
        assert data(owner, 'GET', branch_root)['simulationClock'] == data(owner, 'GET', root)['simulationClock']
        old = data(owner, 'GET', root + '/transfers')['transfers']
        new = data(owner, 'GET', branch_root + '/transfers')['transfers']
        assert len(old) == len(new) == 2
        assert not ({r['id'] for r in old} & {r['id'] for r in new})
        pending = data(owner, 'GET', branch_root + '/obligations?' + urlencode({'actingClub': branch_club}))
        assert len(pending['items']) == len(before_pending['items']) > 0
        old_loans = data(owner, 'GET', root + '/loans?' + urlencode({'actingClub': club}))
        new_loans = data(owner, 'GET', branch_root + '/loans?' + urlencode({'actingClub': branch_club}))
        assert len(old_loans) == len(new_loans) == 1
        assert old_loans[0]['id'] != new_loans[0]['id']
        for field in ['startsAt', 'endsAt', 'borrowerSalarySharePercent', 'status']:
            assert old_loans[0][field] == new_loans[0][field], field
        assert len(data(owner, 'GET', branch_root + '/shortlist?' + urlencode({'actingClub': branch_club}))) == 1
        assert not ({r['playerId'] for r in current['slots']} & {r['playerId'] for r in branch['slots']})
        assert data(owner, 'POST', '/me/lineup-saves/' + saved['id'] + '/copy', copy_body)['id'] == branch['id']
        return {'sourceId': saved['id'], 'branchId': branch['id'], 'transactions': len(new), 'pending': len(pending['items']), 'cash': after['cashBalance']}

    check('Complete-progress branch preserves cash, obligations, wages, transactions, clock, shortlist and remaps IDs', cloned)

    def independent():
        pending = data(owner, 'GET', branch_root + '/obligations?' + urlencode({'actingClub': branch_club}))
        obligation = next(item for item in pending['items'] if item['type'] == 'INSTALLMENT')
        old = finance()
        data(owner, 'POST', branch_root + '/obligations/' + obligation['id'] + '/settle',
             {'actingClub': branch_club, 'expectedVersion': obligation['version'], 'idempotencyKey': key()})
        assert finance() == old
        assert D(finance(branch_root, branch_club)['cashBalance']) == D(before_finance['cashBalance']) - D(obligation['amount'])
        original_ids = {item['id'] for item in before_pending['items']}
        assert {item['id'] for item in data(owner, 'GET', root + '/obligations?' + urlencode({'actingClub': club}))['items']} == original_ids
        return {'originalUnchanged': True, 'branchPaid': obligation['amount']}

    check('Paying copied installment updates only copied finance and obligation', independent)

    def edit_version():
        latest = data(owner, 'GET', '/me/lineup-saves/' + branch['id'])
        edit = {'name': 'QA branch renamed', 'teamName': 'QA Branch Renamed', 'expectedVersion': latest['version']}
        changed = data(owner, 'PUT', '/me/lineup-saves/' + branch['id'], edit)
        assert changed['version'] > latest['version']
        owner.call('PUT', '/me/lineup-saves/' + branch['id'], edit, 409)
        assert data(owner, 'GET', '/me/lineup-saves/' + saved['id'])['name'] == saved['name']
        return {'versionIncreased': True}

    check('Renaming a save is versioned and isolated from its source', edit_version)

    def concurrent_copy():
        current = data(owner, 'GET', '/me/lineup-saves/' + saved['id'])
        body = {'name': 'QA concurrent branch', 'expectedVersion': current['version'], 'idempotencyKey': key()}
        clients = [TestClient(), TestClient()]
        for client in clients:
            client.login(username, password)
        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
            futures = [pool.submit(data, client, 'POST', '/me/lineup-saves/' + saved['id'] + '/copy', body) for client in clients]
            results = [future.result() for future in futures]
        assert results[0]['id'] == results[1]['id']
        copied = results[0]
        data(owner, 'DELETE', '/me/lineup-saves/' + copied['id'], {'expectedVersion': copied['version']})
        assert copied['id'] not in {item['id'] for item in data(owner, 'GET', '/me/lineup-saves')}
        owner.call('POST', '/scenarios/' + copied['contextId'] + '/clock',
                   {'actingClub': copied['actingClub'], 'idempotencyKey': key()}, 403)
        return {'singleCopy': copied['id'], 'archivedWritesBlocked': True}

    check('Concurrent copy retry creates one branch; archive preserves history and blocks writes', concurrent_copy)

    # Keep synthetic credentials out of reports and command lines, for UI QA only.
    (ROOT / '.local/lineup-saves-qa.json').write_text(json.dumps({'username': username, 'password': password,
        'lineupId': saved['id'], 'branchId': branch['id']}), encoding='utf-8')
    report.update(result='PASS', finishedAt=time.strftime('%Y-%m-%dT%H:%M:%S'), source=saved['id'], branch=branch['id'])
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')


if __name__ == '__main__':
    run()
