# 球员训练模块实施计划

> **执行方式：**本会话直接实现时使用 `executing-plans`，逐项完成并核对。每个任务按复选框执行；不要将写入验收指向现有开发数据库。

**目标：**在独立阵容存档中，根据可信的近期比赛记录推荐训练，允许用户预览并选择 1、3、7 天训练，现实时间到期后手动完成并保存模拟能力增益。

**架构：**训练规则在纯 Java 领域层计算；训练记录和增益属于 SIMULATION 域，以现有存档和场景授权为边界。服务端按固定快照与确认身份读取 REAL/GAME 数据，保存可追溯训练记录；门户通过现有 Servlet/EJB 链路调用训练服务。显示和市场筛选使用同一模拟能力投影，原始发布不变。

**技术：**Java 8、JUnit 4、javax Java EE 7、JPA/JTA、MySQL 5.7、WildFly 10、Tomcat 9、原生 JavaScript/HTML/CSS；构建缓存、运行目录、测试库和临时文件留在 E 盘。

**设计：**[球员训练模块第一版设计](../specs/2026-10-28-player-training-design.md)

## 全局约束

- 基线为本地 `feature/player-training` 分支；先重新获取远端并核对迁移编号，不自动合并未审阅的团队改动。
- 保留历史 V001–V015 字节。当前计划新增 `V016__player_training.sql`；若远端已使用 V016，先与整合基线对齐并改用下一空闲编号。
- 五个方向的三个属性分别是：射门 `finishing/shotpower/longshots`；传球 `shortpassing/longpassing/vision`；体能与速度 `stamina/acceleration/sprintspeed`；防守 `defensiveawareness/interceptions/standingtackle`；门将 `gkdiving/gkhandling/gkreflexes`。
- 短/中/长是现实时间 24/72/168 小时，预期每属性 +1/+2/+3；已知能力上限 100。未知基准仅显示和保存独立的模拟增益，不补 0、不进入数值筛选。
- 必须保留 REAL、GAME、SIMULATION 隔离；GAME→REAL 只接受存档映射版本内唯一、双向无歧义的 CONFIRMED 关联。用户手动选择不受推荐缺失影响。
- 单球员单存档最多一项活动训练；开始/完成/离队在场景锁下完成，用户、存档、球队、球员、版本和幂等键均由服务端验证。
- 公开 GET、预览与倒计时不写业务数据；未到期不能完成。所有写入、迁移和 HTTP 验收只能在隔离测试库/测试服务执行。
- 数据库口令、应用口令、SQL 备份与会话凭据只保存在 E 盘私有配置；不打印、不提交、不复制到测试报告。不得运行会覆盖旧库的初始化或强制导入。

## 自审重点

1. **未知值与上限：**缺失基准只产生模拟增益；99.5 + 3 最多变成 100；不存在的属性不能因训练进入市场筛选。由任务 1、4 验证。
2. **身份和发布歧义：**未确认或双向冲突身份、同一存档目录对应多个现实发布时不读取他人/当前门户统计。由任务 3 验证。
3. **并发与重复：**开始、完成和球员离队共用锁顺序；同键同请求可重放，同键不同请求拒绝；只能完成一次。由任务 2、3、5 验证。
4. **存档复制：**新旧档复制的活动训练有独立 ID/占位和同一绝对结束时间；分别完成一次、不会共享增益。由任务 2、5 验证。
5. **现有市场 99 上限：**训练后可到 100 的 15 个属性能够以 100 筛选和排序，未训练字段沿用原 99 验证；列表和筛选结果一致。由任务 4 验证。

## Task 0: 准备可复用的构建命令和隔离测试环境

**文件：**新增 `FootballCloud/tools/run_training_unit.ps1`、`FootballCloud/tools/prepare_training_test.py`、`FootballCloud/tools/test_training_runtime.ps1`、`FootballCloud/tools/test_prepare_training_test.py`；更新 `FootballCloud/docs/DEVELOPMENT_AND_TESTING.md`。

**接口：**`run_training_unit.ps1 -Module <football-domain|football-services|football-portal> -Tests <JUnit类名数组>` 将类名用逗号连接后调用 `-pl <Module> -am -Dtest=<Tests> -Dsurefire.failIfNoSpecifiedTests=false test`。从 `.local/runtime.json` 读取 Java、Maven、数据包及 `mavenRepository`，将 `TEMP/TMP` 指向 `FootballCloud-environment/temp`；不能打印 JSON 或口令。整体验证仍用外部 `FootballCloud-environment/build.ps1 -Goal verify -Offline`。

