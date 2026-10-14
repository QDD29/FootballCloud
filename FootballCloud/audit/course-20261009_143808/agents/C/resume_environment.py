from pathlib import Path
import json,xml.etree.ElementTree as ET,zipfile,re,datetime
o=Path(__file__).parent;p=Path('D:/云服务工程项目/FootballCloud');base=o.parents[1];src=base/'source';t=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).isoformat()
def save(n,x):(o/n).write_text(json.dumps(x,ensure_ascii=False,indent=2),encoding='utf-8')
def lines(path,needle):
 return [i for i,s in enumerate(path.read_text(encoding='utf-8-sig').splitlines(),1) if needle in s]
def ev(i,path,needle,claim,boundary=''):
 return {'evidence_id':i,'path':str(path.resolve()),'line_numbers':lines(path,needle),'locator':needle,'claim':claim,'boundary':boundary}
cfg=p/'.runtime/wildfly/configuration/standalone.xml';root=ET.parse(cfg).getroot();d=[]
for e in root.iter():
 if e.tag.split('}')[-1]=='datasource' and e.attrib.get('pool-name')=='FootballDS':
  white={'connection-url','driver','transaction-isolation'};rec={'attributes':dict(e.attrib),'source_path':str(cfg),'lines':{}}
  for x in e:
   n=x.tag.split('}')[-1]
   if n in white:
    v=x.text or '';v=re.sub(r'(?i)((?:password|user|username|token|secret)=)[^&\s]+',r'\1[REDACTED]',v);rec[n]=v;rec['lines'][n]=lines(cfg,'<'+n+'>')
   if n=='security':rec['credential_configuration_present']=True
   if n=='validation':rec['validation']={y.tag.split('}')[-1]:y.text for y in x if y.tag.split('}')[-1] in {'check-valid-connection-sql','background-validation'}}
  d.append(rec)
save('resumed-datasource-whitelist.json',{'observed_at':t,'scope':'configured file only; no live management query; no credentials or raw security block emitted','datasources':d})
wf=Path('C:/Users/19148/Desktop/云服务器/runtime/wildfly-10.0.0.Final/modules/system/layers/base');tc=Path('C:/Users/19148/Desktop/云服务器/runtime/apache-tomcat-9.0.24/lib');arts=[]
files=[tc/'servlet-api.jar',tc/'jsp-api.jar']
for rel in ['javax/persistence/api/main','javax/transaction/api/main','javax/ejb/api/main','javax/servlet/api/main']:
 files.extend((wf/rel).glob('*.jar'))
for f in files:
 z=zipfile.ZipFile(f);m=z.read('META-INF/MANIFEST.MF').decode(errors='replace');m=re.sub(r'\r?\n ', '',m);fields={}
 for line in m.splitlines():
  if ':' in line:
   k,v=line.split(':',1)
   if k in ['Specification-Title','Specification-Version','Implementation-Title','Implementation-Version','Bundle-Version']:fields[k]=v.strip()
 arts.append({'path':str(f),'fields':fields})
