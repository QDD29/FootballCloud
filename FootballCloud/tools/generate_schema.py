from pathlib import Path
import os,subprocess,json
ROOT=Path(__file__).resolve().parents[1];cfg=json.loads((ROOT/'.local/runtime.json').read_text(encoding='utf-8'))
api=Path(os.environ['TEMP'])/'footballcloud-m2/javax/javaee-api/7.0/javaee-api-7.0.jar'
classes=[]
for p in (ROOT/'football-persistence/src/main/java').rglob('*.java'):
 if '@Entity' in p.read_text(encoding='utf-8'):classes.append('.'.join(p.relative_to(ROOT/'football-persistence/src/main/java').with_suffix('').parts))
classes.sort();tmp=ROOT/'.local/schema-tool';tmp.mkdir(exist_ok=True)
classpath=os.pathsep.join([str(api),str(ROOT/'football-persistence/target/classes'),str(tmp)])
subprocess.run([str(Path(cfg['java'])/'bin/javac.exe'),'-encoding','UTF-8','-cp',classpath,'-d',str(tmp),str(ROOT/'tools/SchemaExport.java')],check=True)
sql=subprocess.run([str(Path(cfg['java'])/'bin/java.exe'),'-cp',classpath,'SchemaExport']+classes,capture_output=True,text=True,encoding='utf-8',check=True).stdout
path=ROOT/'football-persistence/src/main/resources/db/migration/V001__initial.sql';path.parent.mkdir(parents=True,exist_ok=True)
if path.exists():raise RuntimeError('V001 already generated; schema changes need next migration')
path.write_text(sql,encoding='utf-8')
xml='''<?xml version="1.0" encoding="UTF-8"?>
<persistence xmlns="http://xmlns.jcp.org/xml/ns/persistence" version="2.1"><persistence-unit name="FootballPU" transaction-type="JTA"><jta-data-source>java:/jdbc/FootballDS</jta-data-source>'''+''.join('<class>'+c+'</class>' for c in classes)+'''<exclude-unlisted-classes>true</exclude-unlisted-classes><validation-mode>NONE</validation-mode><properties><property name="hibernate.dialect" value="org.hibernate.dialect.MySQL5InnoDBDialect"/><property name="hibernate.hbm2ddl.auto" value="validate"/><property name="hibernate.jdbc.batch_size" value="100"/><property name="hibernate.order_inserts" value="true"/><property name="hibernate.show_sql" value="false"/></properties></persistence-unit></persistence>'''
p=ROOT/'football-persistence/src/main/resources/META-INF/persistence.xml';p.parent.mkdir(parents=True,exist_ok=True);p.write_text(xml,encoding='utf-8')
print('Generated V001 and FootballPU for '+str(len(classes))+' entity classes; not yet applied.')
# Java .properties InputStream is ISO-8859-1, so escape non-ASCII paths.
def prop(v):return ''.join('\\u%04x'%ord(c) if ord(c)>127 else '\\\\' if c=='\\' else c for c in v)
(ROOT/'.local/portal.properties').write_text('provider.url=http-remoting://127.0.0.1:8080\nusername='+cfg['ejbUser']+'\npassword='+cfg['ejbPassword']+'\nuploads='+prop(cfg['uploads'])+'\n',encoding='ascii')
