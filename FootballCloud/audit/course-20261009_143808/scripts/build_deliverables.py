from pathlib import Path
import json,csv,re,collections,hashlib,datetime
R=Path(__file__).resolve().parents[1]; P=R.parents[1]
def load(p):return json.loads((R/p).read_text(encoding='utf-8-sig'))
def save(p,v): (R/p).write_text(v,encoding='utf8')
def js(p,v):save(p,json.dumps(v,ensure_ascii=False,indent=2))
def csvout(p,rows):
    with (R/p).open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.DictWriter(f,fieldnames=list(rows[0]));w.writeheader();w.writerows(rows)
def src(p,line):return str(P/p)+':'+str(line)
factory=src('football-portal/src/main/java/cloud/football/portal/CloudServiceFactory.java',7)
servlet=src('football-portal/src/main/java/cloud/football/portal/ApiServlet.java',15)
facade=src('football-services/src/main/java/cloud/football/service/FootballFacade.java',8)
identity=src('football-services/src/main/java/cloud/football/service/identity/IdentityServiceBean.java',6)
persist=src('football-persistence/src/main/resources/META-INF/persistence.xml',2)
api=src('football-contracts/src/main/java/cloud/football/contracts/FootballRemote.java',3)
front=src('football-portal/src/main/webapp/assets/app.js',928)
cfg='agents/C/stack-specification-crosswalk.json; agents/C/deployment-hashes.json; agents/B/artifact-comparison.json'
run='evidence/http/results.json; evidence/http/detail-results.json; evidence/http/request-id-log-chain.json; evidence/browser/'
excluded='用户明确排除实际实验报告和PowerDesigner原生模型；未核内容，不判不存在，也不沿用此前提取/旧报告相关结论。'
requirements=load('agents/A/requirement-candidates.json')
rows=[]
for q in requirements:
    rows.append(dict(q,source_file=next(x['name'] for x in load('source/manifest.json') if x['id']==q['source_id']),current_implementation='未取得该项必要的本轮验收证据',source_code='不适用/尚无可证明该要求的源码引用',configuration_evidence='无直接证据',runtime_evidence='本轮未验证该项',model_report_evidence=excluded,verdict='D',severity='一般项',gap='证据不足，不能判已完成',minimal_remediation='按本行验收条件补真实证据；仅建议，本轮不实施',verification_after_remediation=q['acceptance'],teacher_question=q['ambiguity'] or '无'))
M={x['requirement_id']:x for x in rows}
def setrow(i,v,impl,code='',conf='',runtime='',gap='',fix='',sev='一般项',question=''):
    r=M[i];r.update(verdict=v,current_implementation=impl,source_code=code or '不适用（该项不由源码证明）',configuration_evidence=conf or '不适用/无直接证据',runtime_evidence=runtime or '该项未执行动态验证',gap=gap or ('在本行明确限定范围内未发现差距' if v=='A' else '见当前实现及证据边界'),minimal_remediation=fix or ('保留证据；变更后复验' if v=='A' else r['minimal_remediation']),severity=sev)
    if question:r['teacher_question']=question
def ids(prefix,nums):return [f'REQ-{prefix}-{n:03}' for n in nums]
for i in ids('MODEL',range(1,27)):
    setrow(i,'D',excluded,gap='范围排除，实际成果是否齐全/一致未知',fix='若后续允许审查，逐项核对原生模型与当前代码/40表/部署；本轮不要求重建',sev='重要项')
for i in ['REQ-MODEL-025','REQ-MODEL-026']:
    M[i]['teacher_question']='这些为方法/理论分类；需要老师明确本项目必须提交的具体视图，不把所有参考模型和UML图种都变成必交。'
M['REQ-MODEL-008']['teacher_question']='Q03：70节点要求是逻辑规划/仿真还是实际运行实例？'
for i in ids('REPORT',[1,2,3,4,5,9,10,11]):
    setrow(i,'D',excluded,gap='无法评价报告、身份、截图真实性、提交记录和完整性',fix='按教师模板自行核对；若恢复实际报告审查再逐栏验收',sev='重要项')
M['REQ-REPORT-011']['teacher_question']='Q05：S1 p13给定2026-10-07试填模板交付时间，是否另有延期/补交通知？不因当前日期直接判逾期。'
for i in ids('REPORT',[6,7,8])+ids('COURSE',[1,2,3,4])+ids('TEAM',[1,2,3]):
    setrow(i,'D','原文规则已提取；学生群昵称、考勤、评分、团队分工和反馈/提交记录未核验',gap='软件运行不能证明课堂行政与团队完成情况',fix='核对相应课程记录，不计算或编造得分')
