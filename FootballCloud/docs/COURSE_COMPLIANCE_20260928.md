# 足球云课程要求复核（2026-09-28）

**结论：现有 Java 技术栈和门户—业务组件—数据库部署链与课程主线吻合，可以继续保留；但课程设计模式、建模成果、IDE 实操与实验报告证据尚不完整，不能认定“全部满足老师要求”。** 本次完成资料重读与代码、构建、健康检查核对，未通过改类名、补空壳或模拟截图把缺口标成完成。

## 1. 原始资料与阅读范围

资料目录：`D:\云服务工程项目\老师下发的参考资料和作业`。递归清点共 5 个文件，没有遗漏的子目录文件。

|代号|原文件|完整范围|
|---|---|---|
|L|[云计算平台和环境的搭建、配置、与部署机制](<D:/云服务工程项目/老师下发的参考资料和作业/1 云计算平台和环境的搭建、配置、与部署机制20260924 (1).pdf>)|117 页|
|C0|[云服务工程概述](<D:/云服务工程项目/老师下发的参考资料和作业/C0云服务工程概述（Overview）20260910.pdf>)|72 页|
|C1|[云服务工程概述与基础](<D:/云服务工程项目/老师下发的参考资料和作业/C1云服务工程概述与基础20260917 (1).pdf>)|91 页|
|P|[SOA 设计基础和云计算开发环境与平台](<D:/云服务工程项目/老师下发的参考资料和作业/C1+2SOA设计基础和云计算开发环境与平台20261001.pptx>)|84 张，含隐藏页 14、37、40、81，以及备注、SmartArt 文字|
|W|[实验一报告模板](<D:/云服务工程项目/老师下发的参考资料和作业/学号_姓名_班级一Cloud Service Enginee (1).doc>)|Word 只读排版导出 4 页，正文、表格及 StoryRanges|

累计 280 页 PDF、84 张幻灯片、4 页 Word。PDF 逐页提取；PPT 按真实幻灯片顺序读取正文和关联备注；旧 DOC 使用 Word 只读打开。全部页面渲染并进行本地 OCR，补读图中新增内容。PowerPoint 常规 PDF 导出只有 80 页，已单独导出并补读 4 张隐藏页，报告中的 P 页码始终使用原 PPT 页序。

重要要求页另做图像核对：L 第 9、13、67、70 页，P 第 41、42、44、45、47、50 张，W 第 3 页。**未把全部 368 页都声称为逐张人工视觉验收**；低分辨率菜单、旧技术架构小字仍可能存在 OCR 误识别，不据此推导新增硬性要求。正文、备注与 OCR 补充已完整读过，不把外链教程、视频视为本轮已观看内容。

原件没有修改；5 个 SHA-256 复核全部一致。清单、逐页原文、OCR、渲染、复现脚本保存在 [审计目录](<D:/云服务工程项目/FootballCloud/audit/course-20260928>)。

## 2. 要求与实现对照

判定含义：“符合”限于本行证据；“部分”表示已有实现但不足以覆盖该要求；“待证”不能计作完成。理论介绍与课程示例不自动等同于每个项目必须全量实现。

