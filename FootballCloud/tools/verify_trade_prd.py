"""Isolated HTTP acceptance for the trade PRD. Never writes to the development endpoint.

Uses the independently cloned test database behind port 8098. Credentials stay in
memory and are deliberately omitted from the persisted report.
"""
import concurrent.futures
import argparse
import copy
import json
import secrets
import sys
import time
import uuid
from decimal import Decimal as D
from urllib.parse import urlencode, urlsplit
from http_client import Client, ROOT

if hasattr(sys.stdout, 'reconfigure'):
    sys.stdout.reconfigure(encoding='utf-8')

BASE = 'http://127.0.0.1:8098/football-portal/api/v1'
parser = argparse.ArgumentParser()
parser.add_argument('--report', default='audit/trade-prd-20261019/api-acceptance.json')
REPORT = (ROOT / parser.parse_args().report).resolve()
if (ROOT / 'audit').resolve() not in REPORT.parents:
    raise ValueError('Report must stay inside the project audit directory')
report = {'baseUrl': BASE, 'startedAt': time.strftime('%Y-%m-%dT%H:%M:%S'),
          'checks': [], 'scenarios': [], 'users': []}


class TestClient(Client):
    def __init__(self):
        super().__init__()
        self.base = BASE

    def call(self, method, path, body=None, expect=200):
        address = urlsplit(self.base)
        assert address.hostname == '127.0.0.1' and address.port == 8098
        assert address.path == '/football-portal/api/v1' and path.startswith('/')
        return super().call(method, path, body, expect)


def key():
    return str(uuid.uuid4())


def save():
    REPORT.parent.mkdir(parents=True, exist_ok=True)
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')


def check(name, fn):
    started = time.time()
    try:
        detail = fn()
        report['checks'].append({'name': name, 'result': 'PASS', 'detail': detail,
                                 'seconds': round(time.time()-started, 2)})
        print('PASS: ' + name, flush=True)
        save()
        return detail
    except Exception as error:
        report['checks'].append({'name': name, 'result': 'FAIL', 'error': str(error),
                                 'seconds': round(time.time()-started, 2)})
        print('FAIL: ' + name + ': ' + str(error), flush=True)
        report['result'] = 'FAIL'
        report['finishedAt'] = time.strftime('%Y-%m-%dT%H:%M:%S')
        save()
        raise


def data(client, method, path, body=None, expect=200):
    return client.call(method, path, body, expect)['data']


def error(client, method, path, body, code, status=409):
    result = client.call(method, path, body, status)
    assert result['error']['code'] == code, result


admin = TestClient()
admin.login()
stamp = str(int(time.time()))


def create_user(label):
    username = 'qa_trade_' + label + '_' + stamp
    initial, changed = 'Initial-7!' + secrets.token_hex(8), 'Changed-8!' + secrets.token_hex(8)
    user = data(admin, 'POST', '/admin/users', {'username': username, 'password': initial, 'role': 'USER'})
    client = TestClient()
    client.login(username, initial)
    error(client, 'POST', '/me/favorites', {'type': 'PLAYER', 'subjectId': 'unused'}, 'FORBIDDEN', 403)
    data(client, 'POST', '/me/password', {'currentPassword': initial, 'newPassword': changed})
    client.login(username, changed)
    report['users'].append({'id': user['id'], 'username': username})
    return client, user, username, changed


owner, user, username, password = create_user('owner')
stranger, stranger_user, _, _ = create_user('stranger')


def immutable_snapshot():
    paths = ['/standings?seasonId=REAL:PL:SEASON:2025-26',
             '/game/players/GAME:FC26:PLAYER:206585/attributes',
             '/game/attribute-definitions', '/releases/active']
    snapshot = {path: data(owner, 'GET', path) for path in paths}
    for collection in ('/game/players', '/players'):
        rows = []
        for page in range(1, 100):
            result = owner.call('GET', collection+'?'+urlencode({'page':page,'pageSize':100}))
            payload = result['data']
            page_rows = payload['items'] if isinstance(payload,dict) else payload
            total = payload['total'] if isinstance(payload,dict) else result['meta']['total']
            rows.extend(page_rows)
            if len(rows) >= total:
                break
        assert len(rows) == total, 'Incomplete immutable collection snapshot'
        snapshot[collection] = rows
    return snapshot


before = immutable_snapshot()