setrow('REQ-LAB-001','B','PowerDesigner16.5.3982安装已证；实际打开与截图未核',conf='agents/C/software-registry.json; agents/C/versions-command-output.txt',gap='安装A与打开/截图D不能合并为A')
setrow('REQ-LAB-002','A','项目实际选择J2EE/MyEclipse路线，模板明确与WCF二选一',code=src('pom.xml',6),conf=cfg,runtime=run)
setrow('REQ-LAB-017','F','模板标可选的Visual Studio SaaS/内核路线未选择',gap='无；不把未选.NET路线判缺项',fix='保持所选Java路线')
for i in ids('LAB',[4,5,6,7,8,9,10,11,12,13,14,15,16]):
    setrow(i,'D','实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图',conf='agents/C/ide-runtime.prefs; agents/C/ide-maven.prefs; agents/C/database-metadata.json',gap='该行截图/IDE启动过程未验证',sev='重要项')
M['REQ-LAB-009']['runtime_evidence']='17:42 Tomcat根路径404，应用路径200；根欢迎页要求未被本轮当前结果证明；实际报告截图排除。'
M['REQ-LAB-010']['runtime_evidence']='17:42 WildFly根路径200；仅当前欢迎页面响应A，不证明实际报告已收录。'
for i in ids('LAB',[18,19]):
    setrow(i,'D','IDE现有prefs不等于已逐菜单确认课件指定勾选项；未操作IDE',conf='agents/C/ide-maven.prefs; agents/C/ide-runtime.prefs',gap='取消全部指定选项的操作未证；截图排除')
setrow('REQ-LAB-020','B','脚本设置进程JAVA_HOME并实际使用JDK8；用户/机器全局JAVA_HOME与CLASSPATH为空，默认PATH指向Java25',src('tools/build.ps1',4),'agents/C/java-environment.json; agents/B/maven-version.log',run,'功能运行与指定全局变量操作不同','先确认是否接受脚本级隔离环境；不要直接改系统Java',question='Q04：可否以项目脚本环境替代全局变量操作？')
for i in ids('LAB',[21,22]):setrow(i,'B','服务真实运行并可读业务；本轮未主动启停、未执行MyEclipse启动/停止实验',conf=cfg,runtime=run,gap='运行部分有证据，完整启停操作过程D',fix='在独立端口验收环境记录真实启停/Console，不打断现网')
for i in ids('LAB',[23,24,25,26]):setrow(i,'D','当前AI辅助审计可读构建，但不等于当时选做实验的原Cloud工程编译/审查/人工修正过程',conf='agents/B/build-result.json',gap='原Cloud源码来源/适配、选做过程证据未建立',fix='先确认是否选做及原Cloud来源，再提供真实适配和操作记录',question='Q06：原Cloud工程从何取得，FootballCloud能否作为其适配实现？')
for i,v,impl in [('001','A','JDK/javac8u504，本轮隔离Maven构建使用Java8；当前两个Java服务也使用8u504'),('002','A','Tomcat9.0.24实际承载门户WAR'),('003','A','WildFly10.0.0.Final实际承载EAR/EJB'),('004','B','MyEclipse2017安装与Tomcat/WildFly Runtime配置存在；工程导入/IDE编译/发布未证'),('005','E','真实MySQL5.7.44；S1p24为5.6，S1p43和S2未固定补丁；不能用查询成功替代老师许可'),('006','D','数据库SELECT和元数据已证；SQLyog指定工具实操/截图未证'),('007','B','CLI Maven3.9.16构建A；IDE使用EMBEDDED，Maven界面指定操作与截图D'),('008','B','PowerDesigner16.5.3982安装A；打开/模型操作D'),('009','F','SOAP/WSDL/UDDI/BPEL/OSGI/WCF等按理论与可选路线解释，不要求全部安装实现')]:
    setrow('REQ-STACK-'+i,v,impl,src('pom.xml',6),cfg,run,sev='重要项' if v!='A' else '一般项')
M['REQ-STACK-005']['teacher_question']='Q01：MySQL5.7.44可否替代课件5.6？'
for i in ids('ARCH',[1,2,3,4,7]):
    setrow(i,'A','Tomcat Servlet→JNDI远程FootballRemote→WildFly领域EJB→FootballPU/JTA→FootballDS→MySQL；A限分层、组件及只读链路',f'{servlet}; {factory}; {facade}; {persist}',cfg,run)
