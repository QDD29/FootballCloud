"""Preview/apply scoped, guarded historical team corrections; raw observations stay intact."""
import argparse,csv,hashlib,json
from datetime import datetime,timezone
from pathlib import Path
import database
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'audit/integrity-20261009'
def quote(value):
    if value is None or value=='':return 'NULL'
    return "'"+str(value).replace('\\','\\\\').replace("'","''")+"'"
def records(sql):
    return [json.loads(line) for line in database.run(sql,database=database.cfg['database']).splitlines()[1:]]
def main():
    parser=argparse.ArgumentParser();parser.add_argument('--apply',action='store_true')
    parser.add_argument('--proposals',default='data/historical-attribution-repair-proposals.csv')
    parser.add_argument('--batch',default='historical-repair');args=parser.parse_args()
    assert args.batch.replace('-','').isalnum()
    manifest=json.loads((OUT/'database-backup.json').read_text(encoding='utf-8'))
    proposal_path=(OUT/args.proposals).resolve();assert OUT.resolve() in proposal_path.parents
    proposals=list(csv.DictReader(proposal_path.open(encoding='utf-8-sig')))
    approved=[p for p in proposals if p['status'] in ('OFFICIAL_TRANSFER_WINDOW_CONFIRMED','ZERO_MINUTE_OBSOLETE_FIXTURE_OBSERVATION','OFFICIAL_MATCH_SQUAD_NOT_LISTED')]
    pub=approved[0]['publicationId']
    sql="SELECT JSON_OBJECT('id',id,'publicationId',publicationId,'playerId',playerId,'matchId',matchId,'sourceGroupingTeamId',sourceGroupingTeamId,'matchTeamId',matchTeamId,'quality',attributionQuality,'packageHash',packageHash,'rawHash',SHA2(rawJson,256),'minutes',minutes,'goals',goals,'ownGoals',ownGoals,'assists',fplAssists) FROM real_player_match WHERE publicationId="+quote(pub)+';'
    current={r['id']:r for r in records(sql)}
    plan=[];already=[]
    for p in approved:
        r=current[p['rowId']]; target=p['expectedMatchTeamId'] or None
        assert r['sourceGroupingTeamId']==p['sourceGroupingTeamId']
        assert [r['minutes'],r['goals'],r['assists']]==[int(p[k]) for k in ['minutes','goals','assists']]
        assert not target or target in (p['homeTeamId'],p['awayTeamId'])
        quality=p['proposedAttributionQuality']
        if r['matchTeamId']==target and r['quality']==quality:already.append(r['id']);continue
        assert r['matchTeamId']==(p['actualMatchTeamId'] or None) and r['quality']==p['actualAttributionQuality'],r['id']
        plan.append(dict(before=r,after=dict(matchTeamId=target,quality=quality),evidence=p))
    fixtures=records("SELECT JSON_OBJECT('id',publicId,'home',homeTeamId,'away',awayTeamId,'homeGoals',homeGoals,'awayGoals',awayGoals) FROM real_match WHERE publicationId="+quote(pub)+';')
    projected={k:dict(v) for k,v in current.items()}
    for item in plan:projected[item['before']['id']].update(item['after'])
    sides={f['id']:{f['home']:0,f['away']:0} for f in fixtures}
    for r in projected.values():
        if r['matchTeamId']:
            score=sides[r['matchId']];team=r['matchTeamId'];other=next(t for t in score if t!=team)
            score[team]+=r['goals'] or 0;score[other]+=r['ownGoals'] or 0
        else:assert not r['goals'] and not r['ownGoals'],'Unassigned scoring row'
    failures=[f for f in fixtures if sides[f['id']]!={f['home']:f['homeGoals'],f['away']:f['awayGoals']}]
    assert not failures,failures
    result=dict(time=datetime.now(timezone.utc).isoformat(),mode='apply' if args.apply else 'preview',publicationId=pub,totalRows=len(current),planned=len(plan),alreadyApplied=len(already),projectedFixtureSideGoalChecks=len(fixtures),deferred=[p for p in proposals if p not in approved],changes=plan)
    (OUT/(args.batch+'-preview.json')).write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
    if args.apply and plan:
        backup=Path(manifest['dump'])
        if not backup.is_file():
            candidates=list((ROOT/'.runtime/backups/20261009-integrity-db-095005').glob('*.sql'))
            assert len(candidates)==1;backup=candidates[0]
        assert hashlib.sha256(backup.read_bytes()).hexdigest()==manifest['sha256'],'Backup integrity failed'
        statements=['START TRANSACTION;']
        for item in plan:
            r=item['before'];a=item['after']
            predicate='id='+quote(r['id'])+' AND publicationId='+quote(pub)+' AND packageHash='+quote(r['packageHash'])+' AND sourceGroupingTeamId='+quote(r['sourceGroupingTeamId'])+' AND matchTeamId <=> '+quote(r['matchTeamId'])+' AND attributionQuality='+quote(r['quality'])+' AND SHA2(rawJson,256)='+quote(r['rawHash'])
            statements.append('UPDATE real_player_match SET matchTeamId='+quote(a['matchTeamId'])+',attributionQuality='+quote(a['quality'])+' WHERE '+predicate+';')
            # Invalid JSON aborts the batch/connection on a failed assertion, rolling back all DML.
            statements.append("SELECT IF(ROW_COUNT()=1,1,JSON_EXTRACT('REPAIR_GUARD_FAILED','$')) AS repair_guard;")
        statements.extend(['COMMIT;','SELECT COUNT(*) AS rowsAfter FROM real_player_match WHERE publicationId='+quote(pub)+';'])
        database.run('\n'.join(statements),database=database.cfg['database'])
        after={r['id']:r for r in records(sql)}
        assert len(after)==len(current)
        for ident,before in current.items():
            expected=next((p['after'] for p in plan if p['before']['id']==ident),None)
            actual=after[ident]
            assert actual['rawHash']==before['rawHash'] and actual['sourceGroupingTeamId']==before['sourceGroupingTeamId']
            assert [actual[k] for k in ('minutes','goals','assists')]==[before[k] for k in ('minutes','goals','assists')]
            if expected:assert actual['matchTeamId']==expected['matchTeamId'] and actual['quality']==expected['quality']
            else:assert actual==before
        result['verification']='All rows preserved; only planned attribution fields changed; all raw hashes and metrics unchanged'
        (OUT/(args.batch+'-applied.json')).write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps({k:result[k] for k in ['mode','totalRows','planned','alreadyApplied']}))
if __name__=='__main__':main()
