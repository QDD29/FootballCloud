# 足球云统一球员资料与工作区改版实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. 用户选择在当前会话由本代理实施；按项目规则不创建子代理。

**Goal:** 交付欢迎首页、按需筛选、统一球员资料与全结果能力排序、固定分析图、清晰的个人空间及带能力图和可靠重试的训练页面。

**Architecture:** 新增只读球员聚合服务及独立的合并/查询组件，复用发布、目录、现实统计与 FC 审定属性。门户共享抽屉和原始属性雷达，各页面保留自己的业务控制器；交易、收藏与训练继续使用原权限边界和接口。

**Tech Stack:** Java 8、javax Java EE 7、Maven、JUnit 4、Tomcat 9、WildFly 10、MySQL、原生 HTML/CSS/JavaScript、现有 Plotly、Node VM/DOM 回归。

**Spec:** [已批准的书面设计](../specs/2026-11-02-football-workspace-redesign-design.md)

## Global Constraints

- 保留 Java 8、Java EE 7、远程 EJB、JPA/JTA、MySQL 与原生 HTML/CSS/JS；不更换框架。
- 只有双向唯一、状态为 CONFIRMED 的现实 ID 与 FC ID 可以合并；REAL、GAME、SIMULATION隔离。
- 所有目录查询先合并、筛选和全结果排序，再分页；缺失值始终末尾，0保留，主ID稳定破同值。
- 固定发布组合为catalogPublicationId、realPublicationId、gameSnapshotId、mappingVersion；显式版本不静默替换。
- 雷达仅用已审定原始属性；未知不补0，不合成未经确认的六大分数。
- “阵容收藏”复用原有球员、球队收藏，已有比赛收藏仍可访问；不增加阵容加星。
- 新建仍为11名不同首发、0–14名替补；固定来源与初始预算由后端验证。
- 训练仍为24/72/168小时、每属性申请+1/+2/+3、上限100，到期手动完成。
- 本轮无新表、无迁移；V001–V016及原始包字节保持不变。
- 临时文件、备份、依赖缓存、隔离库和运行文件留在E盘；凭据、构建包及SQL备份不入Git。
- 写入验收只用经校验的独立本机测试库/服务；开发库不用于制造训练完成或故障。
- 推送现有feature/player-training分支并更新草稿PR #2；不自动合并main。

## Review Focus

1. 部分发布缺失或不同版本的同名球员：可用来源继续显示，不错连、不以活动版本覆盖显式版本。由任务1/2验证。
2. 全目录最优能力记录落在末页、缺失与0并存：排序后分页仍正确，升降序均缺失末尾。由任务1验证。
3. 抽屉应用/取消、快速切球员和账号、旧请求迟到：不覆盖新条件，不泄露前账号草稿或解锁新操作。由任务3/4/6/7验证。
4. 25人名单跨页去重、来源切换、长姓名与不兼容身份：不提交错误来源ID，允许空替补，草稿可恢复。由任务6验证。
5. 训练POST已提交但响应丢失并刷新页面：复用原URL/载荷/幂等键，历史相似训练不当成功凭据，原始未知不变成0。由任务7/8验证。

## 路径、接口与执行约定

下文 `S` 指 `football-services/src/main/java/cloud/football/service`，`ST` 指 `football-services/src/test/java/cloud/football/service`，`W` 指 `football-portal/src/main/webapp`，`T` 指 `tools`；均相对本计划所在的Maven工程 `FootballCloud/`。每个文件路径由该前缀直接展开，不跨出本工程。

执行前核对Git、现有专用整合副本与用户会话约定；保留当前开发分支、私有环境和已部署版本，不复制原包/媒体/数据库来建立重复环境。需要新worktree时按using-git-worktrees核对既有授权与环境，不在计划阶段创建。

按任务执行测试先失败、最小实现、测试通过、审查本任务差异、精简中文提交。提交只列本任务实际文件，不用git add .。代码与测试存在未解决失败时不进入部署。任务的目录/模块数据模型约定见下文，不增加隐式字段。

## Task 1: 统一球员合并、筛选与全结果排序

**Files:** 新建 `S/player/PlayerProfileQuery.java`、`ST/player/PlayerProfileQueryTest.java`。