class Scene:
    def __init__(self, label, budget='2000000000.00'):
        self.scene = data(owner, 'POST', '/scenarios', {'workspaceId': user['workspaceId'],
            'name': 'QA Trade PRD ' + label + ' ' + stamp, 'initializationSource': 'GAME',
            'initialTime': '2026-07-01T00:00:00Z', 'confirmInitialMembership': True, 'manageAllClubs': False})
        self.root = '/scenarios/' + self.scene['id']
        self.clubs = data(owner, 'GET', self.root + '/clubs')
        assert len(self.clubs) == 20, len(self.clubs)
        self.players = []
        for page in range(1, 20):
            result = owner.call('GET', self.root+'/market?'+urlencode({'page':page, 'pageSize':100}))
            self.players.extend(result['data'])
            if len(self.players) >= result['meta']['total']:
                break
        assert len(self.players) > 500
        self.club = max(self.clubs, key=lambda c: sum(p['playingClub'] == c['id'] for p in self.players))['id']
        data(owner, 'POST', self.root+'/managers', {'clubId': self.club, 'userId': user['id']})
        self.own = [p for p in self.players if p['playingClub'] == self.club]
        self.foreign = sorted([p for p in self.players if p['owningClub'] and p['owningClub'] != self.club],
                              key=lambda p: D(p['simulatedValuation']))
        slots = [{'slot': 'S'+str(i+1), 'playerId': p['id'], 'starter': True} for i, p in enumerate(self.own[:11])]
        self.plan = data(owner, 'POST', '/me/lineups', {'workspaceId': user['workspaceId'], 'name': 'QA chosen '+label,
            'contextType':'SIMULATION', 'contextId':self.scene['id'], 'actingClub':self.club, 'formation':'4-2-3-1','slots':slots})
        self.other_plan = data(owner, 'POST', '/me/lineups/'+self.plan['id']+'/copy', {'name':'QA untouched '+label})
        data(owner, 'POST', self.root+'/context', {'actingClub':self.club, 'lineupId':self.plan['id']})
        data(owner, 'POST', self.root+'/finance', {'actingClub':self.club, 'initialBudget':budget, 'idempotencyKey':key()})
        report['scenarios'].append({'id':self.scene['id'], 'label':label, 'clubId':self.club,
                                    'lineupId':self.plan['id'], 'untouchedLineupId':self.other_plan['id']})
        save()

    def finance(self):
        return data(owner, 'GET', self.root+'/finance?'+urlencode({'actingClub':self.club}))

    def reg(self, player):
        return data(owner, 'GET', self.root+'/players/'+player['id']+'/memberships')['registration']

    def offer(self, player, fee, selling=False, kind='PERMANENT', **extra):
        body = {'actingClub':self.club, 'playerId':player['id'],
                'fromClub':self.club if selling else player['owningClub'],
                'toClub':player['owningClub'] if selling else self.club,
                'type':kind, 'fee':str(D(fee).quantize(D('.01'))), 'currency':'GBP', 'expiresAt':'2026-12-31T00:00:00Z'}
        if kind == 'LOAN':
            body['loanEndAt'] = '2027-06-01T00:00:00Z'
            body['borrowerSalarySharePercent'] = '50.00'
        body.update(extra)
        return data(owner, 'POST', self.root+'/offers', body)

    def command(self, offer, action, client=owner, **extra):
        body = {'actingClub':self.club, 'expectedVersion':offer['version'], 'idempotencyKey':key()}
        body.update(extra)
        result = data(client, 'POST', '/offers/'+offer['id']+'/'+action, body)
        return result, body

    def ready(self, offer, fee=None):
        extras = {} if fee is None else {'fee':str(D(fee).quantize(D('.01')))}
        result, _ = self.command(offer, 'negotiate', **extras)
        offer = result['offer']
        assert offer['status'] == 'ACCEPTED', offer
        result, _ = self.command(offer, 'contract', annualSalary='20000000.00', contractYears=3,
                                 squadRole='CORE', signingFee='0.00', agentFee='0.00')
        assert result['offer']['status'] == 'READY_TO_SETTLE', result
        return result['offer']


scene = Scene('core')
check('Isolated GAME scene with 20 clubs, explicit budget and one selected lineup',
      lambda: {'scenarioId':scene.scene['id'], 'players':len(scene.players), 'budget':scene.finance()['cashBalance']})


def basic_buy():
    p = scene.foreign[0]
    valuation = D(p['simulatedValuation'])
    factors = {'HARDLINE':D('1.25'),'FINANCE_DRIVEN':D('1.02'),'TALENT_DEVELOPER':D('1.15'),
               'RELATIONSHIP_DRIVEN':D('1.08'),'PRAGMATIC':D('1.10')}
    club = next(c for c in scene.clubs if c['id']==p['owningClub'])
    target = (valuation*factors[club['personality']]).quantize(D('.01'))
    o = scene.offer(p, (target*D('.75')).quantize(D('.01')))
    result, _ = scene.command(o,'negotiate')
    assert result['offer']['status']=='COUNTERED', result
    assert scene.reg(p)['owningClub']==p['owningClub']
    o = scene.ready(result['offer'], target*D('1.10'))
    finance = scene.finance()
    done, body = scene.command(o,'settle')
    replay = data(owner,'POST','/offers/'+o['id']+'/settle',body)
    assert done==replay and done['registration']['owningClub']==scene.club
    assert D(scene.finance()['cashBalance'])==D(finance['cashBalance'])-D(o['fee'])
    conflict = dict(body, reason='changed payload')
    error(owner,'POST','/offers/'+o['id']+'/settle',conflict,'IDEMPOTENCY_CONFLICT')
    history=data(owner,'GET',scene.root+'/transfers')['transfers']
    assert sum(t['offerId']==o['id'] for t in history)==1
    assert data(owner,'GET','/me/lineups/'+scene.plan['id'])['slots']==scene.plan['slots']
    assert any(x['id']==p['id'] for x in data(owner,'GET',scene.root+'/roster?'+urlencode({'actingClub':scene.club,'pageSize':100})))
    return {'offerId':o['id'],'playerId':p['id'],'fee':o['fee']}


check('Counter, revised price, contract, atomic buy, exact retry and payload conflict', basic_buy)


