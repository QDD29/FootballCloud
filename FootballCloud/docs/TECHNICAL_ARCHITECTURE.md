# 绿茵云 Football Cloud 技术架构说明

版本：2026-10-13；依据当前源码、Maven POM、持久化配置、部署脚本和已保存的运行证据。本文区分已实现功能与待补工作，旧交接方案中的目标不等同于当前实现。

## 1. 系统定位与交付范围

本系统是面向课程本地环境的足球数据服务平台，核心为 2025/26 英超。提供现实比赛、球队/球员目录、积分与指标榜单，独立 FC 26 球员属性及比较，账号、私人空间、收藏/阵容，模拟转会与租借，以及数据导入、审查、发布和回退。

其他联赛保留目录补充协议和扩展点，当前活动发布并未提供其他联赛完整真实数据。模拟市场不是现实转会平台；金额是用户输入的 GBP 模拟金额，没有支付、真实合同签署或自动估值。

桌面网页采用原生 HTML/CSS/JavaScript，保持浅紫渐变、彩色队徽和标准球员头像。前端不依赖 React/Vue、Node 开发服务器或 npm 构建。Java Web 运行时直接提供静态资源和 API。

## 2. 部署架构

```mermaid
flowchart LR
  B[桌面浏览器] -->|HTTP 8088| T[Tomcat 9\nfootball-portal.war]
  T -->|http-remoting 8080\n远程EJB| W[WildFly 10\nfootball-paas.ear]
  W -->|JPA / JTA\njava:/jdbc/FootballDS| M[(MySQL 5.7\nmysqlPort：本机3307)]
  D[现实数据 / FC ZIP] -->|只读导入| W
  I[PNG资源与展示映射] --> T
```

这是一套分层、分进程的单机 Java EE 系统，不是 Kubernetes 微服务集群。Tomcat 与 WildFly 分别使用项目自己的 base 目录，软件安装目录可以共用。当前仅绑定回环地址；9990 是 WildFly 管理端口，不能当作网页入口。

| 组件 | 已核验基线 | 职责 |
|---|---|---|
| JDK | Java 8u504，源码/目标1.8 | 两个Java容器和Maven构建 |
| Maven | 3.9.16 | 八模块构建、测试、WAR/EAR组装 |
| Tomcat | 9.0.24 | Servlet会话、静态前端、API适配 |
| WildFly | 10.0.0.Final，Java EE7 | 远程EJB、事务、JPA、数据源 |
| MySQL | 5.7.44 | 40张业务表与持久状态 |
| JDBC | mysql-connector-java 5.1.49 | WildFly连接MySQL，独立驱动部署 |
| JSON | Jackson 2.17.3 | HTTP/远程契约的JSON边界 |
| 测试 | JUnit4.13.2、Surefire3.5.2 | 规则和模块验证 |
| 工具 | PowerShell7、Python3.10+ | 环境配置、启停、审计及HTTP验收 |

这些是项目兼容基线，不表示它们是面向公网的新部署推荐版本。不要在复现时擅自升级到 Jakarta 命名空间、Tomcat10、WildFly新版本或 MySQL8；版本替换需要单独兼容验证。MyEclipse2017是可选IDE，命令行运行不依赖它；课程要求的IDE实操和截图是另一项交付。

## 3. Maven 模块与依赖方向

| 模块 | 包装 | 职责和主要依赖 |
|---|---|---|
| football-contracts | JAR | 可序列化 ApiRequest/ApiResponse、FootballRemote 远程接口 |
| football-domain | JAR | 领域异常、身份/密码规则、积分算法、转会状态/金额/版本校验 |
| football-ingestion | JAR | CSV/ZIP解析、来源命名空间、REAL/FC适配与规则，不提供网页 |
| football-persistence | EJB JAR | JPA实体、Repository、FootballPU及SQL迁移 |
| football-services | EJB JAR | 组合领域规则、解析器及持久化仓储，实现业务服务 |
| football-portal | WAR | HTML/CSS/JS、Servlet、远程工厂；依赖contracts和EJB客户端，不依赖persistence |
| football-paas | EAR | 组装services/persistence EJB以及contracts/domain/ingestion/JSON库 |
| football-integration-tests | 测试模块 | 集成验证边界；真实容器HTTP脚本还位于tools |

依赖由门户指向契约，由服务指向领域、解析及仓储。门户没有JDBC连接、EntityManager或JPA实体访问。领域规则可脱离容器测试。业务服务按身份、个人、目录、现实、游戏、发布、模拟分包；`FootballFacade` 是远程入口与路由，不是所有逻辑的单一实现。

