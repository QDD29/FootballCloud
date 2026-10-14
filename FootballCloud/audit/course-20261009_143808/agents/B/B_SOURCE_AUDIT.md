# B：源码、架构、课程模式与服务契约审计

审计时间：2026-10-09。代码根：`D:\云服务工程项目\FootballCloud`；证据根：本文件所在目录。执行配置为父 Agent 指定的 **GPT-6.1-Sol / high**；子 Agent 没有独立运行时模型自省接口，配置来源及工具事实已记录在 `source-inventory.json`，不虚构模型验证。

## 结论与边界

当前实现存在真实的 Tomcat 门户 → JNDI 远程 EJB → 本地领域 EJB → JPA/JTA 数据源链路；门户没有直接引用实体、Repository 或 JDBC。隔离源码重新构建成功，新构建 WAR 的 2460 个 class、EAR 的 1175 个 class 与本轮比对时正式部署归档逐个字节相同，包括门户 7 个及 EAR 97 个项目 class。由此可以把下文源码事实对应到部署归档，而不是只凭类名、截图或旧进度描述认定。

课程模式符合性有实质缺口：`CloudServiceFactory` 确实在请求链执行，但主要功能是服务定位/代理缓存和静态菜单拼装；没有课程图示的 `Cloud` 上下文、`ICloudService`、`produce(...)` 服务选择、`PortalBuilder` 或 `UserFacade` 组合。会员/工作区功能存在，但工作区并未形成完整组织、业务线、产品资源模型。上述缺口应分开判断：S1 实验 3 的工厂运用属于明示实验要求；S3/S4 中抽象模式、组织体系的具体实现形式及项目适用深度，应按 A 原始要求矩阵分类，不能把所有理论图的类名都升级为强制 API，也不能要求足球项目实现老师示例的四种业务领域。

另有一个可复现功能问题：个人中心“加入成员”表单没有传 `expectedVersion`，后端更新已有普通成员要求该字段。第一次新增会员可以成功；再次添加已存在的 MEMBER 或重启其 inactive 记录会因缺字段被拒绝。已用原业务类和内存 Repository 定向复现，未写正式数据库。

本报告不查看或评价用户排除的实际实验报告及 PowerDesigner 原生模型；没有将现网写接口、EJB 容器并发、数据库回滚或浏览器完整交互标为已实测。原始要求的全页审阅和最终 A/B/C/D/E/F 归类由主 Agent/A 合并；本报告提供可追溯实现事实和分类建议。

## 原文锚点及实现证据

S1 p9 的原始图像已查看：实验 3 为创建 Web 项目并运用 CloudServiceFactory 编写 SaaS 用户页面；实验 4 定义/实现 PaaS API 并进行本地、远程开放；实验 5 包含远程 PaaS、JNDI 数据库、JPA 数据库和综合联调。其文本与图像位于本轮 `source/S1`。S3 p21–22、S4 s41/s47–49 是 CloudServiceFactory、Cloud/ICloudService/produce、PortalBuilder/UserFacade 及门户构件要求的关联锚点；原文的强制程度与可替代形式采用 A 的要求矩阵。源码、文档和验收脚本不能反向创造老师原文没有的硬要求。

以下行号均指代码根下当前原文件，`source-numbered.txt` 保存本轮编号副本；`source-inventory.json` 保存输入 hash，`artifact-comparison.json` 的 source_snapshot_guard 显示 1416 个隔离输入比对无变更。

| 主题 | 决定性位置 | 实现判断 |
|---|---|---|
| 模块与 Java 8 | `pom.xml:3–4,11–15`；各子模块 `pom.xml:1` | 八个模块、source/target 1.8、WAR/EAR/EJB 插件；隔离实际 JDK 为 Temurin 1.8.0_504，Maven 3.9.16。 |
| 门户实际工厂调用 | `football-portal/src/main/java/cloud/football/portal/ApiServlet.java:6–7,14–15`；`CloudServiceFactory.java:4–10` | 初始化 factory、导航及普通请求调用 service；不是死类。factory 用 JNDI 查找/缓存一个 FootballRemote，不生成课程领域上下文。 |
| 远程 API | `football-contracts/src/main/java/cloud/football/contracts/FootballRemote.java:3`；`ApiRequest.java:3–7`；`ApiResponse.java:3–6` | @Remote execute(ApiRequest)；Serializable DTO 带 serialVersionUID、method/path/body/query/sessionToken/requestId，响应 status/json。属于泛型路由合同，领域载荷仍为 JSON/Map。 |
| 本地业务组件 | `football-services/src/main/java/cloud/football/service/FootballFacade.java:4–6,8–18`；`support/DomainEndpoint.java:3` | @Stateless 远程外观注入八个领域 EJB，DomainEndpoint 提供本地 handle；本地调用是 @LocalBean no-interface EJB，不能把它等同老师 ICloudService。 |
| 数据库链 | `football-persistence/src/main/resources/META-INF/persistence.xml:2`；`football-persistence/src/main/java/cloud/football/persistence/identity/IdentityRepository.java:3–4` | FootballPU/JTA，java:/jdbc/FootballDS；40 个显式实体，exclude-unlisted，hbm2ddl validate；容器注入 EntityManager。 |
| 门户实体隔离 | `football-portal/pom.xml:1`、门户生产 Java 全文件扫描 | 门户直接依赖 contracts；无 domain/persistence/service、EntityManager、java.sql/JDBC/Repository 引用。上传落盘不等于数据库直连。 |
| 浏览器改版与数据调用 | `football-portal/src/main/webapp/index.html:25,30–44,52,178`；`assets/app.js:153–171,920–931` | 原生 HTML/CSS/JS；真实 API 请求、失败显示和角色菜单隐藏。无生产 JSP；静态菜单不是 PortalBuilder 生成的页面。前端没有 /navigation 调用。 |
| 包装与运行边界 | `football-portal/pom.xml:1`、`football-paas/pom.xml:1` | 门户独立 WAR；EAR 含 services/persistence 两个 EJB 模块与共享 JAR，不把 Tomcat WAR 嵌入 EAR。没有从本机多进程推导多机云集群。 |