save('runtime-api-manifests.json',{'observed_at':t,'boundary':'installed container artifacts; not live API usage','artifacts':arts})
catalog=[
ev('C-EV-001',p/'pom.xml','<maven.compiler.source>','Java source/target1.8'),
ev('C-EV-002',p/'pom.xml','<artifactId>javaee-api','Java EE API7.0 provided'),
ev('C-EV-003',p/'pom.xml','<ejbVersion>','EJB plugin target3.2'),
ev('C-EV-004',p/'football-portal/pom.xml','<packaging>war','portal WAR, contracts + javax API + WildFly10 EJB client'),
ev('C-EV-005',p/'football-persistence/pom.xml','<packaging>ejb','persistence EJB module'),
ev('C-EV-006',p/'football-services/pom.xml','<packaging>ejb','business EJB module'),
ev('C-EV-007',p/'football-paas/pom.xml','<version>7</version>','EAR schema7 and two EJB modules'),
ev('C-EV-008',p/'football-portal/src/main/webapp/WEB-INF/web.xml','<web-app','web descriptor3.1; index.html welcome'),
ev('C-EV-009',p/'football-portal/src/main/java/cloud/football/portal/ApiServlet.java','@WebServlet','real Servlet mapping/api/v1/*'),
ev('C-EV-010',p/'football-persistence/src/main/resources/META-INF/persistence.xml','transaction-type="JTA"','JPA descriptor2.1; JTA FootballPU; JNDI datasource; validate only'),
ev('C-EV-011',p/'football-persistence/src/main/java/cloud/football/persistence/real/RealRepository.java','@PersistenceContext','FootballPU entity manager injection'),
ev('C-EV-012',p/'football-services/src/main/java/cloud/football/service/FootballFacade.java','@TransactionAttribute','Facade NOT_SUPPORTED; do not claim facade wraps entire transaction'),
ev('C-EV-013',p/'football-services/src/main/java/cloud/football/service/simulation/TransferServiceBean.java','@Stateless','business EJB container managed default; behavioral coverage assigned B'),
ev('C-EV-014',p/'football-persistence/src/main/java/cloud/football/persistence/provenance/PublicationRepository.java','TransactionAttributeType.REQUIRES_NEW','publication/recovery explicit transaction boundaries'),
ev('C-EV-015',cfg,'<datasource jndi-name="java:/jdbc/FootballDS"','datasource enabled JNDI binding; credential block intentionally excluded'),
ev('C-EV-016',cfg,'<driver>mysql-connector-java','driver configuration5.1.49'),
ev('C-EV-017',cfg,'<transaction-isolation>','configured READ_COMMITTED; not live query'),
ev('C-EV-018',o/'ide-servers.xml','id="Tomcat v9.0 Server at localhost"','IDE Tomcat9 runtime configuration'),
ev('C-EV-019',o/'ide-servers.xml','id="WildFly v10.x at localhost"','IDE WildFly10 runtime configuration'),
ev('C-EV-020',o/'ide-jdk.prefs','PREF_VM_XML','IDE default Java8u112'),
ev('C-EV-021',o/'ide-maven.prefs','defaultRuntime','IDE embedded Maven'),
ev('C-EV-022',o/'versions-command-output.txt','Apache Maven','14:xx installed version output; not build result'),
ev('C-EV-023',o/'process-snapshot.json','"Name"','14:xx process snapshot only','superseded by resumed current-state snapshot; retain historical date'),
ev('C-EV-024',o/'deployment-hashes.json','"equal": true','14:xx deployed package equals existing target','new-source build hash comparison assigned B'),
ev('C-EV-025',o/'packaging-inspection.json','"assets"','14:xx source/WAR/exploded three-resource equality'),
ev('C-EV-026',o/'delivery-zip-inspection.json','"comparisons"','old delivery ZIP hash content differences'),
ev('C-EV-027',o/'database-metadata.json','"stdout"','14:xx MySQL metadata SELECT results','not current resumed database connection'),
ev('C-EV-028',o/'software-registry.json','DisplayVersion','PowerDesigner installation16.5.3982; model excluded'),
ev('C-EV-029',o/'java-environment.json','UserJavaHome','global Java variable metadata'),
ev('C-EV-030',o/'resumed-process-ports-20261009_173651.json','"observed_at"','17:36:52+08 current matching processes/ports empty','no service start performed'),
ev('C-EV-031',o/'resumed-datasource-whitelist.json','"datasources"','resumed read-only datasource whitelist without secrets'),
ev('C-EV-032',o/'runtime-api-manifests.json','"artifacts"','installed Servlet/JSP/JPA/JTA/EJB manifests'),
]
save('evidence-index.json',{'observed_at':t,'excluded':'USER_SCOPE_EXCLUSIONS.json; no excluded content listed here','evidence':catalog})
# Source requirement IDs are A candidates, not silently final curriculum interpretations.
rows=json.loads((o/'stack-findings.json').read_text(encoding='utf-8'));mapids={'C-STACK-01':['REQ-STACK-001'],'C-STACK-02':['REQ-LAB-020'],'C-STACK-03':['REQ-STACK-007'],'C-STACK-04':['REQ-STACK-002'],'C-STACK-05':['REQ-STACK-003'],'C-STACK-06':['REQ-STACK-005'],'C-STACK-07':['REQ-STACK-004','REQ-LAB-011','REQ-LAB-014'],'C-STACK-08':['REQ-LAB-023','REQ-LAB-026'],'C-STACK-09':['REQ-STACK-008'],'C-STACK-10':['REQ-ARCH-002','REQ-ARCH-003'],'C-DEPLOY-01':[],'C-DELIVERY-01':[],'C-DATABASE-01':[]}
for r in rows:
 if r['observation_id'] not in mapids:continue
 r['requirement_ids']=mapids[r['observation_id']];r['observed_period']='2026-10-09 14:xx +08:00 (before stop)'
 fixed=[]
 for e in r['evidence']:
  suffix=re.search(r':\d+$',e);path=e[:suffix.start()] if suffix else e
  fixed.append(str((o/path).resolve())+(suffix.group(0) if suffix else ''))
 r['evidence']=fixed
 if r['observation_id']=='C-STACK-03':r.update(status='A 符合',topic='Maven CLI安装版本子项',gap='IDE实操/报告截图另列D，不因用户排除判缺项',minimum_remediation='',verification='版本证据完成；当前源码构建由B',teacher_question='')
 if r['observation_id']=='C-STACK-09':r.update(status='A 符合',topic='PowerDesigner安装版本子项',gap='打开/模型/截图另列D用户排除，不因排除判部分符合',minimum_remediation='',verification='安装文件和注册表证据完成')
 if r['observation_id']=='C-STACK-10':r.update(topic='JDBC/数据源配置与既存加载子项',status='D 未验证',gap='配置和14:xx加载子项充分，但整体JNDI/JPA真实业务判定交主Agent/B；17:36没有当前服务进程')
 if r['observation_id']=='C-STACK-08':r.update(source='S1 p43,p42/116；S4 原s7；S2 §4.1,4.2',gap=r['gap']+'；原工程/AI选做指定操作与通用大作业要求适用范围需区分')
