# 用途：将 JNDI 数据源写入当前项目的 WildFly 私有配置。
from pathlib import Path
import json,re,html,argparse
ROOT=Path(__file__).resolve().parents[1]
VALIDATION='<validation><check-valid-connection-sql>SELECT 1</check-valid-connection-sql><validate-on-match>true</validate-on-match><background-validation>false</background-validation><exception-sorter class-name="org.jboss.jca.adapters.jdbc.extensions.mysql.MySQLExceptionSorter"/></validation>'

def harden_validation(source):
 pattern=r'(<datasource\b[^>]*\bpool-name="FootballDS"[^>]*>)(.*?)(</datasource>)'
 matches=list(re.finditer(pattern,source,re.S))
 if len(matches)!=1:raise ValueError('Expected one FootballDS datasource; no configuration written')
 def replace(m):
  body=re.sub(r'<validation>.*?</validation>','',m.group(2),flags=re.S)
  return m.group(1)+body+VALIDATION+m.group(3)
 return re.sub(pattern,replace,source,flags=re.S)

def main():
 parser=argparse.ArgumentParser();parser.add_argument('--test',action='store_true');args=parser.parse_args()
 c=json.loads((ROOT/'.local/runtime.json').read_text(encoding='utf-8'))
 if args.test:
  test=json.loads((ROOT/'.local/test-runtime.json').read_text(encoding='utf-8'));base=Path(test['wildflyBase']).resolve();expected=(ROOT/'.runtime/wildfly-test').resolve()
  if base!=expected or base==Path(c['wildflyBase']).resolve():raise ValueError('Test base ownership mismatch')
  path=base/'configuration/standalone.xml';source=path.read_text(encoding='utf-8-sig')
  if 'jdbc:mysql://127.0.0.1:13307/'+c['testDatabase']+'?' not in source:raise ValueError('Expected isolated test datasource on 13307; no configuration written')
  updated=harden_validation(source);path.write_text(updated,encoding='utf8');print('Validated isolated test datasource recovery policy.');return
 # Preserve each subsystem's original default namespace. ElementTree-generated prefixes
 # exposed a WildFly 10 namespace serialization bug on management reload.
 source=(Path(c['wildflyHome'])/'standalone/configuration/standalone.xml').read_text(encoding='utf-8-sig')
 source=re.sub(r'<deployments>.*?</deployments>','',source,flags=re.S)
 ds='''<datasource jndi-name="java:/jdbc/FootballDS" pool-name="FootballDS" enabled="true" use-java-context="true">
 <connection-url>jdbc:mysql://127.0.0.1:'''+str(c.get('mysqlPort',3306))+'/'+c['database']+'''?useUnicode=true&amp;characterEncoding=UTF-8&amp;useSSL=false&amp;serverTimezone=UTC&amp;rewriteBatchedStatements=true</connection-url>
 <driver>mysql-connector-java-5.1.49.jar_com.mysql.jdbc.Driver_5_1</driver>
 <transaction-isolation>TRANSACTION_READ_COMMITTED</transaction-isolation>
 <security><user-name>'''+c['dbUser']+'</user-name><password>'+html.escape(c['dbPassword'])+'''</password></security>
 '''+VALIDATION+'''
 </datasource>'''
 source=source.replace('<drivers>',ds+'<drivers>',1)
 source=source.replace('<coordinator-environment/>','<coordinator-environment default-timeout="900"/>')
 if 'default-timeout="900"' not in source:source=source.replace('<subsystem xmlns="urn:jboss:domain:transactions:3.0">','<subsystem xmlns="urn:jboss:domain:transactions:3.0"><coordinator-environment default-timeout="900"/>')
 source=source.replace('${jboss.bind.address:127.0.0.1}','127.0.0.1').replace('${jboss.bind.address.management:127.0.0.1}','127.0.0.1')
 (Path(c['wildflyBase'])/'configuration/standalone.xml').write_text(source,encoding='utf-8')
 print('Wrote project WildFly configuration preserving subsystem namespaces.')

if __name__=='__main__':main()