for i in ids('ARCH',[5,6,8]):
    setrow(i,'B','已有workspace/member、OWNER/MEMBER及ADMIN/MAINTAINER/USER，场景和俱乐部管理权限；未形成课程多组织注册/部门岗位/生命周期完整映射',identity+'; '+src('football-services/src/main/java/cloud/football/service/simulation/SimulationAccess.java',6),'agents/B/static-results.json','匿名保护接口401；完整跨租户写入/角色矩阵本轮未测','已有隔离基础，不是完全没有租户；组织治理和课程领域映射不完整','先确定足球领域角色与组织边界，再完善必要行为并做跨租户隔离测试',sev='重要项',question='Q02：领域云组织治理应覆盖课件哪些角色/部门/生命周期？')
setrow('REQ-ARCH-009','F','电子商务订单/生产等业务线是特定示例，不强制足球云实现相同行业功能',gap='无；保留通用服务建模原则',fix='按足球业务服务映射')
for i in ids('API',[1,3,4,5]):
    setrow(i,'A','@Remote接口与本地DomainEndpoint/@Stateless组件已分离并参与公开查询真实路径；不代表每个写接口都验收',f'{api}; {facade}; '+src('football-services/src/main/java/cloud/football/service/real/RealServiceBean.java',41),cfg,run)
for i in ids('API',[2,6]):
    setrow(i,'B','通用execute包络、v1文档、错误码、权限和事务存在；逐服务前后置/非功能协议未完整对应，已有成员更新契约可复现不一致',api+'; '+src('docs/CONTRACT_V1.md',4)+'; '+src('football-portal/src/main/webapp/assets/personal.js',354)+'; '+src('football-services/src/main/java/cloud/football/service/identity/IdentityServiceBean.java',20),'agents/B/contract-probe.log; agents/B/WorkspaceMemberContractProbe.java',run,'已有MEMBER请求缺expectedVersion；尚缺完整字段/状态/并发/兼容性契约闭环','补成员版本获取与传递；对照各端点整理契约及负向测试',sev='重要项')
setrow('REQ-API-007','F','J2EE API列表是能力介绍，不要求当前项目逐个实现JMS/Applet等',gap='无',fix='使用符合所选架构的API子集')
setrow('REQ-DOMAIN-001','A','S3明确体育选题，足球业务在该范围；A仅选题范围，不代表小组正式审批已验证',runtime=run)
setrow('REQ-DOMAIN-002','F','医疗/光伏/企业等是领域案例；足球选题无需复制全部案例',gap='无；S4至少四种服务另列E，不由此豁免',fix='明确足球映射并请老师确认指定教学服务范围')
for i in ids('PATTERN',[1,2,3,4,5,6]):
    setrow(i,'B','CloudServiceFactory.service()缓存单一JNDI代理；真实业务会经过它，但并无服务族生产和用户上下文驱动门户装配；普通业务Facade不等于课程用户Facade',f'{factory}; {front}; {api}', 'agents/B/static-results.json',run,'八模块src范围未检得Cloud/ICloudService/produce/PortalBuilder/UserFacade对应完整语义；硬编码导航且前端不消费/navigation','分离服务定位与领域工厂；建立实际上下文/领域服务抽象，再由Builder/UserFacade驱动权限/服务装配并测试',sev='重要项',question='Q02：指定命名/签名及企业教育医疗政府四类服务如何适用于足球选题？')
# 原始复合项保留父行，追加原子验收行，避免安装/配置/截图互相代证。
def child(parent,suffix,title,v,impl,code='',conf='',runtime='',gap='',fix='',question=''):
    q=dict(M[parent]);q['requirement_id']=parent+'-'+suffix;q['relations']='子项属于 '+parent;q['interpretation']=title;q['acceptance']=title;rows.append(q);M[q['requirement_id']]=q
    setrow(q['requirement_id'],v,impl,code,conf,runtime,gap,fix,sev=q['severity'],question=question)
