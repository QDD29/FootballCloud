"""Check active training uniqueness on the isolated local test database only."""
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import uuid
from migrate_training import validate_target
from prepare_training_test import validate_test_grants

ROOT=Path(__file__).resolve().parents[1]

def main():
    dev=json.loads((ROOT/'.local/runtime.json').read_text(encoding='utf-8-sig'))
    test=json.loads((ROOT/'.local/training-test-runtime.json').read_text(encoding='utf-8-sig'))
    validate_target('test',test['schema'],dev['database'],None,None)
    if test.get('host')!='127.0.0.1' or test.get('state')!='database-ready' or int(test['mysqlPort'])!=int(dev['mysqlPort']):
        raise ValueError('Test-only runtime is not ready')
    if not re.fullmatch(r'fc_train_\d{14}',test['dbUser']) or test['dbUser']==dev['dbUser']:
        raise ValueError('Test-only account required')
    temporary=Path(r'Q:\mysql-tmp')
    if not temporary.is_dir(): raise ValueError('E-drive MySQL temp alias unavailable')
    fd,name=tempfile.mkstemp(prefix='training-check-',suffix='.ini',dir=temporary)
    os.close(fd)
    option=Path(name)
    try:
        option.write_text('[client]\nuser="'+test['dbUser']+'"\npassword="'+test['dbPassword']+'"\nhost=127.0.0.1\nport='+str(test['mysqlPort'])+'\n',encoding='ascii')
        command=[str(Path(dev['mysqlHome'])/'bin/mysql.exe'),'--defaults-extra-file='+str(option),'--protocol=TCP','--batch','--skip-column-names','--raw',test['schema']]
        def run(sql):
            return subprocess.run(command,input=sql,encoding='utf-8',stdout=subprocess.PIPE,stderr=subprocess.PIPE)
        probe=run('SELECT DATABASE()')
        if probe.returncode or probe.stdout.strip()!=test['schema']: raise RuntimeError('Connected schema does not match isolated test schema')
        grants=run('SHOW GRANTS FOR CURRENT_USER()')
        if grants.returncode: raise RuntimeError('Cannot verify isolated account privileges')
        validate_test_grants(grants.stdout.splitlines(),test['schema'])
        prefix='training-test-'+uuid.uuid4().hex
        scenario=prefix+'s';player=prefix+'p';club=prefix+'c'
        setup=("INSERT INTO sim_scenario(id,workspaceId,ownerId,name,catalogPublicationId,identityMappingVersion,simulationClock,version) VALUES ('{s}','w','u','test','c','v',0,0);"
               "INSERT INTO sim_club(id,scenarioId,sourceTeamId,name) VALUES ('{c}','{s}','source','test');"
               "INSERT INTO sim_player(id,scenarioId,subjectRef,identityKey,displayName,originType) VALUES ('{p}','{s}','subject','identity','test','GAME');").format(s=scenario,c=club,p=player)
        if run(setup).returncode: raise RuntimeError('Unable to create isolated uniqueness fixture')
        def insert(suffix):
            return ("INSERT INTO sim_training_session(id,scenarioId,lineupId,playerId,clubId,status,activeKey,direction,tier,ruleVersion,previewHash,baselineJson,plannedJson,evidenceJson,startedAt,finishesAt,version) "
                    "VALUES ('{id}','{s}','plan','{p}','{c}','ACTIVE','{s}|{p}','SHOOTING','SHORT','r1','h','{{}}','{{}}','{{}}',0,1,0)").format(id=prefix+suffix,s=scenario,p=player,c=club)
        first=subprocess.Popen(command,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True,encoding='utf-8')
        second=subprocess.Popen(command,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True,encoding='utf-8')
        first.stdin.write(insert('1'));first.stdin.close()
        second.stdin.write(insert('2'));second.stdin.close()
        first.wait(timeout=20);second.wait(timeout=20)
        if sorted([first.returncode,second.returncode]).count(0)!=1: raise RuntimeError('Expected exactly one concurrent training to succeed')
        count=run("SELECT COUNT(*) FROM sim_training_session WHERE scenarioId='"+scenario+"' AND playerId='"+player+"' AND status='ACTIVE'")
        if count.returncode or count.stdout.strip()!='1': raise RuntimeError('Active training uniqueness check failed')
        print('Isolated database concurrency check passed: one active training for one player.')
    finally:
        option.unlink(missing_ok=True)

if __name__=='__main__': main()