**Interfaces:**
- 输入源记录为`Map<String,Object>`：id、name、realPlayerId或gamePlayerId、position、realTeamIds、gameTeamId、realMetrics、fcAttributes；属性数值使用BigDecimal，未知为null或缺字段。
- `public static List<Map<String,Object>> merge(List<Map<String,Object>> realRows, List<Map<String,Object>> gameRows, Map<String,String> confirmedGameToReal)`；返回行包含id、name、realPlayerId、gamePlayerId、source（REAL/GAME/LINKED）及原来源字段。
- `public static Query parse(Map<String,String> parameters, Set<String> allowedRealMetrics, Set<String> allowedFcCodes)`；内部`Query`保存全部已校验筛选、排序与分页。
- `public static Page select(List<Map<String,Object>> rows, Query query)`；`Page.items`为结果页，`Page.total`为筛选后总数，`Page.page/pageSize`为实际请求值。
- 参数：keyword；source=ALL/REAL/GAME/LINKED（REAL/GAME为拥有对应资料）；seasonId；teamId与teamSource=REAL/GAME配对；position；ranges为JSON数组`[{code,min,max}]`且code来自FC审定白名单；sortBy=name、`real.<code>`或`fc.<rawCode>`；sortDirection=asc/desc；page=1–1000000（默认1），pageSize=1–100（默认20），沿用Requests限制。默认name/asc。

- [ ] 写合并测试`mergeOnlyUniqueConfirmedPairs`：一对一合并一次、REAL主ID不变；同名不合并；缺失端点不生成虚构记录；一对多/多对一关系独立保留。
- [ ] 写`sortBeforePaginationAndKeepNullLast`：真实样本含能力0、100、未知；取pageSize=1，断言desc首页=100、asc首页=0，未知均最后，同值按ID。写`rejectUnknownSortAndInvalidRanges`及多来源/球队/位置/姓名组合筛选、page越界返回空页但total不变的测试。
- [ ] 执行：`./tools/run_training_unit.ps1 -Module football-services -Tests PlayerProfileQueryTest`；确认缺少实现而失败。
- [ ] 实现上述签名；关系按所有映射双向计数再合并，不能边遍历边选择第一条。能力字段只读；不混合PL/FPL指标。Query对同字段重复区间取交集，空交集明确报INVALID_INPUT；缺值不通过数值筛选。
- [ ] 重跑同命令，预期0失败/错误；审查并提交“实现统一球员目录查询规则”。

## Task 2: 固定版本球员读取服务与公共接口

**Files:** 新建`S/player/PlayerProfileLoader.java`、`S/player/PlayerProfileServiceBean.java`、`ST/player/PlayerProfileServiceBeanTest.java`；修改`S/FootballFacade.java`、`S/provenance/PublicationServiceBean.java`、`docs/CONTRACT_V1.md`。仅如复用读取需要，给`S/game/GameServiceBean.java`与`S/real/RealServiceBean.java`增加明确的批量只读方法，不复制其写入逻辑。

**Interfaces:**
- `PlayerProfileLoader.load(ApiRequest request): Data`；Data包含sources（四版本及releaseId）、realRows、gameRows、confirmedGameToReal、allowedRealMetrics、allowedFcCodes。复用Repositories与GameServiceBean的批量审定属性、唯一确认映射读取；检查选定赛季与发布兼容。
- `PlayerProfileLoader.detail(Data data, String id): Map<String,Object>`返回identity、real、game、availability、sources；real/game各含本来源ID、已知统计/属性和来源信息。
- `PlayerProfileServiceBean implements DomainEndpoint`，`handle(ApiRequest,Actor): ApiResponse`；只接收GET `/player-profiles`与`/player-profiles/{id}`。列表`data={items,total,page,pageSize,sources,availability}`，详情data为上述detail。源数据只批量读，不逐行发API。
- sources是后续请求的完整版本依据。为该命名空间新增`PublicationServiceBean.resolveProfileSources(ApiRequest): Map<String,Object>`，在通用inject填入活动版本前执行：显式releaseId固定整份清单并校验所给版本一致；无releaseId但含版本参数时匹配已发布清单，多组不确定则返回INVALID_INPUT并要求releaseId；全未指定才选活动清单。注入后完整回传sources，防止缺失参数被其他活动发布补入。该公共接口即使由维护者访问也不允许草稿版本。首读缺少某类发布可返回部分结果；明确无效版本返回DATASET_INVALID，不返回伪造空目录。