child('REQ-LAB-001','INSTALL','安装PowerDesigner16.5','A','可执行文件和卸载注册表16.5.3982',conf='agents/C/software-registry.json; agents/C/versions-command-output.txt')
child('REQ-LAB-001','OPEN','实际打开工具','D','未启动工具，按用户排除范围不做模型操作')
child('REQ-STACK-004','INSTALL','MyEclipse2017安装','A','2017 CI安装及features版本存在',conf='agents/C/software-registry.json; agents/C/active-artifact-metadata.csv')
child('REQ-STACK-004','RUNTIME','IDE两种服务器Runtime配置','A','Tomcat9与WildFly10实际配置存在',conf='agents/C/ide-runtime.prefs; agents/C/ide-servers.xml')
child('REQ-STACK-004','DEPLOY','当前工程IDE导入/构建/部署','D','最近工作区只检得Servers；当前FootballCloud工程导入/构建/发布未证',conf='agents/C/ide-project-list.json',gap='搜索限最近已知工作区，不宣称所有工作区无项目')
child('REQ-STACK-007','CLI','Maven命令行构建','A','隔离verify成功，49测试中1skip；已执行48项成功',conf='agents/B/build-result.json; agents/B/maven-version.log')
child('REQ-STACK-007','IDE','IDE Maven指定配置/使用','D','EMBEDDED仅配置，界面选项及实际IDE构建未证',conf='agents/C/ide-maven.prefs')
child('REQ-STACK-005','PRODUCT','MySQL产品实际使用','A','SELECT VERSION5.7.44、40表、DS连接池测试成功',conf='agents/C/database-metadata.json; agents/C/restarted-datasource-test.txt',runtime=run)
child('REQ-LAB-009','LIVE','当前Tomcat根欢迎页','B','根路径404但门户应用200',runtime='evidence/http/results.json',gap='当前没有证明老师所示根欢迎页；不能认定Tomcat故障',fix='确认老师是否接受应用页，或在隔离实验环境保留真实默认欢迎页',question='Q07：欢迎页可否使用当前应用入口作为等价结果？')
child('REQ-LAB-010','LIVE','当前WildFly根欢迎页','A','根路径200且返回WildFly10欢迎HTML',runtime='evidence/http/wildfly-root.html; evidence/http/results.json')
child('REQ-PATTERN-005','PRODUCTION','工厂具有真实领域服务生产/选择行为','C','当前只有单代理JNDI定位，没有produce语义的领域服务族创建/选择',factory,'agents/B/static-results.json',run,'明确课程工厂要求未由服务定位器满足','保留JNDI定位器，新增真实服务抽象/上下文/工厂并接入调用；拒绝空方法')
child('REQ-PATTERN-006','BUILDER','用户/租户上下文驱动门户构建','C','静态HTML导航+前端角色显隐，未形成Builder组装行为',front+'; '+factory,'agents/B/static-results.json',run,'门户可用不等于课程PortalBuilder模式','定义门户配置产物与Builder，以用户权限/服务组合实际装配并验证')
child('REQ-PATTERN-005','FOUR-DOMAINS','至少企业/教育/医疗/政府四类教学服务的适用范围','E','足球在允许选题内；四类教学服务未实施，是否必须跨领域需确认',factory,question='Q02：四类最低要求是教学抽象演示还是每组选题必交？')
child('REQ-MODEL-008','SCALE','70节点需实际部署还是模拟规划','E','当前仅本机Tomcat/WildFly/MySQL三个进程，不是70节点；实际模型排除',conf='agents/C/restarted-process-ports-20261009_175152.json',question='Q03：按需70台是逻辑/仿真/真实实例哪一种？')
child('REQ-API-002','MEMBER','已有成员更新请求与后端版本契约一致','C','personal.js缺expectedVersion，Requests.version必填；内存探针对照复现',src('football-portal/src/main/webapp/assets/personal.js',354)+'; '+src('football-services/src/main/java/cloud/football/service/identity/IdentityServiceBean.java',20),'agents/B/WorkspaceMemberContractProbe.java; agents/B/contract-probe.log','仅源码与隔离内存复现，未写现网','已有成员再次授权失败；创建新成员路径不受同一分支影响','提供成员版本读取并提交expectedVersion；测试首次添加、重启用、过期版本冲突')
child('REQ-ARCH-007','JTA-STATIC','JTA事务声明与关键写操作边界','A','FootballPU为JTA；Facade NOT_SUPPORTED，领域EJB默认REQUIRED；模拟锁及回执在领域事务内',persist+'; '+src('football-services/src/main/java/cloud/football/service/FootballFacade.java',4)+'; '+src('football-services/src/main/java/cloud/football/service/simulation/TransferServiceBean.java',21),conf='agents/B/ARCHITECTURE_CANDIDATES.md',gap='A仅静态边界，不证明回滚/并发动态行为')
child('REQ-ARCH-007','JTA-LIVE','关键事务回滚/竞争/故障恢复动态证明','D','本轮无正式写入/停服；单元内存用例不能替代容器数据库并发恢复验证',conf='agents/B/build-result.json',fix='在独立数据库/端口环境运行竞争、回滚、重启与幂等回执测试')
child('REQ-ARCH-005','ISOLATION','跨用户/空间动态隔离矩阵','D','源码存在workspace/owner/club校验；匿名401已证，跨租户已认证读写本轮未执行',identity,'agents/B/static-results.json',run,fix='隔离环境建立两个用户/空间做允许与拒绝矩阵，确认无跨空间访问')
child('REQ-REPORT-005','PACKAGE','当前源码与提交包一致性','B','20260929旧ZIP与当前index/app/media/架构说明hash不同；不是以日期推断',conf='agents/C/delivery-zip-inspection.json',gap='旧ZIP不能代表当前交付版本；实际课程提交包选择未确认',fix='确认要交版本后重打包并对源码、WAR/EAR、清单hash复验')
child('REQ-API-006','RECOVERY','未知命令结果的客户端恢复契约','B','后端幂等回执与commands读取存在；前端动作每次创建新key，未消费commands',src('football-portal/src/main/webapp/assets/simulation.js',339)+'; '+src('football-services/src/main/java/cloud/football/service/simulation/TransferServiceBean.java',18),'agents/B/findings.json','静态核查；未制造现网超时','恢复链不完整，不是已证重复成交','保留原key至结果确定，通过回执查询恢复，隔离测试超时/重试')
M['REQ-API-006-RECOVERY']['attribute']='理论契约质量对照；项目恢复性建议，非独立指定课程操作'
M['REQ-API-006-RECOVERY']['severity']='一般项'
M['REQ-API-002-MEMBER']['attribute']='API实现要求下的契约一致性检查；expectedVersion并非老师指定字段'
M['REQ-REPORT-005-PACKAGE']['attribute']='交付一致性质量检查，非原文独立指定ZIP打包要求'
setrow('REQ-API-008','F','未选择WCF路线，SmartArt中的WCF端点/契约分类是理论介绍；通用合同职责对照见REQ-API-006',gap='无WCF部署必交缺项',fix='保留通用合同职责，不另部署WCF')
setrow('REQ-REPORT-003','B','平台实操部分已由当前Java栈/部署/查询证明；完整IDE指定操作D，实际报告内容D用户排除',servlet+'; '+persist,cfg,run,'这是平台实操+报告复合项，不能以报告排除否定已有运行证据','分别验收平台、IDE操作和报告，见STACK/ARCH/LAB对应条目',sev='重要项')
setrow('REQ-REPORT-005','D','当前领域工程实现见ARCH/API；团队归属、分工及各人完整成果记录未取得，实际报告部分用户排除',facade,cfg,run,'团队/归属证据未取得，与报告内容排除区分；不判软件完全无成果','对应REQ-TEAM-*核查团队记录，实际报告待允许后审查',sev='重要项')
setrow('REQ-COURSE-005','D','Java构建与当前运行已有证据；学生按教程完成基础语法学习的记录未取得，未访问参考网页',src('pom.xml',4),'agents/B/build-result.json',run,'学习完成情况D；不扩展未读外链中的新要求','核对学生学习记录，保留现有构建/运行证据')
for rid in ['REQ-PATTERN-005-PRODUCTION','REQ-PATTERN-006-BUILDER']:
    M[rid]['relations']+='；共同依据S1 p9明确实验工厂，S3 p21设计/p22工程实施，S4 s41/47/49模式展开'