### 模块依赖

`contracts`、`domain` 无本项目内部依赖；`ingestion→domain`；`persistence→domain`；`services→contracts/domain/ingestion/persistence`；`portal→contracts`；`paas→services/contracts/domain/ingestion/persistence`；`integration-tests→contracts/domain`。扫描未发现模块循环。细目见 `static-results.json`；五类实际架构图候选见 `ARCHITECTURE_CANDIDATES.md`（逻辑层、模块、调用链、物理部署、事务边界），它们是审计图候选，不是原生模型交付。

## 模式与多组织/租户

生产源码扫描没有 Cloud、ICloudService、PortalBuilder、UserFacade 类型，也没有 produce 方法；不能仅凭同名 factory 认定整套课程模式已完成。`CloudServiceFactory.java:3` 自注释声明是适配边界，不是老师原始源码；该注释仅说明项目作者意图，不是课程豁免依据。`:7` 将所有请求指向同一远程 FootballFacade；`:10` 按全局角色拼装导航。`ApiServlet.java:14` 可以提供 /navigation，但前端实际使用 `index.html:30–44` 和 `app.js:928–931` 静态显隐。PortalBuilder 所示 Header/Footer/ServicePortfolio/ContentNavigation/Workplace 的可替代组合不能由“页面有页头页脚”直接证明。

身份领域确有账户、会话、个人工作区和成员关联：`IdentityServiceBean.java:7–11,16,20`；`WorkspaceMember.java:3,5–8`；`UserAccount.java:3,5–10`。新账户建立 PERSONAL workspace；active membership 控制工作区进入，OWNER 控制成员管理，scenario owner/ClubManager 控制模拟操作。`Scenario.java:5,7–11` 固定 workspace、来源版本及模拟时钟；`SimulationAccess.java:6–11` 查工作区、scenario、club、player 与 manager 权限；`SimulationRepository.java:11–19` 为工作区/scenario 范围查询。这是实际的逻辑隔离机制，不是只在页面显示一个组织选择器。

但是不存在 Workspace/Organization 独立实体、组织目录或完整组织生命周期；全局 ADMIN/MAINTAINER/USER 与工作区 OWNER/MEMBER、ClubManager 含义不同。没有独立数据库/schema 租户隔离。建议将 REQ-ARCH-005/006 判为部分实现/适用深度待确认；当前写入跨租户、权限矩阵和竞争行为未本轮现网复验，不能据静态查到过滤器就宣布所有越权路径通过。

## 认证、授权、CSRF 与服务合同

`ApiServlet.java:8–11,16–18`：门户 session 存后端随机令牌，禁止客户端直接选择 sessionToken；登录替换旧 session；非 GET/HEAD 的普通写请求检查 Origin（存在时）和 session/header CSRF。登录及公开球员比较 POST 是明确例外，不宜笼统称“所有 POST 都要求 CSRF”。`web.xml:4` 指定 HttpOnly/COOKIE；`META-INF/context.xml:1` SameSite strict。`SecurityHeadersFilter.java:7–8` 实施 CSP/nosniff/frame 等响应头。

