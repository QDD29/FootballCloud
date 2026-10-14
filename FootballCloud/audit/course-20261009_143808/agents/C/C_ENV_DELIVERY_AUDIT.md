# C 环境与交付审计

本轮观测日期为 2026-10-09（Asia/Hong_Kong），包含14:xx初次核验、17:36恢复核验与17:51用户启动后的再次核验。最新真实运行链为 JDK8u504 → Tomcat9.0.24 门户 → WildFly10.0.0.Final → MySQL5.7.44；17:51:53实际进程与四端口均存在。已有门户 WAR、业务 EAR 与正式部署包字节一致的hash证据形成于14:xx，新构建class比较由B负责。MyEclipse2017已安装且Tomcat/WildFly运行时配置实际存在；当前FootballCloud在IDE导入、构建和部署仍未验证。MySQL5.6与当前5.7.44不同，需要按出处和实验范围确认替代。旧20260929交付ZIP门户代码与当前源码不同，不能作为当前版本交付证明。

用户在本轮过程中明确排除“实际实验报告和 PowerDesigner 原生模型”。与实际报告正文、嵌图、个人信息、原生模型内容、模型打开能力有关的项目统一为 **D 未验证：用户排除本轮实际内容审查**。此前已生成的中间提取物只保留过程记录，不用于本轮判定，不引用其内容或旧结论；参见 USER_SCOPE_EXCLUSIONS.json。老师原始 DOC 模板仍属审计依据。

## 依据与范围

- 阅读唯一 AGENTS.md 与统一进度顶部；进度只是检索入口，未拿历史通过代替本轮通过。
- 亲自读取老师 S1 PDF 的环境相关页文本及第19、20、30、31页图像，核对第14、24、29、43、51、72、79、90、106页文本；原 DOC 模板 source/S2/body.txt 与 structure.json 全文复核。
- 本子任务不独立声称完整覆盖五份教材。全课程要求归类由 A 与主 Agent 整合，以下 C- 编号是证据观察编号，不代替统一 REQ 编号。
- 工作区搜索：`rg --files --hidden D:\云服务工程项目`，搜索名录已保存；包含隐藏路径，未加 `--no-ignore`，受 rg 默认忽略规则限制。安装检索扩展至实际 runtime 父目录、MyEclipse 安装/最近工作区以及 Windows 卸载注册表。初始对模型扩展名的搜索不完整；不据此下全局不存在结论。用户排除模型后不继续内容搜索。
- 未启动、停止、迁移或覆盖正式应用；仅版本查询、进程/端口、配置、归档、数据库 SELECT。C 的写入均为该审计子目录。

## 实际技术栈

|项|老师原文与属性|本轮实证|判断与边界|
|---|---|---|---|
|JDK / Java|S1 p20、p29、p43：JDK1.8；安装配置p30|`java`和`javac`均1.8.0_504；两个Java服务进程真正来自同一JDK8；项目class major52|版本 A 符合；SDK安装文件名在p30与标题存在历史示例混用，不能强制固定补丁341|
|JAVA_HOME / CLASSPATH / PATH|S1 p30列三变量的指定操作|User和Machine JAVA_HOME/CLASSPATH空；默认Oracle javapath文件版本25.0.2；tools/build.ps1第4行只设置进程JAVA_HOME到8u504|指定全局操作 B 部分符合/替代口径 E；当前构建和业务进程并未使用Java25|
|Java EE|根POM第6行javaee-api7.0；课程泛称J2EE|项目javax Java EE7 API，EJB3.2插件；WildFly真实启动|已证实际产品和配置；教材没有因此强制所有Java EE SDK安装器或固定Java EE规范版本|
|Maven|S1 p20/p43列MAVEN；DOC2.3要求Maven界面截图|显式CLI3.9.16，运行查询Java8u504；IDE prefs为EMBEDDED|CLI安装版本 A；IDE版本/使用 D，截图 D 用户排除；已拆子项，不把排除当缺项|
|Tomcat|S1p20/p43 Tomcat9.0，p20图9.0.24；DOC3.1/4.1|ServerInfo9.0.24；进程22996，localhost8088；base为当前FootballCloud|版本和当前进程 A；IDE部署、报告截图 D|
|WildFly|S1p20/p43 WildFly10.0；DOC3.2/4.2|进程11908，localhost8080/9990；当前base日志13:35启动10.0.0.Final，FootballPU/FootballDS/远程EJB绑定|产品、当前进程及加载 A；全业务执行由主Agent运行验证；IDE部署/截图 D|
|MySQL|S1p19 MySQL56、p24 MySQL5.6；p43只MySQL，DOC2.4未规定版本|真正mysqld26096来自恢复目录；本轮服务器SELECT VERSION=5.7.44|版本替代 E 待老师确认；数据库产品使用 A，不把兼容性当课程许可|
|JDBC|课程JNDI/JPA数据链；明确固定驱动版需统一要求清单确认|部署jar manifest实现5.1.49/JDBC4.2，log11683成功加载；DS指定该驱动|实际版本充分，驱动硬性版本若未明确不能臆造|
|MyEclipse|S1p43 MyEclipse2017；DOC2.3、4.1、4.2|安装features201705；真实最近workspace配置Tomcat9和WildFly10；IDE VM自带8u112|安装及运行时配置 A；最近workspace仅Servers，未找到FootballCloud项目导入证据；不能断言所有其他工作区没有；工程导入、构建和发布 D|
|PowerDesigner|S1p43 PowerDesigner16.5，DOC1.1“安装并打开”|卸载注册表16.5.3982，D:\PowerDisgner\PdShell16.exe版本16.5.0.3982|安装和产品版 A；打开、实操、模型内容 D（用户排除）；已拆子项，不因排除判B|
|Servlet/JSP/EJB/JPA/JTA|课件及后续实验分项|现WAR有ApiServlet、CloudServiceFactory、SecurityHeadersFilter；部署日志有FootballFacade Remote、FootballPU、Hibernate5.0.7|仅证加载/产物，不用版本清单代替语义和完整调用；源码专项由B复核|