rows=[r for r in rows if r['observation_id']!='C-RUN-RESUMED-01']
rows.append({'observation_id':'C-RUN-RESUMED-01','requirement_ids':['REQ-STACK-002','REQ-STACK-003'],'topic':'恢复后的当前服务可用性','source':'本轮只读运行验证','quote':'明确区分本轮时点和历史运行','status':'D 未验证','severity':'重要项','observed_period':'2026-10-09T17:36:52.9331288+08:00','current':'指定进程筛选为空，3306/8080/8088/9990无监听；主Agent17:34–17:35 GET ConnectionRefused10061','evidence_ids':['C-EV-030'],'evidence':[str(o/'resumed-process-ports-20261009_173651.json')],'gap':'不能以14:xx运行成功声称恢复时点当前服务可用','minimum_remediation':'审计不启动服务；保留不可用时点，待允许环境恢复后只读重查','verification':'在明确运行的环境重查端口、GET及requestId链','teacher_question':''})
save('stack-findings.json',rows)
save('resumed-scope-check.json',{'observed_at':t,'excluded_content_read':False,'source_modified':False,'config_modified':False,'formal_database_modified':False,'services_started_or_stopped':False,'new_build_class_comparison':'assigned B, C does not duplicate','evidence_index_rows':len(catalog),'mapped_candidate_requirements':mapids})
print('Updated safe configuration, API manifest, evidence catalog and findings; no excluded artifacts read.')