def sell():
    p=copy.deepcopy(scene.own[0]); p['owningClub']=scene.foreign[1]['owningClub']
    o=scene.ready(scene.offer(p,'100000.00',selling=True))
    old=scene.finance(); done,_=scene.command(o,'settle')
    assert done['registration']['owningClub']==p['owningClub']
    assert D(scene.finance()['cashBalance'])==D(old['cashBalance'])+D('100000')
    chosen=data(owner,'GET','/me/lineups/'+scene.plan['id'])
    untouched=data(owner,'GET','/me/lineups/'+scene.other_plan['id'])
    assert len(chosen['slots'])==10 and not any(x['playerId']==p['id'] for x in chosen['slots'])
    assert untouched['slots']==scene.other_plan['slots']
    return {'offerId':o['id'],'removedOnlyFrom':scene.plan['id']}


check('Sale credits cash and removes only selected lineup slot', sell)


def installments():
    p=scene.foreign[2]; fee=(D(p['simulatedValuation'])*2).quantize(D('.01'))
    future=D('100000.00'); upfront=fee-future
    o=scene.ready(scene.offer(p,fee,upfrontAmount=str(upfront),installments=[str(future)]))
    old=scene.finance();scene.command(o,'settle');new=scene.finance()
    assert D(new['cashBalance'])==D(old['cashBalance'])-upfront
    assert D(new['reservedObligations'])==D(old['reservedObligations'])+future
    obligations=data(owner,'GET',scene.root+'/obligations?'+urlencode({'actingClub':scene.club}))['items']
    pending=next(x for x in obligations if x.get('offerId')==o['id'] and x['type']=='INSTALLMENT')
    body={'actingClub':scene.club,'expectedVersion':pending['version'],'idempotencyKey':key()}
    path=scene.root+'/obligations/'+pending['id']+'/settle'
    paid=data(owner,'POST',path,body);assert data(owner,'POST',path,body)==paid
    final=scene.finance()
    assert D(final['cashBalance'])==D(new['cashBalance'])-future
    assert D(final['reservedObligations'])==D(old['reservedObligations'])
    error(owner,'POST',path,dict(body,idempotencyKey=key()),'VERSION_CONFLICT')
    return {'offerId':o['id'],'obligationId':pending['id']}


check('Installment reserves future cost and manual payment occurs once', installments)


def loan_actions(buyout):
    p=scene.foreign[3 if not buyout else 4]
    clauses=[] if not buyout else [{'type':'BUYOUT','amount':'1000000.00','buyoutType':'OPTIONAL'}]
    o=scene.ready(scene.offer(p,D(p['simulatedValuation'])*D('.20'),kind='LOAN',clauses=clauses))
    result,_=scene.command(o,'settle'); reg=result['registration']
    assert reg['owningClub']==p['owningClub'] and reg['playingClub']==scene.club and reg['activeLoanId']
    loan=next(x for x in data(owner,'GET',scene.root+'/loans?'+urlencode({'actingClub':scene.club})) if x['id']==reg['activeLoanId'])
    clock=data(owner,'GET',scene.root)
    data(owner,'POST',scene.root+'/clock',{'expectedVersion':clock['version'],'newTime':'2028-07-01T00:00:00Z','idempotencyKey':key()})
    assert scene.reg(p)['activeLoanId']==loan['id'], 'Clock must not automatically return loans'
    if buyout:
        clause=next(x['clause'] for x in data(owner,'GET',scene.root+'/extras/clauses?'+urlencode({'actingClub':scene.club,'pageSize':100})) if x['clause']['transferId']==loan['transferId'])
        old=scene.finance();body={'actingClub':scene.club,'expectedVersion':clause['version'],'idempotencyKey':key()}
        path=scene.root+'/extras/loans/'+loan['id']+'/buyout'
        done=data(owner,'POST',path,body);assert done==data(owner,'POST',path,body)
        assert done['registration']['owningClub']==scene.club and done['registration']['activeLoanId'] is None
        assert D(scene.finance()['cashBalance'])==D(old['cashBalance'])-D('1000000')
    else:
        # LoanAgreement has no version; return is serialized by scenario and active-loan state.
        body={'actingClub':scene.club,'idempotencyKey':key()}
        path=scene.root+'/loans/'+loan['id']+'/return';done=data(owner,'POST',path,body)
        assert done==data(owner,'POST',path,body)
        assert done['registration']['playingClub']==p['owningClub'] and done['registration']['activeLoanId'] is None
    return {'loanId':loan['id'],'offerId':o['id']}


check('Loan retains ownership, clock does not auto-return, explicit return is idempotent', lambda:loan_actions(False))
# Keep later offers valid after the deliberately advanced clock.
# A separate scene provides the original initial time for optional-buyout coverage.
original_scene=scene
scene=Scene('extended')
check('Optional loan buyout changes ownership only after manual payment',lambda:loan_actions(True))
scene=Scene('clauses-exchange')


