# 用途：为新环境生成私有运行配置、数据源与空库迁移文件。
"""Generate a NEW teammate's private configuration. Never starts services or executes SQL."""
import argparse
import hashlib
import json
import re
import secrets
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

def main():
    p = argparse.ArgumentParser(description=__doc__)
    for name in ('java', 'maven', 'wildfly', 'tomcat', 'mysql', 'driver'):
        p.add_argument('--'+name, required=True, type=Path)
    p.add_argument('--database', default='football_cloud_peer')
    p.add_argument('--db-user', default='football_peer')
    p.add_argument('--mysql-port', type=int, default=3306)
    p.add_argument('--check-only', action='store_true')
    a = p.parse_args()
    if not 1024 <= a.mysql_port <= 65535:
        p.error('mysql-port must be between 1024 and 65535')
    for name in ('database', 'db_user'):
        if not re.fullmatch(r'[a-z][a-z0-9_]{0,39}', getattr(a, name)):
            p.error(name+' must contain lowercase ASCII letters, numbers and underscores')
    if len(a.db_user) > 28:
        p.error('db-user too long for the verified MySQL version')
    paths = {'java':a.java, 'maven':a.maven, 'wildflyHome':a.wildfly,
             'tomcatHome':a.tomcat, 'mysqlHome':a.mysql}
    paths = {k:v.resolve() for k,v in paths.items()}
    required = [a.java/'bin/java.exe', a.maven/'bin/mvn.cmd', a.wildfly/'jboss-modules.jar',
                a.wildfly/'standalone/configuration/standalone.xml', a.tomcat/'bin/bootstrap.jar',
                a.tomcat/'conf/web.xml', a.mysql/'bin/mysql.exe', a.mysql/'bin/mysqld.exe',
                a.driver,
                ROOT.parent/'原始数据/英超现实数据/英超2025-26真实数据.zip',
                ROOT.parent/'原始数据/FC数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip']
    missing = [str(f) for f in required if not f.is_file()]
    if missing: p.error('Missing required files:\n'+'\n'.join(missing))
    if a.driver.name != 'mysql-connector-java-5.1.49.jar':
        p.error('Use mysql-connector-java-5.1.49.jar; datasource driver name is version-specific')
    source = (a.wildfly/'standalone/configuration/standalone.xml').read_text(encoding='utf-8-sig')
    if '<drivers>' not in source or 'FootballDS' in source or 'football-paas' in source:
        p.error('Use a clean WildFly vendor configuration, not an existing project configuration')
    migration_dir = ROOT/'football-persistence/src/main/resources/db/migration'
    migrations = sorted(migration_dir.glob('V*.sql'))
    if (not migrations or
        any(not re.fullmatch(r'V\d{3}__[a-zA-Z0-9_]+\.sql', f.name) for f in migrations) or
        [int(f.name[1:4]) for f in migrations] != list(range(1, len(migrations)+1))):
        p.error('The complete, consecutively numbered migration chain is required')
    if a.check_only:
        print('Input paths and clean WildFly configuration checked. No files written; versions/ports still require verification.')
        return
    local, runtime = ROOT/'.local', ROOT/'.runtime'
    if local.exists() or runtime.exists():
        p.error('.local or .runtime already exists. Refusing to overwrite; inspect existing configuration instead.')
    local.mkdir()
    for d in ('wildfly/configuration','wildfly/deployments','wildfly/log','wildfly/data','wildfly/tmp',
              'tomcat/conf','tomcat/logs','tomcat/temp','tomcat/work','tomcat/webapps','uploads','staging',
              'mysql/data','mysql/logs'):
        (runtime/d).mkdir(parents=True, exist_ok=True)
    for f in (a.wildfly/'standalone/configuration').iterdir():
        if f.is_file() and f.suffix in ('.xml','.properties'):
            shutil.copy2(f, runtime/'wildfly/configuration'/f.name)
    for f in (a.tomcat/'conf').iterdir():
        if f.is_file(): shutil.copy2(f, runtime/'tomcat/conf'/f.name)
    cfg = {k:str(v) for k,v in paths.items()}
    cfg.update(database=a.database, testDatabase=a.database+'_test', dbUser=a.db_user,
               mysqlPort=a.mysql_port, mysqlDefaultsFile=str(runtime/'mysql/my.ini'),
               mysqlDataDirectory=str(runtime/'mysql/data'),
               mavenRepository=str(ROOT/'.m2'), python=sys.executable,
               dbPassword=secrets.token_hex(24), ejbUser='football_portal', ejbPassword=secrets.token_hex(24),
               wildflyBase=str(runtime/'wildfly'), tomcatBase=str(runtime/'tomcat'),
               adminPasswordFile=str(local/'admin-password.txt'), uploads=str(runtime/'uploads'),
               staging=str(runtime/'staging'), realDirectory=str(ROOT.parent/'原始数据/英超现实数据/英超2025-26真实数据'),
               realZip=str(ROOT.parent/'原始数据/英超现实数据/英超2025-26真实数据.zip'),
               gameZip=str(ROOT.parent/'原始数据/FC数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip'))
    (local/'runtime.json').write_text(json.dumps(cfg,ensure_ascii=False,indent=2),encoding='utf-8')
    (local/'admin-password.txt').write_text(secrets.token_urlsafe(24),encoding='utf-8')
    (runtime/'mysql/my.ini').write_text(
        '[mysqld]\nbasedir='+a.mysql.resolve().as_posix()+
        '\ndatadir='+(runtime/'mysql/data').as_posix()+
        '\nport='+str(a.mysql_port)+'\nbind-address=127.0.0.1\n'
        'character-set-server=utf8mb4\ncollation-server=utf8mb4_unicode_ci\n'
        'default-storage-engine=InnoDB\nexplicit_defaults_for_timestamp=ON\nmax_allowed_packet=64M\n'
        'log-error='+(runtime/'mysql/logs/mysql-error.log').as_posix()+
        '\n[client]\nhost=127.0.0.1\nport='+str(a.mysql_port)+
        '\ndefault-character-set=utf8mb4\n',encoding='utf-8')
    digest = hashlib.md5((cfg['ejbUser']+':ApplicationRealm:'+cfg['ejbPassword']).encode()).hexdigest()
    (runtime/'wildfly/configuration/application-users.properties').write_text(cfg['ejbUser']+'='+digest+'\n',encoding='ascii')
    (runtime/'wildfly/configuration/application-roles.properties').write_text(cfg['ejbUser']+'=portal\n',encoding='ascii')
    subprocess.run([sys.executable, str(ROOT/'tools/write_wildfly_config.py')], check=True)
    (runtime/'tomcat/conf/server.xml').write_text('''<?xml version="1.0" encoding="UTF-8"?>
<Server port="-1"><Service name="FootballCloud"><Connector address="127.0.0.1" port="8088" protocol="HTTP/1.1" connectionTimeout="20000" URIEncoding="UTF-8" maxPostSize="83886080"/><Engine name="FootballCloud" defaultHost="localhost"><Host name="localhost" appBase="webapps" unpackWARs="true" autoDeploy="true"/></Engine></Service></Server>''',encoding='utf-8')
    def prop(v):
        return ''.join('\\u%04x'%ord(ch) if ord(ch)>127 else ch.replace('\\','\\\\') for ch in v)
    (local/'portal.properties').write_text('provider.url=http-remoting://127.0.0.1:8080\nusername='+cfg['ejbUser']+'\npassword='+cfg['ejbPassword']+'\nuploads='+prop(cfg['uploads'])+'\n',encoding='ascii')
    shutil.copy2(a.driver, runtime/'wildfly/deployments'/a.driver.name)
    (runtime/'wildfly/deployments'/(a.driver.name+'.dodeploy')).write_text('',encoding='ascii')
    # Plain CREATE (no IF NOT EXISTS), no DROP/ALTER USER and no automatic execution.
    sql = '-- NEW EMPTY PROJECT DATABASE ONLY. Execute manually WITHOUT --force.\n'
    sql += 'CREATE DATABASE `'+cfg['database']+'` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;\n'
    sql += "CREATE USER '"+cfg['dbUser']+"'@'127.0.0.1' IDENTIFIED BY '"+cfg['dbPassword']+"';\n"
    sql += "GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,INDEX,REFERENCES ON `"+cfg['database']+"`.* TO '"+cfg['dbUser']+"'@'127.0.0.1';\n"
    sql += 'USE `'+cfg['database']+'`;\n'
    sql += ('CREATE TABLE IF NOT EXISTS meta_schema_migration ('
            'filename VARCHAR(180) NOT NULL PRIMARY KEY,checksum VARCHAR(64) NOT NULL,'
            'appliedAt BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 '
            'COLLATE=utf8mb4_unicode_ci;\n')
    for migration in migrations:
        checksum = hashlib.sha256(migration.read_bytes()).hexdigest()
        sql += '\n-- '+migration.name+'\n'+migration.read_text(encoding='utf-8-sig')+'\n'
        sql += ("INSERT INTO meta_schema_migration(filename,checksum,appliedAt) VALUES ('"+
                migration.name+"','"+checksum+"',UNIX_TIMESTAMP()*1000);\n")
    (local/'peer-bootstrap.sql').write_text(sql,encoding='utf-8')
    print('New private config and SQL created. No database SQL executed; no services started. Never share .local or .runtime.')

if __name__ == '__main__':
    main()
