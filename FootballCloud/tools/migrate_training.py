"""Safety checks shared by the training migration runner."""
import hashlib
import re
from pathlib import Path


def validate_migration(path, migration_dir):
    path, migration_dir = Path(path).resolve(), Path(migration_dir).resolve()
    if path.parent != migration_dir or not re.fullmatch(r'V\d{3}__[A-Za-z0-9_]+\.sql', path.name) or not path.is_file():
        raise ValueError('Migration must be a reviewed project migration')
    content = path.read_text(encoding='utf-8-sig')
    if re.search(r'\b(?:DROP|TRUNCATE|DELETE)\b', content, re.I):
        raise ValueError('Destructive statements are not permitted')
    return hashlib.sha256(path.read_bytes()).hexdigest()


def migration_decision(recorded, current):
    if recorded is None: return 'apply'
    if recorded != current: raise ValueError('Applied migration checksum changed')
    return 'skip'


def validate_target(target, schema, dev_schema, backup, verification):
    if target == 'test':
        if schema == dev_schema or not re.fullmatch(r'football_training_test_\d{14}', schema):
            raise ValueError('Test target is not isolated')
    elif target == 'development':
        if schema != dev_schema or not backup or not verification:
            raise ValueError('Development requires the correct schema, a verified backup, and test evidence')
        for artifact in (backup, verification):
            p=Path(artifact).resolve()
            if p.drive.upper() != 'E:' or not p.is_file() or p.stat().st_size == 0:
                raise ValueError('Backup and test evidence must be nonempty E-drive files')
    else:
        raise ValueError('Unknown migration target')


def apply_migration(execute, sql_file, migration_dir):
    import time
    path=Path(sql_file).resolve()
    checksum=validate_migration(path,migration_dir)
    recorded=execute("SELECT checksum FROM meta_schema_migration WHERE filename='"+path.name+"'").strip()
    if migration_decision(recorded or None,checksum)=='skip': return 'skipped'
    execute(path.read_text(encoding='utf-8-sig'))
    execute("INSERT INTO meta_schema_migration(filename,checksum,appliedAt) VALUES ('"+path.name+"','"+checksum+"',"+str(int(time.time()*1000))+")")
    return 'applied'


def main():
    import argparse
    import json
    import os
    import subprocess
    import tempfile
    project=Path(__file__).resolve().parents[1]
    parser=argparse.ArgumentParser()
    parser.add_argument('--target',choices=['test','development'],required=True)
    parser.add_argument('--sql-file',required=True,type=Path)
    parser.add_argument('--backup',type=Path)
    parser.add_argument('--verification',type=Path)
    args=parser.parse_args()
    dev=json.loads((project/'.local/runtime.json').read_text(encoding='utf-8-sig'))
    test=json.loads((project/'.local/training-test-runtime.json').read_text(encoding='utf-8-sig'))
    if test.get('host')!='127.0.0.1' or int(test['mysqlPort'])!=int(dev['mysqlPort']):
        raise ValueError('Test runtime metadata is not local')
    if args.target=='test':
        if test.get('state') not in ('database-ready','sources-seeded','server-staged'): raise ValueError('Test runtime is not ready')
        target=test
        validate_target('test',target['schema'],dev['database'],None,None)
        if not re.fullmatch(r'fc_train_[0-9]{14}',target['dbUser']) or target['dbUser']==dev['dbUser']:
            raise ValueError('Test account is not isolated')
    else:
        target={'schema':dev['database'],'dbUser':dev['dbUser'],'dbPassword':dev['dbPassword'],'mysqlPort':dev['mysqlPort']}
        validate_target('development',target['schema'],dev['database'],args.backup,args.verification)
        manifest=json.loads((args.backup.parent/'manifest.json').read_text(encoding='utf-8'))
        if manifest.get('database')!=dev['database'] or Path(manifest.get('dump','')).resolve()!=args.backup.resolve() or manifest.get('bytes')!=args.backup.stat().st_size or manifest.get('sha256')!=hashlib.sha256(args.backup.read_bytes()).hexdigest():
            raise ValueError('Verified backup manifest does not match its E: SQL dump')
        evidence=json.loads(args.verification.read_text(encoding='utf-8'))
        if evidence.get('database')!=test['schema'] or evidence.get('port')!=int(test['tomcatHttpPort']) or not evidence.get('checks') or any(item.get('result')!='PASS' for item in evidence['checks']):
            raise ValueError('Isolated training acceptance evidence is incomplete')
    approved=project/'football-persistence/src/main/resources/db/migration'
    validate_migration(args.sql_file,approved)
    tempdir=Path(r'Q:\mysql-tmp')
    if not tempdir.is_dir(): raise ValueError('Private E-drive MySQL temporary directory is unavailable')
    fd,filename=tempfile.mkstemp(prefix='training-client-',suffix='.ini',dir=tempdir)
    os.close(fd)
    option=Path(filename)
    try:
        option.write_text('[client]\nuser="'+target['dbUser']+'"\npassword="'+target['dbPassword']+'"\nhost=127.0.0.1\nport='+str(target['mysqlPort'])+'\n',encoding='ascii')
        client=str(Path(dev['mysqlHome'])/'bin/mysql.exe')
        def execute(sql):
            cmd=[client,'--defaults-extra-file='+str(option),'--protocol=TCP','--batch','--skip-column-names','--raw',target['schema']]
            result=subprocess.run(cmd,input=sql,encoding='utf-8',stdout=subprocess.PIPE,stderr=subprocess.PIPE)
            if result.returncode: raise RuntimeError('Training migration failed; partial state retained, inspect target schema locally')
            return result.stdout
        if execute('SELECT DATABASE()').strip()!=target['schema']: raise ValueError('Unexpected connected schema')
        result=apply_migration(execute,args.sql_file,approved)
        print('Training '+args.target+' migration '+result+'.')
    finally:
        option.unlink(missing_ok=True)


if __name__=='__main__': main()