安装查询见 versions-command-output.txt、software-registry.json；当前进程与端口见 process-snapshot.json、listening-ports.json。版本查询中的 Maven 本机CMD出现一次 `Access is denied.` 和GBK路径乱码，但随后确实输出Maven和Java版本；没有把该调用写为构建成功。默认Oracle `java -version`本轮未及时返回，已结束本轮查询，仅以可执行文件VersionInfo=25.0.2记载默认路径，未声称默认Java命令运行验证成功。

## 运行与部署证据

|项|本轮值|证明范围|
|---|---|---|
|Tomcat|127.0.0.1:8088，PID22996，JDK8u504|当前本机进程，不能算虚拟机/多节点集群|
|WildFly|127.0.0.1:8080、9990，PID11908，JDK8u504|业务组件另一个Java进程，不能算独立物理机|
|MySQL|127.0.0.1:3306，PID26096，5.7.44|当前数据库实例；本轮未改数据|
|门户WAR|SHA256 `113df51438897b814b7e59cc811748f5a1a197110d4c1ccf6fc904346d9fa090`|14:21:02既存target和正式webapps包一致，不是C本轮新构建|
|业务EAR|SHA256 `1a86b9829341682a287e45446dd2a810baa41d1fe8c944816c0fc9637c7c70e5`|10:44:45既存target和正式deployments包一致，不是C本轮新构建|
|门户重点资源|index.html/app.js/media.js源码、WAR内、正式exploded目录hash一致|三项当前前端资源字节一致，其他资源由主Agent进一步核验|
|项目字节码|所有项目classes major52，WAR/EAR manifest Build-Jdk-Spec1.8|Java8目标兼容信息；不证明本轮构建使用哪个JDK补丁|
|Jackson2.17.3|较高major位于module-info或META-INF/versions|不能只因归档含较高字节码而认定Java8不兼容；本轮实际调用仍需运行证据|

正式部署 `.runtime/wildfly/configuration/standalone.xml` 第144—148行指定 `java:/jdbc/FootballDS`、开发库、5.1.49驱动和 `TRANSACTION_READ_COMMITTED`。数据库只读元数据的新CLI连接默认 `REPEATABLE-READ`，这是不同连接，不能拿它反证WildFly业务连接隔离。DS实际连接隔离未在C动态查询。40表全InnoDB、utf8mb4_unicode_ci；本轮schema外键约束元数据为空。物理约束缺失是事实，是否与课程/业务验收冲突须由要求矩阵和业务源码判定，不能凭此自动判课程不符合。

日志中13:35启动/绑定证据是今天此前启动的既存日志，本轮亲自读取而不是本轮重新启动。14:22—14:23业务日志为此前媒体/页面验收，不算本輪C发起的API验证。主Agent负责新的GET链路与浏览器验证。不能以日志尾有200或health=UP替代全部功能验收。

## 交付ZIP一致性

`D:\云服务工程项目\交付包\FootballCloud_完整项目与说明_20260929.zip` 共1653条，834476100字节，本轮SHA256 `39dec6acc90caaa093b78252febd541710ac8a2ca2b41eb2aa90b054140a19e5` 与伴随.sha256一致。包内重点文件hash与当前比对：index.html、assets/app.js、assets/media.js、TECHNICAL_ARCHITECTURE.md均不同；根POM及FootballFacade.java相同。ZIP是内容过时，不能只凭文件日期判断，也不能说所有后端代码都过时。