|课程要求与出处|当前项目证据|判定及后续|
|---|---|---|
|领域云服务选题；包含文体等方向（C0 第 12、69 页）|足球云提供英超赛事、球队球员、FC 属性、个人空间和模拟交易|方向相容；未验证老师对小组选题的正式确认。资料没有要求必须覆盖多个足球联赛|
|JDK 1.8、Maven、MyEclipse 2017、Tomcat 9、WildFly 10、MySQL（L 第 19–43 页；P 第 6–7 张）|Java/javac 1.8.0_504；Maven 3.9.16；Tomcat 9.0.24；WildFly 10.0.0.Final；MySQL 5.7.44；八模块 Maven 工程|核心版本路线符合；MySQL 小版本及 IDE 实操见下文|
|J2EE 多层：客户端、Web、EJB、EIS（P 第 65–72 张）|浏览器 → Tomcat WAR/Servlet → 远程 EJB → JPA/JTA → MySQL；WildFly EAR 单独打包|符合该分层主线；不能因此声称已部署实际多机云集群|
|Lab 3 工厂模式、Lab 4 组件接口、Lab 5 JNDI/JPA 集成（L 第 9 页）|已有 `FootballRemote`、`@Stateless`、`@EJB`、JNDI 查找、JPA 数据源；健康请求实际贯穿业务与数据库|组件和持久化链符合；工厂设计模式部分符合，见问题 A|
|`Cloud` 上下文、`ICloudService`、`CloudServiceFactory.produce` 及具体领域服务（P 第 41–42、82 张；C0 第 21–22 页）|现有 `CloudServiceFactory.service()` 执行 JNDI lookup，另生成导航；不存在 `ICloudService`、`produce` 领域生产流程|明确缺口；现有类更接近服务定位器，不能凭同名认定课程工厂完成|
|多租户门户、`PortalBuilder`、`UserFacade`、门户组成（P 第 47–49 张）|已有登录、角色导航、页面与业务 Facade；无对应的门户装配抽象|部分；业务 `FootballFacade` 不等于面向用户的 `UserFacade`|
|多组织与用户、岗位、角色、责任、业务服务（P 第 43–49、52、55–56 张）|workspace/member、模拟场景、俱乐部管理者和访问控制|部分；球队资料目录不等于租户组织。组织注册、部门岗位等课程模型尚无完整映射|
|PowerDesigner 建模；应用场景含基础设施、虚拟化、IaaS/PaaS/SaaS、接口、网络、四类服务参与者（W 第 2 页 §1.1–1.2；L 第 65–70 页）|已有源码模块和 Markdown 设计说明；未找到足球云 PowerDesigner 原生模型及其实际操作证据|待补，不能用网站截图代替建模成果|
|70 台 IaaS 节点及规格、网络、安全、互联（W 第 3 页 §1.3；L 第 68–70 页；P 第 64 张）|当前开发部署为本机独立进程；没有 70 节点足球云模型和运行证据|缺口；至少要补明确的 70 节点逻辑模型。是否需实际启动 70 台应依据课堂验收口径，不能擅自降低要求或伪称部署完成|
|PRM/BRM/SRM/TRM/DRM、多视图和 UML/SOA/SCA 建模（P 第 8–39 张；C1 第 66–89 页）|有业务、契约、实体和运行说明，但未形成逐项关联的课程建模交付件|设计材料不完整；五参考模型是课程方法，不能把联邦政府示例中的全部组件数量变为足球云需求|
|接口规格含操作、签名、语义、前后置条件、非功能性质与交互（C1 第 87 页）|`FootballRemote.execute(ApiRequest)` 加 API 文档、领域规则、错误码|部分；可追溯到业务接口，但课程级服务组件图、时序图和前后置条件说明仍需整理|
|MyEclipse Maven、服务器运行时和启停配置、Console、网页、数据库实测截图（W 第 3–4 页；L 第 81、85、103、110 页）|MyEclipse 已安装；本轮仅 CLI 构建和在线健康检查|未验证 IDE 导入、编译、部署、Console。不能把 CLI 成功写成 MyEclipse 验收通过|
|原 Cloud 工程的编译与部署（L 第 42 页；P 第 7 张）|新建 FootballCloud 工程可构建；已有教学 CloudPortal/CloudCore 记录|原 Cloud 源码未在本资料目录及已检查的工作区、桌面教学目录中找到。部署目录或同名演示入口不能替代源码核验|
|实验成果、团队与个人报告及实际截图（C0 第 64–68 页；W 第 1–4 页）|已有开发验收日志、API/部署文档；不是完整课程报告包|待补。评分包含平时 10%、实验 20%、课程大作业 70%；代码能运行不等于报告完成|
|AI 编程可选，原工具链仍需验证（L 第 9、42、112–116 页；P 第 6–7 张）|本轮保留实际工具命令、源码核对、构建和健康证据|AI 不替代 MyEclipse/PowerDesigner 交付；人工审查等历史步骤不补造|

## 3. 当前真实架构与验证

```mermaid
flowchart LR
  Browser[电脑浏览器 HTML/CSS/JS] --> Portal[Tomcat 9 · football-portal WAR]
  Portal --> Factory[CloudServiceFactory · JNDI 服务查找]
  Factory --> Remote[FootballRemote · 远程 EJB]
  Remote --> Business[WildFly 10 · football-paas EAR / 领域 EJB]
  Business --> Persistence[JPA 2.1 / JTA · FootballPU]
  Persistence --> DB[(MySQL · java:/jdbc/FootballDS)]
```