def bonus():
    p=scene.foreign[6];fee=D(p['simulatedValuation'])*2
    o=scene.ready(scene.offer(p,fee,clauses=[{'type':'BONUS','conditionType':'APPEARANCES','threshold':'1','amount':'25000.00'}]))
    scene.command(o,'settle');old=scene.finance()
    event=data(owner,'POST',scene.root+'/extras/events/simulate',{'actingClub':scene.club,'playerId':p['id'],'seed':42,'idempotencyKey':key()})
    assert len(event['triggeredClauseIds'])==1
    new=scene.finance();assert new['cashBalance']==old['cashBalance']
    assert D(new['reservedObligations'])==D(old['reservedObligations'])+D('25000')
    clause=next(x['clause'] for x in data(owner,'GET',scene.root+'/extras/clauses?'+urlencode({'actingClub':scene.club,'pageSize':100})) if x['clause']['id']==event['triggeredClauseIds'][0])
    assert clause['status']=='TRIGGERED_PENDING_SETTLEMENT'
    body={'actingClub':scene.club,'expectedVersion':clause['version'],'idempotencyKey':key()}
    path=scene.root+'/extras/clauses/'+clause['id']+'/settle'
    paid=data(owner,'POST',path,body);assert paid==data(owner,'POST',path,body)
    assert D(scene.finance()['cashBalance'])==D(new['cashBalance'])-D('25000')
    return {'eventId':event['event']['id'],'clauseId':clause['id']}


check('Simulated bonus first creates pending obligation then manual single settlement',bonus)


def exchange():
    p=scene.foreign[8]
    asset=max(scene.own,key=lambda x:D(x['simulatedValuation']))
    o=scene.offer(p,'0.00',exchangeAssets=[{'playerId':asset['id'],'annualSalary':'20000000.00','contractYears':3,'squadRole':'CORE'}])
    o=scene.ready(o)
    revision=o['revisions'][0]
    assert D(str(revision['effectiveValue']))>0
    old=scene.finance();scene.command(o,'settle');new=scene.finance()
    assert new['cashBalance']==old['cashBalance'] and new['reservedObligations']==old['reservedObligations']
    assert scene.reg(p)['owningClub']==scene.club and scene.reg(asset)['owningClub']==p['owningClub']
    return {'offerId':o['id'],'assetPlayerId':asset['id'],'effectiveValue':revision['effectiveValue']}


check('Zero cash exchange is valued as assets and swaps both registrations atomically',exchange)


def safeguards():
    p=scene.foreign[9]
    error(stranger,'GET',scene.root,None,'FORBIDDEN',403)
    error(owner,'POST',scene.root+'/offers',{'actingClub':p['owningClub'],'playerId':p['id'],'fromClub':p['owningClub'],
          'toClub':scene.club,'type':'PERMANENT','fee':'100.00','expiresAt':'2026-12-31T00:00:00Z'},'FORBIDDEN',403)
    o=scene.offer(p,'0.00')
    body={'actingClub':scene.club,'expectedVersion':o['version'],'idempotencyKey':key()}
    error(owner,'POST','/offers/'+o['id']+'/submit',body,'INVALID_INPUT',400)
    error(owner,'POST',scene.root+'/finance',{'actingClub':scene.club,'initialBudget':'999999.00',
          'expectedVersion':scene.finance()['version'],'idempotencyKey':key()},'BUDGET_LOCKED')
    o=scene.offer(p,'10000000.00')
    result,_=scene.command(o,'submit');o=result['offer']
    body={'actingClub':scene.club,'expectedVersion':o['version'],'idempotencyKey':key()}
    error(owner,'POST','/offers/'+o['id']+'/complete',body,'TRANSFER_STATE_CONFLICT')
    return {'workspaceIsolation':True,'managerIsolation':True,'zeroFeeRejected':True,'oldCompleteCannotBypass':True}


check('Permissions, post-settlement budget lock and old zero-fee/complete bypass blocked',safeguards)


def mandatory_over_budget():
    s=Scene('over-budget','1000000.00');p=s.foreign[10]
    fee=D(p['simulatedValuation'])*D('.20')
    # Each leg fits independently, but their combined cost exceeds the confirmed budget.
    mandatory=(D('1000000.00')-fee+D('1.00')).quantize(D('.01'))
    assert 0<fee<D('1000000') and 0<mandatory<D('1000000')
    o=s.ready(s.offer(p,fee,kind='LOAN',clauses=[{'type':'BUYOUT','buyoutType':'MANDATORY','amount':str(mandatory)}]))
    old=s.finance();reg=s.reg(p)
    error(owner,'POST','/offers/'+o['id']+'/settle',{'actingClub':s.club,'expectedVersion':o['version'],'idempotencyKey':key()},'INSUFFICIENT_BUDGET',422)
    assert s.finance()==old and s.reg(p)==reg
    assert not data(owner,'GET',s.root+'/transfers')['transfers']
    return {'scenarioId':s.scene['id'],'offerId':o['id'],'combinedCost':str(fee+mandatory)}


check('Loan fee plus mandatory buyout exceeding budget rolls back money and ownership',mandatory_over_budget)


