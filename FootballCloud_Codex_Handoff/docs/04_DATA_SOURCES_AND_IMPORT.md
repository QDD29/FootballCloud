# 04 · 数据来源、口径、导入和追溯

> 数字来自上一轮方案记录的附件审计基线。本文件是文字整理，没有重新执行本地审计。Codex必须以本地实际文件重算并记录差异。

## 1. 本地输入与包内路径

以下位置相对本文件：

- 现实ZIP：[英超2025-26真实数据.zip](../../足球云数据/英超2025-26真实数据.zip)
- 现实目录：[英超2025-26真实数据](../../足球云数据/英超2025-26真实数据/)
- FC ZIP：[FC26原始数据包](<../../球员球队联赛资源数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip>)

以下R路径相对现实包中的`英超2025-26真实数据/`根目录；G路径相对FC包中的`FC26_LiveStart_2026-05-25_PL_Data_2D/`根目录。实际解压目录应先核验，不能重复拼接根目录。

| 代号 | 包内文件 |
|---|---|
| R0 | `README.md` |
| R1 | `fpl_scraper/fpl_stats/fixtures/2025-26_all_fixtures.csv` |
| R2 | `fpl_scraper/fpl_stats/_merged/players/2025-26_all_players_gw.csv` |
| R3 | `pl_stats/<球队>_<代码>/events_stats/2025-26_events_stats.csv`，20份 |
| R4 | `pl_stats/<球队>_<代码>/players_stats/2025-26_players_stats.csv`，20份 |
| G0 | `PACKAGE_README_zh.md`、`prepare_summary.json`及运行时状态文件 |
| G1 | `data/offline/pl_players_full_from_save.csv` |
| G2 | `data/offline/pl_teams_full_from_save.csv` |
| G3 | `data/runtime/pl_roster_20260925_082335.csv` |
| G4 | `data/runtime/pl_fixtures_20260925_082335.csv` |
| G5 | `data/runtime/pl_stats_20260925_082335.csv` |
| G6 | `image_link_index.csv`、`FILE_MANIFEST_SHA256.csv`及相关资源报告 |

全部CSV/README无页码；来源定位采用相对路径、逻辑记录行号、外部键与哈希。

## 2. 待本地复验的现实基线

| 项目 | 上轮基线 | 不能误解为 |
|---|---:|---|
| CSV/README | 42个CSV+1份README | README所述整个上游仓库都在ZIP中 |
| R1比赛 | 380行、15列，380唯一code，全完成 | 实时赛事服务 |
| R2球员逐场记录 | 29,747行、40列 | 29,747次实际出场 |
| R2球员 | 841个player_code | 当前注册名单 |
| R3球队单场 | 760行，20队各38行，联合193列 | 760场不同比赛 |
| R4球员赛季 | 665行、665不同playerId，联合136列 | 每人都有完整所有统计 |
| 两球员来源 | 共同622个ID、并集884个ID | 884人均出场或都是当前球员 |
| 赛程覆盖 | 2025-08-15T19:00:00Z至2026-05-24T15:00:00Z | 各文件统一采集时间 |

R3列数181—188、R4列数127—134；按列名读取，不能固定列号。每队比赛数/主客数是本数据包核验基准，不能写死为所有联赛规则。

## 3. 关联规则

| 关联 | 使用方法 |
|---|---|
| 比赛 | R1.code = R2.fixture_code = R3.matchId |
| 球员 | 按R0声明关联R2.player_code与R4.playerId；本机仍做一致性核验 |
| R2.element | 保存为FPL内部标识，不等同player_code |
| 球队 | R2.team_code与R3/R4.team_id同源关联；R1.team_h/team_a是另一套编号 |
| R1球队编号 | 通过共同match code+Home/Away与R3建立一一映射，并检查全380场一致 |
| FC编号 | 独立命名空间，不和现实数值相同就关联 |

数据库生成内部ID；所有外部ID使用命名空间、实体类型、赛季/快照作用域。名称仅用于候选或别名，不能充当全局唯一主键。

## 4. 历史归属与出场问题

R2基线有303条记录、25名球员的team_code不是对应比赛双方；135条有正分钟。每名球员在该表只出现一个team_code，因此当前分组不等于完整历史球队分段。

保存sourceGroupingTeamId；matchTeamId需比赛参赛方校验。异常记录的球队归属标PENDING_REVIEW，球员个人数据仍留存；分队统计和首发分队不能使用待核对值。R4的文件分组也不能证明全赛季历史归属。

R2零分钟18,255行、正分钟11,492行；存在零分钟含牌记录。保留零分钟数据。若“出场记录数”采用minutes>0，明确算法和来源，不自动等同其他来源appearances。

每场starts合计22只证明该字段总量，不能消除球队归属异常。没有实际阵型坐标，不生成真实阵型。

## 5. 首选现实统计来源

| 规范指标/展示 | 来源与规则 |
|---|---|
| 赛程时间、完成状态、比分 | R1；使用带Z的UTC时间 |
| 球队积分、胜平负、进失球 | 从R1已完成赛果按规则计算 |
| 球队控球、射门、传球、防守/xG | R3同口径单场字段 |
| 球员进球、分钟、首发、黄红牌、扑救 | R2按player+match去重汇总 |
| 出场记录数 | R2中minutes>0的比赛数，名称注明定义 |
| FPL零封 | R2.clean_sheets，显式FPL口径 |
| PL归档助攻 | R4.goalAssists，只排序已知值并说明覆盖 |
| FPL助攻 | R2.assists，单独指标，不与上项合并 |
| 其他赛季技术指标 | R4对应字段，不倒推未提供的逐场明细 |
| 平均比赛评分 | 未提供可靠来源，不使用BPS或FC OVR替代 |