`IdentityServiceBean.java:6,23` 对会话 hash、过期、撤销、用户 active 状态复查；登录失败 5 次锁定 5 分钟，随机 token 存 hash、有效 8 小时。`Passwords.java:4,6–10` 为 SecureRandom、32 字节 token、PBKDF2-HMAC-SHA256/210000 轮、随机盐与常量时间比对。业务授权在后端执行：`Requests.java:9–11`；`PersonalServiceBean.java:6–15`；`SimulationAccess.java:6–11`；`TransferServiceBean.java:13,21–23`。隐藏管理员菜单只是 UI 行为，不是权限边界。技术 JNDI 凭据与应用用户身份分离；本机 http-remoting 的传输设置不构成已验证的公网 TLS 安全契约。

`Json.java:5,7,9,11–13` 严格重复字段检测、规范化对象排序、成功/错误 envelope；`FootballFacade.java:20–21` 将领域异常展开为 HTTP 401/403/404/400/409/422，未知异常 503；`ApiServlet.java:20` 记录并重建失败代理，没有伪造本地成功。读模型由后端组装 Map，门户没有直接序列化持久化实体。泛型 execute 与 JSON Map 可以实现调用，但不能据此声称存在完整强类型领域接口、独立版本协商或 SCA service/reference/binding 运行环境。S5 合同理论要点应作设计质量对照，不替换 S1 的具体实验要求。

### B-F01：已有普通成员更新缺少版本（已定向复现）

调用链：`assets/personal.js:352–356`（`:354` body 仅 userId/active）→ `IdentityServiceBean.java:20`（已有非 OWNER 会员执行 Requests.version）→ `Requests.java:6`（缺失 expectedVersion，INVALID_INPUT）。`WorkspaceMemberContractProbe.java` 注入 MemoryIdentity，建立 inactive、version=3 的既有 MEMBER：原前端 body 被拒绝；增加 expectedVersion=3 的对照返回 200、active=true。`contract-probe.log` 保存结果；中文消息受控制台编码影响，但错误码和对照结果清晰。

最小修正方向：为 OWNER 提供当前成员及 version 的读合同，并让更新/恢复请求带实际版本；相同状态的重复添加可定义明确幂等 no-op。不要默认 version=0 或删除版本检查。隔离验收应涵盖新成员、重复添加、恢复 inactive、旧版本冲突和非 OWNER。该缺陷是项目功能/合同缺陷，不是原文独立点名 expectedVersion 的课程硬要求。

### B-F02：命令幂等已实现，前端未知结果恢复链未完成（静态）

`TransferServiceBean.java:26,36,53–56` 用 actor/scenario/command/key 建回执、规范请求 hash 比较和同事务回执；`:18` 提供 commands 读取。前端 `assets/simulation.js:339,370` 每次动作创建新随机 key，未发现 /commands 消费。网络超时后的重试无法使用原 key 查询原结果。这不等于已证实重复转会：状态机、expectedVersion 和锁仍阻止多种重复动作。建议保留命令 key 至确定结果，按 commands 回执读取后更新 UI。本轮没有制造现网超时写入。

## 事务、版本、并发、来源隔离

`FootballFacade.java:4` 外层 NOT_SUPPORTED；领域 @Stateless EJB 使用容器默认 REQUIRED，并由 Repository 加入事务。跨同一业务调用的变更、事件、flush 与回执因此在源码上有同事务设计；不能误读为每个远程请求由外观开启一个覆盖全部步骤的事务。

`TransferServiceBean.java:13,21` 与 `SimulationRepository.java:5,8` 对 Scenario/Offer 用 PESSIMISTIC_WRITE；`Requests.java:6`、`TransferRules.java:8` 加乐观版本前置条件。接受只预留 player；`:39–42` 完成才创建转会记录、变更模拟归属/租借、写历史并清理相关报价。`:46–48` 时钟推进限定向前、批量上限，并处理过期与归还。`CommandReceipt.java:4–9` 存确定返回。`PersonalServiceBean.java:7,9–10` 校验 owner/workspace，更新阵容锁定+version+flush，不能由前端替后端决定归属。

`PublicationServiceBean.java:23,27–30` 导入按来源 hash/解析器/规则版本去重，发布要求 READY；ActiveRelease 加锁、expectedVersion、publish receipt 和 audit。`:33` 以 NOT_SUPPORTED 触发异步工作；`ImportWorker.java:6` 是 @Asynchronous/NOT_SUPPORTED，实际导入业务在其 EJB 事务中执行。`PublicationRepository.java:21,26` 恢复/完成记账为 REQUIRES_NEW；`ImportRecovery.java:16–18` 对中断批次标失败，不代表自动断点续跑。导入与最终批次记账不是一个跨线程长事务。

`RealServiceBean.java:63–83` 比赛统计及积分榜在后端；`GameServiceBean.java:237–250` 比较限制 2–3 个球员、同 snapshot、批准数值字段；`ScenarioServiceBean.java:18–20` 从已发布来源建立独立 SIM 状态，固定 catalog/game/mapping 版本，模拟不会把现实参赛记录反向改掉。`HistoricalAttribution.java:17–25,30,36–37` 依据包 hash/球员/比赛及资源映射、前后条件应用归属修正，不是前端改分。现实、游戏、目录与模拟的域边界有真实后端代码证据。

