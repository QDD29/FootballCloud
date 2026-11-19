# 用途：读取项目配置，在指定数据库执行初始化、迁移和只读查询。
"""Operate only dedicated project schemas; secrets are loaded locally, never printed."""
import argparse,json,os,re,subprocess,tempfile,hashlib,time
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];cfg=json.loads((ROOT/'.local/runtime.json').read_text(encoding='utf-8'))
LEGACY_SYNC='V017__football_sync.sql'
SYNC_MIGRATION='V019__football_sync.sql'
SYNC_CHECKSUM='433b7af1777288e645304faaa87530af45548ebac95088c59a1e71a92caef77c'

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

def adopt_legacy_sync(database, checksum, has_history):
    tables=run(
        "SELECT TABLE_NAME,ENGINE FROM information_schema.TABLES "
        "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('meta_sync_settings','meta_sync_run') "
        "ORDER BY TABLE_NAME;",database=database).splitlines()[1:]
    recorded=run(
        "SELECT checksum FROM meta_schema_migration WHERE filename='"+LEGACY_SYNC+"';",
        database=database).splitlines()[1:] if has_history else []
    if not recorded and not tables:
        return False
    if recorded!=[SYNC_CHECKSUM] or checksum!=SYNC_CHECKSUM:
        raise RuntimeError('旧同步迁移的文件记录或校验和不符，请先核对备份与实际表结构。')
    if tables!=['meta_sync_run\tInnoDB','meta_sync_settings\tInnoDB']:
        raise RuntimeError('旧同步表不完整，请先核对备份与实际表结构。')

    expected={
        'meta_sync_run':(
            'id:varchar:80:NO status:varchar:24:NO createdBy:varchar:80:YES '
            'releaseId:varchar:80:YES baseReleaseId:varchar:80:YES parentId:varchar:80:YES '
            'sourceHash:varchar:64:YES message:varchar:500:YES payloadJson:longtext:4294967295:YES '
            'sourceJson:longtext:4294967295:YES changesJson:longtext:4294967295:YES '
            'startedAt:bigint:0:NO finishedAt:bigint:0:NO publishAt:bigint:0:NO '
            'completedPlayers:int:0:NO totalPlayers:int:0:NO held:bit:0:NO version:bigint:0:NO'),
        'meta_sync_settings':(
            'id:varchar:20:NO enabled:bit:0:NO autoPublish:bit:0:NO times:varchar:100:NO '
            'timeZone:varchar:60:NO reviewMinutes:int:0:NO nextRunAt:bigint:0:NO '
            'lastCheckedAt:bigint:0:NO lastSuccessAt:bigint:0:NO runningId:varchar:80:YES '
            'overridesJson:longtext:4294967295:YES version:bigint:0:NO')
    }
    for table, definition in expected.items():
        columns=run(
            "SELECT CONCAT(COLUMN_NAME,':',DATA_TYPE,':',"
            "CASE WHEN DATA_TYPE='longtext' THEN CHARACTER_OCTET_LENGTH "
            "ELSE COALESCE(CHARACTER_MAXIMUM_LENGTH,0) END,':',IS_NULLABLE) AS definition "
            "FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='"+table+
            "' ORDER BY ORDINAL_POSITION;",database=database).splitlines()[1:]
        if columns!=definition.split():
            raise RuntimeError('旧同步表列定义不符：'+table)
    indexes=run(
        "SELECT CONCAT(TABLE_NAME,':',INDEX_NAME,':',SEQ_IN_INDEX,':',COLUMN_NAME,':',NON_UNIQUE) "
        "FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() "
        "AND TABLE_NAME IN ('meta_sync_settings','meta_sync_run') "
        "ORDER BY TABLE_NAME,INDEX_NAME,SEQ_IN_INDEX;",database=database).splitlines()[1:]
    if indexes!=['meta_sync_run:ix_sync_due:1:status:1','meta_sync_run:ix_sync_due:2:publishAt:1',
                 'meta_sync_run:ix_sync_started:1:startedAt:1','meta_sync_run:PRIMARY:1:id:0',
                 'meta_sync_settings:PRIMARY:1:id:0']:
        raise RuntimeError('旧同步表索引与迁移定义不符。')
    if run("SELECT COUNT(*) FROM meta_sync_settings WHERE id='football';",
           database=database).splitlines()[1:]!=['1']:
        raise RuntimeError('旧同步设置缺少 football 记录。')
    run("INSERT INTO meta_schema_migration(filename,checksum,appliedAt) "
        "SELECT '"+SYNC_MIGRATION+"',checksum,appliedAt FROM meta_schema_migration "
        "WHERE filename='"+LEGACY_SYNC+"' AND checksum='"+SYNC_CHECKSUM+"';",database=database)
    return True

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
        elif path.name==SYNC_MIGRATION and adopt_legacy_sync(target_database,checksum,history=='1'):
            print('Verified existing synchronization tables and recorded '+path.name)
        else:
            run(sql,database=target_database)
            tracking="CREATE TABLE IF NOT EXISTS meta_schema_migration (filename VARCHAR(180) NOT NULL PRIMARY KEY,checksum VARCHAR(64) NOT NULL,appliedAt BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;"
            run(tracking+"INSERT INTO meta_schema_migration(filename,checksum,appliedAt) VALUES ('"+path.name+"','"+checksum+"',"+str(int(time.time()*1000))+");",database=target_database)
            print('Applied and recorded '+path.name)
    if args.action=='query':
        if not args.query or not re.match(r'^\s*(SELECT|SHOW)\b',args.query,re.I):raise RuntimeError('Only read queries accepted')
        print(run(args.query,database=target_database))
