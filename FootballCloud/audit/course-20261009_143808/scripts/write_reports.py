exec((__import__('pathlib').Path(__file__).parent/'build_deliverables.py').read_text(encoding='utf8'))
save('01_AUDIT_REPORT.md',f'''# 绿茵云 Football Cloud 课程符合性审计

2026-10-09 · 审计对象为当前源码、既存部署和五份教师原始资料。**不能认定课程要求全部满足。核心Java部署路线与公开只读业务调用已证实；课程工厂生产语义和门户构建模式存在明确缺口，组织模型与契约部分符合。** 本轮仅审计，未实施业务整改。

|首页问题|结论|矩阵锚点|
|---|---|---|
|核心技术栈是否满足？|Java8、Tomcat9.0.24、WildFly10以及EJB/JNDI/JPA实际链路有充分证据；MySQL5.7.44与课件5.6存在替代口径E；MyEclipse安装不等于IDE实操完成。|REQ-STACK-001～008及INSTALL/CLI/DEPLOY子项|
|分层与组件是否真实？|A：八模块、WAR/EAR分离、门户不直连DAO、远程EJB→JPA→数据库读取链成立。A限这些明确边界；不是70节点云集群验收，也不是全部写事务通过。|REQ-ARCH-001～004、REQ-API-001/003/004/005|
|指定模式是否参与运行？|定位器确实参与调用；但没有真实领域工厂produce行为（C），没有用户上下文驱动的PortalBuilder装配（C）。UserFacade/Cloud抽象与组织服务只有部分等价职责（B），命名和四领域范围E。|REQ-PATTERN-001～006及PRODUCTION/BUILDER/FOUR-DOMAINS|
|模型、IDE操作、报告截图是否齐全？|**无法给齐全结论**。实际报告和PD原生模型按用户要求排除，D表示未审而非缺失。IDE Runtime配置A；当前工程IDE导入/构建/发布与指定操作D。|REQ-MODEL-*、REQ-REPORT-*、REQ-LAB-*、REQ-STACK-004-DEPLOY|
|哪些可能影响验收？|工厂/Builder的明确语义缺口；成员更新契约缺陷；IDE操作缺证；版本/70节点/原Cloud口径待确认；旧交付ZIP与当前源码不一致。实验一原文日期为10月7日，但未查提交记录，不判逾期。|REQ-API-002-MEMBER、REQ-REPORT-005-PACKAGE、REQ-REPORT-011及上述行|
|哪些仍未验证？|完整写事务回滚/并发/故障恢复、已认证跨租户矩阵、模型/实际报告、课堂/团队/提交记录。不能用health、单元测试或历史数据审查替代。|REQ-ARCH-007-JTA-LIVE、REQ-ARCH-005-ISOLATION、REQ-TEAM/COURSE-*|

## 范围与判定

五份原始资料共368页/幻灯片，已读完整正文、全部PPT备注和全部页面图像，含隐藏页14/37/40/81和原s80两组SmartArt；清单及SHA复验见02，逐页覆盖与小字/OCR/转换限制见03。联系图阅读不是每页细字逐字放大验收；OCR生成不等于全部OCR文本逐文件读完。S2本轮原DOC只读正文解析成功，新PDF导出失败；已核原件哈希与正文一致的历史派生PDF本轮重渲染，未冒称新转换。未阅读外链教程/录屏；缺失后续实验完整模板的细则不能替老师补造。

104条独立要求候选及拆出的原子验收子项组成{len(rows)}行矩阵，包含明确要求、指定操作、评分、条件选做、理论和示例，不等于{len(rows)}项强制任务。判定统计：{counts}。父子项有重叠，统计只作导航，不计算通过率或扣分。A符合；B部分；C明确冲突/缺失；D未验证；E待老师确认；F不适用。严重程度表示处理优先级，不代表老师扣分。

用户明确排除实际实验报告和PowerDesigner原生模型。本轮最终结论不采纳范围调整前的提取内容，不复用旧报告对此的缺失/质量结论。教师模板仍完整读取并逐栏映射；本次新截浏览器图是运行核查证据，不冒充学生已交实验截图。模型与报告存在与否、内容与源码是否一致均不作结论。行政/团队记录D的原因是未取得证据，不是用户排除。

## 本轮证实的架构与验证

源码静态扫描、实际编译、既存部署比对和当前运行分别记录。隔离Maven verify在14:53:19退出0：49个测试，0失败/错误，**1跳过，实际48执行**。跳过原因为隔离复制未带目录fixture；复制7个已核hash的fixture后，原测试方法独立补验1例通过，不改写原verify的跳过数。另有显式只读RealApiIT 1例通过、Node三项VM/mock回归通过，成员内存探针成功复现缺陷。详见11及B报告。

新隔离WAR的2460个class、EAR的1175个class与既存部署归档逐个一致（项目class分别7/97），输入1416文件无变更；这不等于新旧归档整体hash相同。既存target与部署包hash相同；C检查的index/app/media源码、WAR和展开部署相同。新包未覆盖正式部署。

用户17时恢复时尚未启动服务，早先请求连接拒绝；用户说明并启动后，17:42–17:54本轮20次GET覆盖门户、两容器根路径、健康、目录、详情、权限拒绝和参数错误。门户200、WildFly根200、Tomcat根404；最后一点是欢迎页证据差异，不是门户停机。匿名me/admin/scenarios返回401，非法pageSize/重复查询400，未知路径404。初始limit=3并非已支持参数，实际返回默认20；后以pageSize=3明确验证3条，不将测试参数误用认定项目分页bug。

同一requestId可在Tomcat与WildFly业务日志对应。17:51进程为Tomcat9628/WildFly27644/MySQL28088，端口8088/8080/9990/3306，两个Java进程真正使用8u504；数据源enabled和pool test均success。结合源码JPA查询和当前数据库40表元数据，支持独立容器至数据库读取链。没有开启SQL逐语句追踪，不声称已测每个事务隔离与回滚。

浏览器实际经过首页→比赛统计→72条球员逐场记录→Salah详情，能力目录546人→Milner详情雷达；本轮已捕获控制台warn/error为空。截图和AX在evidence/browser，浏览器抽样不是全站/所有浏览器功能验收。

## 需要优先处理的差距

1. **课程模式实质（重要；可能阻断对应实验验收）**：CloudServiceFactory.service只定位/缓存单个FootballRemote。应保留现有调用链，明确Cloud上下文与领域服务抽象，建立真正生产/选择服务的工厂，连接用户门户装配；不能改名或加空produce。S1p9和S3p21–22为原文依据，具体形制/四领域范围先确认。见08。
2. **已有成员更新契约（重要）**：personal.js:354发userId/active；IdentityServiceBean:20对已有MEMBER调用Requests.version，缺expectedVersion即INVALID_INPUT。内存对照加3成功；这不是现网写验收。应提供成员version读合同并正确传递，保留并发检查。见REQ-API-002-MEMBER。
3. **组织与恢复链（重要/一般）**：已有工作区和owner/club权限，应承认这部分实现；完整组织目录/部门岗位/生命周期、课程角色映射仍不完整。后端命令回执已实现，但前端每次生成新key且未消费commands，未知结果恢复待完善；未证明重复成交。见REQ-ARCH-005/006/008和B-F02。
4. **操作与交付证据（重要）**：当前IDE导入/编译/部署未证；旧ZIP重点文件与当前不同。报告/模型只列未来验收条件，不提出基于未审内容的“缺少模型/报告”整改。

整改顺序、依赖、最小动作及复验见12。老师确认问题见13，旧审计逐项变化见14。审计本身不降级MySQL、不重装IDE、不改课程报告、不停止现网。

## 交付索引

02资料清单；03逐页阅读；04完整要求；05含全部证据字段的CSV/JSON矩阵；06技术栈；07五类架构图；08模式与契约；09模型检查表（排除）；10模板/截图检查表（排除）；11命令与验证；12整改优先级；13确认问题；14旧审计变化。A反向检查结果在agents/A/REVERSE_REVIEW.md，最终完成状态以audit-summary.json与唯一统一进度为准。
''')
save('06_TECHNOLOGY_STACK.md','# 实际技术栈逐项对照\n\n矩阵锚点REQ-STACK-*、REQ-ARCH-001～004/007。安装、配置、编译、部署、运行、实验截图分栏见 agents/C/stack-specification-crosswalk.json 和 C_ENV_DELIVERY_AUDIT.md；后者为完整技术栈附表，不以产品存在替代操作。\n\n'+(R/'agents/C/C_ENV_DELIVERY_AUDIT.md').read_text(encoding='utf8').split('## 实际技术栈')[1].split('## 交付ZIP一致性')[0]+'\n\n最新进程以17:51快照为准：Tomcat9628、WildFly27644、MySQL28088。早先进程号均为各自时间点。JavaEE API7.0、Servlet编译3.1/容器4.0、EJB3.2、JPA2.1、JTA1.2、JDBC驱动5.1.49(4.2)见C规格交叉表。课件没有固定所有API小版本；生产无JSP，不据理论列举就要求全部改JSP。前端HTML/CSS/原生JS由WAR提供，没有Node后端替换Java链。')
save('08_PATTERNS_AND_CONTRACTS.md',f'''# 课程模式与契约专项

原文：S1p9实验三；S3p21设计及p22实施；S4s41/47/49；S5p87接口规格。具体名称不能单独判成败，判断下面行为。

|对象|存在与实际调用|实质行为|结论与矩阵|
|---|---|---|---|
|Cloud上下文|八模块生产源码未检得同名类型|ApiRequest/发布版本/Actor提供请求状态的一部分；不是统一领域云上下文|B，REQ-PATTERN-003|
|ICloudService|未检得；FootballRemote与DomainEndpoint真实存在|通用远程execute及本地域handle，不等于课件的领域服务族抽象|B，REQ-PATTERN-004；具体形式E|
|CloudServiceFactory|ApiServlet:init和业务service调用真实存在|JNDI定位、缓存单一代理；失效后清缓存，无本地假成功|父项B；不能判完全无工厂调用|
|produce|未找到对应真实生产/选择行为|领域路由是Facade内路径分派；并不生产课程领域云服务|C，REQ-PATTERN-005-PRODUCTION|
|PortalBuilder|未检得；HTML静态导航与app.js角色显隐在运行|Factory的navigation端点也不被前端消费，未形成用户上下文驱动的门户装配|C，REQ-PATTERN-006-BUILDER|
|UserFacade|FootballFacade为业务分派；Identity/me负责身份|有用户功能但不是课程PortalBuilder配合的用户门户外观|B，REQ-PATTERN-002/006|
|组织/租户|WorkspaceMember/Scenario/ClubManager及权限真正参与源码路径|共享库逻辑空间隔离；没有完整组织注册/部门/岗位/生命周期|B；跨租户动态D，REQ-ARCH-005/006/008|

搜索范围为当前八模块src及构建中的项目class（B static-results/source-inventory），并非整个电脑任何文件。源码决定性引用：{factory}；{servlet}；{facade}；{front}；{identity}。本轮动态证据见HTTP及browser目录；它证明现有路径，不能证明缺失模式已运行。

服务契约有execute(ApiRequest)->ApiResponse、Serializable DTO和v1包络、域错误码、分页、ID命名空间；身份由后端令牌解析，普通写请求有CSRF/Origin、权限再次校验。登录及公开比较POST是例外，不笼统声称所有POST受CSRF。细节与行号见agents/B/B_SOURCE_AUDIT.md。

明确契约缺陷：REQ-API-002-MEMBER，原表单缺expectedVersion导致已有MEMBER更新被拒；探针无EJB容器/数据库，所以不将200对照称现网恢复成功。后端version/悲观锁/幂等回执与状态机确实存在；前端未知结果后缺持久key和commands查询为B-F02静态差距，未认定重复成交。

FootballPU为JTA；Facade NOT_SUPPORTED，领域EJB默认REQUIRED；导入异步NOT_SUPPORTED，业务导入与REQUIRES_NEW批次记账分开。中断恢复标FAILED，不是自动续跑。写事务、竞争、崩溃恢复动态D。通用JSON合同可运作，不强制改成每业务一个Java方法，但应补逐端点前后置、权限、事务、幂等、非功能与版本兼容性；S5表为理论评估依据，具体必做来自S1 API要求。

四类教学服务“至少包括”不能被足球可选题一句抹去，也不能不经确认要求四行业全量业务。Q02先确认范围，再按真实行为实现，不建空壳。
''')
def checklist(name,title,select):
    rr=[r for r in rows if select(r)]
    save(name,'# '+title+'\n\n实际实验报告/PowerDesigner原生模型按用户要求排除。只保留原始要求与核验条件，D不是缺失。安装/当前独立运行证据可单列，不替代成果内容。\n\n|编号|来源与栏目|验收条件|判定与边界|\n|---|---|---|---|\n'+'\n'.join(f"|{r['requirement_id']}|{r['source_id']} {r['locator']}|{r['acceptance']}|{r['verdict']}：{r['current_implementation']}|" for r in rr))