本项依据用户要检查现交付物，属于当前版本交付一致性重要问题；不是老师另行规定9月29日这个ZIP必须提交。最小建议是在确认提交版本后更新完整交付包、清单与hash，再比对包内WAR/EAR、源码与正式部署，原旧包保留。本轮只给建议，不更新包。

## 模板栏目、模型与截图

原老师S2是旧DOC，主Agent Word COM取得4页、1表、0InlineShape、0Shape；正文与页码StoryRange均提取。其栏目必须保留明确归类，老师成绩与评语不是学生自行打分项。老师模板正文没有单独“问题与解决方法”“实验总结”的空栏目，不能凭通用报告惯例补成强制缺项。

|老师模板项目|准确验收对象|本轮判定|
|---|---|---|
|封面身份栏|学号、姓名、班级、小组成员、日期、报告题目|D 用户排除实际报告内容审查|
|1.1|PowerDesigner安装、Finish、初始界面截图|安装A；打开/截图D 用户排除|
|1.2|智慧XXX场景图的基础设施、虚拟化、三云层、组件/接口、Internet、4类用户|D 用户排除原生模型和报告图内容审查|
|1.3|70台、指定规格、IPv4/IPv6、安全机房、网络互联，4项结果图|D 用户排除原生模型/报告结果图；逻辑建模与必须实际70节点的口径E须老师确认，当前仅证本机3进程不能作70节点证据|
|2.1|PowerDesigner基础设施/运行时/开发平台/中间件PaaS图|D 用户排除模型|
|2.2/2.3|Visual Studio WCF与MyEclipse二选一；所选路线安装、Maven、Startup/Shutdown截图|IDE安装/配置部分A；实操、截图、报告完整性D 用户排除；未选WCF不可直接列缺项|
|2.4|数据库连接与数据库详情图|实时连接/40表元数据A；两图D 用户排除|
|3.1/3.2|Tomcat和WildFly运行时主界面|当前进程/端口A；实际报告图D 用户排除|
|3.3/3.4|Visual Studio门户/核心内核开发环境，原文标可选|所选Java路线F不适用；不能当强制缺项|
|4.1|MyEclipse Tomcat Runtime配置、IDE启动Console图、访问结果|真实配置A；当前FootballCloud工程在IDE发布D；报告图D 用户排除|
|4.2|MyEclipse WildFly Runtime配置、IDE启动Console图、访问结果|真实配置A；当前FootballCloud工程在IDE发布D；报告图D 用户排除|
|报告问题/总结|模板没有独立明确栏目|不能评作明确必交缺项；若其他文件另有要求由A合并|
|文件名/个人团队|原模板名含学号_姓名_班级，可作命名线索|实际身份、个人团队分工、实际文件名合规D 用户排除，不仅凭模板名定强制命名规则|

实际截图真实性、清晰度、错误、敏感信息和当前项目对应性全部留D，不复用限制到达前查看过的截图内容。主Agent本轮新浏览器证据为独立运行核验，与学生实际报告截图区分。

## 最小整改与确认

1. MySQL5.7替代5.6、脚本进程级Java环境替代全局变量、70节点逻辑建模还是实部署：先引用S1p24/p30、S2§1.3/2.4向老师确认，禁止为审计降级/重装/清库。
2. 若课程要求当前FootballCloud必须由MyEclipse导入构建发布，补真实工程导入、相应JDK/Maven配置与IDE部署操作；目前证据仅证明安装和服务器Runtime配置。需在授权的隔离验收环境执行，避免占用正式8088/8080。
3. 完成当前版本交付包核对与重打包；旧ZIP保留。依据本轮hash差异验证，不用更改文件名冒充新内容。
4. 实际模型/报告由用户排除，当前不提出由内容推导的整改，不声称缺少、齐全、通过或不通过。相关需求只能列验收条件与后续待审项目。

## 可追溯文件

- `process-snapshot.json`、`listening-ports.json`：真实进程/端口。
- `versions-command-output.txt`、`java-environment.json`、`software-registry.json`：版本、全局变量、安装信息。
- `ide-servers.xml`、`ide-runtime.prefs`、`ide-jdk.prefs`、`ide-maven.prefs`、`ide-project-list.json`：IDE配置，原路径和修改时间见active-artifact-metadata.csv。
- `deployment-hashes.json`、`packaging-inspection.json`、`delivery-zip-inspection.json`：部署/构建旧产物/ZIP一致性。
- `database-metadata.json`：本轮只读SELECT结果。密码使用MYSQL_PWD子进程内存环境，不写参数/文件/日志；默认沙箱10013失败后通过提升只读重查成功。
- `wildfly-current-relevant-log.txt`：带原行号、原日期的既存日志摘录。
- `stack-findings.json`、`model-findings.json`、`report-findings.json`、`screenshots-findings.json`：主Agent整合输入。

