from pathlib import Path
import json,secrets
from database import run,ROOT
p=ROOT/'.local/runtime.json';cfg=json.loads(p.read_text(encoding='utf-8'));new_password=secrets.token_urlsafe(32)
run("ALTER USER '"+cfg['dbUser']+"'@'127.0.0.1' IDENTIFIED BY '"+new_password+"';",admin=True)
cfg['dbPassword']=new_password;p.write_text(json.dumps(cfg,ensure_ascii=False,indent=2),encoding='utf-8')
commands='/subsystem=datasources/data-source=FootballDS:write-attribute(name=driver-name,value="mysql-connector-java-5.1.49.jar_com.mysql.jdbc.Driver_5_1")\n'
commands+='/subsystem=datasources/data-source=FootballDS:write-attribute(name=password,value="'+new_password+'")\n:reload\n'
(ROOT/'.local/repair-datasource.cli').write_text(commands,encoding='utf-8')
print('Created local datasource correction; credentials rotated and not printed.')