EAR中的EJB文件名固定为 `football-services.jar`、`football-persistence.jar`；它们与远程JNDI名称有关，不能只改产物名却不改查找配置。

## 4. 一次请求如何执行

1. 浏览器由 `app.js` 发起 `/football-portal/api/v1/...` 请求，携带同源会话Cookie；写请求携带CSRF Token。
2. `ApiServlet` 校验Origin、CSRF、重复查询参数和请求体大小，创建请求号。JSON请求上限1MiB，单上传文件80MiB；上传先验证维护权限。
3. `CloudServiceFactory` 读取 `.local/portal.properties`，通过 `http-remoting://127.0.0.1:8080` 建立EJB客户端代理。
4. JNDI查找 `football-paas/football-services/FootballFacade!cloud.football.contracts.FootballRemote`，调用 `execute(ApiRequest)`。
5. `FootballFacade` 解析用户会话、限制首次改密用户、注入有效发布上下文，再分发给对应EJB。
6. 业务EJB通过Repository和容器管理事务查询/修改MySQL，生成ApiResponse。
7. Servlet设置HTTP状态和JSON。登录时服务端token保存在Tomcat会话内，不直接交给浏览器；浏览器获得CSRF Token。

`/health` 经过同一远程链路并查询发布状态，因此HTTP200且data.status=UP比“Java进程已启动”更强。但空库可能健康UP而尚无活动发布，业务数据仍要另验。

失败返回明确错误及请求号：401未登录、403权限、404未找到、400输入问题、409版本/状态冲突，其他领域拒绝可能为422，容器/数据库不可用为503。EJB代理失效时工厂清理缓存，以便后续重新连接；不使用静态假数据兜底。

## 5. 数据模型与隔离原则

`FootballPU` 使用JTA数据源 `java:/jdbc/FootballDS`，Hibernate配置为 `validate`，不会自动建表。SQL迁移必须在首次部署前显式执行。当前V001创建40表；V002增加模拟初始化证据及唯一性约束。没有自动迁移版本表，操作者必须保存已执行记录。

| 领域 | 主要实体/表族 | 隔离维度 |
|---|---|---|
| 目录 | CatalogEntry、CatalogMembership、CatalogSource | publicationId、实体类型、来源关联 |
| 现实 | RealMatch、RealTeamMatch、RealPlayerMatch、RealPlayerSeason | 发布、赛季、比赛/球队/球员键 |
| 游戏 | GameSnapshot、GamePlayer/Team、各Snapshot、AttributeDefinition/Value | snapshotId、字典版本、GAME实体键 |
| 身份关联 | PlayerIdentityMatch | 映射版本、证据、确认状态 |
| 身份/个人 | UserAccount、UserSession、WorkspaceMember、AuditEvent、Favorite、LineupPlan | 账号、空间所有者/成员 |
| 发布 | SourceArtifact、ImportBatch、ValidationIssue、ReleaseManifest、ActiveRelease、ReleaseReceipt | 包哈希、批次、版本及幂等回执 |
| 模拟 | Scenario、SimulationClub/Player、Registration、ClubManager、ShortlistEntry、TransferOffer、Transfer、LoanAgreement、MembershipHistory、TransferEvent、CommandReceipt | scenarioId、管理权限、固定基准版本 |

现实主体键如 `REAL:PL:PLAYER:472713`，游戏键如 `GAME:FC26:PLAYER:277909`。数字相同不能推导为同一人，同名仅可产生候选。展示头像别名是UI资源映射，不等于已确认业务身份。模拟归属只改SIMULATION表，不回写现实/FC表。

## 6. 现实数据与统计

目前本地包含380场赛程、29,747条FPL逐场球员记录、760条PL球队逐场记录和665条PL球员赛季记录，合并目录884个现实球员主体。

- 赛果来自赛程源；PL主客两份球队统计是同场两队，不计为两场。
- 积分榜基于已结束比赛计算，保留场次/胜平负/进失球/净胜球/积分。
- 球员主区以FPL逐场汇总展示进球、正分钟出场、分钟、FPL助攻；PL归档单独保留，空白不改0。
- `PlayerStatisticsView` 为逐场记录补轮次、开球时间、主客队、比分；只有可靠球队归属才能推导对手和主客场。
- 2026-10-09核对并修复319条历史归属：313条确认历史比赛球队、6条零分钟观察不适用；原始字段保留。HistoricalAttribution按原包SHA256、球员、比赛和旧字段校验应用规则。导入器同时创建MATCH_APPEARANCE关系，球队页面使用可靠出场证据。
- 球队封面从该队有效归属的FPL进球榜选第一名，并列按稳定ID顺序；不按阵容文件第一行选人。