js('04_REQUIREMENTS.json',[{k:r[k] for k in requirements[0]} for r in rows]);csvout('04_REQUIREMENTS.csv',[{k:r[k] for k in requirements[0]} for r in rows])
js('05_TRACEABILITY_MATRIX.json',rows);csvout('05_TRACEABILITY_MATRIX.csv',rows)
save('05_TRACEABILITY_MATRIX.md','# 要求—证据矩阵\n\n完整机器可读矩阵见同名CSV/JSON（含原文、上下文、源码行号、构建、运行、排除证据、最小整改等字段）。父复合项与原子子项分别保留；计数不是扣分或独立权重。\n\n|编号|要求|属性|判定|关键差距|\n|---|---|---|---|---|\n'+'\n'.join('|'+ '|'.join(str(r[k]).replace('|','／').replace('\n',' ') for k in ['requirement_id','interpretation','attribute','verdict','gap'])+'|' for r in rows))
manifest=load('source/manifest.json')
for m in manifest:
    if m['id']=='S2':m.update(pages=4,reading='本轮Word只读正文/StoryRanges/表格解析；本轮PDF导出未成功。经原DOC哈希与正文一致核验的历史PDF副本重新渲染4页。')
    m['final_sha256']=hashlib.sha256(Path(m['path']).read_bytes()).hexdigest();m['original_unchanged']=m['sha256']==m['final_sha256']
