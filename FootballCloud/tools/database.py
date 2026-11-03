"""Operate only dedicated project schemas; secrets are loaded locally, never printed."""
import argparse,json,os,re,subprocess,tempfile,hashlib,time
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];cfg=json.loads((ROOT/'.local/runtime.json').read_text(encoding='utf-8'))
def mysql_port():
    value=cfg.get('mysqlPort',3306)
    if isinstance(value,bool) or not re.fullmatch(r'\d+',str(value)) or not 1<=int(value)<=65535:
        raise RuntimeError('mysqlPort must be an integer between 1 and 65535')
    return int(value)
def option_value(value):
    return '"'+str(value).replace('\\','\\\\').replace('"','\\"').replace('\n','\\n').replace('\r','\\r')+'"'
def run(sql,admin=False,database=None):
    temporary=None
    if admin:
        defaults=ROOT/'.local/mysql-admin.ini'
        if not defaults.is_file():raise RuntimeError('Private administrator client configuration is missing: .local/mysql-admin.ini')
    else:
        # MySQL 5.7 on Windows cannot reliably read option files under a non-ASCII TEMP path.
        fd,path=tempfile.mkstemp(prefix='mysql-client-',suffix='.ini',dir=ROOT/'.local')
        os.close(fd);temporary=Path(path);defaults=temporary
    try:
        port=mysql_port()
        if not admin:defaults.write_text('[client]\nuser='+option_value(cfg['dbUser'])+'\npassword='+option_value(cfg['dbPassword'])+'\nhost=127.0.0.1\nport='+str(port)+'\ndefault-character-set=utf8mb4\n',encoding='utf-8')
        cmd=[str(Path(cfg['mysqlHome'])/'bin/mysql.exe'),'--defaults-extra-file='+str(defaults),'--protocol=TCP','--host=127.0.0.1','--port='+str(port),'--batch','--raw']
        if database:cmd.append(database)
        result=subprocess.run(cmd,input=sql,encoding='utf-8',capture_output=True)
        if result.returncode:
            error=result.stderr.replace(cfg.get('dbPassword','\0'),'[REDACTED]')
            if admin:
                for line in defaults.read_text(encoding='utf-8-sig').splitlines():
                    if line.strip().lower().startswith('password='):
                        error=error.replace(line.split('=',1)[1].strip().strip('"'),'[REDACTED]')
            error=re.sub(r"(?i)(IDENTIFIED\s+BY\s+)'[^']*'",r"\1'[REDACTED]'",error)
            raise RuntimeError('MySQL operation failed (exit '+str(result.returncode)+'): '+error.strip())
        return result.stdout
    finally:
        if temporary is not None:temporary.unlink(missing_ok=True)
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('action',choices=['health','init','migrate','query']);p.add_argument('--sql-file');p.add_argument('--query');p.add_argument('--target',choices=['development','test'],default='development');args=p.parse_args()
    target_database=cfg['testDatabase'] if args.target=='test' else cfg['database']
    if args.action=='health':print(run('SELECT VERSION(), @@port, @@character_set_server;'))
    if args.action=='init':
        existing=run("SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME IN ('"+cfg['database']+"','"+cfg['testDatabase']+"');",admin=True)
        if cfg['database'] in existing or cfg['testDatabase'] in existing:raise RuntimeError('Project schema already exists; refusing reinitialization')
        user_exists=run("SELECT COUNT(*) AS total FROM mysql.user WHERE User='"+cfg['dbUser']+"';",admin=True).splitlines()[-1]
        if user_exists!='0':raise RuntimeError('App account already exists; refusing credential replacement')
        sql=''.join('CREATE DATABASE `'+name+'` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;\n' for name in [cfg['database'],cfg['testDatabase']])
        sql+="CREATE USER '"+cfg['dbUser']+"'@'127.0.0.1' IDENTIFIED BY '"+cfg['dbPassword']+"';\n"
        for name in [cfg['database'],cfg['testDatabase']]:sql+="GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,INDEX,REFERENCES ON `"+name+"`.* TO '"+cfg['dbUser']+"'@'127.0.0.1';\n"
        run(sql,admin=True);print('Created dedicated development/test schemas and scoped application account.')
    if args.action=='migrate':
        if not args.sql_file:raise RuntimeError('--sql-file required')
        path=Path(args.sql_file).resolve();approved=(ROOT/'football-persistence/src/main/resources/db/migration').resolve()
        if approved not in path.parents:raise RuntimeError('Migration must be a reviewed project migration')
        sql=path.read_text(encoding='utf-8')
        if re.search(r'\b(DROP|TRUNCATE|DELETE)\b',sql,re.I):raise RuntimeError('Destructive migration needs explicit approval')
        if not re.fullmatch(r'V\d{3}__[a-zA-Z0-9_]+\.sql',path.name):raise RuntimeError('Migration filename is invalid')
        checksum=hashlib.sha256(path.read_bytes()).hexdigest()
        history=run("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='meta_schema_migration';",database=target_database).splitlines()[-1]
        previous=None
        if history=='1':
            recorded=run("SELECT checksum FROM meta_schema_migration WHERE filename='"+path.name+"';",database=target_database).splitlines()
            if len(recorded)>1:previous=recorded[-1]
        if previous is not None:
            if previous!=checksum:raise RuntimeError('Applied migration checksum changed: '+path.name)
            print('Already applied (checksum verified): '+path.name)
        else:
            run(sql,database=target_database)
            tracking="CREATE TABLE IF NOT EXISTS meta_schema_migration (filename VARCHAR(180) NOT NULL PRIMARY KEY,checksum VARCHAR(64) NOT NULL,appliedAt BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;"
            run(tracking+"INSERT INTO meta_schema_migration(filename,checksum,appliedAt) VALUES ('"+path.name+"','"+checksum+"',"+str(int(time.time()*1000))+");",database=target_database)
            print('Applied and recorded '+path.name)
    if args.action=='query':
        if not args.query or not re.match(r'^\s*(SELECT|SHOW)\b',args.query,re.I):raise RuntimeError('Only read queries accepted')
        print(run(args.query,database=target_database))
