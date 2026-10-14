from pathlib import Path
import json,datetime,re
o=Path(__file__).parent;p=o.parents[3];course=o.parents[1];t=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).isoformat()
def get(n):return json.loads((o/n).read_text(encoding='utf-8-sig'))
def save(n,x):(o/n).write_text(json.dumps(x,ensure_ascii=False,indent=2),encoding='utf-8')
index=get('evidence-index.json');ev=index['evidence']
for eid,file,needle,claim in [('C-EV-033','restarted-process-ports-20261009_175152.json','"observed_at"','17:51:53 current process/ports present after user started services'),('C-EV-034','restarted-datasource-test.txt','"result"','DS enabled true and pool test true; live readonly management check'),('C-EV-035','restarted-wildfly-log.txt','17:40:','new startup and current DS/driver/EAR binding'),('C-EV-036','read-datasource.cli','/subsystem','exact two read-only CLI operations; no sensitive full-resource query')]:
 path=o/file;ev.append({'evidence_id':eid,'path':str(path),'line_numbers':[i for i,s in enumerate(path.read_text(encoding='utf-8-sig').splitlines(),1) if needle in s],'locator':needle,'claim':claim,'boundary':'no service changes; local read-only check'})
save('evidence-index.json',index)
eidmap={'C-STACK-01':['C-EV-001','C-EV-022','C-EV-023','C-EV-033'],'C-STACK-02':['C-EV-029'],'C-STACK-03':['C-EV-021','C-EV-022'],'C-STACK-04':['C-EV-023','C-EV-033'],'C-STACK-05':['C-EV-023','C-EV-033','C-EV-035'],'C-STACK-06':['C-EV-027','C-EV-033'],'C-STACK-07':['C-EV-018','C-EV-019','C-EV-020'],'C-STACK-08':['C-EV-018','C-EV-019'],'C-STACK-09':['C-EV-028'],'C-STACK-10':['C-EV-010','C-EV-015','C-EV-016','C-EV-017','C-EV-031','C-EV-034','C-EV-035'],'C-DEPLOY-01':['C-EV-024','C-EV-025'],'C-DELIVERY-01':['C-EV-026'],'C-DATABASE-01':['C-EV-027'],'C-RUN-RESUMED-01':['C-EV-030']}
rows=get('stack-findings.json')
for r in rows:
 r['evidence_ids']=eidmap.get(r['observation_id'],r.get('evidence_ids',[]))
 if r['observation_id']=='C-RUN-RESUMED-01':r.update(severity='一般项',gap='用户确认当时忘记启动，非项目缺陷；17:51启动后新快照有全部服务，旧记录仅留作时点追溯',minimum_remediation='无需针对忘记启动时点整改项目',verification='启动后进程/端口已复查见C-RUN-RESTARTED-01')
 if r['observation_id']=='C-STACK-10':r.update(status='A 符合',current='配置与最新绑定子项已证：驱动5.1.49/JDBC4.2、FootballDS/JPA/JTA，最新enabled true/test-connection true',gap='A只限驱动和DS配置/池连通子项，完整JNDI/JPA业务执行采用主Agent/B链路验证；不从池测试代替全业务')
rows.append({'observation_id':'C-RUN-RESTARTED-01','requirement_ids':['REQ-STACK-002','REQ-STACK-003','REQ-STACK-001'],'topic':'用户启动后的最新服务时点','source':'本轮只读运行验证','quote':'当前进程真正使用的运行时','status':'A 符合','severity':'一般项','observed_period':'2026-10-09T17:51:53.5371215+08:00','current':'Tomcat9628 localhost8088、WildFly27644 localhost8080/9990、MySQL28088 localhost3306；Java真正JDK8u504；DS启用及连接池测试success','evidence_ids':['C-EV-033','C-EV-034','C-EV-035'],'evidence':[str(o/'restarted-process-ports-20261009_175152.json'),str(o/'restarted-datasource-test.txt')],'gap':'仅时点进程/端口/DS，业务GET由主Agent记录','minimum_remediation':'','verification':'已完成只读快照/管理连通测试','teacher_question':''})
save('stack-findings.json',rows)
reqs=json.loads((course/'agents/A/requirement-candidates.json').read_text(encoding='utf-8'));reqmap={r['requirement_id']:r for r in reqs}
traces=[]
for r in rows:
 for rid in r.get('requirement_ids',[]):
  q=reqmap[rid];traces.append({'observation_id':r['observation_id'],'requirement_id':rid,'source_id':q['source_id'],'locator':q['locator'],'original_quote':q['quote'],'attribute':q['attribute'],'applicable_stage':q['applicable_stage'],'acceptance':q['acceptance'],'ambiguity':q['ambiguity'],'evidence_ids':r['evidence_ids'],'judgment_scope':r['topic'],'status':r['status'],'classification_authority':'A candidate; main Agent must review scope'})