静态未决项：管理员用户/成员更新返回 view 前没有显式 flush（`IdentityServiceBean.java:19–20`），response 中 @Version 是否为新值需容器实测，暂不认定确定 bug。C 提供的当前 DB 无外键属于补充证据；没有把 SQL 客户端隔离级别与 WildFly 数据源隔离级别混为一谈，也不单凭缺 FK 判课程不合格。事务回滚、竞争锁、跨工作区写入、幂等超时恢复及崩溃导入，需要后续隔离数据库/EJB 容器验证，本轮单元/内存探针不能覆盖。

## 本轮验证账本（不得合并为历史测试全通过）

| 本轮动作 | 结果 | 留存与限制 |
|---|---|---|
| 隔离 offline Maven verify | 2026-10-09 14:52:01–14:53:19，exit 0；49 tests，0 failure/error，**1 skipped**（实际执行 48） | `maven-verify.log`、`build-result.json`、隔离 Surefire XML；9 reactor 项目全成功。默认 Surefire 不选择 *IT，无 Failsafe 配置。 |
| Catalog 原跳过项独立补验 | 17:38:37，exit 0，1 个原测试方法实际通过 | 原 isolation 未复制 src 外的 catalog-supplement-v1，`CatalogImportServiceTest.java:20–25` 的 Assume 跳过；复制 7 个 fixture（hash 见 `catalog-fixture-inputs.json`）后直接运行未修改的原方法，memory repo，`catalog-fixture-probe.log`。不改写原 verify 的 1 skip。 |
| 显式 RealApiIT | 14:49:55 成功，1 test/0 failure/error/skip | `real-it.log`、`real-it-result.json`、JUnit XML；当时只读 GET，match=1、teamStatistics=2、standings=20。它是本轮早先时点证据；服务器停止/重启后最新 14 GET 由主 Agent持有。 |
| Node 回归 | 三个脚本各 exit 0 | `node-test-results.json`；比较竞态、球员详情竞态、spring 动画。使用 VM/mock 环境，不是实际浏览器/完整 HTTP 操作。 |
| 成员合同探针 | INVALID_INPUT 复现、带 version 对照 200 | `contract-probe.log`、源码/脚本；直接业务类+内存 repo，无 EJB/JPA/正式 DB。 |
| 新构建/部署逐 class 比对 | 17:36；WAR 2460、EAR 1175 class 均一致，无缺失/额外/不同；project class 7/97 | `artifact-comparison.json`，包含每个项目 class hash/major=52。归档整体 hash 因构建元信息差异不能等同逐 class 一致；本报告不宣称新旧整包相同。两个归档的各 2 个重点配置/资源亦一致。 |

所有构建、临时目录、M2 cache 和 probe class 都在 B owned 目录；输入真实 FC ZIP/现实 CSV 是只读路径。预先审查脚本及测试连接范围，未启动/停止正式服务、部署新包或写正式数据库。已有 `verify_simulation`/导入恢复脚本可能写数据库或默认正式 8088，故未盲目执行，不能将历史日志算本轮。

初次 sandbox verify 在 EAR ZipFileSystem.checkWritable 失败（ReadOnlyFileSystemException），不是 Java 编译/测试失败；保存 `maven-verify-sandbox.log`、`build-sandbox-result.json`、`ear-diagnostic-sandbox.log`。经过审阅的隔离构建 require_escalated 重跑成功，`ear-diagnostic.log` 与完整 verify 分开记录。首次 RealApiIT sandbox Permission denied: connect 失败，随后获准重跑成功；第一次 raw real-it.log 被重跑覆盖，故仅工具输出/暂停 checkpoint 保留首次观察，不虚称存在独立首轮原始 log。服务器未启动产生的 ConnectionRefused 也不得计为课程缺陷。

## 合并建议与后续入口

可认定的本轮实现事实：Java8 可重新构建、分层与包隔离、工厂实际进入远程调用、远程 EJB/JNDI/JPA 配置和部署代码对应、后端认证/权限/版本/状态/来源规则存在。部分满足/需修正：工厂课程行为、Builder/UserFacade 组合、组织/业务线体系、已有成员表单版本合同。只能静态肯定而未运行覆盖：完整写事务、真实容器并发/幂等/租户越权、崩溃恢复、前端命令回执恢复。

恢复入口为本目录脚本和隔离项目，不需要再次 clean/verify。`findings.json` 提供带路径行号、原文 REQ 锚点、验证等级及最小修正方向的整合条目。最终课程分级以 A 的原文矩阵和主 Agent 本轮现网证据为准，避免将“源码存在”“内存测试通过”“容器实测通过”混写。
