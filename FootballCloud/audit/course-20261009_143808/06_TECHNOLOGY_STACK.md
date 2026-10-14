# 实际技术栈逐项对照

矩阵锚点REQ-STACK-*、REQ-ARCH-001～004/007。安装、配置、编译、部署、运行、实验截图分栏见 agents/C/stack-specification-crosswalk.json 和 C_ENV_DELIVERY_AUDIT.md；后者为完整技术栈附表，不以产品存在替代操作。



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



最新进程以17:51快照为准：Tomcat9628、WildFly27644、MySQL28088。早先进程号均为各自时间点。JavaEE API7.0、Servlet编译3.1/容器4.0、EJB3.2、JPA2.1、JTA1.2、JDBC驱动5.1.49(4.2)见C规格交叉表。课件没有固定所有API小版本；生产无JSP，不据理论列举就要求全部改JSP。前端HTML/CSS/原生JS由WAR提供，没有Node后端替换Java链。