def competition():
    s=Scene('competing-budget','10000000.00')
    offers=[]
    for p in s.foreign[12:14]:
        offers.append(s.ready(s.offer(p,'6000000.00')))
    clients=[]
    for _ in offers:
        client=TestClient();client.login(username,password);clients.append(client)
    def settle_pair(item):
        client,o=item
        body={'actingClub':s.club,'expectedVersion':o['version'],'idempotencyKey':key()}
        try:return {'ok':data(client,'POST','/offers/'+o['id']+'/settle',body)}
        except AssertionError as e:return {'error':str(e)}
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        results=list(pool.map(settle_pair,zip(clients,offers)))
    assert sum('ok' in x for x in results)==1,results
    failure=next(x['error'] for x in results if 'error' in x)
    assert 'INSUFFICIENT_BUDGET' in failure,failure
    final=s.finance()
    assert D(final['cashBalance'])==D('4000000') and D(final['reservedObligations'])==0
    assert len(data(owner,'GET',s.root+'/transfers')['transfers'])==1
    return {'scenarioId':s.scene['id'],'successfulSettlements':1,'cashBalance':final['cashBalance']}


check('Concurrent different offers share one strict budget and only one settles',competition)


def profile_path(s, player):
    return s.root+'/profiles/'+player['id']


def profile_body(s, player, **fields):
    existing=data(owner,'GET',profile_path(s,player))
    body={'source':'SIMULATED','confirmSimulationOnly':True,
          'reason':'QA explicit simulation assumption; immutable sources remain unchanged',
          'idempotencyKey':key()}
    if existing['version'] is not None:
        body['expectedVersion']=existing['version']
    body.update(fields)
    return body


def profiles():
    global profile_scene
    s=profile_scene=Scene('profiles-free-release')
    p=s.foreign[0];path=profile_path(s,p);initial=data(owner,'GET',path)
    assert initial['source']=='UNKNOWN' and initial['contractStatus']=='UNKNOWN'
    assert initial['age'] is None and initial['version'] is None and initial['canEdit'] is True
    reg=s.reg(p)
    body=profile_body(s,p,contractStatus='CONTRACTED',age=24,annualSalary='100000.00',
                      simulatedValue='1234567.00',releaseClauseAmount='1000000.00')
    error(stranger,'GET',path,None,'FORBIDDEN',403)
    # A workspace member can read, but ownership remains necessary for profile writes.
    data(owner,'POST','/workspaces/'+user['workspaceId']+'/members',{'userId':stranger_user['id']})
    assert data(stranger,'GET',path)['canEdit'] is False
    error(stranger,'PUT',path,body,'FORBIDDEN',403)
    for changed in ({'confirmSimulationOnly':False},{'source':'REAL_SOURCE'},
                    {'age':20.5},{'simulatedValue':'0.00'}):
        error(owner,'PUT',path,dict(body,**changed),'INVALID_INPUT',400)
    no_reason=dict(body);no_reason.pop('reason')
    error(owner,'PUT',path,no_reason,'INVALID_INPUT',400)
    assert data(owner,'GET',path)==initial and s.reg(p)==reg
    saved=data(owner,'PUT',path,body)
    assert data(owner,'PUT',path,body)==saved
    assert saved['source']=='SIMULATED' and saved['contractStatus']=='CONTRACTED'
    assert saved['age']==24 and D(str(saved['simulatedValue']))==D('1234567')
    assert saved['reason']==body['reason'] and saved['version'] is not None
    error(owner,'PUT',path,dict(body,reason='different payload'),'IDEMPOTENCY_CONFLICT')
    update=profile_body(s,p,annualSalary=None)
    missing=dict(update);missing.pop('expectedVersion')
    error(owner,'PUT',path,missing,'INVALID_INPUT',400)
    error(owner,'PUT',path,dict(update,expectedVersion=saved['version']-1),'VERSION_CONFLICT')
    updated=data(owner,'PUT',path,update)
    assert updated['annualSalary'] is None and updated['age']==24
    assert updated['releaseClauseAmount']==saved['releaseClauseAmount']
    assert updated['version']>saved['version'] and s.reg(p)==reg
    return {'scenarioId':s.scene['id'],'playerId':p['id'],'source':updated['source'],
            'profileVersion':updated['version'],'ownerOnly':True,'idempotent':True}


check('Profile assumptions require owner, explicit SIMULATED confirmation, reason and exact version',profiles)


def market_profiles():
    s=profile_scene
    for p,status,age,value in ((s.foreign[1],'EXPIRING',24,'2345678.00'),
                               (s.foreign[2],'CONTRACTED',25,'1234567.00')):
        data(owner,'PUT',profile_path(s,p),profile_body(s,p,contractStatus=status,age=age,simulatedValue=value))
    query={'ageMin':24,'ageMax':24,'contractStatus':'CONTRACTED,EXPIRING',
           'simulatedValueMin':'1200000.00','simulatedValueMax':'2400000.00',
           'originType':'GAME','sortBy':'simulatedValue','sortDirection':'desc','pageSize':1}
    rows=[]
    for page in (1,2):
        result=owner.call('GET',s.root+'/market?'+urlencode(dict(query,page=page)))
        assert result['meta']['total']==2 and result['meta']['context']=='SIMULATION',result
        assert len(result['data'])==1
        rows.extend(result['data'])
    assert [p['id'] for p in rows]==[s.foreign[1]['id'],s.foreign[0]['id']]
    for p in rows:
        assert p['age']==24 and p['ageSource']=='SIMULATED'
        assert p['contractSource']=='SIMULATED' and p['valuationSource']=='SIMULATED_USER'
        assert p['gameAttributeSource']==s.scene['gameSnapshotId'] and p['originType']=='GAME'
        assert p['context']=='SIMULATION' and p['valuationCurrency']=='GBP'
        assert p['missing']['age'] is False and p['missing']['contract'] is False
    assert not data(owner,'GET',s.root+'/market?'+urlencode(dict(query,originType='REAL')))
    assert not data(owner,'GET',s.root+'/market?'+urlencode(dict(query,contractStatus='FREE_AGENT')))
    error(owner,'GET',s.root+'/market?ageMin=24&ageMax=23',None,'INVALID_INPUT',400)
    error(owner,'GET',s.root+'/market?marketValueMin=1',None,'FILTER_UNAVAILABLE',422)
    return {'scenarioId':s.scene['id'],'matchingPlayerIds':[p['id'] for p in rows],
            'combinedFilters':query,'sourcesVerified':True,'unknownAgesExcluded':True}