来源差异不是全部可自动修正的错误：Hickey的PL进球/助攻为空，FPL为0；PL分钟685、FPL分钟679。详见 `DATA_LINKAGE_REVIEW_20260928.md` 与逐行审计CSV。

## 7. FC属性、图片与界面

FC包有546名完整属性球员，保存149个原字段，其中34项通过直接数值解释白名单。总评/潜力、分项条形/雷达与最多3人比较来自实际字段；未知枚举保留原码，不猜惯用脚、位置或造综合评分。

资源链：现实/游戏主体 → media-display-map.js展示关联与直接头像路径 → media-index.js及assets/media本地资源 → media.js与portrait-crops显示窗口。早期原包导出886张资源；后续补图已随源码接入。2026-10-09验收现实884与能力546条目录记录全部有头像，引用913个独立资产，含2条明确标识的AI辅助图。原图、映射、裁切与署名信息随包交付，无需重新提取。

`index.html` 是页面容器；`real.js`管理现实目录/详情，`game`相关行为主要在app.js与样式中，`personal.js`、`simulation.js`、`admin.js`分别管理个人、模拟和管理流程。Hash路由包括home/schedule/teams/players/leaderboards/game/market/workspace。服务器API不同于浏览器Hash路由。

现有材质/动效层为正式默认界面；motion-spring/motion-prototype负责弹簧运动和连续切换，支持减少动态效果。异步页面以请求序号/发布revision丢弃过期响应。CSS缓存版本随实际修改更新。当前设计以桌面为验收范围。

## 8. 导入、审查、发布与版本

源包只读；Artifact记录来源、哈希、保存位置。安全解压限制路径、条目、大小，不执行输入代码。导入按包哈希与规则进行幂等处理，生成新的现实发布或游戏快照。

```mermaid
flowchart LR
 A[SourceArtifact] --> B[VALIDATING]
 B --> C[IMPORTING]
 C --> D[READY]
 C --> E[REVIEW_REQUIRED]
 B --> F[FAILED]
 C --> F
 E -->|审查并处理问题| D
 D --> G[PUBLISHED]
 G --> H[ReleaseManifest]
 H -->|expectedVersion + 幂等键| I[ActiveRelease]
```

后台ImportWorker执行实际导入。启动恢复会把残留运行中的批次标为失败，需明确重处理；不能在重启后猜测完成并自动发布。公开API只读取允许的已发布版本。ReleaseManifest同时固定现实、目录、游戏快照及身份匹配版本，激活以乐观版本与幂等回执防重复。回退是激活旧清单，不删除新旧数据。

历史 `publish_initial_data.py` 会自动按旧包规则处理所有OPEN问题，不能用于未知新包。组员指南要求先核对包哈希和问题类型，再选择已核对原包初始化或逐项管理台处理。额外联赛样例位于data/catalog-supplement-v1，不能因文件存在就声称已发布。

## 9. 账号、权限与个人空间

应用账号（ADMIN/MAINTAINER/普通用户）、EJB通信账号、MySQL应用账号、MySQL管理员是四类不同凭据。密码存本机私有配置，不打包共享。用户密码采用带盐PBKDF2摘要；业务会话由后端验证。权限依据后端身份和所有权检查，前端隐藏按钮不是安全边界。

ADMIN负责平台账号，MAINTAINER可维护数据；平台管理员不自动拥有他人的私人空间、球队操作权。收藏与阵容按所有者隔离；空间成员和场景球队管理者有独立授权。首次改密、注销与禁用影响会话有效性。远程通信凭据只赋予门户连接身份，不替代业务用户授权。

## 10. 模拟转会与并发一致性

场景固定初始发布、身份规则及模拟时间，现实发布变化不使场景归属漂移。候选清单与报价分开；永久转会和租借具有提交、接受/拒绝、取消、到期、执行等显式动作。接受报价预留球员，执行成交才修改模拟归属；租借到期通过时钟/回归流程处理。

`TransferRules` 校验状态、expectedVersion、当前归属、活跃租借/预留、截止时间和金额；费用非负，最多两位小数。Repository悲观锁、实体@Version、唯一约束及同事务幂等回执共同防止重复成交和并发覆盖。记录TransferEvent、MembershipHistory等历史。未知初始归属须显式处理，不能套用当前俱乐部猜测。