关键实现：[根 POM](<D:/云服务工程项目/FootballCloud/pom.xml>)、[工厂现状](<D:/云服务工程项目/FootballCloud/football-portal/src/main/java/cloud/football/portal/CloudServiceFactory.java>)、[API 入口](<D:/云服务工程项目/FootballCloud/football-portal/src/main/java/cloud/football/portal/ApiServlet.java>)、[远程契约](<D:/云服务工程项目/FootballCloud/football-contracts/src/main/java/cloud/football/contracts/FootballRemote.java>)、[业务 Facade](<D:/云服务工程项目/FootballCloud/football-services/src/main/java/cloud/football/service/FootballFacade.java>)、[持久化配置](<D:/云服务工程项目/FootballCloud/football-persistence/src/main/resources/META-INF/persistence.xml>)。

本轮实际执行并保留结果：

- `tools/build.ps1 -Goal verify -RealData -Offline`：2026-09-28 20:32:49 构建成功，耗时 33.512 秒，产生 WAR/EAR。14 份本轮 Surefire 报告合计 **41 tests / 0 failures / 0 errors / 0 skipped**。日志：[build-verify.log](<D:/云服务工程项目/FootballCloud/audit/course-20260928/build-verify.log>)。
- 八模块直接依赖图无环；门户 Java 源码无 JPA/EntityManager/Repository/DAO 引用，门户内部模块依赖只有 contracts。属于静态边界核验，不是运行时类加载追踪。
- GET `http://127.0.0.1:8088/football-portal/api/v1/health` 返回 HTTP 200、UP；结合 `/health` 在 EJB 中读取 `publication.active()` 的实现，确认当时已部署实例能访问 JPA/MySQL。
- 新构建产物本轮**未重新部署**；健康结果证明原在运行实例健康，不能冒充新产物的全量容器验收。`football-integration-tests` 构建有空 JAR 提示；41 项测试不包含本轮完整浏览器/事务/租户隔离回归。
- `java -version` / `javac -version` 实测 JDK 8u504，`mysqld --version` 实测 5.7.44；当前 WildFly 日志含 10.0.0.Final 启动记录。版本目录、POM、操作说明交叉核对，没有重装运行环境。
- 本轮未启动 MyEclipse、PowerDesigner，未进行全站浏览器验收，未新增账号、迁移数据库、导入业务数据或修改前端。

结构化证据：[verification.json](<D:/云服务工程项目/FootballCloud/audit/course-20260928/verification.json>)，可通过同目录 `verify_evidence.py` 重查。旧验收结果仍保留其原日期，不混成本轮测试。

## 4. 必须正确处理的差异

### A. 工厂与门户模式应补实质行为

P 第 41 张明确写出 `ICloudService` 和 `produce`，并写“至少包括企业云、教育云、医疗云、政府云”。不能直接宣布这四类全部可忽略。该处是通用平台教学模型，而 C0 允许具体领域选题：足球云应先建立真实领域服务抽象、上下文引用与工厂生产行为，并把是否需保留四类教学服务的交付口径列为待核对项。未经确认，不扩展四套无关业务，也不拿空类充数。

推荐保留现有 Tomcat/EJB/JPA 链，明确分离 JNDI 服务定位和领域服务创建；新增可实际驱动门户与权限导航的 Builder/Facade。验收必须含工厂选型、未知类型、用户权限和真实服务调用，避免只增加类名。此项尚未实施，本报告不把修正建议写成完成项。

### B. 建模与部署层级不能混称

W 明确列出 70 节点规格：每台 Intel i5 3.2GHz、4G 内存、100G 存储、IPv4/IPv6、Windows、防火墙/防病毒、安全机房及互联网络。L 第 9 页又强调 PowerDesigner 绘制模拟环境。需分别交付“课程逻辑模型”和“本机实际部署图”，标注哪部分仅为设计。当前机器上三个服务进程不等于 70 台虚拟机，也不等于弹性资源调度已实现。

