"""Operate only dedicated project schemas; secrets are loaded locally, never printed."""
import argparse,json,os,re,subprocess,tempfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];cfg=json.loads((ROOT/'.local/runtime.json').read_text(encoding='utf-8'))
def run(sql,admin=False,database=None):
    user=cfg['dbUser'];password=cfg['dbPassword']
    if admin:
        source=(Path(cfg['mysqlHome'])/'mysql-init.sql').read_text(encoding='utf-8-sig')
        match=re.search(r"(?:ALTER|CREATE)\s+USER(?:\s+IF\s+NOT\s+EXISTS)?\s+'root'@'127\.0\.0\.1'\s+IDENTIFIED\s+BY\s+'([^']+)'",source,re.I)
        if not match:raise RuntimeError('No local bootstrap credential configuration matched; user input required')
        user='root';password=match.group(1)
    fd,path=tempfile.mkstemp(prefix='footballcloud-mysql-',suffix='.ini')
    try:
        os.close(fd);Path(path).write_text('[client]\nuser='+user+'\npassword="'+password+'"\nhost=127.0.0.1\nport=3306\ndefault-character-set=utf8mb4\n',encoding='utf-8')
        cmd=[str(Path(cfg['mysqlHome'])/'bin/mysql.exe'),'--defaults-extra-file='+path,'--batch','--raw']
        if database:cmd.append(database)
        result=subprocess.run(cmd,input=sql,encoding='utf-8',capture_output=True)
        if result.returncode:raise RuntimeError('MySQL operation failed: '+result.stderr.replace(password,'[REDACTED]'))
        return result.stdout
    finally:Path(path).unlink(missing_ok=True)
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('action',choices=['health','init','migrate','query']);p.add_argument('--sql-file');p.add_argument('--query');args=p.parse_args()
    if args.action=='health':print(run('SELECT VERSION(), @@port, @@character_set_server;',admin=True))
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
        run(sql,database=cfg['database']);print('Applied '+path.name)
    if args.action=='query':
        if not args.query or not re.match(r'^\s*(SELECT|SHOW)\b',args.query,re.I):raise RuntimeError('Only read queries accepted')
        print(run(args.query,database=cfg['database']))