check('Market combines age, contract and simulated value before pagination and labels all sources',market_profiles)


def explicit_free_agent():
    s=profile_scene;p=s.own[0];path=profile_path(s,p)
    initial=s.reg(p)
    # A sentinel cannot turn an unknown/owned player into a free agent.
    invalid={'actingClub':s.club,'playerId':p['id'],'fromClub':'SIMULATION:FREE_AGENT',
             'toClub':s.club,'type':'PERMANENT','fee':'0.00','currency':'GBP',
             'expiresAt':'2026-12-31T00:00:00Z'}
    error(owner,'POST',s.root+'/offers',invalid,'UNKNOWN_MEMBERSHIP',422)
    body=profile_body(s,p,contractStatus='FREE_AGENT')
    error(owner,'PUT',path,body,'INVALID_INPUT',400)
    assert s.reg(p)==initial and data(owner,'GET',path)['contractStatus']=='UNKNOWN'
    history_before=data(owner,'GET',s.root+'/players/'+p['id']+'/memberships')['history']
    body['releaseToFreeAgency']=True
    profile=data(owner,'PUT',path,body)
    assert data(owner,'PUT',path,body)==profile and profile['contractStatus']=='FREE_AGENT'
    memberships=data(owner,'GET',s.root+'/players/'+p['id']+'/memberships')
    assert memberships['registration']['owningClub'] is None and memberships['registration']['playingClub'] is None
    assert len(memberships['history'])==len(history_before)+1
    assert sum(h['reason']=='FREE_AGENT' for h in memberships['history'])==1
    chosen=data(owner,'GET','/me/lineups/'+s.plan['id'])
    assert not any(x['playerId']==p['id'] for x in chosen['slots'])
    assert data(owner,'GET','/me/lineups/'+s.other_plan['id'])['slots']==s.other_plan['slots']
    market=data(owner,'GET',s.root+'/market?'+urlencode({'availability':'FREE_AGENT','contractStatus':'FREE_AGENT'}))
    assert [x['id'] for x in market]==[p['id']]
    p=copy.deepcopy(p);p['owningClub']='SIMULATION:FREE_AGENT'
    o=s.offer(p,'0.00');result,_=s.command(o,'negotiate');o=result['offer']
    assert o['status']=='ACCEPTED' and D(o['terms']['aiTargetAmount'])==0
    assert result['registration']['owningClub'] is None
    error(owner,'POST','/offers/'+o['id']+'/settle',
          {'actingClub':s.club,'expectedVersion':o['version'],'idempotencyKey':key()},'TRANSFER_STATE_CONFLICT')
    result,_=s.command(o,'contract',annualSalary='20000000.00',contractYears=3,
                       squadRole='CORE',signingFee='0.00',agentFee='0.00')
    o=result['offer'];assert o['status']=='READY_TO_SETTLE'
    old=s.finance();done,command=s.command(o,'settle')
    assert data(owner,'POST','/offers/'+o['id']+'/settle',command)==done
    assert done['registration']['owningClub']==s.club and s.finance()['cashBalance']==old['cashBalance']
    assert data(owner,'GET','/me/lineups/'+s.plan['id'])['slots']==chosen['slots']
    signed=owner.call('GET',s.root+'/market?'+urlencode({'q':p['id'],'contractStatus':'CONTRACTED',
        'salaryMin':'20000000.00','salaryMax':'20000000.00','pageSize':100}))
    assert signed['meta']['total']==1 and len(signed['data'])==1,signed
    current=signed['data'][0]
    assert current['id']==p['id'] and current['contractStatus']=='CONTRACTED'
    assert current['contractSource']=='SIMULATED_SIGNED_CONTRACT'
    assert D(str(current['annualSalary']))==D('20000000.00')
    assert current['owningClub']==s.club and current['playingClub']==s.club
    assert current['availability']=='AVAILABLE' and current['missing']['contract'] is False
    signed_profile=data(owner,'GET',path)
    assert signed_profile['contractStatus']=='CONTRACTED'
    assert signed_profile['contractSource']=='SIMULATED_SIGNED_CONTRACT'
    assert D(str(signed_profile['annualSalary']))==D('20000000.00')
    assert not data(owner,'GET',s.root+'/market?'+urlencode({'q':p['id'],'contractStatus':'FREE_AGENT'}))
    selling=copy.deepcopy(current);selling['owningClub']=s.foreign[0]['owningClub']
    resale=s.offer(selling,'100.00',selling=True)
    assert resale['status']=='DRAFT' and resale['fromClub']==s.club
    assert resale['toClub']==selling['owningClub'] and resale['fromClub']!='SIMULATION:FREE_AGENT'
    assert D(resale['fee'])==D('100.00') and s.reg(p)['owningClub']==s.club
    return {'scenarioId':s.scene['id'],'playerId':p['id'],'offerId':o['id'],
            'fromClub':o['fromClub'],'fee':o['fee'],'releaseHistoryAddedOnce':True,
            'signedContractSource':current['contractSource'],'resaleDraftOfferId':resale['id']}


