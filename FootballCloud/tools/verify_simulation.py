"""Live HTTP contract checks. Creates isolated qa users/scenarios; never deletes source data."""
import concurrent.futures, hashlib, json, time, uuid
from http_client import ROOT
from verification_runtime import (TestClient as Client, after_days, agreement, mark_due,
                                  prepare_trade_club, rejected_clock, return_loan, server_time)

report={'startedAt':time.strftime('%Y-%m-%dT%H:%M:%S'), 'checks':[]}
def check(name, condition):
 assert condition, name
 report['checks'].append({'name':name,'result':'PASS'})
def data(client,method,path,body=None,expect=200): return client.call(method,path,body,expect)['data']
def key(): return str(uuid.uuid4())
admin=Client(); admin.login()
stamp=str(int(time.time()))
users=[]
for role in ('owner','source','stranger'):
 name='qa_'+role+'_'+stamp
 u=data(admin,'POST','/admin/users',{'username':name,'password':'Initial-Test-Password7!','role':'USER'})
 c=Client(); c.login(name,'Initial-Test-Password7!')
 c.call('POST','/me/favorites',{'type':'PLAYER','subjectId':'anything'},403)
 data(c,'POST','/me/password',{'currentPassword':'Initial-Test-Password7!','newPassword':'Changed-Test-Password8!'})
 c.call('GET','/me',expect=401)
 c.login(name,'Changed-Test-Password8!'); users.append((c,u,name))
owner,u,_=users[0]; source,su,_=users[1]; stranger,_,_=users[2]
check('initial password enforcement and session revocation', True)
release=data(owner,'GET','/releases/active')
before=[data(owner,'GET',p) for p in ('/standings?seasonId=REAL:PL:SEASON:2025-26','/game/players/GAME:FC26:PLAYER:206585/attributes')]
s=data(owner,'POST','/scenarios',{'workspaceId':u['workspaceId'],'name':'qa acceptance '+stamp,'initialTime':'2026-07-01T00:00:00Z','confirmInitialMembership':True,'manageAllClubs':True})
sid=s['id']; root='/scenarios/'+sid
report.update(scenarioId=sid,owner=u['id'],source=su['id'],releaseId=release['releaseId'])
clubs=data(owner,'GET',root+'/clubs')
clock=server_time(owner,root)
market=data(owner,'GET',root+'/market?pageSize=100')
p=next(p for p in market if p['owningClub'])
from_club=p['owningClub']; to_club=next(c['id'] for c in clubs if c['id']!=from_club)
data(owner,'POST','/workspaces/'+u['workspaceId']+'/members',{'userId':su['id']})
data(owner,'POST',root+'/managers',{'clubId':from_club,'userId':su['id']})
stranger.call('GET',root,expect=403)
admin.call('GET',root,expect=403)
check('workspace isolation including admin',True)
favorite=data(owner,'POST','/me/favorites',{'type':'PLAYER','subjectId':p['subjectRef']})
again=data(owner,'POST','/me/favorites',{'type':'PLAYER','subjectId':p['subjectRef']})
check('favorite duplicate is idempotent',favorite['id']==again['id'])
stranger.call('DELETE','/me/favorites/'+favorite['id'],{},404)
players=data(owner,'GET','/players?pageSize=20')
slots=[{'slot':'S'+str(i+1),'playerId':p['id'],'starter':True} for i,p in enumerate(players[:11])]
lineup_body={'workspaceId':u['workspaceId'],'name':'qa plan','contextType':'REAL','contextId':release['catalogPublicationId'],'formation':'4-2-3-1','slots':slots}
plan=data(owner,'POST','/me/lineups',lineup_body)
stranger.call('GET','/me/lineups/'+plan['id'],expect=404)
bad=dict(lineup_body);bad['slots']=slots[:-1]+[slots[0]]
owner.call('POST','/me/lineups',bad,400)
copy=data(owner,'POST','/me/lineups/'+plan['id']+'/copy',{'name':'qa copy'})
check('lineup copy and private ownership',copy['slots']==slots and copy['id']!=plan['id'])

for club in (from_club, to_club):
 prepare_trade_club(owner, root, club, u['workspaceId'])

def draft(player,src,dst,kind='PERMANENT'):
 body={'actingClub':dst,'playerId':player,'fromClub':src,'toClub':dst,'type':kind,'fee':'1000.25','currency':'GBP','expiresAt':after_days(clock,30)}
 if kind=='LOAN':body['loanEndAt']=after_days(clock,60)
 return data(owner,'POST',root+'/offers',body)
def command(client,offer,action,acting,**extra):
 body={'actingClub':acting,'expectedVersion':offer['version'],'idempotencyKey':key()};body.update(extra)
 return data(client,'POST','/offers/'+offer['id']+'/'+action,body),body
offer=draft(p['id'],from_club,to_club)
submitted,_=command(owner,offer,'submit',to_club);offer=submitted['offer']
source.call('POST','/offers/'+offer['id']+'/accept',{'actingClub':to_club,'expectedVersion':offer['version'],'idempotencyKey':key()},403)
accepted,_=command(source,offer,'accept',from_club);offer=accepted['offer']
check('accept reserves without moving ownership',accepted['registration']['owningClub']==from_club and accepted['registration']['reservedOfferId']==offer['id'])
offer=command(owner,offer,'contract',to_club,**agreement())[0]['offer']
done,body=command(owner,offer,'complete',to_club)
replay=data(owner,'POST','/offers/'+offer['id']+'/complete',body)
check('permanent transfer and exact retry receipt',done==replay and done['registration']['owningClub']==to_club)
changed=dict(body);changed['reason']='different'
owner.call('POST','/offers/'+offer['id']+'/complete',changed,409)
check('idempotency key payload conflict',True)
history=data(owner,'GET',root+'/players/'+p['id']+'/memberships')
check('membership history closes old row',len(history['history'])==2 and sum(h['validTo'] is not None for h in history['history'])==1)