- [ ] 先执行 `git status -sb` 和 `git fetch --all --prune`，检查远端所有分支及本地迁移目录；确认 `V016__player_training.sql` 没有被占用，记录基线提交，不改动现有未提交文件。
- [ ] 添加测试命令包装器，验证其 Maven 本地仓库、`TEMP/TMP` 和 `java.io.tmpdir` 都解析到 E 盘；运行 `-Module football-domain -Tests PasswordsTest`，预期该现有测试通过且缓存不写入默认 C 盘 Maven 目录。
- [ ] 新增独立测试环境准备器：要求显式指定仅限 `127.0.0.1` 的 MySQL 端口、尚不存在的 `football_training_test_YYYYMMDDHHMMSS` schema、`fc_train_YYYYMMDDHHMMSS` 独立测试用户、E 盘私有管理员配置文件和 E 盘测试根目录；schema、应用端口、目录或账号与开发环境相同则拒绝。允许复用本机 MySQL `3308` 实例，但测试账号只授权测试 schema，不借用开发账号。先检查权限和端口，再仅对新空库执行 V001–V015；任务 2 新增 V016 后单独应用它。出错保留现场，不清库重跑。
- [ ] 测试 WildFly、Tomcat、上传和 staging 必须分别位于 `.runtime/training-test/`，使用空闲且与开发环境不同的端口；本机建议 WildFly HTTP `18090`、管理 `19991`、门户 `18098`，其余 WildFly 绑定逐一核对并错开。测试 URL 和 schema 名必须写入忽略的 `.local/training-test-runtime.json`，不要调用现有硬编码 8088/8080/13307 的测试准备器。
- [ ] 编写只读配置/守卫测试：开发 schema 或 `18088`、非 localhost、已有非空测试 schema、配置目录逃逸或端口占用均拒绝；缺少凭据不得回退 root。测试运行目录和 MySQL 客户端临时配置均位于 E 盘/Q 别名。
- [ ] 构造并记录隔离测试库、账号和测试容器；确认 `SELECT DATABASE()` 为测试库，且测试用户无法写开发库。测试夹具包括两个用户各自的存档、REAL/GAME 发布、一个唯一确认匹配和一个未匹配球员；为已匹配球员准备 5 场已结束且有出场的比赛，其中至少 3 场进球/助攻字段为已知 0。仅向测试库写入，凭据和用户私人数据不进入夹具或 Git。
- [ ] 执行 `python -m unittest discover -s FootballCloud/tools -p test_prepare_training_test.py`，确认路径、端口、schema 和账号守卫通过；执行前将 Python 临时目录和 `PYTHONDONTWRITEBYTECODE` 设为 E 盘本机环境使用的值。

## Task 1: 纯训练规则和推荐算法

**文件：**新增 `football-domain/src/main/java/cloud/football/domain/training/TrainingRules.java`、`TrainingRecommendation.java`；新增同包 `TrainingRulesTest.java`、`TrainingRecommendationTest.java`。

**接口：**`TrainingRules.Direction {SHOOTING,PASSING,FITNESS,DEFENDING,GOALKEEPING}`、`Tier {SHORT,MEDIUM,LONG}`；`codes(Direction)` 返回全局约束中固定有序的 3 个代码，`hours(Tier)` 返回 24/72/168，`requestedGain(Tier)` 返回 1/2/3。`preview(BigDecimal base, BigDecimal existingBonus, Tier tier)` 返回 `Change {baselineKnown,currentValue,plannedGain,expectedValue,bonusAfter}`，数值以 `BigDecimal` 处理；`base=null` 或超出 0–100 表示未知，绝对值保持 null，累计模拟增益不超过 100。