save('requirement-evidence-crosswalk.json',traces)
spec=[('Java EE','7.0 provided','pom.xml:6','REQ-API-007','教材未指定该规范版本；事实对照'),('Servlet','target descriptor3.1; Tomcat API4.0','football-portal/src/main/webapp/WEB-INF/web.xml:2','REQ-API-007','有HttpServlet实际入口，业务执行由主Agent'),('JSP','Tomcat API2.3; no .jsp in portal webapp search','football-portal/src/main/webapp/WEB-INF/web.xml:5','REQ-API-007','未用JSP不自动不符合；p27技术介绍'),('EJB','plugin3.2; installed API3.2','pom.xml:15','REQ-API-007','业务行为由B'),('JPA','descriptor/API2.1; Hibernate provider5.0.7','football-persistence/src/main/resources/META-INF/persistence.xml:2','REQ-ARCH-003','配置与运行加载；实际数据库操作链另复核'),('JTA','transaction-type JTA; installed API1.2','football-persistence/src/main/resources/META-INF/persistence.xml:2','REQ-API-007','理论API列表不独立强制业务功能；具体事务覆盖由B'),('JDBC','driver implementation5.1.49/API4.2','../../../../.runtime/wildfly/configuration/standalone.xml:146','REQ-API-007','部署端驱动，无指定固定版出处'),('JNDI datasource','FootballDS enabled; READ_COMMITTED; pool testtrue','.runtime/wildfly/configuration/standalone.xml:144','REQ-ARCH-002','配置与池连通不代替完整业务链')]
save('stack-specification-crosswalk.json',[{'topic':a,'actual':b,'build_configuration':str(p/c.split(':')[0])+':'+c.rsplit(':',1)[1] if not c.startswith('../') else str(p/'.runtime/wildfly/configuration/standalone.xml')+':146','requirement_id':d,'interpretation':e,'runtime_api_evidence':'C-EV-032','source_code_evidence':'evidence-index C-EV-002..017'} for a,b,c,d,e in spec])
save('remediation-and-questions.json',{'observed_at':t,'actual_remediation_executed':False,'items':[
{'id':'C-REM-01','requirement_ids':['REQ-STACK-005'],'priority':'重要项','action':'确认MySQL5.7.44可替代5.6后记录正式基线；若必须5.6只在隔离环境迁移验证','dependencies':'老师验收口径','order':1,'verify':'版本/驱动/DS池连通/业务查询','teacher_confirmation':True},
{'id':'C-REM-02','requirement_ids':['REQ-LAB-020'],'priority':'一般项','action':'确认项目进程级Java8环境可替代p30全局变量操作；不把业务Java8写成默认PATH Java25','dependencies':'老师口径；可复现终端','order':1,'verify':'显式JAVA_HOME/java/javac/构建与进程路径','teacher_confirmation':True},
{'id':'C-REM-03','requirement_ids':['REQ-LAB-023','REQ-LAB-026'],'priority':'重要项','action':'如选择AI选做指定原工程路线，补当前工程在MyEclipse真实导入/构建/隔离服务器发布证据','dependencies':'确认原Cloud工程来源及替代许可；隔离端口和库','order':2,'verify':'IDE工程/配置/构建日志和部署执行，不能仅增加IDE名称','teacher_confirmation':True},
{'id':'C-REM-04','requirement_ids':[],'priority':'重要项','action':'确认本次最终提交范围后重制当前版本交付ZIP，保留旧包','dependencies':'主Agent最终版本与B源码/部署比较','order':3,'verify':'ZIP条目hash/可重现构建/产物对部署/敏感配置排除','teacher_confirmation':'最终提交范围和格式需材料或老师确认'},
{'id':'C-REM-05','requirement_ids':['REQ-MODEL-008'],'priority':'重要项','action':'仅提出70节点验收是逻辑规划还是实际部署的范围问题；不查实际模型内容','dependencies':'老师解释与用户范围','order':1,'verify':'用户重新授权后才能审模型；目前D排除','teacher_confirmation':True}
],'teacher_questions':[
{'ids':['REQ-STACK-005'],'question':'MySQL5.6是强制验收版本，还是允许当前5.7.44兼容替代？'},
{'ids':['REQ-LAB-020'],'question':'p30 JAVA_HOME/CLASSPATH/PATH操作是否必须全局设置，或允许构建/服务进程显式Java8？安装器示例与标题不同如何验收？'},
{'ids':['REQ-LAB-023','REQ-LAB-026'],'question':'可选AI路线中的原Cloud工程未附五文件，是否接受足球云Maven多模块适配？MyEclipse负责构建部署的指定操作是否适用当前选做路线？'},
{'ids':['REQ-MODEL-008','REQ-MODEL-016'],'question':'实验一70台节点要求逻辑建模/仿真还是必须70个实际物理/虚拟实例？'}
]})
checks=[]
for e in ev:
 path=Path(e['path']);nl=len(path.read_text(encoding='utf-8-sig').splitlines()) if path.exists() else 0
 checks.append({'id':e['evidence_id'],'exists':path.exists(),'lines_valid':all(0<n<=nl for n in e['line_numbers']),'has_locator_line':bool(e['line_numbers'])})
save('reference-validation.json',{'observed_at':t,'checks':checks,'missing_requirement_ids':[rid for r in rows for rid in r.get('requirement_ids',[]) if rid not in reqmap],'excluded_content_read':False,'existing_file_safety':'validated only evidence-index allowlist','all_valid':all(c['exists'] and c['lines_valid'] and c['has_locator_line'] for c in checks)})
print('Final C evidence rows',len(ev),'reference check',all(c['exists'] and c['lines_valid'] and c['has_locator_line'] for c in checks));print([c for c in checks if not(c['exists'] and c['lines_valid'] and c['has_locator_line'])])