check('Only explicitly released FREE_AGENT signs for zero cash after personal contract agreement',explicit_free_agent)


def release_clause():
    s=profile_scene;p=s.foreign[3];path=profile_path(s,p)
    data(owner,'PUT',path,profile_body(s,p,contractStatus='CONTRACTED',simulatedValue='100000000.00',
                                      releaseClauseAmount='1000000.00'))
    normal=s.offer(p,'1000000.00');response,_=s.command(normal,'negotiate')
    assert response['offer']['status']=='REJECTED',response
    insufficient=s.offer(p,'999999.00',useReleaseClause=True)
    error(owner,'POST','/offers/'+insufficient['id']+'/negotiate',
          {'actingClub':s.club,'expectedVersion':insufficient['version'],'idempotencyKey':key()},'INVALID_INPUT',400)
    reg=s.reg(p);old=s.finance()
    offer=s.offer(p,'1000000.00',useReleaseClause=True);response,_=s.command(offer,'negotiate');offer=response['offer']
    assert offer['status']=='ACCEPTED' and offer['terms']['useReleaseClause'] is True
    assert D(offer['terms']['releaseClauseSnapshot'])==D('1000000') and offer['terms']['clubRound']==1
    assert s.reg(p)['owningClub']==reg['owningClub'] and s.finance()==old
    error(owner,'POST','/offers/'+offer['id']+'/settle',
          {'actingClub':s.club,'expectedVersion':offer['version'],'idempotencyKey':key()},'TRANSFER_STATE_CONFLICT')
    rejected,_=s.command(offer,'contract',annualSalary='0.00',contractYears=3,squadRole='BENCH')
    assert rejected['offer']['status']=='PLAYER_REJECTED' and s.reg(p)['reservedOfferId'] is None
    assert s.reg(p)['owningClub']==reg['owningClub'] and s.finance()==old
    retry=s.offer(p,'1000000.00',useReleaseClause=True)
    ready=s.ready(retry);done,_=s.command(ready,'settle')
    assert done['registration']['owningClub']==s.club
    assert D(s.finance()['cashBalance'])==D(old['cashBalance'])-D('1000000')
    return {'scenarioId':s.scene['id'],'playerId':p['id'],'offerId':ready['id'],
            'ordinaryOfferId':normal['id'],'playerRejectedOfferId':offer['id'],
            'releaseClauseAmount':'1000000.00','personalAgreementRequired':True}


check('Full explicit release clause bypasses club bargaining but never personal contract consent',release_clause)


def purchase_right(s, player, kind):
    p=copy.deepcopy(player)
    p['owningClub']=s.foreign[0]['owningClub']
    clause={'type':kind}
    if kind=='BUYBACK':
        clause['amount']='1.00'
    sale_fee=(D(p['simulatedValuation'])*D('.70')).quantize(D('.01'))
    before_sale=s.finance()
    sold=s.ready(s.offer(p,sale_fee,selling=True,clauses=[clause]))
    s.command(sold,'settle')
    assert s.reg(p)['owningClub']==p['owningClub']
    assert D(s.finance()['cashBalance'])==D(before_sale['cashBalance'])+sale_fee
    def current():
        rows=data(owner,'GET',s.root+'/extras/clauses?'+urlencode({'actingClub':s.club,'pageSize':100}))
        return next(row['clause'] for row in rows if row['transfer']['offerId']==sold['id'] and row['clause']['type']==kind)
    right=current()
    assert right['status']=='ACTIVE' and right['beneficiaryClub']==s.club and right['debtorClub']==p['owningClub']
    before_request=s.reg(p);cash=s.finance()
    body={'actingClub':s.club,'expectedVersion':right['version'],'idempotencyKey':key()}
    path=s.root+'/extras/clauses/'+right['id']+'/exercise'
    requested=data(owner,'POST',path,body)
    assert data(owner,'POST',path,body)==requested
    assert requested['clause']['status']=='EXERCISE_REQUESTED'
    assert requested['settled'] is False and requested['ownershipChanged'] is False
    assert requested['nextStep']=='CREATE_TRANSFER_OFFER' and s.reg(p)==before_request and s.finance()==cash
    error(owner,'POST',path,dict(body,expectedVersion=requested['clause']['version'],idempotencyKey=key()),'TRANSFER_STATE_CONFLICT')
    assert current()==requested['clause'] and s.reg(p)==before_request
    return p,sold,current,cash


