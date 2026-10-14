from pathlib import Path
import json,os,subprocess,datetime
out=Path(__file__).parent
p=Path('D:/云服务工程项目/FootballCloud');cfg=json.loads((p/'.local/runtime.json').read_text(encoding='utf-8'))
queries=["SELECT VERSION() AS server_version, @@port AS port, @@character_set_server AS character_set_server, @@tx_isolation AS transaction_isolation;", "SELECT TABLE_NAME,ENGINE,TABLE_COLLATION FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() ORDER BY TABLE_NAME;", "SELECT COUNT(*) AS tables_total FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE();", "SELECT CONSTRAINT_NAME,TABLE_NAME,REFERENCED_TABLE_NAME FROM information_schema.REFERENTIAL_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE() ORDER BY TABLE_NAME,CONSTRAINT_NAME;"]
env=os.environ.copy();env['MYSQL_PWD']=cfg['dbPassword']
cmd=[str(Path(cfg['mysqlHome'])/'bin/mysql.exe'),'--host=127.0.0.1','--port=3306','--user='+cfg['dbUser'],'--database='+cfg['database'],'--batch','--raw','--default-character-set=utf8mb4']
result=[]
for q in queries:
 r=subprocess.run(cmd,input=q,text=True,encoding='utf-8',capture_output=True,env=env)
 result.append({'sql':q,'exit_code':r.returncode,'stdout':r.stdout,'stderr':r.stderr.replace(cfg['dbPassword'],'[REDACTED]')})
(out/'database-metadata.json').write_text(json.dumps({'observed_at':datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).isoformat(),'read_only':True,'credential_transport':'MYSQL_PWD inherited process environment; no command argument/file/log password','queries':result},ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(result,ensure_ascii=False,indent=2))
