"""Create project-only runtime configuration; never replace existing lab deployments."""
import json,os,secrets,shutil,re
from pathlib import Path
from xml.etree import ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
LAB=Path('C:/Users/19148/Desktop/云服务器')
LOCAL=ROOT/'.local'; LOCAL.mkdir(exist_ok=True)
RUN=ROOT/'.runtime';RUN.mkdir(exist_ok=True)
java=LAB/'runtime/jdk8u504-b01';wf=LAB/'runtime/wildfly-10.0.0.Final';tc=LAB/'runtime/apache-tomcat-9.0.24'
mysql=Path(os.environ['TEMP'])/'cloudlab-runtime/mysql-5.7.44-winx64'
for p in [java/'bin/java.exe',wf/'jboss-modules.jar',tc/'bin/bootstrap.jar',mysql/'bin/mysqld.exe']:
 if not p.exists():raise RuntimeError('Missing runtime '+str(p))
config_path=LOCAL/'runtime.json'
if config_path.exists():raise RuntimeError('Runtime already configured; do not overwrite secrets')
for d in ['wildfly/configuration','wildfly/deployments','wildfly/log','wildfly/data','wildfly/tmp','tomcat/conf','tomcat/logs','tomcat/temp','tomcat/work','tomcat/webapps','uploads','staging']:(RUN/d).mkdir(parents=True,exist_ok=True)
for file in (wf/'standalone/configuration').iterdir():
 if file.is_file() and file.suffix in ['.xml','.properties']:shutil.copy2(file,RUN/'wildfly/configuration'/file.name)
for file in (tc/'conf').iterdir():
 if file.is_file():shutil.copy2(file,RUN/'tomcat/conf'/file.name)
admin_password=secrets.token_urlsafe(24);app_password=secrets.token_urlsafe(32);ejb_password=secrets.token_urlsafe(32)
(LOCAL/'admin-password.txt').write_text(admin_password,encoding='utf-8')
config={'java':str(java),'wildflyHome':str(wf),'tomcatHome':str(tc),'mysqlHome':str(mysql),'wildflyBase':str(RUN/'wildfly'),'tomcatBase':str(RUN/'tomcat'),'database':'football_cloud_dev_20260925','testDatabase':'football_cloud_test_20260925','dbUser':'football_app','dbPassword':app_password,'ejbUser':'football_portal','ejbPassword':ejb_password,'adminPasswordFile':str(LOCAL/'admin-password.txt'),'uploads':str(RUN/'uploads'),'staging':str(RUN/'staging'),'realDirectory':str(ROOT.parent/'足球云数据/英超2025-26真实数据'),'realZip':str(ROOT.parent/'足球云数据/英超2025-26真实数据.zip'),'gameZip':str(ROOT.parent/'球员球队联赛资源数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip')}
config_path.write_text(json.dumps(config,ensure_ascii=False,indent=2),encoding='utf-8')
# Dedicated application-realm identity, hashed in the exact WildFly legacy realm format.
import hashlib
digest=hashlib.md5((config['ejbUser']+':ApplicationRealm:'+ejb_password).encode()).hexdigest()
(RUN/'wildfly/configuration/application-users.properties').write_text(config['ejbUser']+'='+digest+'\n',encoding='utf-8')
(RUN/'wildfly/configuration/application-roles.properties').write_text(config['ejbUser']+'=portal\n',encoding='utf-8')
# Preserve default XML namespaces for WildFly 10 compatibility.
import runpy
runpy.run_path(str(ROOT/'tools/write_wildfly_config.py'))
# Tomcat project base contains only this application, HTTP loopback, no AJP.
(RUN/'tomcat/conf/server.xml').write_text('''<?xml version="1.0" encoding="UTF-8"?>
<Server port="-1"><Service name="FootballCloud"><Connector address="127.0.0.1" port="8088" protocol="HTTP/1.1" connectionTimeout="20000" URIEncoding="UTF-8" maxPostSize="83886080"/><Engine name="FootballCloud" defaultHost="localhost"><Host name="localhost" appBase="webapps" unpackWARs="true" autoDeploy="true"/></Engine></Service></Server>''',encoding='utf-8')
def prop(v):return ''.join('\\u%04x'%ord(ch) if ord(ch)>127 else ch.replace('\\','\\\\') for ch in v)
(LOCAL/'portal.properties').write_text('provider.url=http-remoting://127.0.0.1:8080\nusername='+config['ejbUser']+'\npassword='+config['ejbPassword']+'\nuploads='+prop(config['uploads'])+'\n',encoding='ascii')
print('Project runtime configuration created; secret values not printed.')