本子任务没有完成整套软件功能验收，也没有新构建源码。源码新构建及正式部署class比较由B负责，C不重复；真实GET由主Agent执行。

## 恢复后时点复核与规范版本补充

17:36:52快照的项目Java/MySQL进程与3306/8080/8088/9990监听均为空。用户随后明确刚才忘了启动服务器，现已启动。故这是服务未启动时点，不认定项目缺陷，也不覆盖旧快照。17:51:53再次只读观测：MySQL28088、WildFly27644、Tomcat9628；四端口均监听localhost，两个Java服务仍实际使用JDK8u504。证据C-EV-030保留17:36记录，C-EV-033为启动后的最新快照。主Agent成功GET另见其运行证据，C不代替其业务判定。

17:40:48既存最新启动日志重新绑定FootballDS，17:40:53加载驱动/EAR并完成WildFly启动。C在17:52后通过本地管理CLI仅执行`read-attribute(name=enabled)`与`test-connection-in-pool`，分别success/true与success/[true]。只读测试未改变数据源配置、业务数据或服务状态，未输出security块或凭据；完整资源read-resource没有执行。证据C-EV-034、C-EV-035。

|规范/组件|构建配置与源码|容器/运行产物核验|判定边界|
|---|---|---|---|
|Java EE|根POM:6 `javax:javaee-api:7.0` provided；EAR POM:1 schema7|WildFly10 API模块；部署中两个EJB模块|实际构建基线7明确；课件J2EE技术介绍未独立要求某固定规范版本|
|Servlet|web.xml:2 version3.1；ApiServlet.java:4/5真实映射与HttpServlet|Tomcat servlet-api manifest规范4.0、实现4.0.FR|目标描述符3.1与容器4.0不同信息，不误报成冲突；业务入口由主AgentGET验证|
|JSP|欢迎页index.html，搜索范围football-portal/src/main/webapp未找到.jsp|Tomcat jsp-api manifest规范2.3|容器支持JSP不等于源码使用JSP；S1p27 Servlet/JSP列表是技术介绍，不能自动强制同时用JSP|
|EJB|根POM:15 ejbVersion3.2；服务/持久化POM:1 packaging ejb；FootballRemote.java:3 @Remote|WildFly EJB API manifest规范3.2；已有Remote绑定日志|安装/配置/绑定已证；核心业务与契约判定见B|
|JPA|persistence.xml:2 version2.1，FootballPU；RealRepository.java:11 @PersistenceContext|WildFly Hibernate JPA API manifest2.1，Hibernate运行日志5.0.7|JPA API2.1与Hibernate实现5.0.7不是同一版本字段；实际操作要求REQ-ARCH-003需业务链证据|
|JTA|persistence.xml:2 transaction-typeJTA；EJB服务；Facade.java:4 NOT_SUPPORTED；PublicationRepository显式REQUIRES_NEW|WildFly transaction API manifest规范1.2|不能把整个Facade宣称单一事务，也不能只因入口NOT_SUPPORTED说无事务；B核具体服务事务边界|
|JDBC|Maven模块不把MySQL驱动打入EAR；服务端单独部署5.1.49，DS:146指向该驱动|jar manifest实现5.1.49/规范4.2；DS最新连接池测试true|JDBC规范号与驱动实现号区分；固定驱动版非五材料独立强制要求|
|JNDI/DS|persistence.xml:2 java:/jdbc/FootballDS；standalone.xml:144启用、145URL、146驱动、147READ_COMMITTED、148校验|最新DS binding日志与连接池测试|配置、池连通和业务调用分别记录；没有输出用户/密码|

WildFly Servlet API安装jar文件名/Implementation-Title标3.1，但Manifest Specification-Version为3.0，是产物元数据自身不一致。原字段完整保存在runtime-api-manifests.json，不凭其中单字段宣布容器降成Servlet3.0。本项目实际门户由Tomcat提供，web.xml3.1和Tomcat4.0证据独立。

证据编号与精确绝对路径/行号现集中于evidence-index.json；C-观察编号已映射A的候选REQ编号，并标清候选解释需主Agent复核。S1p27的API列表为课程技术介绍；JNDI/JPA来自S1p9实验五明确要求，不能从JTA/JSP被提及直接扩为必做独立功能。MyEclipse安装/Runtime配置的A子项不等于REQ-LAB-012/015 IDE Console实操已完成；实际报告截图仍排除D。

最小整改/确认清单见remediation-and-questions.json。全部建议未实施：保持Java8现有构建链，在老师认可口径后补IDE真实操作；确认MySQL5.7替代与全局变量配置要求；重制当前版本交付包前先确认提交范围；不针对用户排除成果推导整改。