- [ ] 写`fixedReleaseAndPartialSources`、`explicitIncompatibleReleaseRejected`、`detailKeepsUnmatchedSourcesSeparate`、`facadeRoutesProfilesBeforeCatalog`：断言未登录GET可用、POST拒绝、版本原样回传、缺FC仅返回REAL、显式坏版本错误、映射冲突不拼接。
- [ ] 执行`./tools/run_training_unit.ps1 -Module football-services -Tests PlayerProfileQueryTest,PlayerProfileServiceBeanTest`，确认新接口测试先失败。
- [ ] 实现Loader/Service及Facade分发；按来源白名单定义可排序统计，分页与total由任务1产生。详情中的FC原始快照不叠加训练。局部不可用返回明确availability，读取异常保留错误块标识。
- [ ] 更新契约，写明source语义、空值、版本、range编码和错误码。缓存首版不引入额外状态；如实测需要，公共缓存最多2个完整版本/赛季键，不缓存账号或模拟资料。
- [ ] 重跑本任务及已有`GamePlayerDirectoryTest`、`CatalogServiceBeanTest`；预期通过并提交“提供固定发布的统一球员资料接口”。

## Task 3: 欢迎首页、共享筛选抽屉与原始属性雷达

**Files:** 新建`W/assets/workspace-controls.js`、`workspace-controls.css`、`ability-chart.js`、`T/test_workspace_controls.cjs`、`test_ability_chart.cjs`；修改`W/index.html`、`W/assets/app.js`、`real.js`、`simulation.js`、`compact-workspace.css`及`T/test_workspace_navigation.cjs`。

**Interfaces:**
- `window.fcWorkspaceControls.createDrawer({trigger,title,readApplied,applyDraft}): {open(),close(),destroy(),content}`；由页面挂载原有筛选控件，open克隆当前已应用条件，applyDraft验证/提交成功才关闭，取消不提交。触发按钮aria-expanded与焦点、Esc、dialog背景约束由组件负责。
- `window.fcAbilityChart.render(host,{axes,series}): void`；axes为`[{code,label}]`，series为`[{label,values:{code:number|null}}]`，0–100；只绘制已知值，不补0或跨未知轴闭合；始终附带可读数值表。
- `#home`新的欢迎view注册到现有navigate；旧overview不再作为首页渲染。各页面工具条调用同一个抽屉协议，保留原提交/重试业务入口。

- [ ] Node夹具写`cancelDoesNotApply`、`applyFailureKeepsDraft`、`escRestoresFocus`、`radarLeavesUnknownGapAndKeepsZero`；精确断言：`assert.equal(appliedCount,0)`（取消后），`assert.equal(chartValueForUnknown,null)`，键盘可关闭且焦点回触发器。
- [ ] 运行新用例确认失败，检查首页路由回归仍能暴露旧行为。
- [ ] 实现组件与欢迎页；原始轴标签用textContent，验证数值有限且在0–100。沿用设计token，按钮有中文名称；工具条与drawer样式集中在新增CSS，清理本轮冲突规则，不再追加互相覆盖的大量选择器。
- [ ] 比赛、球队、榜单、模拟市场筛选移入抽屉，已应用摘要与清除按钮连接现有加载函数；draft与applied分离，版本变化清理不兼容条件。原数据列表保持可滚动，错误态不覆盖工具条。
- [ ] 执行新用例、`test_workspace_navigation.cjs`和`test_real_discovery.cjs`、`test_workspace_pagination.cjs`、`test_trade_desk.cjs`和`test_trade_extras_ui.cjs`。通过后提交“重整欢迎首页与按需筛选工具”。

## Task 4: 统一球员页面与详情

**Files:** 新建`W/assets/player-profiles.js`、`player-profiles.css`、`T/test_player_profiles_ui.cjs`；修改`W/index.html`、`W/assets/app.js`、`real.js`、`T/test_workspace_navigation.cjs`。

