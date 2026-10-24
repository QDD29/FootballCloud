"""Isolated configuration-generation smoke check; does NOT run SQL or start a service."""
import hashlib, json, shutil, subprocess, sys, tempfile
from pathlib import Path
from xml.etree import ElementTree as ET

root=Path(__file__).resolve().parents[1]
cfg=json.loads((root/'.local/runtime.json').read_text(encoding='utf-8'))
tmp=Path(tempfile.mkdtemp(prefix='peer-config-check-',dir=root/'.local')).resolve()
assert tmp.is_relative_to((root/'.local').resolve())
result={}
try:
    project=tmp/'FootballCloud'; (project/'tools').mkdir(parents=True)
    for name in ('configure_peer.py','write_wildfly_config.py'):
        shutil.copy2(root/'tools'/name,project/'tools'/name)
    shutil.copytree(root/'football-persistence/src/main/resources/db/migration',project/'football-persistence/src/main/resources/db/migration')
    for name in ('原始数据/英超现实数据/英超2025-26真实数据.zip','原始数据/FC数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip'):
        f=tmp/name; f.parent.mkdir(parents=True,exist_ok=True); f.write_bytes(b'PATH_CHECK_FIXTURE_ONLY')
    command=[sys.executable,str(project/'tools/configure_peer.py'),'--java',cfg['java'],
             '--maven',cfg['maven'], '--mysql-port',str(cfg.get('mysqlPort',3306)),
             '--wildfly',cfg['wildflyHome'],'--tomcat',cfg['tomcatHome'],'--mysql',cfg['mysqlHome'],
             '--driver',str(Path(cfg['wildflyBase'])/'deployments/mysql-connector-java-5.1.49.jar')]
    first=subprocess.run(command,capture_output=True,text=True,encoding='utf-8')
    assert first.returncode==0, 'Isolated configuration generation failed'
    c=json.loads((project/'.local/runtime.json').read_text(encoding='utf-8'))
    assert c['wildflyBase']==str(project/'.runtime/wildfly')
    assert c['mysqlPort']==cfg.get('mysqlPort',3306)
    for key, relative in (
        ('gameZip','原始数据/FC数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip'),
        ('realZip','原始数据/英超现实数据/英超2025-26真实数据.zip'),
        ('realDirectory','原始数据/英超现实数据/英超2025-26真实数据')):
        assert Path(c[key])==tmp/relative, key
    assert Path(c['gameZip']).is_file() and Path(c['realZip']).is_file()
    assert Path(c['mysqlDefaultsFile']).is_relative_to(project/'.runtime')
    assert 'port='+str(c['mysqlPort']) in Path(c['mysqlDefaultsFile']).read_text(encoding='utf-8')
    ET.parse(project/'.runtime/wildfly/configuration/standalone.xml')
    ET.parse(project/'.runtime/tomcat/conf/server.xml')
    sql=(project/'.local/peer-bootstrap.sql').read_text(encoding='utf-8')
    migrations=sorted((root/'football-persistence/src/main/resources/db/migration').glob('V*.sql'))
    for migration in migrations:
        checksum=hashlib.sha256(migration.read_bytes()).hexdigest()
        assert ('-- '+migration.name+'\n') in sql
        assert ("VALUES ('"+migration.name+"','"+checksum+"',") in sql
    assert sql.count('INSERT INTO meta_schema_migration(')==len(migrations)
    assert 'CREATE TABLE usr_lineup_save' in sql
    assert 'CREATE DATABASE `football_cloud_peer`' in sql and c['dbPassword'] in sql
    digest=hashlib.md5((c['ejbUser']+':ApplicationRealm:'+c['ejbPassword']).encode()).hexdigest()
    assert digest in (project/'.runtime/wildfly/configuration/application-users.properties').read_text(encoding='utf-8')
    before=(project/'.local/runtime.json').read_bytes()
    second=subprocess.run(command,capture_output=True)
    assert second.returncode!=0 and before==(project/'.local/runtime.json').read_bytes()
    result={'configurationGeneration':'PASS','dataPathConfiguration':'PASS','xmlParse':'PASS','migrationsIncluded':len(migrations),
            'migrationChecksumsRecorded':'PASS','lineupSaveSchemaIncluded':True,
            'realmDigest':'PASS','existingConfigurationRefused':'PASS','sqlExecuted':False,
            'servicesStarted':False,'boundary':'Temporary project; data ZIP path fixtures only. Not a fresh-machine end-to-end deployment.'}
finally:
    assert tmp.is_relative_to((root/'.local').resolve()) and tmp.name.startswith('peer-config-check-')
    shutil.rmtree(tmp)
out=root/'.local/qa'; out.mkdir(parents=True,exist_ok=True)
(out/'peer-setup-verification.json').write_text(json.dumps(result,indent=2),encoding='utf-8')
print(json.dumps(result))