字段字典至少包含metricDefinitionId、来源字段、业务名、单位、对象、时间范围、可相加性、空值策略和规则版本。不同定义即使同名也分开。

FPL total_points/bonus/bps/ict_index/value/transfers_in/transfers_out不能当现实积分、比赛评分、真实身价和交易。FC属性也不能作为现实统计的缺失兜底。

基线：R2进球1,005+乌龙40=R1比赛总进球1,045，逐场总量核查通过。R4非空进球合计996；R2助攻942、R4非空助攻685。这些用于复核，不强行补平或把差值全解释为错误。

R2与R4分钟也存在大量差异，不逐人无说明切源拼榜单。

## 6. 缺失和时间

R3基线：射正空16行、扑救空52行；yellowCard/redCard全部0，另有totalYelCard/totalRedCard，需选正确字段。R4基线：goals空391、goalAssists空388、appearances/timePlayed各空167。

空白保留未知，不默认0。只有经说明且规则审定的稀疏零值语义才允许转换，并保留原始空值与转换依据。

R3 kickoff无时区；与R1文本存在0/1小时差。标准比赛时间用R1 UTC，不给所有R3时间固定减1。源时间仍保存供追溯。

区分比赛发生时间、来源观察日期、包导出时间、导入时间、发布时间、模拟时间。未知采集时刻不以文件修改时间代替；离线包不称实时服务。

## 7. FC包用途与边界

G1基线546行149列，G2为20队，G3当前546人。G5总1,967条/8赛事对象；筛compobjid=821得到英超602条587人。41人仅有英超统计，15人有两队统计，不因此认定有完整转会事实。

G6资源900目标、886成功、14缺失；文件清单1,797项此前核验通过。本机重新核验。图片数量不等于球队数，英超球队的多赛事统计不等于已接入其他联赛。

G1游戏属性必须实际入库并可视化，详见07号。G4/G5可保留原始审计，不发布为现实默认事实。游戏内日期2026-05-25、导出批次20260925_082335分别保存；游戏构建号未知。

read_report里提及的原存档表名不能当作已导出完整playerloans/其他联赛数据。派生stats_with_images不与原统计表重复导入累加。

## 8. 三类适配器与统一输出

1. RealPlCsvAdapter：分别解析R1/R2/R3/R4并标明来源定义。
2. Fc26SnapshotAdapter：解析FC主体、属性、游戏名单和图片。
3. CatalogSupplementAdapter：新增多联赛目录包；格式与验收见08号。

共同操作：inspectSource、readCompetitionsAndSeasons、readStagesAndParticipants、readTeamsAndPlayers、readFixturesAndResults、readStatistics、readAssets、validateAndNormalize。

输出规范观察记录而非直接写业务公开表。能力声明可为AVAILABLE/PARTIAL/NOT_PROVIDED/NOT_APPLICABLE/PENDING_REVIEW，并说明实际对象数和覆盖。

## 9. 导入与发布流程

登记原包 → 安全/哈希核验 → 表头类型预检 → 原始记录暂存 → 外部ID映射 → 字段标准化 → 业务校验 → 冲突审查 → 发布清单切换。

重复键同值可幂等去重，重复键异值保留两份观察进入冲突。实际唯一约束见05号。同场主客两文件不能去掉其中一队，也不能建两场比赛。

相同包哈希+适配器/规则版本重复任务返回已有结果；显式重处理创建新批次。失败批次不发布。分批暂存避免长事务，发布指针短事务原子切换。

来源优先级仅在同一主体、赛事、赛季、时间范围、指标定义下比较。现实优先游戏；两个不同现实口径不互相覆盖，合并前必须证明可比。

## 10. 可追溯与回退

保存sourceId、packageHash、filePath、logicalRowNumber、externalKey、batchId、parserVersion、definitionVersion、mappingVersion、selectedValueReason、reviewer、publicationId。

REAL、GAME、Catalog各自版本独立，通过ReleaseManifest组合。更新现实版本不覆盖FC；更新身份匹配不追溯改写已初始化模拟场景。回退切已有发布指针，不清库、不删用户收藏/方案/模拟历史。

原始文件和历史批次不可变。人工修正形成覆写记录及证据，不能直接编辑CSV后继续声称原始未变。

## 11. 数据和素材使用说明

现实包是第三方整理，不称英超官方产品。README对上游仓库范围及许可的声明要逐项核对，不能扩大到当前未提供目录或所有媒体。公开发布前核实数据、头像、队徽和FC素材使用条件。

新增外部目录使用允许的来源，记录页面/实体ID、赛季、观察日期与许可状态。不要绕过登录、付费或访问限制，也不要未经授权上传本地完整数据包到外部服务。

## 12. 本模块验收

逐文件行数/字段、主键、关联、重复、缺失和哈希可重现；识别历史归属异常；发布失败不影响现版；重复导入不加倍；版本回退不影响私有/模拟/GAME数据。测试不能把上述基线硬编码为所有未来数据的合法条件。