def complete_purchase_right(s, p, offer, current, before_cash):
    assert offer['status']=='ACCEPTED' and s.reg(p)['owningClub']==p['owningClub']
    assert current()['status']=='EXERCISE_REQUESTED'
    error(owner,'POST','/offers/'+offer['id']+'/settle',
          {'actingClub':s.club,'expectedVersion':offer['version'],'idempotencyKey':key()},'TRANSFER_STATE_CONFLICT')
    assert current()['status']=='EXERCISE_REQUESTED' and s.finance()==before_cash
    result,_=s.command(offer,'contract',annualSalary='20000000.00',contractYears=3,
                       squadRole='CORE',signingFee='0.00',agentFee='0.00')
    ready=result['offer'];assert ready['status']=='READY_TO_SETTLE'
    assert current()['status']=='EXERCISE_REQUESTED' and s.reg(p)['owningClub']==p['owningClub']
    selected=data(owner,'GET','/me/lineups/'+s.plan['id'])['slots']
    done,body=s.command(ready,'settle')
    assert data(owner,'POST','/offers/'+ready['id']+'/settle',body)==done
    assert done['registration']['owningClub']==s.club and done['registration']['playingClub']==s.club
    assert D(s.finance()['cashBalance'])==D(before_cash['cashBalance'])-D(ready['fee'])
    assert data(owner,'GET','/me/lineups/'+s.plan['id'])['slots']==selected
    final=current();assert final['status']=='EXERCISED'
    transfers=data(owner,'GET',s.root+'/transfers')['transfers']
    purchase=next(t for t in transfers if t['offerId']==ready['id'])
    assert final['triggeredByTransferId']==purchase['id'] and final['settledAt'] is not None
    assert sum(t['offerId']==ready['id'] for t in transfers)==1
    error(owner,'POST',s.root+'/extras/clauses/'+final['id']+'/exercise',
          {'actingClub':s.club,'expectedVersion':final['version'],'idempotencyKey':key()},'TRANSFER_STATE_CONFLICT')
    return {'scenarioId':s.scene['id'],'playerId':p['id'],'offerId':ready['id'],
            'clauseId':final['id'],'status':final['status'],'fee':ready['fee']}


def buyback_right():
    global rights_scene
    s=rights_scene=Scene('purchase-rights')
    p,sold,current,cash=purchase_right(s,min(s.own,key=lambda p:D(p['simulatedValuation'])),'BUYBACK')
    wrong=s.offer(p,'2.00')
    error(owner,'POST','/offers/'+wrong['id']+'/negotiate',
          {'actingClub':s.club,'expectedVersion':wrong['version'],'idempotencyKey':key()},'INVALID_INPUT',400)
    assert data(owner,'GET','/offers/'+wrong['id'])['status']=='DRAFT'
    assert s.reg(p)['reservedOfferId'] is None and current()['status']=='EXERCISE_REQUESTED'
    assert s.finance()==cash
    offer=s.offer(p,'1.00');result,_=s.command(offer,'negotiate');offer=result['offer']
    assert offer['status']=='ACCEPTED' and offer['terms']['clubRound']==1
    assert D(offer['terms']['aiTargetAmount'])==D('1.00')
    club=next(r for r in offer['revisions'] if r['stage']=='CLUB')
    assert json.loads(club['payloadJson'])['reason']=='SIMULATED_BUYBACK_RIGHT'
    assert D(str(club['targetValue']))==D('1.00')
    result=complete_purchase_right(s,p,offer,current,cash)
    result['saleOfferId']=sold['id'];result['wrongAmountOfferId']=wrong['id']
    return result


check('Requested fixed-price BUYBACK honors GBP 1.00 only, requires contract and settles once into EXERCISED',buyback_right)


def first_refusal_right():
    s=rights_scene
    player=sorted(s.own,key=lambda p:D(p['simulatedValuation']))[1]
    p,sold,current,cash=purchase_right(s,player,'FIRST_REFUSAL')
    low=s.offer(p,'1.00');rejected,_=s.command(low,'negotiate')
    assert rejected['offer']['status']=='REJECTED'
    assert current()['status']=='EXERCISE_REQUESTED' and s.reg(p)['owningClub']==p['owningClub']
    assert s.finance()==cash
    fee=(D(p['simulatedValuation'])*2).quantize(D('.01'))
    offer=s.offer(p,fee);result,_=s.command(offer,'negotiate');offer=result['offer']
    assert offer['status']=='ACCEPTED' and D(offer['terms']['aiTargetAmount'])>D('1.00')
    club=next(r for r in offer['revisions'] if r['stage']=='CLUB')
    assert json.loads(club['payloadJson'])['fee']==str(fee)
    result=complete_purchase_right(s,p,offer,current,cash)
    result['saleOfferId']=sold['id'];result['lowOfferId']=low['id']
    return result


check('FIRST_REFUSAL request preserves ownership and completes only through ordinary price, contract and settlement',first_refusal_right)
check('REAL standings/catalog and GAME snapshot data unchanged after all simulation writes',
      lambda: {'unchanged': True} if immutable_snapshot()==before else (_ for _ in ()).throw(AssertionError('REAL/GAME content changed')))
report['result']='FAIL' if any(x['result']=='FAIL' for x in report['checks']) else 'PASS'
report['finishedAt']=time.strftime('%Y-%m-%dT%H:%M:%S')
save()
print(json.dumps({'result':report['result'],'checks':len(report['checks']),'report':str(REPORT)},ensure_ascii=False))
sys.exit(0 if report['result']=='PASS' else 1)
