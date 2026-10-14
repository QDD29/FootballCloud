"""Consistent read-only backup before evidence-based data corrections. No restore performed."""
import hashlib,json,os,re,subprocess,tempfile
from datetime import datetime
from pathlib import Path
from database import cfg,run,ROOT
schema=cfg['database']
if not re.fullmatch(r'[a-zA-Z0-9_]+',schema):raise ValueError('Invalid database name')
engine=run("SELECT TABLE_NAME,ENGINE FROM information_schema.TABLES WHERE TABLE_SCHEMA='"+schema+"' AND TABLE_TYPE='BASE TABLE';")
if any(line.split('\t')[-1]!='InnoDB' for line in engine.strip().splitlines()[1:]):raise RuntimeError('Nontransactional tables require a different consistency strategy')
folder=ROOT/'.runtime/backups'/('20261009-integrity-db-'+datetime.now().strftime('%H%M%S'));folder.mkdir(parents=True,exist_ok=False)
dump=folder/(schema+'.sql')
fd,filename=tempfile.mkstemp(prefix='fc-integrity-client-',suffix='.ini')
try:
    os.close(fd)
    Path(filename).write_text('[client]\nuser='+cfg['dbUser']+'\npassword="'+cfg['dbPassword']+'"\nhost=127.0.0.1\nport=3306\ndefault-character-set=utf8mb4\n',encoding='utf-8')
    command=[str(Path(cfg['mysqlHome'])/'bin/mysqldump.exe'),'--defaults-extra-file='+filename,'--single-transaction','--quick','--skip-lock-tables','--no-tablespaces','--hex-blob','--skip-comments',schema]
    with dump.open('wb') as output:result=subprocess.run(command,stdout=output,stderr=subprocess.PIPE)
    if result.returncode:raise RuntimeError(result.stderr.decode('utf-8',errors='replace').replace(cfg['dbPassword'],'[REDACTED]')[:500])
finally:Path(filename).unlink(missing_ok=True)
counts=run('SELECT (SELECT COUNT(*) FROM real_player_match) AS playerMatch,(SELECT COUNT(*) FROM real_match) AS matches;',database=schema)
metadata={'created':datetime.now().isoformat(),'database':schema,'dump':str(dump),'bytes':dump.stat().st_size,'sha256':hashlib.sha256(dump.read_bytes()).hexdigest(),'engineCheck':engine,'counts':counts,'method':'mysqldump --single-transaction; all base tables InnoDB; no schema/data mutation'}
(folder/'manifest.json').write_text(json.dumps(metadata,ensure_ascii=False,indent=2),encoding='utf-8')
(ROOT/'audit/integrity-20261009/database-backup.json').write_text(json.dumps(metadata,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({k:metadata[k] for k in ['database','dump','bytes','sha256','counts']},ensure_ascii=True))