**Interfaces:**
- 统一view为`#players-view`，主路由`#players`；`#game`进入该view并默认source=GAME。原能力读取和比较代码保留为辅助比较view（`#game-comparison`，复用现有game-view），不再形成重复的主导航页；统一目录仍提供2–3人比较入口。
- `window.fcPlayerProfiles.open({id,sources,seasonId}): Promise<void>`用于收藏、分析等页面打开已固定版本的详情；目录请求消费任务2返回data，后续显式沿用sources。
- 收藏动作使用realPlayerId或gamePlayerId及对应原有收藏类型；不提交统一展示ID代替来源ID。已关联资料展示一个人、两类来源。

- [ ] 写`loadsFullResultSortFromServer`、`rapidSwitchRejectsOldDetail`、`partialDetailRetry`、`favoriteUsesOriginalSubject`、`legacyGameRouteKeepsFcFilter`；断言sortBy=fc.overallrating被发送，旧响应不改新球员，未匹配不创建另一来源，收藏的ID/版本准确。
- [ ] 跑新Node测试与导航测试，确认先失败；实现列表、排序、抽屉与详情加载，按任务2协议固定sources，变更查询重置页码。
- [ ] 详情同时提供现实表现、FC总评/潜力、原始属性雷达和数据表；局部错误独立重试，未知保持未知。原球员逐场表现与比较可从详情明确进入，旧链接仍指向同一身份与版本。改接`fc:open-game-player`、PLAYER类型的`fc:open-real-record`与`fc:analysis-open-real`到fcPlayerProfiles.open；球队/比赛事件保持原详情路径。`fc:analysis-compare-game`保留原版本比较能力并打开辅助比较view，避免隐藏旧页面仍响应数据加载。
- [ ] 用任务3渲染雷达：外场六轴及门将五轴按spec，缺失不画假值；单来源也有明确空块说明。保留原头像与来源台账，改头像相关布局前查看现有图。
- [ ] 跑新测试、导航及`test_player_detail_race.cjs`、`test_comparison_race.cjs`，检查JS语法；通过后提交“合并球员现实表现与FC能力详情”。

## Task 5: 固定分析图、显式缩放与公式说明

**Files:** 修改`W/assets/analytics.js`、`analytics-model.js`、`analytics.css`、`T/test_analytics_ui.cjs`；新增`T/test_analytics_viewport.cjs`。

**Interfaces:**
- `fcAnalyticsModel.zoom2D({xRange,yRange},factor): {xRange,yRange}`；放大factor=0.8，缩小factor=1.25，保持中心。`zoom3D(eye,factor)`等比调整eye长度并限制0.2–10；非有限输入恢复当前查询默认视角。
- `fcAnalyticsModel.formulaText(meta,axes,valueMode): string`只使用真实指标及服务端投影元数据；每90分钟和分位公式按spec，原始FC标注直接读取快照。
- Plotly配置scrollZoom=false、doubleClick=false；默认dragmode=false，平移/框选/套索/旋转由按钮显式启用，交互不重新发查询。

- [ ] 写配置捕获断言`assert.equal(config.scrollZoom,false)`、`assert.equal(config.doubleClick,false)`；测试按钮缩放范围、相机上限、重置、公式同来源分母、LOW方向说明及列表滚动不改视图。
- [ ] 运行`node tools/test_analytics_viewport.cjs`与`node tools/test_analytics_ui.cjs`；确认新增断言在现状失败。
- [ ] 抽屉接管原analysis-filters，应用时才切换指标组合；图表右上角提供设置与公式入口。二维放大/缩小用当前轴范围，三维用当前camera；只调用Plotly.relayout，重置使用当前数据布局。
- [ ] CSS分配固定图表区与独立列表滚动区，窄屏自然滚动；保留WebGL失败二维回退、重叠点与框选。测量容器尺寸变化后重绘，防止抽屉收起后画布重叠。
- [ ] 重跑两项测试及JS语法，预期通过；提交“固定分析视图并显示指标计算口径”。

## Task 6: 三入口个人空间与候选添加流程

