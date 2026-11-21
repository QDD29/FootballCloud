"""Concurrency, stale-state and transaction rollback in the dedicated acceptance database only."""
import concurrent.futures,json,time,uuid
from http_client import ROOT
from verification_runtime import (TestClient as Client, after_days, agreement, fixture_sql, mark_due,
                                  prepare_trade_club, rejected_clock, runtime, server_time)
_,DB=runtime()
checks=[]
def ok(name,value=True):assert value,name;checks.append({'name':name,'result':'PASS'})
def d(c,m,p,b=None,expected=200):return c.call(m,p,b,expected).get('data')
def key():return str(uuid.uuid4())
c=Client();u=c.login();ws=d(c,'GET','/me')['workspaceId']
s=d(c,'POST','/scenarios',{'name':'qa edge '+key(),'workspaceId':ws,'initialTime':'2026-07-01T00:00:00Z','confirmInitialMembership':True,'manageAllClubs':True});root='/scenarios/'+s['id']
clock=server_time(c,root)
players=d(c,'GET',root+'/market?pageSize=100');player=next(p for p in players if p['owningClub']);src=player['owningClub'];clubs=d(c,'GET',root+'/clubs');targets=[x['id'] for x in clubs if x['id']!=src][:2]
def draft(dst,playerId=player['id'],source=src):return d(c,'POST',root+'/offers',{'actingClub':dst,'playerId':playerId,'fromClub':source,'toClub':dst,'type':'PERMANENT','fee':'42.25','expiresAt':after_days(clock,10)})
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
winner=cmd(c,winner,'contract',winner['toClub'],**agreement())['data']['offer']
rejected_clock(c,root,d(c,'GET',root)['version'])
mark_due(c,root,'offer',[a['id'],b['id']])
membership=root+'/players/'+player['id']+'/memberships'
reg=d(c,'GET',membership)['registration']
ok('elapsed time does not silently release a reserved player',reg['reservedOfferId']==winner['id'])
expired=cmd(c,winner,'complete',winner['toClub'],409)
ok('expired accepted offer cannot settle',expired['error']['code']=='TRANSFER_STATE_CONFLICT' and '到期' in expired['error']['message'])
cancelled=cmd(c,winner,'cancel',winner['toClub'],reason='QA cancel expired offer')['data']['offer']
ok('manual cancellation releases the accepted reservation',d(c,'GET',membership)['registration']['reservedOfferId'] is None)
expired=cmd(c,loser,'accept',src,409)
ok('expired competing offer cannot revive',expired['error']['code']=='TRANSFER_STATE_CONFLICT' and '到期' in expired['error']['message'])
ok('cancelled offer stays terminal',d(c,'GET','/offers/'+cancelled['id'])['status']=='CANCELLED')
# Distinct accepted offer: violate existing UNIQUE(offerId) at flush to force a real transaction rollback.
p2=next(p for p in players if p['owningClub'] and p['id']!=player['id']);dst=next(x['id'] for x in clubs if x['id']!=p2['owningClub'])
for club in (dst,p2['owningClub']):
 prepare_trade_club(c,root,club,ws)
offer=draft(dst,p2['id'],p2['owningClub'])
offer=cmd(c,offer,'submit',dst)['data']['offer']
offer=cmd(c,offer,'accept',p2['owningClub'])['data']['offer']
offer=cmd(c,offer,'contract',dst,**agreement())['data']['offer']
fields=[key(),offer['id'],s['id'],p2['id'],p2['owningClub'],dst]
assert all("'" not in v for v in fields)
sql="INSERT INTO sim_transfer (id,offerId,scenarioId,playerId,fromClub,toClub,type,fee,currency,completedAt,recordedAt) VALUES ('qa-fault-"+"','".join(fields)+"','PERMANENT',42.25,'GBP',0,0);"
fixture_sql(sql)
before=[d(c,'GET','/offers/'+offer['id']),d(c,'GET',root+'/players/'+p2['id']+'/memberships')]
cmd(c,offer,'complete',dst,503)
after=[d(c,'GET','/offers/'+offer['id']),d(c,'GET',root+'/players/'+p2['id']+'/memberships')]
ok('database uniqueness failure rolls back offer, membership and registration atomically',before==after)
report={'result':'PASS','finishedAt':time.strftime('%Y-%m-%dT%H:%M:%S'),'database':DB,'scenarioId':s['id'],'faultFixture':'qa-fault-'+fields[0],'checks':checks}
output=ROOT/'audit/integration/transfer-edges.json'
output.parent.mkdir(parents=True,exist_ok=True)
output.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'result':'PASS','checks':len(checks)}))