js('02_SOURCE_MANIFEST.json',manifest)
save('02_SOURCE_MANIFEST.md','# 原始资料清单\n\n目录实际为指定五份，没有新增或缺少；文件名日期不用于决定优先级。全部原文件本轮最终SHA256复验一致。\n\n|ID|文件|格式|字节|修改时间|页数|SHA256|\n|---|---|---|---|---|---|---|\n'+'\n'.join(f"|{m['id']}|{m['name']}|{m['format']}|{m['bytes']}|{m['mtime']}|{m.get('pages',84)}|{m['sha256']}|" for m in manifest)+'\n\nS2转换限制见 source/S2/conversion-verification.json；不存在新DOC导出成功的结论。S4按原84页序包含隐藏14/37/40/81，未用80页常规导出替代。')
coverage=load('agents/A/reading-coverage.json')
for c in coverage:
    c['root_visual_review']='主Agent已实际查看全部页图（联系图）；关键页另放大。S2四页逐页原尺寸查看。'
    c['ocr_scope']='S1/S3/S4/S5均生成OCR；不宣称所有OCR文件逐字读完。正文+全部图像覆盖，决定性小字以单页原图复核。'
    c['requirements_on_source'] = ', '.join(r['requirement_id'] for r in requirements if r['source_id']==c['source_id'] and re.search(r'(?<!\d)'+str(c['original_page_or_slide'])+r'(?!\d)',r['locator'])) or '无该页独立引用；见正文/图像理论上下文'
csvout('03_READING_COVERAGE.csv',coverage);js('03_READING_COVERAGE.json',coverage)
save('03_READING_NOTES.md','# 阅读覆盖与限制\n\n368页：S1 117、S2 4、S3 72、S4 84、S5 91。正文、PPT全部备注、隐藏页及全部页面图像已阅读。逐页记录见CSV；联系图用于全页覆盖，不声称每页细小截图已逐字辨认。OCR全部生成，不把生成误写为逐文件阅读。\n\n主Agent关键单页放大复核包括S1 p10/13/24/30/32/35/42/43/69/80/81/85/90/98/103/110/116，S3 p21/22，S4 s41/47/49，S5 p87及S2全部4页。A另核原s80两组SmartArt及data/drawing XML。原PPT无嵌入包；外链与缺失E盘课堂考勤文件仅记录，没有假称访问链接/观看录屏。\n\nS2本轮只读解析成功，新PDF导出挂起；历史派生PDF经同一DOC的SHA与正文一致检查后重渲染。见source/S2/conversion-verification.json。正文编号/项目符号存在可解释归一差异，不能把此过程写成全新转换。\n\n后续实验完整模板和录屏没有随这五份提供；对实验2–5只审原文可知要求，不能声称覆盖未下发细则。实际学生报告和PD模型排除，范围外不判缺失。')
save('07_ARCHITECTURE.md',(R/'agents/B/ARCHITECTURE_CANDIDATES.md').read_text(encoding='utf8')+'\n\n## 本轮动态补证与边界\n\n主Agent新GET业务及请求编号见 evidence/http/request-id-log-chain.json；同一ID分别出现Tomcat和WildFly日志。当前FootballDS连接池测试成功（agents/C/restarted-datasource-test.txt）。结合远程接口、独立进程/端口、JPA查询源码、部署字节码一致性，支持跨容器读取链；无SQL逐语句跟踪，不把该链说成已证明全部写事务。图为本轮审计重建，不冒充学生既有PowerDesigner成果。\n')
counts=dict(collections.Counter(r['verdict'] for r in rows));js('audit-summary.json',dict(time=datetime.datetime.now().astimezone().isoformat(),sourcePages=368,requirements=len(rows),counts=counts,scopeExclusions=['actual student lab reports','PowerDesigner native models'],status='DRAFT pending reverse review'))
print('generated',len(rows),'rows',counts)