## 11. 运行目录与运维

`.local`保存runtime.json、portal.properties、管理员密码和PID；`.runtime`保存各容器base、上传、staging、日志和部署备份，均不入共享包。原始数据位于工程的兄弟目录，不能把它当缓存删除。MySQL datadir不属于项目资源包。

启停顺序：MySQL → WildFly（先驱动/数据源/表再EAR）→ Tomcat；日常`start_all.ps1`检查端口和进程归属，已运行则跳过。停止只允许确认属于本项目的容器，MySQL可能被其他实验使用。部署先备份WAR/EAR，再替换、启动并验health；回滚代码与回退数据发布是两件不同的事。

恢复数据库应使用新空库，不能覆盖当前非空库；共享包不包含用户账号摘要、会话、私人空间、模拟操作历史或生产数据库备份。新组员从原包重新导入会生成自己的发布UUID，这是正常行为。

## 12. 验证、限制和扩展

历史完整功能基线：2026-10-09数据任务49项Maven测试通过；本次2026-10-13重建的实际计数见交付验收报告，20队射手接口和本地数据一致，首页/赛程/球队/球员相关浏览器流程已实际检查。历史结果不等于接收电脑验收；必须重新记录构建、健康、活动发布、数据数量和界面观察。

当前限制：其他联赛数据不完整；头像已覆盖现实884＋能力546条目录记录，含2条明确标识的AI辅助头像；历史归属规则已入导入器；FC未知编码不解释；公网TLS/反向代理、分布式会话、高可用、备份调度与负载压测不是已完成能力。大规模数据应先优化SQL分页/索引、异步批次监控，再评估缓存或拆服务，不在前端拼假数据。

课程方面：目前CloudServiceFactory是实际远程适配器，FootballFacade是EJB统一入口，但不等于老师原`ICloudService`、`produce`工厂和门户Builder/UserFacade已全部实现。课程设计模式和IDE证据差距，以及实际模型/报告排除范围见 `../audit/course-20261009_143808/01_AUDIT_REPORT.md`，不要在组员报告中写成全项合规。

## 13. 关键入口索引

- 启动接手：`AI_SETUP_GUIDE.md`。
- API/错误/请求示例：`CONTRACT_V1.md`；运维：`OPERATIONS.md`。
- 代码：portal/CloudServiceFactory.java、ApiServlet.java；services/FootballFacade.java；各领域ServiceBean。
- 数据库：persistence.xml、db/migration/V001__initial.sql、V002__simulation_initialization_evidence.sql。
- 数据与图片审计：`DATA_LINKAGE_REVIEW_20260928.md`、tools/audit_unified_data.py。
- 历史过程：工作区根目录的项目统一进度.md；最新交付优先于早期计划。

## 14. 当前前端和数据修复实现

前端仍是原生HTML/CSS/JavaScript，设计系统位于assets/design-system.css，现实和个人等模块polish样式在其后叠加；theme.js管理系统/浅色/深色主题。主要路由仍为home/schedule/teams/players/leaderboards/game/market/workspace，模块通过同源API读取服务。media.js处理跨目录展示映射与裁切窗口，真实业务身份由后端映射版本管理。

1430条球员目录引用913个独立头像资产（2026-10-09验收），两条AI辅助图保留署名和页面标识。来源与许可见media-credits.html、audit/integrity-20261009媒体台账；照片展示并不发布REAL/GAME业务身份确认。

football-services/src/main/resources/real/historical-attribution.tsv维护精确包版本的319条修正规则；HistoricalAttribution在RealImportService逐场导入过程中调用，校验旧值与比赛参与者。football-persistence/src/main/resources/catalog/player-search-names.tsv由PlayerSearchAliases用于常用名、重音和别名检索。球队目录去重与实际出场关系由CatalogRepository/CatalogServiceBean和导入器实现。

2026-10-09课程审计确认：CloudServiceFactory是缓存JNDI代理的服务定位器，领域produce工厂、PortalBuilder装配行为仍是缺项；组织治理映射和契约为部分符合。成员更新前端expectedVersion等审计发现仍需后续任务核验和整改。实际实验报告及PowerDesigner原生模型未在当轮范围中检查。课程审计完成不等于全部课程要求满足。

完整交接和首次运行清单见PROJECT_HANDOFF.md与AI_SETUP_GUIDE.md；本次交付构建、文件校验和运行观察见audit/delivery-20261013/verification.json。