**推荐接口：**`TrainingRecommendation.recommend(Set<String> positions, List<MatchSample> samples)` 返回按 `SHOOTING,PASSING,DEFENDING,GOALKEEPING` 顺序去重的 `Recommendation {direction,reasonCode,knownCount,total}`；`MatchSample` 明确包含比赛 ID、UTC 开球时间、是否结束、是否归属可靠、分钟、进球、FPL 助攻、FPL 零封和扑救。先过滤已结束、可解析时间、归属可靠、分钟 > 0，按时间倒序/比赛 ID 升序取最多 5 场；各字段只计非 null。位置分类与设计文档完全一致。任一规则需要对应指标至少 3 个已知样本；`FITNESS` 不自动推荐。

- [ ] 先写 `TrainingRulesTest`：断言五个方向的属性表；三档时长和增益；`base=99.5, bonus=0, LONG` 的当前值为 99.5、实际预期增益为 0.5、结果为 100；`base=100` 增益为 0；`base=null, bonus=2, SHORT` 返回 null 的当前/结果与 3 的累计模拟增益；无效基准按未知处理；未知方向和时长拒绝。例如：

  ```java
  TrainingRules.Change c = TrainingRules.preview(new BigDecimal("99.5"), BigDecimal.ZERO, TrainingRules.Tier.LONG);
  assertEquals(0, new BigDecimal("0.5").compareTo(c.plannedGain));
  assertEquals(0, new BigDecimal("100").compareTo(c.expectedValue));
  ```
- [ ] 写 `TrainingRecommendationTest`：构造 6 场不按时间排列的样本，确认仅取最近 5 场；未出场、未结束、归属待核对、时间未知不参与；3 场已知进球为 0 的 ST 推荐射门，3 场已知 FPL 助攻为 0 的 CM 推荐传球，3 场已知 FPL 零封为 0 的 CB 推荐防守，3 场已知扑救总数大于 0 的 GK 推荐门将；`null` 不当 0，已知样本不足 3 场不推荐；多位置去重且顺序稳定。
- [ ] 运行 `./FootballCloud/tools/run_training_unit.ps1 -Module football-domain -Tests @('TrainingRulesTest','TrainingRecommendationTest')`，确认因类或方法缺失而失败。实现上述纯规则后重跑，预期全部通过；不得依赖 JPA、浏览器、真实时钟或网络。

## Task 2: 训练持久化、迁移和存档复制

**文件（相对于 `FootballCloud/`）：**新增 `football-persistence/src/main/resources/db/migration/V016__player_training.sql`、`football-persistence/src/main/java/cloud/football/persistence/simulation/TrainingSession.java`、`TrainingBonus.java`、`TrainingRepository.java`、`tools/migrate_training.py`、`tools/test_migrate_training.py`；更新 `football-persistence/src/main/resources/META-INF/persistence.xml`、`football-persistence/src/main/java/cloud/football/persistence/simulation/SimulationRepository.java`、`football-services/src/main/java/cloud/football/service/personal/LineupSaveCloner.java`、`football-services/src/test/java/cloud/football/service/personal/LineupSaveClonerTest.java`。

**数据接口：**`TrainingSession` 保存 `id, scenarioId, lineupId, playerId, clubId, status, activeKey, direction, tier, ruleVersion, previewHash, baselineJson, plannedJson, actualJson, evidenceJson, startedAt, finishesAt, completedAt, version`。`activeKey` 仅活动时为 `scenarioId|playerId`，完成/离队中止后置 null 并建唯一索引；按 MySQL 5.7 的 utf8mb4 索引长度限制使用最多 161 字符。`TrainingBonus` 以 `SHA-256(scenarioId|playerId|attributeCode)` 为 64 字符主键，保存三个字段、`DECIMAL(7,4)` 模拟增益和 `@Version`。`TrainingRepository` 提供按场景/球员查询、活动训练加锁、单项增益查询/加锁、保存及 flush；请求回执复用 `CommandReceipt`。

