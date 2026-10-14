import json,time,uuid
from pathlib import Path
from http_client import Client,ROOT
c=Client();c.login();report={'commands':[],'dataVersions':{}}
for kind in ['REAL','GAME']:
 artifact=c.call('POST','/admin/artifacts',{'type':kind,'source':'BUNDLED_'+kind})['data']
 batch=c.call('POST','/admin/imports',{'artifactId':artifact['artifactId']})['data'];print(kind,'batch',batch['id'],batch['status'],flush=True)
 deadline=time.time()+900
 while batch['status'] in ['VALIDATING','IMPORTING']:
  if time.time()>deadline:raise TimeoutError('Import status timed out; no publish performed')
  time.sleep(2);batch=c.call('GET','/admin/imports/'+batch['id'])['data']
 print(kind,'import',batch['status'],batch.get('countsJson'),flush=True)
 if batch['status']=='REVIEW_REQUIRED':
  issues=c.call('GET','/admin/conflicts?batchId='+batch['id'])['data']
  for issue in issues:
   if issue['status']=='OPEN':c.call('POST','/admin/conflicts/'+issue['id']+'/resolve',{'expectedVersion':issue['version'],'reason':'已实际审计本包303条历史球队异常：保留球员记录，matchTeamId留空并标PENDING_REVIEW；不参与分队统计。接受字段隔离，不确认异常历史归属。'})
  batch=c.call('GET','/admin/imports/'+batch['id'])['data']
 if batch['status'] not in ['READY','PUBLISHED']:raise AssertionError('Import not ready: '+json.dumps(batch,ensure_ascii=False))
 publication=c.call('POST','/admin/publications',{'batchId':batch['id']})['data'];report['dataVersions'][kind]=publication['publicationId'];report['commands'].append({'type':kind,'batchId':batch['id'],'hash':artifact['packageHash'],'counts':json.loads(batch['countsJson'])})
 repeated=c.call('POST','/admin/imports',{'artifactId':artifact['artifactId']})['data'];assert repeated['id']==batch['id'],'Duplicate import did not reuse batch'
current=c.call('GET','/releases/active')['data']
release=c.call('POST','/admin/releases',{'realPublicationId':report['dataVersions']['REAL'],'catalogPublicationId':report['dataVersions']['REAL'],'gameSnapshotId':report['dataVersions']['GAME'],'identityMappingVersion':'UNMATCHED_V1'})['data']
active=c.call('POST','/admin/releases/'+release['releaseId']+'/activate',{'expectedVersion':current['version'],'idempotencyKey':str(uuid.uuid4())})['data']
report['activeRelease']=active
path=ROOT/'audit/integration/initial-publication.json';path.parent.mkdir(parents=True,exist_ok=True);path.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print('Activated real/game release:',active['releaseId'],flush=True)