**Files:** 修改`W/assets/personal.js`、`W/index.html`、`workspace-polish.css`、`T/test_lineup_saves_ui.cjs`；新建`W/assets/lineup-picker.js`、`T/test_personal_workspace_ui.cjs`、`test_lineup_picker.cjs`。

**Interfaces:**
- `window.fcLineupPicker.create({host,source,sources,onChange}): {setContext(source,sources),setSlots(slots),getSlots(),destroy()}`；source=REAL/GAME，slots仍为现有`{slot,playerId,starter}`数组，playerId是固定来源原ID。
- 候选列表使用统一接口：REAL来源source=REAL、GAME来源source=GAME；通过realPlayerId/gamePlayerId解出实际选择ID。真实来源的能力筛选仅用可信映射；缺少适用ID禁用添加。
- 默认添加至首个空首发，再至空替补。getSlots用于现有createLineup，不改body的来源、预算、幂等及版本字段。

- [ ] 写三入口独立显示、原PLAYER/GAME_PLAYER/TEAM/MATCH收藏保留、账号切换清理、离开草稿可取消测试。写跨页相同原ID只添加一次、11首发允许零替补、25人后拒绝第26人、调换位置不产生重复、切来源确认取消保留名单的测试。
- [ ] 运行新测试及`test_lineup_saves_ui.cjs`，确认新增期望先失败。
- [ ] 将个人空间分为首页与三个子内容视图；“阵容收藏”提供球员、球队、其他分类，继续调用现有/me/favorites，不新增数据类型。
- [ ] 实现候选筛选/分页/添加与已选名单；来源变化先确认，清理旧页请求与不兼容选择。已存档编辑从本队名单读取；自由球员未加入本队时不可保存到阵容。加入名单不直接提交数据库。
- [ ] 完整保留存档复制/激活/归档/市场/训练入口、原版本检查；重跑新测试及`test_market_saves_ui.cjs`、`test_trade_desk_bridge.cjs`，通过后提交“拆分我的空间并支持筛选添加阵容球员”。

## Task 7: 训练能力图与可恢复命令

**Files:** 修改`W/assets/training.js`、`training.css`、`S/training/TrainingServiceBean.java`、`T/test_training_ui.cjs`；新建`W/assets/training-command.js`、`T/test_training_command.cjs`、`ST/training/TrainingAbilityViewTest.java`。

**Interfaces:**
- abilities属性增加baselineValue、baselineKnown；保留value与simulationBonus原含义。已知基准从原始审定读取，不能用已封顶的当前值倒推。
- `window.fcTrainingCommand.create({storage,ownerId,saveId}): {begin({url,body,sources}),pending(),resolve(),clear()}`；begin将确切JSON载荷和幂等键冻结，未解决时不得替换成新命令；pending恢复相同账号/存档信封。键前缀`fc.training.pending.v1:`，值无认证信息，读回验证字段类型和大小，异常信封不执行POST并给明确恢复提示。
- 请求重试显式复用冻结的原URL、版本参数、原body；会话CSRF由当前app.request注入。sessionStorage不可写时只保留内存并提示刷新后的恢复限制，不把认证信息持久化。

- [ ] 写`baselineDoesNotReverseFromCappedValue`：原99、累计+5、当前100，baselineValue必须99，未知必须null。写`retryAfterLostResponseReusesExactEnvelope`：首次POST到达但响应丢失，重建controller后body/idempotencyKey不变；不同账号无法读取该信封；历史同方向记录不自动resolve。
- [ ] 写开始确认取消零POST、记录失败禁止新命令、旧finally不释放新锁、预览冲突需重新确认、未知雷达不填0和完成后能力更新测试；运行相关Java与Node用例，确认新测试先失败。
- [ ] 实现后端字段和命令状态组件；训练开始/完成由同一单飞控制器管理，错误分类：网络/超时/5xx保持结果待核实，成功或明确业务拒绝才resolve；幂等冲突保留诊断并禁止自动换键。会话失效等待重新登录，不自动重放写入。
- [ ] 页面读取abilities与preview，用任务3雷达叠加当前/预计，表中展示原始基准和累计增益；选中方向默认三轴，其他已知属性可展开。完成后重读能力/历史，迟到响应按账号、存档、球员、请求序号隔离。
- [ ] 跑`./tools/run_training_unit.ps1 -Module football-services -Tests TrainingAbilityViewTest,TrainingCommandsTest,TrainingContextTest,TrainingAttributeOverlayTest`及两项Node测试；通过后提交“展示训练能力变化并恢复结果未知的命令”。