workspace、模拟俱乐部与平台角色是可复用的业务基础，但目前没有完整的多组织治理模型。应先写足球领域映射：球迷/消费者、俱乐部业务人员、赛事或数据监管人员、平台开发维护人员；再逐项对应实际权限和功能，缺失项如实保留。

### C. 版本、示例与选做范围

- JDK 8u504 与资料中的 8u341 同属 JDK 1.8 主线；补丁不同不自动构成架构偏离。P 的早期 J2EE 1.4 架构图用于讲解；L 的 WildFly 10 安装材料对应 Java EE 7，现用 Java EE 7 与该运行时匹配，不应退回旧 API。
- L 有 Tomcat 7 下载示例/JBoss 6 旧地址与 Tomcat 9.0.24/WildFly 10 配置混排；采用汇总要求与实际安装版本 9/10，不能依据旧链接擅自降级。
- L 提及 MySQL 5.6，当前为 5.7.44：记录为**版本差异**，目前 JPA 构建与线上查询通过，但尚无老师确认“任意兼容版本均可”的证据。不要为了对齐文案重装数据库；严格指定 5.6 时需先制定备份和兼容迁移方案。
- PowerDesigner 安装主线为 16.5；16.7 是推荐学习教程的版本。MyEclipse 2017 必须补实际验证，安装目录存在不能代替导入/编译成功。
- W §2.2/§2.3 明确 WCF 与 MyEclipse 路线二选一，不必再实现 .NET/WCF。SOAP/WSDL/UDDI/BPEL/ESB 等属于 SOA 教学内容；本资料没有足够依据要求当前 Java 路线同时安装并实现所有技术。
- P 第 54、83 张包含 HTML/CSS/JavaScript 等前端技术；现有页面可以保留。没有依据要求放弃桌面设计、补手机适配，或把每个页面改为 JSP。

### D. 实验文档与缺失资料

L 第 13 页实际图像写明实验一交付时间 **2026.10.7**。这是该份文件的日期，不代表已确认后续课堂是否调整。

桌面教学目录已有 `云服务工程实验一报告_待填写信息.docx`：本轮读取正文，含 4 个内嵌图片，主题是智慧医疗，个人信息仍为空、末尾实测截图自查未勾选。其叙述不能证明足球云实际执行过 MyEclipse/PowerDesigner 操作。本轮没有修改它，也没有把未查看的内嵌图片作为通过证据。

给定资料只有 Lab 1 完整模板；P 第 83 张提及的实验二模板/操作录屏、后续实验详细材料和原 Cloud 工程源码没有随这 5 个文件提供。可依据 L 第 9 页继续做 Lab 2–5 的主线映射，但不能保证尚未提供的细则全部满足。W 封面列到 Lab 6、C0/L 课程安排主要列五个实验，按实际下发模板核对，不凭空编写第六次实验。

## 5. 后续实施顺序与完成标准

1. **先补课程验收材料。** 在 PowerDesigner 实际建立足球云场景、70 节点逻辑模型、分层部署/组件、用例/关键时序与数据库模型；保存可编辑原件和真实截图。PRM/BRM/SRM/TRM/DRM 可做精简映射，但应与现有代码、接口、实体一致。
2. **完成 MyEclipse 实操。** 使用现有安装和 JDK 8 导入八模块工程，配置兼容 Maven 与独立服务器运行时，执行构建/部署并保存 Console、运行时、数据库连接和页面结果。先核查其是否支持当前 Maven/plugin 配置，不先重装环境；避免与正在运行实例争用端口。
3. **补工厂、门户装配和用户外观。** 保持部署栈和业务功能，在明确职责后加入实际接口和实现；不得仅改名字。结合原 Cloud 源码（取得后）确定继承、实现和适配关系。
4. **补组织/租户映射与验证。** 先证明现有 workspace 与场景授权能满足哪些足球云角色，再实现必要缺口并做跨租户越权回归；不能把“角色菜单不同”当成数据隔离验证。
5. **整理实验一及课程设计报告。** 逐条引用真实结果，填写学生/团队信息；记录技术版本差异，补齐课程设计模型与实验操作证据。未执行的步骤保持待完成。

这些工作不要求推翻现有前端或改用 Spring Boot/Node/Python 后端。本次已经建立课程核对基线；以上缺口仍未完成，今后开发需优先处理，不能沿用“核心功能验收通过”来推断课程验收全部通过。
