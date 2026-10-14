"""Rotate only this project's development service accounts; never emit their values."""
import hashlib,json,re,secrets
from database import run,ROOT
p=ROOT/'.local/runtime.json';c=json.loads(p.read_text(encoding='utf-8'))
c['dbPassword']=secrets.token_urlsafe(32);c['ejbPassword']=secrets.token_urlsafe(32)
run("ALTER USER '"+c['dbUser']+"'@'127.0.0.1' IDENTIFIED BY '"+c['dbPassword']+"';",admin=True)
p.write_text(json.dumps(c,ensure_ascii=False,indent=2),encoding='utf-8')
digest=hashlib.md5((c['ejbUser']+':ApplicationRealm:'+c['ejbPassword']).encode()).hexdigest()
(ROOT/'.runtime/wildfly/configuration/application-users.properties').write_text(c['ejbUser']+'='+digest+'\n',encoding='utf-8')
p=ROOT/'.local/portal.properties';s=p.read_text(encoding='ascii');s=re.sub(r'(?m)^password=.*$',lambda m:'password='+c['ejbPassword'],s);p.write_text(s,encoding='ascii')
print('Project database and EJB credentials rotated; restart project services to load them.')