loan=draft(p['id'],to_club,from_club,'LOAN')
loan=command(owner,loan,'submit',from_club)[0]['offer']
loan=command(owner,loan,'accept',to_club)[0]['offer']
loan=command(owner,loan,'contract',from_club,**agreement())[0]['offer']
loan_done,_=command(owner,loan,'complete',from_club)
check('loan keeps owning club and changes playing club',loan_done['registration']['owningClub']==to_club and loan_done['registration']['playingClub']==from_club and loan_done['registration']['activeLoanId'])
owner.call('POST',root+'/offers',{'actingClub':from_club,'playerId':p['id'],'fromClub':to_club,'toClub':from_club,'type':'PERMANENT','fee':'1000.25','expiresAt':after_days(clock,30)},409)
loan_id=loan_done['registration']['activeLoanId']
clock_body=rejected_clock(owner,root,data(owner,'GET',root)['version'])
mark_due(owner,root,'loan',[loan_id])
reg=data(owner,'GET',root+'/players/'+p['id']+'/memberships')['registration']
check('due loan stays active until the user returns it',reg['activeLoanId']==loan_id)
return_loan(owner,root,loan_id,from_club)
reg=data(owner,'GET',root+'/players/'+p['id']+'/memberships')['registration']
check('due loan returns only after explicit manual action',reg['owningClub']==to_club and reg['playingClub']==to_club and reg['activeLoanId'] is None)

# Concurrent attempts at completing the same accepted offer: independent HTTP sessions.
offer=draft(p['id'],to_club,from_club)
offer=command(owner,offer,'submit',from_club)[0]['offer']
offer=command(owner,offer,'accept',to_club)[0]['offer']
offer=command(owner,offer,'contract',from_club,**agreement())[0]['offer']
clients=[]
for _ in range(2):
 c=Client();c.login(users[0][2],'Changed-Test-Password8!');clients.append(c)
body={'actingClub':from_club,'expectedVersion':offer['version'],'idempotencyKey':key()}
with concurrent.futures.ThreadPoolExecutor(2) as pool:
 results=list(pool.map(lambda c:data(c,'POST','/offers/'+offer['id']+'/complete',body),clients))
check('concurrent same-key completion returns same receipt',results[0]==results[1])
transfers=data(owner,'GET',root+'/transfers')['transfers']
check('one transfer per offer under concurrent completion',len([t for t in transfers if t['offerId']==offer['id']])==1)
csrf=owner.csrf;owner.csrf=None
owner.call('POST',root+'/clock',clock_body,403);owner.csrf=csrf
check('missing CSRF blocks writes',True)
stranger.call('POST','/admin/releases',{},403)
rejected_clock(owner,root,data(owner,'GET',root)['version'])
check('simulation clock follows the server and rejects manual changes',data(owner,'GET',root+'/clock')['timeSource']=='SYSTEM')
game_scene=data(owner,'POST','/scenarios',{'workspaceId':u['workspaceId'],'name':'qa game origin '+stamp,'initializationSource':'GAME','initialTime':'2026-07-01T00:00:00Z','confirmInitialMembership':True,'manageAllClubs':True})
game_root='/scenarios/'+game_scene['id']
game_players=owner.call('GET',game_root+'/market?pageSize=100&originType=GAME')
check('unmatched FC initializes independent simulation',game_players['meta']['total']==546 and all(x['originType']=='GAME' for x in game_players['data']))
kepa=data(owner,'GET',game_root+'/market?keyword=Kepa&attributeCode=overallrating&minValue=79&maxValue=79')
check('FC market uses approved source attributes',any(p['subjectRef']=='GAME:FC26:PLAYER:206585' and p['gameAttributes']['overallrating']==79 for p in kepa))
check('missing confirmed REAL attributes never satisfy FC filter',owner.call('GET',root+'/market?attributeCode=overallrating&minValue=90')['meta']['total']==0)
owner.call('GET',game_root+'/market?attributeCode=preferredfoot&minValue=1',expect=422)
check('uninterpreted attributes cannot be numeric filters',True)
unknown=next((x for x in market if x['owningClub'] is None),None)
if unknown:
 fixed=data(owner,'POST',root+'/players/'+unknown['id']+'/initialize',{'clubId':from_club,'expectedVersion':unknown['version'],'confirmSimulationOnly':True,'reason':'qa explicit simulation setting; original ambiguous source remains unchanged'})
 check('ambiguous membership requires explicit audited initialization',fixed['owningClub']==from_club)
after=[data(owner,'GET',q) for q in ('/standings?seasonId=REAL:PL:SEASON:2025-26','/game/players/GAME:FC26:PLAYER:206585/attributes')]
check('REAL and GAME immutable through simulation writes',before==after)
report.update(result='PASS',transferCount=len(transfers),playerId=p['id'],favoriteId=favorite['id'],lineupId=plan['id'],username=users[0][2],clubs=[from_club,to_club],finishedAt=time.strftime('%Y-%m-%dT%H:%M:%S'))
output=ROOT/'audit/integration/simulation-api.json'
output.parent.mkdir(parents=True,exist_ok=True)
output.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'result':'PASS','checks':len(report['checks']),'scenarioId':sid},ensure_ascii=False))