- [ ] 在 `LineupSaveClonerTest` 先添加：复制已完成增益和活动训练后，`scenarioId/lineupId/playerId/clubId`、训练 ID 和活动唯一键均变为新档 ID；结束时间和历史来源不变；两份存档的增益实体互不共享；历史回执不可用于重放新档命令。新增实体后现有 `everySimulationEntityIsExplicitlyCovered` 仍须通过。
- [ ] 编写仅增加表、索引和外键的 V016；模型与 SQL 的列名、精度、可空性、索引、`@Version` 相符，并显式加入 `persistence.xml`。不修改旧迁移，不修改 REAL/GAME 表。
- [ ] 新增 `migrate_training.py --target test|development --sql-file <迁移文件>`，按文件 SHA-256 核对/登记 `meta_schema_migration`，已登记同哈希跳过、不同哈希拒绝；拒绝非项目迁移目录及 DROP/TRUNCATE/DELETE。测试目标只接受任务 0 的测试 schema；开发目标要求传入已核验、保存在 E 盘的备份及测试通过记录。MySQL 客户端私有选项临时文件写在 E 盘的 `Q:\mysql-tmp` 并在 finally 移除，避免 MySQL 5.7 无法读取中文路径；不将口令放到命令行或输出。
- [ ] 运行 `python -m unittest discover -s FootballCloud/tools -p test_migrate_training.py`，覆盖目标串用、迁移路径逃逸、危险 SQL、已执行同哈希、不同哈希及缺失开发备份均按规则处理；测试使用桩，不连接开发数据库。
- [ ] 扩展复制器的 `SNAPSHOT_TYPES` 和 `SimulationRepository` 保存入口；对活动键和增益主键按新场景/新球员重新计算，避免简单复制复合键或原存档回执。
- [ ] 在任务 0 的全新隔离库按 V001–V016 顺序迁移，确认 15 个旧迁移原哈希与 V016 独立登记；再次执行 V016 应按迁移记录跳过而不重复建表。使用两个连接竞争同一活动键，确认最多一个成功；允许不同球员各一项。运行 `LineupSaveClonerTest` 并确认通过。

## Task 3: 推荐、预览、开始和完成接口

**文件（相对于 `FootballCloud/`）：**新增 `football-services/src/main/java/cloud/football/service/training/TrainingServiceBean.java`、`TrainingContext.java`、`TrainingCommands.java`，以及 `football-services/src/test/java/cloud/football/service/training/TrainingContextTest.java`、`TrainingCommandsTest.java`；更新 `football-services/src/main/java/cloud/football/service/FootballFacade.java`、`football-persistence/src/main/java/cloud/football/persistence/provenance/PublicationRepository.java`、`football-persistence/src/main/java/cloud/football/persistence/real/RealRepository.java`、`football-services/src/main/java/cloud/football/service/game/GameServiceBean.java`。

**接口：**在 `FootballFacade` 的一般 `/me/lineup-saves/` 路由之前匹配 `/me/lineup-saves/{saveId}/training...`，避免被现有存档处理器截获。定义：

| 方法与路径 | 作用与输入 |
| --- | --- |
| `GET /me/lineup-saves/{saveId}/training/players` | 返回本档当前球队球员及活动训练状态 |
| `GET /me/lineup-saves/{saveId}/training/players/{playerId}/recommendations` | 返回最近有效比赛、来源、已知样本数和建议 |
| `GET /me/lineup-saves/{saveId}/training/players/{playerId}/abilities` | 返回当前档已知模拟能力和单列的未知基准增益 |
| `GET /me/lineup-saves/{saveId}/training/preview?playerId=...&direction=...&tier=...` | 返回规则版本、时长、预计结束时间、属性明细和 `previewHash`，不写入 |
| `GET /me/lineup-saves/{saveId}/training?playerId=...` | 返回训练记录；到期状态为计算结果，不更新表 |
| `POST /me/lineup-saves/{saveId}/training` | 输入 `playerId,direction,tier,previewHash,idempotencyKey`；服务端重新计算并开始 |
| `POST /me/lineup-saves/{saveId}/training/{trainingId}/complete` | 输入 `expectedVersion,idempotencyKey`；到期后事务内写入实际模拟增益 |

`previewHash` 使用规范 JSON 的 SHA-256，覆盖 saveId、playerId、方向、档位、规则版本、固定数据版本、每个属性的基准是否存在/值以及增益行是否存在/值/版本；按属性代码排序。预计结束时刻不参与哈希，正式开始时以服务端时间重算。新增 `PublicationRepository.realPublicationIds(catalogPublicationId,gameSnapshotId,identityMappingVersion)`：`gameSnapshotId` 为 null 时查询 `IS NULL`，否则比较固定 ID；仅有一个不同且非空的现实发布 ID 时允许用作近期数据，零个或多个均报告无可靠依据，不回退到当前活动发布。

