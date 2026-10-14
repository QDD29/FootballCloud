"""Prepare/check live persistence and dependency outage; restart is a separate controlled script."""
import argparse,json,time,uuid,hashlib,datetime
from http_client import Client,ROOT
p=argparse.ArgumentParser();p.add_argument('phase',choices=['prepare','outage','check']);args=p.parse_args()
path=ROOT/'audit/integration/service-restart.json'
def digest(value):return hashlib.sha256(json.dumps(value,sort_keys=True,ensure_ascii=False).encode()).hexdigest()
def d(c,m,p,b=None):return c.call(m,p,b)['data']
def key():return str(uuid.uuid4())
def snapshot(c,root):return {p:d(c,'GET',p) for p in ['/me/favorites','/me/lineups',root,root+'/clock',root+'/transfers']}
if args.phase=='prepare':
 sim=json.loads((ROOT/'audit/integration/simulation-api.json').read_text(encoding='utf-8'));c=Client();c.login(sim['username'],'Changed-Test-Password8!');root='/scenarios/'+sim['scenarioId']
 players=d(c,'GET',root+'/market?pageSize=100');player=next(x for x in players if x['owningClub'] and not x['activeLoanId'] and not x['reservedOfferId']);clubs=d(c,'GET',root+'/clubs');src=player['owningClub'];dst=next(x['id'] for x in clubs if x['id']!=src)
 clock=datetime.datetime.fromisoformat(d(c,'GET',root)['simulationClock'].replace('Z','+00:00'))
 iso=lambda days:(clock+datetime.timedelta(days=days)).isoformat().replace('+00:00','Z')
 offer=d(c,'POST',root+'/offers',{'actingClub':dst,'fromClub':src,'toClub':dst,'playerId':player['id'],'type':'LOAN','fee':'0.00','expiresAt':iso(10),'loanEndAt':iso(20)})
 for action,club in [('submit',dst),('accept',src),('complete',dst)]:
  body={'actingClub':club,'expectedVersion':offer['version'],'idempotencyKey':key()};commandPath='/offers/'+offer['id']+'/'+action;response=d(c,'POST',commandPath,body);offer=response['offer']
 state=snapshot(c,root)
 assert len(state[root+'/clock']['activeLoans'])>=1
 loanId=response['registration']['activeLoanId'];transferId=next(l['transferId'] for l in state[root+'/clock']['activeLoans'] if l['id']==loanId)
 report={'preparedAt':time.strftime('%Y-%m-%dT%H:%M:%S'),'username':sim['username'],'root':root,'snapshot':state,'digest':digest(state),'commandPath':commandPath,'commandBody':body,'commandResponse':response,'playerId':player['id'],'loanId':loanId,'transferId':transferId,'returnTime':iso(21),'checks':[]}
elif args.phase=='outage':
 report=json.loads(path.read_text(encoding='utf-8'));start=time.monotonic();response=Client().call('GET','/health',expect=503)
 assert response['error']['code']=='SERVICE_UNAVAILABLE' and response['meta']['requestId']
 report['checks'].append({'name':'WildFly stopped returns explicit 503, no fallback','result':'PASS','requestId':response['meta']['requestId'],'elapsedSeconds':round(time.monotonic()-start,2)})
else:
 report=json.loads(path.read_text(encoding='utf-8'));c=Client();c.login(report['username'],'Changed-Test-Password8!');root=report['root'];state=snapshot(c,root)
 assert digest(state)==report['digest'],'Persistent state changed across restart'
 assert d(c,'POST',report['commandPath'],report['commandBody'])==report['commandResponse'],'Receipt not restored'
 report['checks'].append({'name':'favorites, lineups, scenario clock, transfers and active loan survive restart','result':'PASS'})
 report['checks'].append({'name':'pre-restart completion key returns original receipt','result':'PASS'})
 scene=d(c,'GET',root);body={'expectedVersion':scene['version'],'idempotencyKey':key(),'newTime':report['returnTime']}
 first=d(c,'POST',root+'/clock',body);second=d(c,'POST',root+'/clock',body);assert first==second
 membership=d(c,'GET',root+'/players/'+report['playerId']+'/memberships');assert membership['registration']['activeLoanId'] is None
 returns=[h for h in membership['history'] if h['reason']=='LOAN_RETURN' and h['transferRef']==report['transferId']]
 assert len(returns)==1,'Due loan did not return exactly once'
 report['checks'].append({'name':'loan due return executes exactly once after restart','result':'PASS'});report['result']='PASS';report['finishedAt']=time.strftime('%Y-%m-%dT%H:%M:%S')
path.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'phase':args.phase,'result':report.get('result','RECORDED'),'checks':len(report['checks'])}))
