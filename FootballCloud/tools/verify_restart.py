"""Prepare/check live persistence and dependency outage; restart is a separate controlled script."""
import argparse,json,time,uuid,hashlib
from http_client import ROOT
from verification_runtime import TestClient as Client, after_days, agreement, mark_due, rejected_clock, return_loan, server_time
p=argparse.ArgumentParser();p.add_argument('phase',choices=['prepare','outage','check']);args=p.parse_args()
path=ROOT/'audit/integration/service-restart.json'
def digest(value):return hashlib.sha256(json.dumps(value,sort_keys=True,ensure_ascii=False).encode()).hexdigest()
def d(c,m,p,b=None):return c.call(m,p,b)['data']
def key():return str(uuid.uuid4())
def snapshot(c,root):
 state={p:d(c,'GET',p) for p in ['/me/favorites','/me/lineups',root,root+'/clock',root+'/transfers']}
 for path in (root,root+'/clock'):
  for name in ('simulationClock','currentTime','currentDate','localTime'):
   state[path].pop(name,None)
 return state
if args.phase=='prepare':
 sim=json.loads((ROOT/'audit/integration/simulation-api.json').read_text(encoding='utf-8'));c=Client();c.login(sim['username'],'Changed-Test-Password8!');root='/scenarios/'+sim['scenarioId']
 player_id=sim['playerId'];reg=d(c,'GET',root+'/players/'+player_id+'/memberships')['registration']
 src=reg['owningClub'];dst=next(club for club in sim['clubs'] if club!=src)
 clock=server_time(c,root)
 offer=d(c,'POST',root+'/offers',{'actingClub':dst,'fromClub':src,'toClub':dst,'playerId':player_id,'type':'LOAN','fee':'0.00','expiresAt':after_days(clock,10),'loanEndAt':after_days(clock,20)})
 for action,club in [('submit',dst),('accept',src),('contract',dst),('complete',dst)]:
  body={'actingClub':club,'expectedVersion':offer['version'],'idempotencyKey':key()}
  if action=='contract': body.update(agreement())
  commandPath='/offers/'+offer['id']+'/'+action;response=d(c,'POST',commandPath,body);offer=response['offer']
 state=snapshot(c,root)
 assert len(state[root+'/clock']['activeLoans'])>=1
 loanId=response['registration']['activeLoanId'];transferId=next(l['transferId'] for l in state[root+'/clock']['activeLoans'] if l['id']==loanId)
 report={'preparedAt':time.strftime('%Y-%m-%dT%H:%M:%S'),'username':sim['username'],'root':root,'snapshot':state,'digest':digest(state),'commandPath':commandPath,'commandBody':body,'commandResponse':response,'playerId':player_id,'loanId':loanId,'transferId':transferId,'borrowerClub':dst,'checks':[]}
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
 rejected_clock(c,root,d(c,'GET',root)['version'])
 mark_due(c,root,'loan',[report['loanId']])
 membership=d(c,'GET',root+'/players/'+report['playerId']+'/memberships')
 assert membership['registration']['activeLoanId']==report['loanId'],'到期后应等待手动归还'
 return_loan(c,root,report['loanId'],report['borrowerClub'])
 membership=d(c,'GET',root+'/players/'+report['playerId']+'/memberships');assert membership['registration']['activeLoanId'] is None
 returns=[h for h in membership['history'] if h['reason']=='LOAN_RETURN' and h['transferRef']==report['transferId']]
 assert len(returns)==1,'Due loan did not return exactly once'
 report['checks'].append({'name':'due loan remains active until manual return and its receipt replays exactly once','result':'PASS'});report['result']='PASS';report['finishedAt']=time.strftime('%Y-%m-%dT%H:%M:%S')
path.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'phase':args.phase,'result':report.get('result','RECORDED'),'checks':len(report['checks'])}))
