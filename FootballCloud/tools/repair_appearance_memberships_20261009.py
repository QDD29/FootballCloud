"""Preview/backfill source-backed positive-minute season appearances, preserving original relations."""
import argparse,csv,hashlib,json
from pathlib import Path
from datetime import datetime,timezone
import database
from repair_historical_attribution_20261009 import quote,records
ROOT=Path(__file__).resolve().parents[1];OUT=ROOT/'audit/integrity-20261009'
def main():
    parser=argparse.ArgumentParser();parser.add_argument('--apply',action='store_true');args=parser.parse_args()
    proposals=list(csv.DictReader((OUT/'data/catalog-match-appearance-proposals.csv').open(encoding='utf-8-sig')))
    pub=proposals[0]['publicationId']
    sql="SELECT JSON_OBJECT('id',id,'playerId',playerId,'teamId',teamId,'seasonId',seasonId,'associationType',associationType,'packageHash',packageHash,'sourcePath',sourcePath,'logicalRow',logicalRow,'evidenceRef',evidenceRef,'validFrom',validFrom,'validTo',validTo) FROM catalog_membership WHERE publicationId="+quote(pub)+';'
    before={r['id']:r for r in records(sql)}
    observed=records("SELECT JSON_OBJECT('playerId',playerId,'teamId',matchTeamId,'count',COUNT(*)) FROM real_player_match WHERE publicationId="+quote(pub)+" AND minutes>0 AND matchTeamId IS NOT NULL GROUP BY playerId,matchTeamId;")
    assert {(r['playerId'],r['teamId']):r['count'] for r in observed}=={(p['playerId'],p['teamId']):int(p['positiveMinuteAppearances']) for p in proposals}
    plan=[]
    for p in proposals:
        p['membershipId']=pub+'|MEMBER:MATCH_APPEARANCE:'+p['playerId']+':'+p['teamId'].rsplit(':',1)[-1]
        if p['membershipId'] in before:
            old=before[p['membershipId']]
            assert all(old[k]==p[k] for k in ('playerId','teamId','seasonId','associationType','packageHash'))
        else:plan.append(p)
    result={'utc':datetime.now(timezone.utc).isoformat(),'mode':'apply' if args.apply else 'preview','beforeCount':len(before),'planned':len(plan),'expectedAppearancePairs':len(proposals),'changes':plan}
    (OUT/'appearance-membership-preview.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
    if args.apply and plan:
        manifest=json.loads((OUT/'database-backup.json').read_text(encoding='utf-8'))
        assert hashlib.sha256(Path(manifest['dump']).read_bytes()).hexdigest()==manifest['sha256']
        (OUT/'appearance-membership-before.json').write_text(json.dumps(before,ensure_ascii=False,indent=2),encoding='utf-8')
        statements=['START TRANSACTION;']
        for p in plan:
            fields=['id','publicationId','playerId','teamId','seasonId','associationType','packageHash','sourcePath','logicalRow','parserVersion','evidenceRef']
            values=[p['membershipId'],pub,p['playerId'],p['teamId'],p['seasonId'],'MATCH_APPEARANCE',p['packageHash'],p['sourcePath'],p['logicalRow'],'appearance-evidence-v1',p['evidenceRef']]
            assert len(p['membershipId'])<=180 and len(p['evidenceRef'])<=300
            where='publicationId='+quote(pub)+' AND playerId='+quote(p['playerId'])+' AND matchId='+quote(p['firstMatchId'])+' AND matchTeamId='+quote(p['teamId'])+' AND packageHash='+quote(p['packageHash'])+' AND sourcePath='+quote(p['sourcePath'])+' AND logicalRow='+str(int(p['logicalRow']))+' AND minutes>0'
            statements.append('INSERT INTO catalog_membership ('+','.join(fields)+') SELECT '+','.join(quote(v) for v in values)+' FROM real_player_match WHERE '+where+';')
            statements.append("SELECT IF(ROW_COUNT()=1,1,JSON_EXTRACT('APPEARANCE_GUARD_FAILED','$')) AS repair_guard;")
        statements.append('COMMIT;');database.run('\n'.join(statements),database=database.cfg['database'])
        after={r['id']:r for r in records(sql)}
        assert len(after)==len(before)+len(plan)
        assert all(after[k]==v for k,v in before.items()),'Original association changed'
        assert {(r['playerId'],r['teamId']) for r in after.values() if r['associationType']=='MATCH_APPEARANCE'}=={(p['playerId'],p['teamId']) for p in proposals}
        result['afterCount']=len(after);result['verification']='All original associations unchanged; full positive-minute pair set exactly matches published match observations'
        (OUT/'appearance-membership-applied.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps({k:result[k] for k in ['mode','beforeCount','planned','expectedAppearancePairs']}))
if __name__=='__main__':main()