checklist('09_MODEL_CHECKLIST.md','建模成果检查表（实际成果排除）',lambda r:r['requirement_id'].startswith('REQ-MODEL'))
checklist('10_REPORT_SCREENSHOT_CHECKLIST.md','教师模板—实验报告与截图检查表',lambda r:r['requirement_id'].startswith('REQ-REPORT') or r['requirement_id'] in ids('LAB',range(1,20)))
save('11_VERIFICATION_LEDGER.md','''# 本轮命令、日志与验证账本

本目录脚本是实际执行记录入口，复跑前仍需审查路径与副作用。本轮未改正式源码/数据库/部署。原始文件已最终SHA复验；源码1416输入守卫见B artifact-comparison。

|阶段|真实动作/命令|结果|证据和限制|
|---|---|---|---|
|资料|PDF提取/Poppler渲染/OCR；PPT COM逐84页及ZIP对象；DOC Word COM|完整正文/图像覆盖；DOC新PDF导出失败|source/manifest、source/S2/conversion-verification，A对象库存；未执行外链|
|静态|B static_scan.py、source inventory、源码逐行读取|八模块无循环，门户无JPA/DAO直接依赖，模式检索有明确边界|agents/B/static-results.json、source-numbered.txt|
|隔离构建|B run_build.ps1，离线Maven verify -f isolated-src/pom.xml，独立m2-cache|14:53:19 exit0；49 tests/0failure/0error/1skip（48实际执行）|build-result.json、maven-verify.log、Surefire XML；没有重新部署|
|最初沙箱失败|同隔离构建在EAR ZipFS写入限制；RealApiIT连接权限失败|后经审阅提升执行成功|sandbox日志保留；不能把环境权限拒绝算代码失败|
|补skip|run_catalog_fixture_probe.ps1，复制7fixture后直接原JUnit方法|17:38:37单例实际通过，无Assume跳过|catalog-fixture-inputs/result/log；内存repo，不能改写verify原1skip|
|独立只读IT|run_additional_checks.ps1 显式RealApiIT|14:49:55 1例通过|real-it-result.json/log；默认verify不包含*IT|
|前端回归|三项Node VM/mock脚本|三个exit0|node-test-results.json；不是浏览器全覆盖|
|契约探针|run_contract_probe.ps1|已有MEMBER缺version->INVALID_INPUT；version3->200|contract-probe.log；内存repo，不写现网|
|构建部署关系|compare_artifacts.py；C archive/hash读取|WAR2460/EAR1175 class全部一致；1416输入未变|不是新旧整包hash相同；C既存target/deploy整包hash相同|
|启动前读取|readonly_http.py|沙箱Permission10013、随后17:34连接拒绝|两个带时间旧结果；用户忘启动，非项目故障|
|当前HTTP|readonly_http.py；readonly_details.py|17:42和17:54共20GET，预期200/400/401/404均记录|results.json/detail-results.json；Tomcat根404单列，不等于应用坏|
|跨容器日志|readonly_details.py筛本轮requestId|25条匹配日志摘录，含门户和WF对应|request-id-log-chain.json；门户提前拒绝的重复查询不必出现WF|
|当前服务|C进程端口查询、DS enabled/test-connection-in-pool|17:51三进程四端口、DS success|restarted-process-ports-20261009_175152.json、restarted-datasource-test.txt|
|浏览器|本轮CUA首页/比赛/球员/能力详情读取与截图|已实际显示数据、雷达图；采集warn/error为空|evidence/browser/*.png/*.txt/console.json；未登录写入|

未执行：正式导入、账号/授权更新、模拟成交、并发故障注入、停服恢复、数据库迁移/重建、IDE实际部署、学生报告/原生模型打开。已有历史测试不混入本轮。只读GET与连接池测试可能产生正常服务日志/连接，并非业务整改。
''')
save('12_REMEDIATION_PRIORITIES.md','''# 问题与最小整改优先级

本轮不实施以下改动。没有为排除项制造缺陷，也不推算扣分。明确工厂/门户模式缺口可能阻断其对应实验验收；其他“重要”不自动等于课程不及格。

|顺序/优先级|要求/问题|具体最小动作与涉及模块|依赖/老师确认|验证|
|---|---|---|---|---|
|1 重要|PATTERN-005-PRODUCTION、006-BUILDER|保留远程定位器；设计Cloud上下文/领域接口/真实工厂，PortalBuilder/UserFacade把用户服务组合变成门户配置并被前端消费|先Q02/Q06确认精确形式与原Cloud|服务选型、未知服务、上下文隔离、权限导航、真实跨EJB调用；不得只改名|
|2 重要|API-002-MEMBER|Identity提供OWNER可读成员版本；personal.js传真实expectedVersion，定义重复添加/恢复语义|无须老师确认修功能，实施另轮|新成员、重复成员、inactive恢复、过期version、非OWNER；隔离DB/EJB与浏览器|
|3 重要|ARCH-005/006/008|写足球俱乐部/球迷/监管/维护角色与组织服务映射；补认可范围内组织生命周期|依赖Q02|两空间允许/拒绝矩阵，确认所有对象和查询均受权限限定|
|4 重要|STACK-004-DEPLOY、LAB操作|独立端口配置当前工程MyEclipse导入/构建/部署；逐指定选项执行|不要覆盖现网；版本兼容先检查|IDE真实Console、Runtime、运行结果及Maven设置；CLI不替代|
|5 重要|STACK-005、LAB-020|先提交版本/环境变量差异给老师；接受替代则记录确认，严格5.6才拟备份隔离迁移方案|Q01/Q04，严禁仅为截图降级正式库|确认记录+隔离兼容性与回滚方案|
|6 重要|REPORT-005-PACKAGE|确认要提交当前版本后重打ZIP与文件hash清单，保留旧包|待确定交付版本；不是审计自动写交付物|关键源码、WAR/EAR与部署字节一致性|
|7 一般|API-002/006、B-F02|补逐接口前后置、错误、权限、事务、版本、幂等及非功能；前端保留原command key并查询回执|先明确重试语义|模拟超时/已提交未知结果、旧版本与同key不同payload，不能只测正常200|
|8 待审|MODEL-*、REPORT-*|实际内容本轮排除，只保存各项验收标准，不基于未审内容要求重做|Q03/Q05/后续范围授权|未来若审则逐模型/模板条目真实检查；截图脱敏且不伪造|
|9 动态证据|ARCH-007-JTA-LIVE、005-ISOLATION|建立独立DB/端口验收环境进行回滚、并发、幂等、重启、租户隔离|依赖环境隔离；不得重置正式库|确认数据库前后状态、回执和日志，失败不能仅由内存mock证明|

源码额外待证：身份管理员/成员更新响应在提交前无显式flush，其version是否已更新需容器测试，暂不定性缺陷。数据库40表无FK仅是事实，原文未强制SQL FK，不能直接判课程不符合。公网TLS/生产运维不在本轮已验收范围，不提出无依据的课程必交清单。
''')
save('13_TEACHER_QUESTIONS.md','''# 待老师确认的问题

|ID|精确依据|需确认的问题|确认前处理|
|---|---|---|---|
|Q01|S1p19/24 MySQL5.6；p43/S2§2.4只称MySQL|当前5.7.44可否替代5.6？|产品/实际查询A，版本E；不自动降级|
|Q02|S1p9；S3p21/22/69；S4s41/45/47–49|足球单领域选题中Cloud/ICloudService/produce、Builder/UserFacade是否需指定接口形式？“至少企业教育医疗政府”要交哪些演示？组织/部门/岗位/监管服务覆盖到哪里？|承认核心模式语义要求；四领域形式E，不抹去工厂实质C|
|Q03|S2p3§1.3；S1p9/43/69/70|70台及规格/安全/IPv4IPv6是逻辑建模、仿真，还是必须启动70实体/虚拟实例？|实际模型D排除；本机三进程不冒充70节点|
|Q04|S1p30/80/81，S2§2.3|脚本进程级JDK8能否代替全局变量步骤？IDE勾选和版本差异允许何种等价证明？|运行A/指定操作D或B分别记|
|Q05|S1p13；S3p67/69|10月7实验一试填模板、9月15团队反馈是否调整？12月24是课堂安排还是具体提交截止？|保留三个不同用途日期，未查记录不判逾期|
|Q06|S1p42/116；S4s7|原Cloud工程源码/后续实验模板录屏从何取得？现工程能否作为适配，AI选做验收是否仅针对选做者？|五文件未包含，不能编造等价批准或全部细则|
|Q07|S2p4§3.1/4.1；S1p89/103|Tomcat默认欢迎页能否以本应用成功页面证明，还是需原根欢迎页？|当前根404、应用200；不是服务停机|
|Q08|S2封面Lab#6；S1p9–11/S3p65五实验|Lab#6是否模板残留？|不增造第六次实验|
|Q09|S1p30/32/35/88/90；p43汇总|旧SDK6u2、Tomcat7ZIP/9.0.50截图、JBoss6.1与JDK8/Tomcat9/WildFly10的混排如何解释？|采用反复出现主线，保留冲突，不按文件名日期定优先|
|Q10|S3p69；S5p3/4；S4s3|全班团队总数5/6等材料不同，最终组织表如何确定？|不影响单队10–11人、负责人/副组长等明确条目；行政D|

报告命名、提交渠道、额外“总结/问题解决”栏目，五份原文未发现明确统一硬要求，不先创造违规；若有补充通知，读到后才能修改基线。PD16.7为教程而16.5为实验主线，教程日期不覆盖实验要求。
''')
save('14_PREVIOUS_AUDIT_COMPARISON.md','''# 与2026-09-28旧审计的变化

旧报告在本轮独立基线与源码/运行证据形成后才读取，路径docs/COURSE_COMPLIANCE_20260928.md。旧材料中涉及实际学生报告/PD模型的内容不进入本轮证据或最终判定；以下只比较论题与当前可验证事实。

|旧论题|本轮重新判断|变化类别/矩阵|
|---|---|---|
|核心Java栈、跨容器链|真实栈仍在；新增完整隔离构建、逐class一致性、20GET、浏览器和跨容器requestId|仍成立并加强证据；STACK/ARCH|
|ICloudService/produce|真实定位器参与调用，但生产语义仍缺|仍存在；PATTERN-005-PRODUCTION C，不说工厂死代码|
|PortalBuilder/UserFacade|静态前端已改版；角色显隐和普通Facade依旧不具完整门户构建语义|部分能力存在、核心缺口仍在；PATTERN-006-BUILDER C|
|多组织/租户|workspace/member/owner/club后端约束本轮确认；不是完全无隔离；组织治理映射不足|部分符合；ARCH-005/006/008；动态D|
|PowerDesigner/五参考模型|实际原生模型排除，不能继承旧“未找到/没有”|当前D；理论分类不能全部升强制|
|MyEclipse|新增实际Runtime配置/安装版本证据；当前工程导入构建发布仍未证|部分证据增强，DEPLOY D；不说完全未配置|
|70节点|当前仍本机三进程；实际模型排除，部署规模解释E|纠正不能沿用“没有模型”结论；MODEL-008-SCALE E|
|MySQL5.6/5.7|当前SELECT5.7.44且DS连接成功；教师允许替代未证|仍需确认E；不能从兼容倒推出许可|
|原Cloud工程|五资料未附源码；本轮八模块源码和已检范围未建立原工程适配依据|D/E，不笼统宣称全机不存在|
|报告截图/个人团队成果|实际报告全部排除；模板要求保留；团队/考勤记录另D|旧缺失与具体内容结论不沿用|
|前端与数据修复|目前HTML/CSS/JS，当前WAR资源和部署一致，业务计算仍在EJB；抽样页面运行|不能拿历史头像/数据全量审查替代课程合规|
|测试41全过|本轮verify49含1skip，独立fixture补1、IT1、Node3；不同测试范围|不可比较成统一通过率，不沿用旧零跳过|
|新增具体问题|已有MEMBER版本请求不一致；旧ZIP重点文件过时；命令回执UI恢复静态差距|API-002-MEMBER C、REPORT-005-PACKAGE B、B-F02|

旧报告曾把“参考模型材料不完整”或模型未找到描述得较宽；本轮对方法/示例/明确模型要求分别登记，并因最新范围排除不评内容。日期只识别原文件，不自动确定通知优先级。未声称旧报告所有结论错误，也不把它当作本轮要求来源。
''')
save('README.md','# 课程审计交付入口\n\n先读01_AUDIT_REPORT.md，再按05_TRACEABILITY_MATRIX.csv或.json追溯每条要求。02–14为本次至少14类交付物，agents为分工原始证据，source/evidence/scripts为可复查提取、运行记录和脚本。\n\n本轮无业务整改；实际报告和PD原生模型按用户要求排除。冻结MAIN_CHECKPOINT/子Agent checkpoint为历史停止断点，不是当前状态。唯一持续进度位于工作区项目统一进度.md。\n')
print('reports written')
