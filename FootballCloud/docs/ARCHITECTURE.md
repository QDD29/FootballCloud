# 技术架构与 API 契约

[模块职责](#模块职责) · [调用与事务](#请求身份与事务) · [接口总览](#接口约定与定位) · [助手与伤情](#助手与伤情接口) · [模拟交易](#2026-10-20--模拟交易扩展兼容v1)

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

Hibernate 仅 `validate`，数据库由运维显式执行 V001–V020，保留原始迁移字节。场景命令采用行锁、`@Version`、唯一约束和事务内幂等回执。同键不同内容会被拒绝，失败时整体回滚。公开 GET 只读，模拟业务时间取服务器系统时钟。

## 数据与业务边界

REAL 保存现实目录、赛程和统计；GAME 保存独立 FC 快照与字段字典；SIMULATION 保存用户假设、合同、报价、财务、归属与事件。外部 ID 带命名空间，同名或同数字不能合并身份。发布清单固定现实、目录、游戏及匹配版本，场景保留自己的基准，不随门户切版漂移。

接受俱乐部报价只预留球员；个人合同同意后进入待结算，结算才改变模拟归属和资金。租借分合同所属队与效力队。分期、租借归还、买断、奖金及权利条款均显式处理，不随现实时间付款或回归。

独立阵容存档是一档一场景，固定初始预算。`LineupSaveCloner` 复制22类模拟实体并重映射内部关联；余额、合同、义务和历史记录中的时间随档复制，当前日期统一读取服务器系统时间，原档保留，历史命令回执不在新档重放。前端只同步本人选定的一份阵容，新增球员进入可用名单，首发由用户安排。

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

## API v1 请求、响应与权限约定

接口统一以门户的 /football-portal/api/v1 为前缀。先查下方领域入口，再按[注册](#2026-11-10-基础注册)、[球员资料](#2026-11-02-统一球员资料只读)、[训练](#2026-10-29-球员训练simulation)、[阵容存档](#2026-10-24-阵容存档接口补充)、[模拟交易](#2026-10-20--模拟交易扩展兼容v1)和[助手与伤情](#助手与伤情接口)定位详细说明。


## 接口约定与定位

请求经同源会话认证，写请求携带CSRF；Actor由服务端验证。成功信封含 `data/meta/warnings`，错误含 `error.code/message` 及 `meta.requestId`。分页从1开始，默认20、最多100；ID为字符串；时间使用UTC ISO-8601，模拟时间另列；金额为GBP定点十进制文本。更新使用expectedVersion，重要命令使用idempotencyKey。

| 领域 | 入口 |
|---|---|
| 数据新鲜度 | `GET /data-status`（公开摘要） |
| 自动同步管理 | `/admin/sync`、`/admin/sync/settings`、`/admin/sync/runs`、`/admin/sync/runs/{id}/records`、`/admin/sync/runs/{id}/{publish,hold,resume,reject,correct}`、`/admin/sync/overrides/clear` |
| 训练助理 | `POST /me/lineup-saves/{id}/training/assistant`，传 `playerId/message/history`，只读生成回答和服务器预览 |
| 健康与发布 | `/health`、`/releases/active` |
| 身份 | `/registration`（GET规则与匿名CSRF、POST普通用户注册）、`/session`、`/me`、`/me/password` |
| 现实目录与统计 | `/competitions`、`/seasons`、`/teams`、`/players`、`/matches`、`/standings`、`/leaderboards` |
| FC | `/game/snapshots`、`/game/players`、`/game/attribute-definitions`、`/game/player-comparisons` |
| 分析 | `/analytics/metrics`、`/analytics/players`，REAL与GAME分别查询 |
| 个人与存档 | `/me/favorites`、`/me/lineups`；存档创建/启用/复制/归档细项见v1契约 |
| 体能健康 | `/injury/model`、`/injury/players/{playerId}`、`/injury/teams/{teamId}`；伤情 `/me/lineup-saves/{lineupId}/injuries` 及 `.../{id}/complete`、`.../{id}` |
| 模拟 | `/scenarios/{id}/market`、报价、财务、合同、租借、义务与extras接口 |
| 管理 | `/admin/`下的来源、导入、审查、发布、账号与身份匹配 |

常见错误：输入400、未登录401、无权限403、不存在404；版本、状态、幂等、占用冲突409；预算不足或规则拒绝422；依赖不可用503。空值和部分覆盖通常是正常业务状态，不能全部当404。恢复超时命令应先查回执，不另起重复交易。

注册先 `GET /registration`，再用同一Cookie及返回的 `meta.csrfToken` 作为 `X-CSRF-Token` 发送 `POST /registration`。请求体仅接受 `username/password/confirmPassword`；角色固定USER，账号、个人空间成员及审计在独立事务中一起创建。成功返回 `registered/username/loginRequired`，不返回密码哈希或会话令牌，不自动登录。重复账号409，输入无效400，已登录注册403，过频429（Retry-After 60）；普通同源及CSRF检查继续适用。

按业务入口记录参数、返回值和权限条件，数据版本和来源分组见[数据来源与处理](API_AND_DATA.md)。

## 2026-11-10 基础注册

`GET /registration` 公开返回账号长度规则，门户在同一匿名会话的 `meta.csrfToken` 提供写入令牌。`POST /registration` 必须携带同源Cookie与 `X-CSRF-Token`，请求体仅为 `username/password/confirmPassword`；账号3–64位ASCII字母、数字或_.-，密码12–128字符且首尾无空白，两次密码必须一致。

只允许未登录用户注册，服务端角色固定USER；账号、独立空间所有者关系及REGISTER_USER审计同事务创建。200返回 `registered: true, username, loginRequired: true`，不自动建立登录会话，不返回哈希或令牌。用户名按数据库不区分大小写的唯一约束判重，并发重名也返回409；输入错误400、已登录或CSRF/来源不符403、同源客户端每分钟超过5次429。不存在邮箱验证、找回密码或管理员自助注册。

## 2026-11-02 统一球员资料（只读）

`GET /player-profiles`先按同一已发布清单中的唯一双向CONFIRMED身份合并REAL/GAME，再筛选、全结果排序和分页。`GET /player-profiles/{id}`接受统一主ID或原FC ID，返回identity、real、game、availability、sources；未关联来源为null。

版本参数为releaseId、catalogPublicationId、realPublicationId、gameSnapshotId、mappingVersion，后两者兼容snapshotId、identityMappingVersion。显式参数必须属于同一清单；首次缺省取活动清单，响应sources返回完整版本；分页、详情沿用该组合，不混入新活动版本。查询keyword、source=ALL/REAL/GAME/LINKED（REAL/GAME含对应已关联记录）、seasonId、teamId+teamSource、position、ranges（最多12个审定能力区间）、sortBy=name/real.<code>/fc.<code>、sortDirection=asc/desc、page及pageSize。缺省姓名升序、每页20；能力未知排末尾、0保留，同值按主ID稳定排序。

列表data包含items,total,page,pageSize,sources,availability,errors,seasons,teams,metricDefinitions,attributeDefinitions。availability按REAL/GAME返回AVAILABLE、UNAVAILABLE（清单缺少来源）或ERROR（读取失败）；errors提供不含底层异常信息的来源错误。单源读取失败不丢弃另一来源数据，页面提供重试。FC-only记录在所选现实赛季下保留；现实记录使用该赛季可核验名单。来源球队单独标注，不代表现实合同。POST及非法区间、未知排序字段、未发布/混搭版本拒绝；公开资料不叠加模拟训练结果。

## 2026-10-29 球员训练（SIMULATION）

所有路径以 `/football-portal/api/v1` 为前缀，`{saveId}` 必须是当前登录用户拥有且未归档的托管模拟存档。训练归属于该存档的场景、球队和球员；写请求沿用会话 CSRF。服务端使用电脑系统时间，短、中、长分别为 24、72、168 小时。

| 方法与路径 | 参数与结果 |
|---|---|
| `GET /me/lineup-saves/{saveId}/training/players` | 当前效力于本队的模拟球员，附活动训练摘要；`subjectRef` 为只读原始来源标识，供头像等来源资源使用，模拟 `id` 仍用于训练操作 |
| `GET /me/lineup-saves/{saveId}/training/preview` | 查询参数 `playerId,direction,tier`；返回三个属性的基准、当前值、预计增益、预计值、`finishesAt` 和 `previewHash`，无业务写入 |
| `GET /me/lineup-saves/{saveId}/training/players/{playerId}/recommendations` | 固定发布中最近 5 场可靠出场的推荐依据；身份或指标不足返回原因，仍可手动训练 |
| `GET /me/lineup-saves/{saveId}/training/players/{playerId}/abilities` | 当前存档内模拟能力投影及独立增益，每项含label、baselineKnown、baselineValue、value、simulationBonus；未知原始值仍为 `null`，封顶不会改变基准 |
| `GET /me/lineup-saves/{saveId}/training?playerId=...` | 该球员在此场景的训练历史和状态 |
| `POST /me/lineup-saves/{saveId}/training` | `playerId,direction,tier,previewHash,idempotencyKey`；按服务端当前时间开始，每名球员同时最多一项 |
| `POST /me/lineup-saves/{saveId}/training/{trainingId}/complete` | `expectedVersion,idempotencyKey`；到期后手动完成，恰好应用一次模拟增益 |

方向为 `SHOOTING`、`PASSING`、`FITNESS`、`DEFENDING`、`GOALKEEPING`；时长为 `SHORT`、`MEDIUM`、`LONG`，每项申请 +1、+2、+3，已知值最多 100。未知基准不补 0，只累计独立模拟增益，不能用于数字筛选。GAME 到 REAL 的推荐只接受固定映射版本中唯一、双向无歧义的 `CONFIRMED` 关系。预览版本变化须重新预览；未到期返回 `TRAINING_NOT_READY`，重复或冲突使用版本和幂等键校验。球员实际离队时活动训练在同一交易事务中变为 `INTERRUPTED`；另存为复制训练与增益，但使用新 ID，之后各档独立推进。REAL、GAME 原发布和公开能力查询不被训练修改。

## 2026-10-24 阵容存档接口补充

新增接口经原Tomcat → 远程EJB → JPA/JNDI链处理，只操作SIMULATION。个人权限域由后台关联，用户不再提交或选择工作空间。每个托管存档关联唯一scenario和本人club；旧场景接口继续服务既有数据，但不能绕过存档的预算、所有权和归档限制。

| 方法与路径 | 行为 |
|---|---|
| GET /me/lineup-saves | 当前用户未归档的托管存档及未启用的旧SIMULATION方案，旧方案saveManaged=false |
| POST /me/lineup-saves | name、teamName、initialBudget、sourceType(REAL/GAME)、contextId(固定来源版本)、formation、slots、note、idempotencyKey；必须11首发，最多25人且不重复。同一JTA创建独立模拟目录、自建球队、映射阵容、初始财务和唯一上下文 |
| GET /me/lineup-saves/{id} | 本人存档平面视图；包含原lineup字段、saveManaged、teamName、initialBudget、cashBalance、reservedObligations、availableBudget、sourceType/sourceContextId、archived、clonedFrom、activatedFromLineupId |
| PUT /me/lineup-saves/{id} | expectedVersion；只允许名称、球队名、阵型、slots和note。slots须属于本档可用球员，交易后可暂不满11首发；禁止修改初始预算、来源、场景和代表球队 |
| POST /me/lineup-saves/{id}/copy | name、可选teamName、expectedVersion、idempotencyKey。锁定原场景并刷新阵容版本后复制完整进度；新ID重映射，所有者权限和当前上下文重建，源目录版本/历史记录时间/账本/义务/合同/报价/交易/租借/条款/候选名单保留，当前日期统一读取服务器系统时间。旧历史回执只作审计，不在新档重放 |
| POST /me/lineup-saves/{id}/activate | 为本人旧SIMULATION阵容克隆独立档，返回新的planId，原阵容和旧场景不动。expectedVersion、idempotencyKey；旧场景尚无财务账户时须initialBudget，已有资金随进度继承 |
| DELETE /me/lineup-saves/{id} | expectedVersion，软归档；不删除交易与财务历史，归档场景拒绝后续业务写入 |

创建/复制请求幂等键在owner+path范围内有效；相同键不同请求返回IDEMPOTENCY_CONFLICT。变更版本过期返回VERSION_CONFLICT；越权读取不存在的档返回NOT_FOUND，绕过场景权限返回FORBIDDEN。托管场景finance POST返回BUDGET_LOCKED，预算在创建时固定；旧/me/lineups的通用copy/PUT/DELETE不能修改托管存档，也不能向其场景添加另一份阵容。活跃数据的后续业务规则保持本契约下文定义。


当前数据约束见[数据来源、处理与发布](API_AND_DATA.md)，模块约束见本文前面的架构说明。Java 包名前缀为 `cloud.football`。远程调用使用 `FootballRemote.execute(ApiRequest) -> ApiResponse`，业务 EJB 位于 EAR 中。

`ApiRequest` 包含方法、去除 /api/v1 的路径、字符串查询参数、JSON 请求体、会话令牌和请求编号。`ApiResponse` 包含 HTTP 状态及 JSON 信封。各领域入口实现 DomainEndpoint.handle(request, actor)，并调用所属领域的 Repository。

Actor 由 IdentityService 验证会话后构造。成功信封包含 data、meta、warnings，错误信封包含 error.code、error.message、meta.requestId。REAL、GAME 和 SIMULATION 的 ID 使用不同命名空间，数据关联固定到批次或版本。

分页从 1 开始，默认 20 条，最多 100 条。时间以 UTC ISO-8601 表示，金额以十进制文本表示，未知值及质量状态分别保留。

共享辅助类包括 JSON 信封与解析的 service.support.Json、输入校验的 service.support.Requests、业务异常 domain.DomainException 和身份 contracts.Actor。JPA 单元为 FootballPU，数据源为 java:/jdbc/FootballDS。Repository 不提交事务，事务由 EJB 管理。数据库迁移编号统一分配，历史迁移保留原字节。公开查询不执行初始化、导入或状态写入。

## 2026-10-18 · 查询扩展（兼容v1）

现实目录/比赛/榜单支持 `q`，兼容 `keyword`。按球员查比赛以发布记录 `minutes > 0` 为准；按球员查球队按赛季的MATCH_APPEARANCE或SEASON_ASSOCIATION，来源分组不作实际归属。常用球队别名仅用于检索，不合并身份。

`GET /players` 新增 `sort=name|team|goals|fplAssists|minutes|appearances|starts|yellowCards|redCards|saves|fplCleanSheets`、`order=asc|desc`；原筛选继续生效。返回附 `teamIds/teamNames/statistics`；现实与目录发布不一致时不拼当前现实统计。排序先于分页，未知数字始终最后，名称及ID稳定断同值。

`GET /teams/{id}` 增加 `statistics.standings/teamMetrics`。每个技术指标携 `value/aggregation/knownRows/totalRows/quality/sourceDefinition`。控球率AVERAGE，其余SUM；PL_R3技术统计与R1赛果分开。

`GET /players/{id}/statistics` 的 `fplDerived` 增加首发、纪律、门将、xG/xA等来自已存FPL_R2原始字段的汇总，以及各项KnownRows。PL_R4赛季归档独立，空值不变为0。

`GET /leaderboards?q=...` 只匹配相关球员，仍返回完整榜单的 `rank/ordinal/targetPage` 和 `totalRanked`；按返回页重新请求时省略q，保留原名次。界面显式搜索唯一球员自动定位，候选多于一人供选择。

`GET /game/players` 新增 `ranges=[{"code":"acceleration","min":70,"max":95},{"code":"stamina","min":75,"max":95}]`，条件AND，缺失值不匹配；仅APPROVED字段、0–100、上下界有效。支持 `sortBy=name|team|已审定rawCode`、`sortDirection=asc|desc`；`q/teamId/minRating`兼容原 `keyword/gameTeamId/minOverall`。新增 `numericAttributes/gameTeamName`，排序后分页，缺值末尾。分页仍page/pageSize，最大每页100，无cap参数。

以上均为只读查询，比较POST仍只读，不创建发布/导入/模拟业务记录；未增迁移或改变远程DTO结构。


## 2026-10-19 · 只读球员分析（兼容v1）

`GET /analytics/metrics?domain=REAL|GAME` 返回当前数据域的可选指标、来源、单位、方向、per90支持及可用人数。REAL必填seasonId；GAME必填snapshotId。沿用PublicationServiceBean对releaseId及目录/现实/游戏版本的可见性验证和参数注入，不修改活动发布。

`GET /analytics/players` 另接收x、y、可选z、valueMode=total|per90、minMinutes=0..20000、position、teamId。REAL默认至少900分钟；GAME仅total、minMinutes=0。服务返回完整筛选群体，分页由前端列表处理，不以目录第一页代替全体样本。散点UI要求各轴不同；后端允许x=y，供单指标分布复用。

返回points、excluded及summary；每个点含原始坐标、升序midrank分位数、逐轴coverage/quality、独立REAL/GAME ID、球队关联与原因。缺任意选中轴则排除并给出原因，已知0保留；相同坐标不抖动。代表点按HIGH取高值端、LOW取低值端，加最接近各轴50分位的样本；NEUTRAL不作优劣判断。

REAL的42项指标由FPL_R2逐场字段及PL_R4归档分别计算，不拼接来源。每90分钟使用同一来源、该指标与分钟均已知记录的分子/分母；分母为0则缺失。FC的34项只来自APPROVED数值字段，范围0–100；FC26 已核对的位置码按对应字典解释，未知码保留未知。REAL缓存键包含realPublicationId、catalogPublicationId与seasonId，GAME按快照，最多缓存4个脱离JPA的只读群体。

## 2026-10-20 · 模拟交易扩展（兼容v1）

以下路径均相对于 `/football-portal/api/v1`。沿用登录会话、写请求CSRF校验、工作空间隔离和球队管理授权；平台管理员不自动取得场景或球队权限。请求中的 `actingClub` 必须是当前场景内已授权球队。全部估值、工资、价格、合同、事件与归属变化属于SIMULATION，不写REAL发布、GAME快照或原始包。

### 上下文、预算与市场

| 接口 | 参数与行为 |
|---|---|
| `GET /scenarios/{id}/context?actingClub=...` | 返回当前用户/场景/球队选中的阵容、上下文version、阵容version及departedPlayerIds；未绑定返回selected=false。 |
| `POST /scenarios/{id}/context` | actingClub、lineupId；已有上下文须expectedVersion。只可选本人、同空间、同场景、同球队的SIMULATION阵容。 |
| `GET /scenarios/{id}/roster?actingClub=...` | 分页返回当前效力该模拟球队的可用名单。新签球员进入名单，不自动安排首发。 |
| `GET /scenarios/{id}/finance?actingClub=...` | initialized、cashBalance、reservedObligations、availableBudget、annualSalaryCommitment、canEditInitialBudget、version、entries、settledIncome、settledExpenses、netCashFlow；读取不初始化账户。后三项只汇总已关联transferId的实际入账流水，排除初始资金/调整和未支付预留，净额为收入减支出。 |
| `POST /scenarios/{id}/finance` | actingClub、initialBudget、idempotencyKey；金额为非负GBP文本，省略时采用100000000.00。调整已初始化账户须expectedVersion，可附reason；首次成交后BUDGET_LOCKED。 |
| `GET /scenarios/{id}/valuation?playerId=...` | amount、currency、source、ruleVersion、explanation；来源为SIMULATED_USER、SIMULATED_FROM_GAME_RATING或SIMULATED_DEFAULT，不代表真实市场身价。 |
| `GET /scenarios/{id}/rules` | 当前服务端规则元数据：TRADE_AI_POLICY_V1、SIMULATED、3轮俱乐部/2轮个人合同、最多2名交换球员/4期分期、5%分期折现、8%工资参考及手动付款标记；当前无规则修改接口。 |

`GET /scenarios/{id}/market` 支持q/keyword、clubId（现效力球队）、leagueId、originType=REAL|GAME、positions/position、availability、contractStatus，以及ageMin/Max、simulatedValueMin/Max、salaryMin/Max。多个合同或状态用逗号分隔；合同状态为UNKNOWN/CONTRACTED/EXPIRING/FREE_AGENT。所有条件AND，缺失数值不满足区间。

FC条件支持overallMin/Max（兼容minOverall/maxOverall）、potentialMin/Max、attributeCode（兼容attribute）及minValue/maxValue，或 `ranges=[{"code":"acceleration","min":70,"max":95}]`。市场FC范围按当前实现限定0–99，仅支持已审定字段；REAL球员仅在固定映射版本中存在已确认身份关联时取得FC值，不能按同名拼接。sortBy=name|club|age|simulatedValue|salary|已审定rawCode，sortDirection=asc|desc；排序/筛选后分页，未知末尾，ID稳定断同值。marketValueMin/Max、birthDateMin/Max无可信来源时返回FILTER_UNAVAILABLE。

市场行返回context=SIMULATION、owningClub/playingClub、availability、contractStatus/contractSource、age/ageSource、annualSalary、releaseClauseAmount、gameAttributes/gameAttributeSource、simulatedValuation/valuationSource/valuationRuleVersion、missing及canEditSimulationProfile。合同/年龄未知仍为UNKNOWN/null；positionOrigin缺失时UNKNOWN，不猜FC位置编码。模拟值不填入真实身价字段。

已签模拟合同优先：存在ACTIVE的PlayerContract且合同clubId等于当前playingClub时，市场合同状态统一采用CONTRACTED，年薪采用该已签合同的annualSalary，contractSource=SIMULATED_SIGNED_CONTRACT；合同/工资筛选、工资排序和显示读取同一值。手设profile及其历史仍保留，不能用旧FREE_AGENT/UNKNOWN覆盖当前有效签约，也不能据此称为真实合同资料。签约后按当前模拟球队归属起草普通有费出售，不再使用自由球员来源标识。

### 显式模拟资料与自由球员

`GET /scenarios/{id}/profiles/{playerId}` 返回contractStatus、contractSource、age、annualSalary、simulatedValue、releaseClauseAmount、source、reason、updatedAt、version、canEdit、currency=GBP。既无手设资料也无有效签约时，合同状态/来源UNKNOWN、数值与version为null。存在与当前playingClub匹配的ACTIVE已签模拟合同时，GET视图优先返回CONTRACTED、已签annualSalary和contractSource=SIMULATED_SIGNED_CONTRACT；source/reason/version仍描述保存的模拟资料，不因读取而覆盖其历史。

`PUT` 同路径仅场景owner可写。每次必须有 `confirmSimulationOnly:true` 和非空reason；source如提供必须为SIMULATED。可写contractStatus、age（16–55整数或null）、annualSalary（非负金额文本或null）、simulatedValue/releaseClauseAmount（正金额文本或null）。未提供字段保留，显式null清除；已有资料必须提供整数expectedVersion。可传idempotencyKey：完全相同请求重放原响应，同键不同请求返回IDEMPOTENCY_CONFLICT。客户端写操作应始终提供幂等键。

CONTRACTED/EXPIRING要求已有模拟归属。已有球队的球员设为FREE_AGENT还必须 `releaseToFreeAgency:true` 二次确认；报价预留阻止资料修改，活跃租借阻止释放。释放关闭旧归属历史、追加FREE_AGENT模拟证据、清空归属/效力队，已有合同置RELEASED，并只清理操作者已选阵容中的离队槽位。

归属未知不等于自由球员。只有明确FREE_AGENT资料且当前无归属/效力队/活跃租借时，可使用 `fromClub:"SIMULATION:FREE_AGENT"`、type=PERMANENT、fee="0.00" 起草。自由签约不含俱乐部交换或附加条款，仍须个人合同同意和正常结算。零转会费不免除另行填写的签字费/经纪费。

### 报价、谈判与事务结算

`POST /scenarios/{id}/offers` 必填actingClub、playerId、fromClub、toClub、type=PERMANENT|LOAN、expiresAt；提交/谈判前必须填写fee。currency仅GBP；LOAN须未来loanEndAt，可含borrowerSalarySharePercent（0–100金额文本）。费用最多两位小数。upfrontAmount与installments之和必须等于fee；installments至多4项，可用金额文本或含amount的对象。

可附cashPayerClub指定交易双方中现金付款方；exchangeAssets至多2名，每名含playerId、annualSalary、contractYears、squadRole，并须满足交换球员归属、可交易与预算校验。有效报价包括交换估值和折现分期，现金方向参与计算，不能只按名义fee判断零现金交换。

`GET /offers/{offerId}` 返回报价及terms、revisions、sellingWillingness、playerInterest、marketEvents、allowedActions。terms含preview、报价创建时保存的engineConfig快照、估值/规则来源、俱乐部轮次、个人合同轮次、分期、现金方向和条款；意愿分数仅为带来源的解释信息，不触发付款或转队。

| 命令（POST `/offers/{id}/{action}`） | 行为 |
|---|---|
| negotiate | DRAFT/SUBMITTED/COUNTERED下可协商；可重新传fee、upfrontAmount、installments、exchangeAssets、clauses、cashPayerClub、useReleaseClause。最多3轮，追加CLUB版本，回应ACCEPTED/COUNTERED/REJECTED。 |
| contract | 仅ACCEPTED；annualSalary、contractYears（1–5）、squadRole=CORE|STARTER|ROTATION|BENCH，另可signingFee、agentFee。最多2轮，追加PLAYER_CONTRACT版本；同意转READY_TO_SETTLE，拒绝转PLAYER_REJECTED并释放预留。 |
| settle | 仅READY_TO_SETTLE；当前操作者须绑定有效阵容。资金、分期义务、合同、条款、归属、选定阵容和审计在同一EJB/JTA事务中提交。 |
| cancel | ACCEPTED/READY_TO_SETTLE取消，释放球员预留；记录原因。 |

以上报价命令均需actingClub、expectedVersion、idempotencyKey。原submit/accept/reject/withdraw仍保留各自角色与状态校验；人工accept仅接受俱乐部阶段。旧complete与settle同样要求READY_TO_SETTLE，不能绕过个人合同或预算。接受/谈判完成均不转移归属，只有成交改变归属。

解约金须先显式设定模拟releaseClauseAmount，并在永久转会报价/协商中传 `useReleaseClause:true`，fee达到解约金、无交换且买方付款时直接接受俱乐部阶段，保存releaseClauseSnapshot；个人合同仍可拒绝。未勾选、费用不足或组合不适用时不能借此跳过普通谈判。

结算即时扣首付、签字费和经纪费，出售收入对应入账；未来分期和强制买断金额作为reservedObligations。可用预算为现金减预留，必须覆盖本次即时支出与新增固定义务；个人年薪单列承诺，不按现实日期自动扣款。并发不同报价共享同一财务边界，失败事务不产生半笔转会或扣款。只清理操作者选定阵容的离队槽位，其他方案保持原样。

### 租借、条款、模拟事件与手动待办

| 接口 | 契约 |
|---|---|
| `GET /scenarios/{id}/loans?actingClub=...` | 返回授权球队参与的ACTIVE租借；LoanAgreement无version字段。 |
| `POST /scenarios/{id}/loans/{loanId}/return` | actingClub、idempotencyKey；场景写锁和activeLoanId校验，不要求租借version。手动归还并恢复父合同；强制买断租借不能直接归还。 |
| `GET /scenarios/{id}/obligations?actingClub=...` | items、currency和context，可按status筛选；待办本身不会付款。 |
| `POST /scenarios/{id}/obligations/{obligationId}/settle` | actingClub、义务expectedVersion、idempotencyKey；普通分期仅结算一次，条款/买断使用对应接口。 |
| `GET /scenarios/{id}/extras/clauses?actingClub=...` | 可按status筛选并分页；行含clause、transfer、player、source=SIMULATION。 |
| `POST /scenarios/{id}/extras/loans/{loanId}/buyout` | actingClub、对应买断条款expectedVersion、idempotencyKey；付款并转为永久归属，非租借自身版本。 |
| `POST /scenarios/{id}/extras/clauses/{clauseId}/settle` | actingClub、条款expectedVersion、idempotencyKey；结算TRIGGERED_PENDING_SETTLEMENT的SELL_ON/BONUS。 |
| `POST /scenarios/{id}/extras/clauses/{clauseId}/exercise` | 权利受益球队、条款expectedVersion、idempotencyKey；BUYBACK/FIRST_REFUSAL仅记录EXERCISE_REQUESTED，nextStep=CREATE_TRANSFER_OFFER，不直接转队。 |
| `POST /scenarios/{id}/extras/events/simulate` | actingClub、当前本队playerId、idempotencyKey、可选整数seed；生成SIMULATED_PERFORMANCE及累计表现，触发奖金仅形成待办/预留，settlement=MANUAL_REQUIRED。 |
| `POST /scenarios/{id}/extras/events/market` | actingClub、offerId、idempotencyKey、可选整数seed；仅DRAFT/SUBMITTED/COUNTERED且非自由签约。每报价一次，影响下一次俱乐部提案的目标价；不立即付款、改状态或归属。 |

clauses最多3项：SELL_ON含percentage（>0且≤40）；BUYBACK含正amount；FIRST_REFUSAL无金额；BONUS含正amount、conditionType=APPEARANCES|GOALS|ASSISTS|HONOUR及1–10000整数threshold；BUYOUT仅LOAN，含正amount与buyoutType=OPTIONAL|MANDATORY。条款数值均用文本。可选买断执行时检查预算；强制买断在租借成交时预留，不等时间自动付款。

BUYBACK/FIRST_REFUSAL申请行使时，当前模拟owner必须仍为条款debtorClub且球员没有活跃租借；重复申请返回状态冲突。申请仅置EXERCISE_REQUESTED。BUYBACK后续独立PERMANENT报价必须由原受益球队购回、fee精确等于约定amount、无交换且回购方付款；俱乐部谈判按约定固定金额接受，不再被普通市场目标价阻断。FIRST_REFUSAL仍走普通价格谈判。两者均须另行取得个人合同同意并成功结算，才将权利置EXERCISED、记录triggeredByTransferId并改变归属；申请、俱乐部接受或个人合同同意均不会直接转队。

场景的当前时间取服务器系统时钟。对有权限的所有者，`POST /scenarios/{id}/clock` 返回 `400 INVALID_INPUT`，提示当前时间无法手动修改。报价命令以服务器时间检查截止时间，归还、付款和结算均由用户确认。使用 `GET /scenarios/{id}/clock` 和 `GET /scenarios/{id}/transfers` 核对活跃租借、报价、成交及事件。

错误状态按FootballFacade：INVALID_INPUT=400、未登录401、FORBIDDEN=403、NOT_FOUND=404；VERSION_CONFLICT、IDEMPOTENCY_CONFLICT、TRANSFER_STATE_CONFLICT、OWNERSHIP_CHANGED、PLAYER_RESERVED、ACTIVE_LOAN、BUDGET_LOCKED为409。INSUFFICIENT_BUDGET、UNKNOWN_MEMBERSHIP、TRADE_CONTEXT_REQUIRED、NEGOTIATION_LIMIT、MARKET_EVENT_LIMIT、FILTER_UNAVAILABLE等业务拒绝为422；不可用服务为503。重试须保留原请求和幂等键；真实编辑使用新键及最新版本。

### 验证与迁移

俱乐部由 `/me/clubs` 管理。俱乐部 ID 同时用作 `org-` 开头的独立成员空间，OWNER 为经理，MEMBER 为球探。个人存档与模拟场景排除组织空间。两种角色均可提交推荐，只有经理可审核和增删球探。采纳只改变推荐状态。经理可以从已采纳记录选择个人存档，通过市场查询参数 `targetSource` 和 `targetPlayerId` 定位球员。跨来源仅使用存档对应的已确认映射，唯一命中后打开球员详情，报价仍由用户发起。

当前迁移链为 V001–V020。执行范围、历史验收与未执行项见[当前状态](PROJECT_STATUS.md)，数据库升级、备份和发布恢复见[运维](DEVELOPMENT_AND_TESTING.md#服务部署迁移与数据库恢复)。

### 助手与伤情接口

以下路径均在 /football-portal/api/v1 下，助手接口需要有效登录。模型配置和个人任务按当前账号隔离。

| 方法与路径 | 用途 |
|---|---|
| GET /agent/settings | 读取当前账号的配置摘要及可选供应商 |
| PUT /agent/settings | 保存当前账号的供应商、模型和密钥配置 |
| POST /agent/settings/test | 测试当前输入的模型连接 |
| POST /agent/settings/models | 获取当前供应商提供的模型目录 |
| GET /agent/runs?lineupId=...；POST /agent/runs | 查询本人存档的助手任务；创建任务 |
| GET /agent/runs/{id}；POST /agent/runs/{id}/messages | 读取任务；提交用户消息或候选选择 |
| POST /agent/runs/{id}/step | 推进一次模型与工具处理 |
| POST /agent/runs/{id}/{pause,resume,takeover} | 暂停、继续或人工接管 |
| POST /agent/runs/{id}/approvals/{approvalId}/{confirm,reject} | 对当前有效确认卡执行确认或拒绝 |
| GET /agent/followups；POST /agent/followups/{purchase,prepare} | 查询后续事项，或准备购买与后续处理 |
| GET /agent/negotiations；POST /agent/negotiations | 查询或创建买入谈判 |
| GET /agent/negotiations/{id}；POST /agent/negotiations/{id}/{action} | 读取谈判，执行该入口支持的状态操作 |
| POST /me/lineup-saves/{id}/training/assistant | 依据当前球员生成训练建议和服务器预览 |
| GET /me/lineup-saves/{id}/injuries | 读取本人存档的伤情记录 |
| POST /me/lineup-saves/{id}/injuries | 按 playerId 和 tier 登记伤情 |
| POST /me/lineup-saves/{id}/injuries/{recordId}/complete | 到期后确认复出 |
| DELETE /me/lineup-saves/{id}/injuries/{recordId} | 解除该存档的伤情记录 |

伤情 tier 为 REST、LIGHT、STRIKE，到期时间为真实时间的 24、72、168 小时。未到期完成返回 NOT_READY。伤情登记目前校验账号与存档归属，登记球员的允许范围仍需按项目需求明确并复核。

交易助手准备方案与最终成交使用不同入口。确认请求须绑定当前有效卡片，服务端继续校验会话、账号、存档、版本和授权。模型目录可用及连接测试通过，不能单独证明所有模型支持完整工具流程。

### 当前供应商模型目录

`POST /agent/settings/models`（登录+CSRF，服务器调用前后复核会话）。请求：`provider`、`apiKey`、自定义接口的`baseUrl`，不要求`modelName`；Key留空仅可复用本人同供应商同接口已保存的Key。返回：`items[{id,label}]`、`partial`、`provider`、`notice`。请求只读供应商目录，不写用户配置。分页、响应与超时有限制，partial表示目录未穷尽；供应商拒绝/无此接口时手工填写。列表不证明模型支持全部Agent工具，需实际训练对话确认。