## Task 8: 集成验收、本机部署与团队交付

**Files:** 新建`T/verify_workspace_redesign.py`、`T/check_workspace_text.py`；更新`T/verify_training.py`、`docs/FEATURES_AND_USAGE.md`、`docs/CONTRACT_V1.md`、`docs/PROJECT_STATUS.md`；必要截图与摘要只写可审查且无凭据的audit目录。

**Interfaces:** 新HTTP验收脚本复用`verify_training.guard()`和隔离测试客户端；不自动创建/重建已存在数据库。测试报告区分本轮真实结果、历史证据、未执行项目。文本检查仅针对本轮变更的HTML/JS/CSS/文档，严格UTF-8解析，报告U+FFFD与常见错误转码片段供核实，合法文字不机械替换。

- [ ] 核对准备环境脚本与现有.local测试元数据；复用隔离库及服务，若未准备则按原训练流程创建新空隔离环境；验证URL=127.0.0.1、测试端口/库/服务base与开发不同。在任何写入前断言隔离约束，故意传开发配置时脚本必须拒绝。
- [ ] 编写并运行HTTP验收：统一目录的跨页排序、无歧义身份、发布固定与来源缺失；创建测试账号/存档，完成11首发/可空替补、原ID收藏、训练已知/未知预览；通过隔离库夹具制造到期，验证完成、重复命令、离队、复制与原数据不变。响应丢失由测试客户端丢弃已成功POST回包，再用原载荷重试；断言同一训练ID、增益只加一次。
- [ ] 执行全模块`./tools/build_peer.ps1 -Goal verify -Offline`，环境设置TEMP/TMP及java.io.tmpdir到已有E盘temp，并使用私有mavenRepository；逐个运行`tools/test_*.cjs`、相关Python工具单测、`python tools/check_repository.py`和文本检查，记录实际计数。不得删除失败断言。
- [ ] 在隔离门户执行真实浏览器流程：欢迎页、六页筛选抽屉、统一球员排序/详情、分析滚轮与按钮、三入口及候选添加、训练图与确认/完成。浅/深色分别检查1920×1080、1366×768、390×844、200%缩放，长姓名/空态/错误态/键盘可达；截图证明无重叠截断。复用浏览器技能，连接失败按文档恢复；若仍不能验收，明确记录剩余项，不能标记视觉通过。
- [ ] 按真实验证结果更新文档，明确原计划已交付项与本轮收尾范围；查阅相关变更diff，修复重要缺陷后重跑受影响验证。按AGENTS保持单代理执行，不能虚构独立代码审查。
- [ ] 使用已有部署工具先备份，再替换本项目WAR/EAR；初始化已核实指向E盘的MySQL别名，使用start_all/整合启动包装恢复本机服务，禁止启动不属于本项目的base。核对健康UP、资源HTTP200/哈希、公共发布与已有账号/存档只读可用；不以健康接口代替业务验收。
- [ ] 审查Git仅含本轮文件，无原包、凭据、SQL或运行产物；提交中文说明、push feature/player-training、更新草稿PR #2的最终范围与测试证据，读取远端PR合并条件。仍有关键未验证项则保持草稿，保留main；交付本机链接、操作路径、提交号与实际限制。

## 计划自审与交接

任务1/2覆盖spec的身份、版本、全结果查询与接口；任务3/4覆盖欢迎页、抽屉、统一详情与原始能力图；任务5覆盖分析；任务6覆盖三入口及原收藏；任务7覆盖训练能力与超时恢复；任务8覆盖端到端、乱码/重叠、部署与推送。五项Review Focus均有对应测试步骤。

各任务应在自己的提交中形成可测试结果；前端消费者从任务2的固定响应结构取数据，不绕过公共接口直连Repository。实施前先由用户审核本计划，沿用已选择的本会话直接实施方式。当前计划本身不表示产品改版已实施或验收完成。
