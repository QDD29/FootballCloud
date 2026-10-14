"""Concurrency, stale-state and transaction rollback in the dedicated acceptance database only."""
import concurrent.futures,json,os,time,uuid
from http_client import Client,ROOT
from database import run
assert ':8098/' in os.environ.get('FOOTBALL_API_BASE_URL',''),'Run only against the isolated acceptance instance'
DB='football_cloud_acceptance_20260925'
checks=[]
def ok(name,value=True):assert value,name;checks.append({'name':name,'result':'PASS'})
def d(c,m,p,b=None,expected=200):return c.call(m,p,b,expected).get('data')
def key():return str(uuid.uuid4())
c=Client();u=c.login();ws=d(c,'GET','/me')['workspaceId']
s=d(c,'POST','/scenarios',{'name':'qa edge '+key(),'workspaceId':ws,'initialTime':'2026-07-01T00:00:00Z','confirmInitialMembership':True,'manageAllClubs':True});root='/scenarios/'+s['id']
players=d(c,'GET',root+'/market?pageSize=100');player=next(p for p in players if p['owningClub']);src=player['owningClub'];clubs=d(c,'GET',root+'/clubs');targets=[x['id'] for x in clubs if x['id']!=src][:2]
def draft(dst,playerId=player['id'],source=src):return d(c,'POST',root+'/offers',{'actingClub':dst,'playerId':playerId,'fromClub':source,'toClub':dst,'type':'PERMANENT','fee':'0.00','expiresAt':'2026-07-10T00:00:00Z'})
def cmd(client,offer,action,acting,expected=200,**more):
 body={'actingClub':acting,'expectedVersion':offer['version'],'idempotencyKey':key()};body.update(more)
 return client.call('POST','/offers/'+offer['id']+'/'+action,body,expected)
a=draft(targets[0]);b=draft(targets[1]);cmd(c,a,'complete',targets[0],409)
ok('draft cannot complete')
a=cmd(c,a,'submit',targets[0])['data']['offer'];b=cmd(c,b,'submit',targets[1])['data']['offer']
clients=[Client(),Client()]
for client in clients:client.login()
def accept(pair):
 client,offer=pair
 try:return cmd(client,offer,'accept',src)['data']['offer']
 except AssertionError as exc:
  assert 'got 409' in str(exc) and 'PLAYER_RESERVED' in str(exc),str(exc)
  return None
with concurrent.futures.ThreadPoolExecutor(2) as pool:results=list(pool.map(accept,zip(clients,[a,b])))
ok('competing offers can reserve at most once',sum(x is not None for x in results)==1)
winner=next(x for x in results if x);loser=b if winner['id']==a['id'] else a
clock=d(c,'GET',root)
d(c,'POST',root+'/clock',{'expectedVersion':clock['version'],'idempotencyKey':key(),'newTime':'2026-07-11T00:00:00Z'})
reg=d(c,'GET',root+'/players/'+player['id']+'/memberships')['registration'];ok('expiry releases accepted reservation',reg['reservedOfferId'] is None)
for offer in (a,b):ok('expired offer stays terminal '+offer['id'],d(c,'GET','/offers/'+offer['id'])['status']=='EXPIRED')
cmd(c,d(c,'GET','/offers/'+winner['id']),'complete',winner['toClub'],409)
ok('expired offer cannot revive')
# Distinct accepted offer: violate existing UNIQUE(offerId) at flush to force a real transaction rollback.
p2=next(p for p in players if p['owningClub'] and p['id']!=player['id']);dst=next(x['id'] for x in clubs if x['id']!=p2['owningClub'])
body={'actingClub':dst,'playerId':p2['id'],'fromClub':p2['owningClub'],'toClub':dst,'type':'PERMANENT','fee':'42.25','expiresAt':'2026-08-10T00:00:00Z'}
offer=d(c,'POST',root+'/offers',body);offer=cmd(c,offer,'submit',dst)['data']['offer'];offer=cmd(c,offer,'accept',p2['owningClub'])['data']['offer']
fields=[key(),offer['id'],s['id'],p2['id'],p2['owningClub'],dst]
assert all("'" not in v for v in fields)
sql="INSERT INTO sim_transfer (id,offerId,scenarioId,playerId,fromClub,toClub,type,fee,currency,completedAt,recordedAt) VALUES ('qa-fault-"+"','".join(fields)+"','PERMANENT',42.25,'GBP',0,0);"
run(sql,database=DB)
before=[d(c,'GET','/offers/'+offer['id']),d(c,'GET',root+'/players/'+p2['id']+'/memberships')]
cmd(c,offer,'complete',dst,503)
after=[d(c,'GET','/offers/'+offer['id']),d(c,'GET',root+'/players/'+p2['id']+'/memberships')]
ok('database uniqueness failure rolls back offer, membership and registration atomically',before==after)
report={'result':'PASS','finishedAt':time.strftime('%Y-%m-%dT%H:%M:%S'),'database':DB,'scenarioId':s['id'],'faultFixture':'qa-fault-'+fields[0],'checks':checks}
(ROOT/'audit/integration/transfer-edges.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8');print(json.dumps({'result':'PASS','checks':len(checks)}))
