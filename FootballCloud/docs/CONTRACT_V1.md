# API v1 请求、响应与权限约定

按业务入口记录参数、返回值和权限条件，数据版本和入口分组见[接口与数据](API_AND_DATA.md)。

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
| POST /me/lineup-saves/{id}/copy | name、可选teamName、expectedVersion、idempotencyKey。锁定原场景并刷新阵容版本后复制完整进度；新ID重映射，所有者权限和当前上下文重建，源目录版本/模拟时间/账本/义务/合同/报价/交易/租借/条款/候选名单保留。旧历史回执只作审计，不在新档重放 |
| POST /me/lineup-saves/{id}/activate | 为本人旧SIMULATION阵容克隆独立档，返回新的planId，原阵容和旧场景不动。expectedVersion、idempotencyKey；旧场景尚无财务账户时须initialBudget，已有资金随进度继承 |
| DELETE /me/lineup-saves/{id} | expectedVersion，软归档；不删除交易与财务历史，归档场景拒绝后续业务写入 |

创建/复制请求幂等键在owner+path范围内有效；相同键不同请求返回IDEMPOTENCY_CONFLICT。变更版本过期返回VERSION_CONFLICT；越权读取不存在的档返回NOT_FOUND，绕过场景权限返回FORBIDDEN。托管场景finance POST返回BUDGET_LOCKED，预算在创建时固定；旧/me/lineups的通用copy/PUT/DELETE不能修改托管存档，也不能向其场景添加另一份阵容。活跃数据的后续业务规则保持本契约下文定义。


当前数据与模块约束见 [API与数据](API_AND_DATA.md) 和 [架构](ARCHITECTURE.md)。Java package prefix `cloud.football`.
Remote transport: `FootballRemote.execute(ApiRequest) -> ApiResponse`, EJB in an EAR.
ApiRequest carries method, path (without /api/v1), query String map, JSON body, opaque session token and requestId.
ApiResponse carries HTTP status and a JSON envelope. Business endpoints are separate stateless local EJB components implementing DomainEndpoint.handle(request, actor).
Actor is constructed exclusively by IdentityService after validating a session. Never accept actor/role from the body.
Response JSON: `{data,meta,warnings}`; errors `{error:{code,message},meta:{requestId}}`.
IDs are prefixed strings with separate REAL/GAME/SIMULATION namespaces. All facts refer to immutable batch/version IDs.
Pagination page 1, default 20, max 100. Strings UTC ISO-8601; decimal money strings; unknown is null with quality.
DomainEndpoint owns route matching and calls only its domain's repositories. No universal SQL/DAO.

Shared helpers: `service.support.Json` (Jackson parsing/envelope), `service.support.Requests` (validated input), `domain.DomainException` (code), `contracts.Actor`.
JPA unit FootballPU, JNDI java:/jdbc/FootballDS. Entities have explicit table names. Repositories do not commit; EJB transactions own boundaries.
数据库迁移编号由主负责人统一分配；历史迁移不改写。
Public query methods must not initialize, import or change clock/state.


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

REAL的42项指标由FPL_R2逐场字段及PL_R4归档分别计算，不拼接来源。每90分钟使用同一来源、该指标与分钟均已知记录的分子/分母；分母为0则缺失。FC的34项只来自APPROVED数值字段，范围0–100；未核实位置码不解释。REAL缓存键包含realPublicationId、catalogPublicationId与seasonId，GAME按快照，最多缓存4个脱离JPA的只读群体。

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

`POST /scenarios/{id}/clock` 仍需owner、expectedVersion、newTime、idempotencyKey；时钟只前进，不自动归还、付款或批量修改报价（响应expiredOffers=0、returnedLoans=0）。后续报价命令仍检查截止时间，不能用过期报价成交。GET clock/transfers用于核对活跃租借、报价、成交及事件。

错误状态按FootballFacade：INVALID_INPUT=400、未登录401、FORBIDDEN=403、NOT_FOUND=404；VERSION_CONFLICT、IDEMPOTENCY_CONFLICT、TRANSFER_STATE_CONFLICT、OWNERSHIP_CHANGED、PLAYER_RESERVED、ACTIVE_LOAN、BUDGET_LOCKED为409。INSUFFICIENT_BUDGET、UNKNOWN_MEMBERSHIP、TRADE_CONTEXT_REQUIRED、NEGOTIATION_LIMIT、MARKET_EVENT_LIMIT、FILTER_UNAVAILABLE等业务拒绝为422；不可用服务为503。重试须保留原请求和幂等键；真实编辑使用新键及最新版本。

### 验证与迁移

当前迁移链为V001–V013。执行范围、历史验收与未执行项见 [当前状态](PROJECT_STATUS.md)，数据库升级、固定备份工具边界和Release恢复见 [运维](OPERATIONS.md)。