- [ ] 编写 `TrainingContextTest`：REAL 来源可在固定发布中读取自身；GAME 来源只有唯一双向 CONFIRMED 才连接 REAL；同名/头像、单向多重和反向多重冲突均不连接；多个候选现实发布不读取；比赛过滤和 FPL 口径与任务 1 一致。
- [ ] 编写 `TrainingCommandsTest`：预览和 GET 无写入；短档 24 小时，提前 1 毫秒完成拒绝，到期时完成；同键同请求返回原响应，同键不同内容拒绝；预览版本变化必须重新预览；未知基准的绝对值为 null；已达 100 的属性实际增量 0。
- [ ] 写授权和并发测试：未登录、其他用户、归档档、非本队球员和离队完成均拒绝；同球员并发开始/完成只成功一次；失败事务不留下增益或回执；不同球员可并行训练。时钟通过测试注入，生产时使用现有 `SystemTime`，不添加公开改时接口。
- [ ] 先运行相关 JUnit 测试确认失败，再实现 `TrainingContext`、`TrainingCommands`、`TrainingServiceBean` 和路由。统一锁顺序为场景 → 球员注册 → 训练 → 按代码排序的增益；按现有 `CommandReceipt` 的请求哈希/重放规则处理开始与完成。历史记录保留预览时数据来源和规则版本。
- [ ] 在隔离库执行接口写入验收：开始前/后各读取模拟、REAL 和 GAME 值；确认到期完成恰好加一次，仅当前档增益变化。记录请求号和测试结果，不输出会话令牌或密码。

## Task 4: 市场和存档能力一致性、球员离队

**文件（相对于 `FootballCloud/`）：**新增 `football-services/src/main/java/cloud/football/service/training/TrainingAttributeOverlay.java`；更新 `football-services/src/main/java/cloud/football/service/simulation/ScenarioServiceBean.java`、`MarketFilters.java`、`TradeRosterServiceBean.java`、`TransferServiceBean.java`、`TradeExtrasServiceBean.java`、`TradeProfileServiceBean.java`，以及 `football-services/src/test/java/cloud/football/service/simulation/MarketFiltersTest.java`、`AttributeRangeQueryParityTest.java`；更新 `football-portal/src/main/webapp/assets/simulation.js` 和 `personal.js` 的存档内展示。

**接口：**`TrainingAttributeOverlay.apply(baseBySubject, bonusByPlayer, scenarioPlayers)` 返回不修改输入 map 的按模拟球员 ID 投影：已知基准 `min(100,base+bonus)`，未知基准保持缺失；模拟增益另行返回并标注 `SIMULATED`。`ScenarioServiceBean` 构建 `MarketFilters.Candidate` 时按模拟球员 ID 使用该投影；`TradeRosterServiceBean` 的当前存档球员行返回 `simulatedAttributes`，门户通过任务 3 的 abilities 接口读取同一投影。将投影用于当前存档内详情与模拟市场展示、过滤和排序；不要修改 `GameServiceBean` 的公开快照返回。

- [ ] 扩展 `MarketFiltersTest` 与 `AttributeRangeQueryParityTest`：训练后 finishing 99→100 时，展示、`ranges` 和排序均能找到 100；未训练球员同快照仍为 99；另一个存档和公开 GAME 仍为原值；未知基准即使有增益也不能命中数字筛选。
- [ ] 修正当前 `MarketFilters.ATTRIBUTE_CEILING=99`：仅任务 1 的 15 个可训练属性接受筛选上限 100，`overallrating`、`potential` 及其他属性沿用原 99。对多属性 JSON ranges 逐项按代码检查；测试 finishing=100 可用、overallrating=100 仍按旧规则拒绝。
- [ ] 在所有会改变 `Registration.playingClub` 的路径（永久交易、交换球员、租借成交/归还、买断、释放为自由球员）使用同一 `TrainingCommands.interruptForDeparture`，在归属变更事务内将旧球队活动训练置为 `INTERRUPTED` 并释放活动键。测试每条路径及失败回滚；训练完成与离队竞态不得同时加成和中止。
- [ ] 验证“另存为”后新旧档分别显示训练记录和增益；同一活动训练的两份副本互不影响，分别最多完成一次。运行 `MarketFiltersTest,AttributeRangeQueryParityTest,LineupSaveClonerTest` 和新增训练服务测试。

