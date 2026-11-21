# 八模块架构与跨层调用

FootballCloud 是 Java 8 / javax Java EE 7 的八模块工程，版本 `1.0.0-SNAPSHOT`。技术栈包括 Tomcat 9、WildFly 10、远程 EJB、JPA/JTA、JNDI 和 MySQL。门户使用 HTML、CSS、JavaScript、本地 Bootstrap 结构样式和 jQuery 事件。Java 依赖版本由 [根 POM](../pom.xml) 锁定。

```mermaid
flowchart LR
  B[浏览器] -->|同源HTTP| T[Tomcat 9 / football-portal.war]
  T -->|FootballServiceConnection / 远程EJB| W[WildFly 10 / football-paas.ear]
  W -->|JPA / JTA / JNDI| M[(MySQL)]
  D[只读 REAL / FC 原始包] -->|受控导入与发布| W
```

## 模块职责

| 模块 | 包装与职责 |
|---|---|
| football-contracts | JAR：ApiRequest、ApiResponse、Actor、FootballRemote 可序列化契约 |
| football-domain | JAR：独立领域规则、密码、积分与转会校验 |
| football-ingestion | JAR：REAL CSV、FC快照、目录补充包的只读解析 |
| football-persistence | EJB：分领域实体、Repository、FootballPU、迁移 |
| football-services | EJB：授权、业务编排、事务、导入发布与查询 |
| football-portal | WAR：Servlet、远程客户端、HTML/CSS/JS及本地媒体 |
| football-paas | EAR：组装两个EJB及领域、解析、契约与JSON库 |
| football-integration-tests | JAR：集成验证源码，真实HTTP脚本另在tools |

门户只依赖契约和客户端库，不访问实体、DAO或数据库。domain 不依赖 Servlet/JPA；services 组合 domain、ingestion 和 persistence。各领域 Repository 只负责本领域持久化，禁止万能 DAO 或循环依赖。

## 请求、身份与事务

1. `ApiServlet` 接收 `/football-portal/api/v1`，校验 Origin、CSRF、重复参数和请求大小，并生成 requestId。
2. `CloudServiceFactory` 为 `PortalServlet` 和 `ApiServlet` 提供同一个应用级体育云环境。`FootballServiceConnection` 读私有 `portal.properties`，定位 `football-paas/football-services/FootballFacade!cloud.football.contracts.FootballRemote`。注册、登录、退出和资料请求经过 `UserProfileServiceFacade`，由原身份服务执行。
3. `FootballFacade.execute` 验证后端会话、首次改密要求和发布可见性，路由到各业务 EJB。
4. Repository 经 `FootballPU`、`java:/jdbc/FootballDS` 访问 MySQL。EJB 管理事务，实体不越过远程边界。

登录后的业务 token 留在 Tomcat 会话内；浏览器写请求携带 CSRF token。Actor 由后端认证构造，不能接受客户端声称的角色。平台 ADMIN、维护者、空间成员和球队管理权分别校验。数据库管理员、应用数据库账号、EJB通信账号、网页账号是不同凭据。

Hibernate 仅 `validate`，数据库由运维显式执行 V001–V019，保留原始迁移字节。场景命令采用行锁、`@Version`、唯一约束和事务内幂等回执。同键不同内容会被拒绝，失败时整体回滚。公开 GET 只读，模拟业务时间取服务器系统时钟。

## 数据与业务边界

REAL 保存现实目录、赛程和统计；GAME 保存独立 FC 快照与字段字典；SIMULATION 保存用户假设、合同、报价、财务、归属与事件。外部 ID 带命名空间，同名或同数字不能合并身份。发布清单固定现实、目录、游戏及匹配版本，场景保留自己的基准，不随门户切版漂移。

接受俱乐部报价只预留球员；个人合同同意后进入待结算，结算才改变模拟归属和资金。租借分合同所属队与效力队。分期、租借归还、买断、奖金及权利条款均显式处理，不随现实时间付款或回归。

独立阵容存档是一档一场景，固定初始预算。`LineupSaveCloner` 复制22类模拟实体并重映射内部关联；余额、合同、义务和模拟时间随档复制，原档保留，历史命令回执不在新档重放。前端只同步本人选定的一份阵容，新增球员进入可用名单，首发由用户安排。

## 常用定位

以下包路径均相对于对应模块的 `src/main/java/cloud/football/`，可用类名搜索，避免维护易过时的逐方法行号清单。

| 内容 | 类或资源 |
|---|---|
| HTTP / EJB边界 | portal：PortalServlet、ApiServlet、CloudServiceFactory、FootballServiceConnection、UserProfileServiceFacade。services：FootballFacade |
| 导入与发布 | services/provenance：PublicationServiceBean、ImportWorker、SafeArchives |
| 现实来源与历史归属 | RealImportService、HistoricalAttribution、PlayerStatisticsView、TeamStatisticsView；services资源 `real/historical-attribution.tsv` |
| 搜索与别名 | CatalogRepository、PlayerSearchAliases；persistence资源 `catalog/player-search-names.tsv` |
| 能力与分析 | GameServiceBean、AnalyticsServiceBean、RealAnalyticsLoader、GameAnalyticsLoader、AnalyticsProjection |
| 个人存档 | LineupSaveServiceBean、LineupSaveCloner；persistence/personal：LineupSave、LineupSaveRepository |
| 模拟交易 | ScenarioServiceBean、TransferServiceBean、SimulationAccess、TradeSettlementService、TradeProfileService |
| 持久化 | persistence `src/main/resources/META-INF/persistence.xml` 与 `db/migration/` |

## 前端与媒体

`ServicePortalDirector` 按 `index.html` 的部件边界组装欢迎页，`ServicePortalBuilder` 提供角色菜单规则。`app.js` 负责共享 API 和路由，按 `/me` 确认的角色应用显隐规则。`player-profiles.js` 和 `real.js` 实际使用局部 Bootstrap 布局和 jQuery 事件，筛选和导航仍调用现有控制器。`trade-desk.js` 提供双货架，`analytics*.js` 和 `metric-preview.js` 负责分析与指标弹卡。请求代次及上下文校验丢弃过时响应，避免跨存档、跨账号覆盖。

展示链为 `media-display-map.js` → `media-index.js`及本地 `assets/media/` → `media.js`与`portrait-crops.*`。头像展示映射不构成业务身份确认。来源及两条AI辅助头像标识保留在 `media-credits.html` 和媒体台账。图表使用本地 Plotly，许可与来源JSON随WAR提供；没有运行时CDN依赖。

页面视觉与来源映射见 [设计系统](../design/FRONTEND_DESIGN_SYSTEM_20261009.md) 和 [参考图台账](../audit/references/fc界面/UI_REFERENCE_MAP.md)。其历史查看记录不等于本次重新视觉验收。

领域云工厂、门户建造者与用户资料外观的课件依据见 [课程要求](COURSE_REQUIREMENTS.md)。