## Task 5: 训练页面与交互回归

**文件：**新增 `football-portal/src/main/webapp/assets/training.js`、`training.css` 和 `tools/test_training_ui.cjs`；更新 `football-portal/src/main/webapp/index.html`、`assets/personal.js` 及相关模拟球员详情展示。页面沿用现有组件和图片资源。

- [ ] 在存档卡片添加“球员训练”入口，始终携带当前 `saveId`；切换账号、存档或返回时清理倒计时与旧请求结果，不能把上个存档的结果显示给新用户。
- [ ] 显示球员列表、近期记录/推荐理由、五个方向、三种时长、预览表、预计结束时间和“模拟”标识；未知基准显示“原始值未知”，不显示 0。未关联或样本不足时仍能选择方向。
- [ ] “开始训练”使用当前预览哈希与新幂等键；响应后显示倒计时。开始或完成进行中禁用重复点击；超时先重新读取训练记录，再决定是否重试同一幂等键。未到期完成按钮不可用，服务端仍必须拒绝绕过 UI 的提前请求。
- [ ] 在 `test_training_ui.cjs` 使用项目现有 Node VM/DOM 夹具测试：选择短/中/长时预览参数及 +1/+2/+3；未知值显示；账号/存档切换时迟到响应不覆盖当前界面；重复点击只发一次；模拟时钟到期后显示完成；服务器版本冲突要求重新预览。
- [ ] 执行 `node --check FootballCloud/football-portal/src/main/webapp/assets/training.js`、`node FootballCloud/tools/test_training_ui.cjs`、现有 `test_lineup_saves_ui.cjs` 和 `test_market_saves_ui.cjs`；使用隔离测试门户浏览器检查桌面布局、操作路径和实际可访问文本。

## Task 6: 端到端验收与本机部署

**文件：**新增 `FootballCloud/tools/verify_training.py`；更新 `FootballCloud/docs/CONTRACT_V1.md`、`FEATURES_AND_USAGE.md`、`PROJECT_STATUS.md` 和工作区外的 `足球云整合版使用说明.md`。

- [ ] `verify_training.py` 必须同时校验：目标主机 `127.0.0.1`、测试端口与测试配置一致且不是 `18088`、测试 schema 名以 `football_training_test_` 开头、开发 schema 和测试 schema 不同。任一校验失败在创建账号、请求或 SQL 写入前退出。
- [ ] 在隔离测试环境创建两名用户和两份存档，覆盖可信 REAL 近期表现、确认 GAME→REAL、未确认身份、已知和未知属性；测试预览不写入、开始持久化、未到期拒绝、通过测试夹具将结束时间推进到过去后完成、幂等重放、非所有者拒绝、离队/归档、复制档隔离和服务器重启恢复。测试夹具直接调整时间只允许测试库；生产环境不提供改时接口。
- [ ] 对运行中的测试应用验证真实数据库/JPA、迁移记录、所有新增端点、市场展示/筛选/排序、头像与基础页面；所有写入只作用测试 schema。检查公开 REAL/GAME 发布快照与另一份存档在训练前后内容不变。
- [ ] 从整合副本根目录运行 `../FootballCloud-environment/build.ps1 -ProjectRoot ./FootballCloud -Goal verify -Offline`，再运行任务 5 的 Node 回归和 `python FootballCloud/tools/check_repository.py`；统计实际测试数、失败与跳过。任何失败先定位根因，不删除断言或用假数据掩盖。
- [ ] 更新接口契约和使用说明，明确时长、增益、上限、未确认身份、未知基准、离队中止、存档复制和时钟来源；`PROJECT_STATUS.md` 只记录实际验证的范围和未完成项。
- [ ] 本机体验需要新 schema 时：先备份整合版开发库并核对备份、迁移名称及开发库迁移记录；只应用新增迁移，不重建库。构建成功后使用 `FootballCloud-environment/start-integrated.ps1 -Deploy` 备份并更新本地整合版；确认 18088 的健康、活动发布、已有存档与公开数据。需要看完成状态时用隔离测试环境，不修改开发库系统时间。
- [ ] 确认 `git status` 只包含训练工作；分组提交并给出本地提交、测试结果、未验证事项和启动方法。没有用户明确要求时不推送、不合并远端 PR。
