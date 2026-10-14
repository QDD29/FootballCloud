# 2026-10-09 数据完整性审计证据

本报告、脚本和 CSV 由 C 数据核对组产出。原始资料只读；数据库备份、事务修复、导入规则与部署由主 Agent 集中执行。最新自动检查计数和未解决问题以本目录 `summary.json`、`issues.csv` 为准；原包缺陷及修复状态单独保存在 `issues-source-baseline.csv`，不能把原包仍有缺陷理解成修复后的 API 仍有同样错误。

## 输入、身份和比赛基线

实际资料目录为 `D:\云服务工程项目\足球云数据\英超2025-26真实数据` 与 `D:\云服务工程项目\球员球队联赛资源数据`。未执行包内程序、Lua 或游戏存档修改。真实包 42 个 CSV 加 README 与 ZIP 逐字节一致，文件清单及 SHA-256 在 `source-manifest.csv`。

| 核对项 | 结果 |
| --- | --- |
| PL/FPL 联合现实球员 | 884；FPL 841，PL 665，共享 622 |
| 现实球队、唯一比赛 | 20、380 |
| 球队逐场观察、球员逐场观察 | 760、29,747 |
| 比赛、球队场次、球员场次、PL 赛季主键重复 | 全部 0 |
| 无对应比赛的球员场次 | 0 |
| FPL team ID → PL code | 20 个一对一映射，由 R3 主客场双向验证 |
| 主客场组合 | 380 个有序对，每对恰好 1 场 |
| 每队赛程 | 38 场、19 主场、19 客场、19 个不同对手 |
| 总进球守恒 | 球员进球 1,005 + 乌龙 40 = 比赛进球 1,045 |

`schedule-coverage.csv` 与 `independent-standings.csv` 独立从比分计算，采用 3/1/0 分及积分、净胜球、进球数排序，完整核对积分榜。380 个比赛详情、884 个球员统计详情均读取；比赛路线和球员路线都得到恰好 29,747 条源主键。球员场次各指标、完整 rawFields、来源路径和行号逐项核对；PL 665 条赛季观察也逐项核对。8 个 FPL 榜单各 841 人，PL 助攻榜 277 个有值来源，完整分页及并列稳定 ID 顺序均核对。

## 历史归属缺陷及修复

原始 FPL `team_code` 是来源分组/快照球队，不是逐场参赛侧。原包的 40 列没有 `was_home`、`opponent_team`，README 也说明 fixture-derived columns 已在预处理时删除，不能从缺失列直接还原。旧导入逻辑仅检查 `team_code` 是否为比赛双方：303 条不在双方的记录被隔离为 PENDING_REVIEW，但球员对阵其新队时会被错误确认。

本轮为 25 人整理 28 次官方有日期转会证据，在 `reviewed-transfer-evidence.json`。转会窗口只推导逐场观察归属，不改变来源分组、现实球员 ID、原始 JSON 或指标，不将 FC 数据作为现实证据。

| 分类 | 数量 | 处理 |
| --- | --- | --- |
| 原缺失归属 | 303 | 其中 297 条恢复，6 条零分钟过期观察保留空参赛侧 |
| 隐藏错误确认 | 16 | 比赛双方校验原本通过，需从新队改回当场旧队 |
| 经证据确认的参赛侧修复 | 313 | `CONFIRMED_TRANSFER_WINDOW` |
| 保留原观察但不适用参赛侧 | 6 | `matchTeamId=null`，`NOT_APPLICABLE` |
| 已应用两批修复总数 | 319 | 主 Agent 的 316 + 3 事务台账，脚本只读核验 |

原 303 条缺失涉及 135 条正分钟观察、15 球、14 次 FPL 助攻，按 P1 登记。修复前 13 场球队侧进球不守恒；修复后的独立球队侧检查覆盖全部 380 场，乌龙计入对手，全部守恒。残留未分队的 6 条记录各自分钟、进球、助攻、乌龙均为 0；不影响个人总量或球队进球守恒。

优先计分证据：Semenyo 在 [英超官方 2026-01-09 转会公告](https://www.premierleague.com/en/news/4515794/man-city-sign-semenyo-from-bournemouth) 前的 10 球属于 Bournemouth；Guehi 在 [英超官方 2026-01-19 转会公告](https://www.premierleague.com/en/news/4549796/man-city-sign-marc-guehi-from-crystal-palace-in-january-transfer-window) 前的 2 球属于 Palace；Johnson 在 [Palace 官方 2026-01-02 签约公告](https://www.cpfc.co.uk/news/announcement/crystal-palace-sign-brennan-johnson/) 前的 2 球属于 Spurs；Strand Larsen 在 [Wolves 官方 2026-02-02 离队公告](https://www.wolves.co.uk/news/mens-first-team/20260202-strand-larsen-makes-wolves-departure/) 前的 1 球属于 Wolves。日期窗口结论与本地逐场得分关联，未用公告日期猜同日比赛注册资格。

三条同日零分钟记录另有比赛名单证据，保存在 `reviewed-match-evidence.json` 和 `same-day-attribution-repair-proposals.csv`：

| 球员 / 比赛 | 结论及官方证据 |
| --- | --- |
| Garnacho / 2561920 / 2025-08-30 United–Burnley | 不在双方名单；[Burnley 下一次对阵预览的 Last time we met](https://www.burnleyfootballclub.com/media-article/match-preview-burnley-v-manchester-united-2026)列出该场首发、已用替补和未用替补，结合同日 Chelsea 完成签约确认此来源零分钟观察不应归给旧队 |
| Ortega / 2562133 / 2026-02-01 Spurs–City | [Spurs 官方双方完整名单](https://www.tottenhamhotspur.com/news/1008954/confirmed-line-ups-spurs-vs-man-city)没有 Ortega；City 首发门将 Donnarumma，替补门将 Trafford |
| McAtee / 2561901 / 2025-08-16 Wolves–City | [City 官方双方完整名单](https://www.mancity.com/news/mens/wolves-manchester-city-202526-team-news-63890950)没有 McAtee，结合 Forest 同日签约公告，保留原零分钟观察但不赋予比赛参赛侧 |

来源页面作为 inert gzip 文件保存，哈希与下载结果见 `official-source-fetch.json`、`same-day-official-source-fetch.json`。部分官方页面拒绝直接下载时保留 URL、人工核验说明及明确失败状态；不把失败下载声称为本地原文已保存。Spurs 名单可经浏览器检索读取，直接下载失败已记录。

已应用台账不由本审计改写。脚本自动读取第一批 `../historical-repair-applied.json`，第二批通过 `--applied-manifest ../same-day-repair-applied.json` 加载。修正匹配必须与实际 publication、来源 package hash、原始 JSON SHA-256、来源分组、原指标及修改前状态一致，修复后的 API 还须符合台账。复核原始字段与复核修正字段分开，不会因为修改了预期值而掩盖 rawFields 变化。

## 赛季球队关系及名单

旧目录仅有 841 个 SOURCE_GROUPING 和 665 个 SEASON_ASSOCIATION，共 1,506 条来源关系。PL 赛季表的 665 人不包含 FPL-only 的 219 人，球队页只查询 SEASON_ASSOCIATION 会遗漏这部分来源球员。两类快照分组关系也无法展示完整多队赛季经历。

已确认正分钟观察形成 551 个球员–球队对，14 名球员确实为两个英超球队出场。15 个历史球队对不在原来源关系联集中，涉及 8,024 分钟、15 球、14 次 FPL 助攻，名单及原始证据在 `catalog-missing-historical-team-proposals.csv`。完整 551 对在 `catalog-match-appearance-proposals.csv`，主 Agent 已据此回填并实现导入支持，保留原 1,506 条关系。

新增关系采用 MATCH_APPEARANCE，只从已确认归属且 minutes>0 的记录生成。0 分钟转会窗口观察、NOT_APPLICABLE 与 PENDING_REVIEW 都不能生成出场关系。对照按 `(playerId,teamId,associationType)` 集合，不假设数据库 ID；建议 membershipId 已按现有末尾 teamCode 规则写出。

SEASON_ROSTER 应是同 publication、同 season 的 SOURCE_GROUPING、SEASON_ASSOCIATION、MATCH_APPEARANCE 联集后 DISTINCT player 的“赛季观察名单”。分页及 total 使用相同条件。它不证明当前合同或注册归属，不能作为模拟所有权的自动决定；首末出场日期不能冒充合同 validFrom/validTo。详情 memberships 保留各类关系的来源证据。

`--catalog-audit` 会严格核对完整 551 个 MATCH_APPEARANCE 对、20 队季名单及去重、884 联合球员/219 FPL-only 的覆盖。新接口部署后的结果见 `catalog-season-roster-coverage.csv` 与最新 `summary.json`。

## FC 能力与中文位置

FC ZIP SHA-256 为 `15d2d2a92a2976786c3bb11cd668c988ad763da5b096ad9427bef9bde94017ce`。546 个球员、149 列、81,354 原始单元全部通过能力接口逐字段核对，包括 rawValue、numericValue、quality、interpretationStatus、sourcePath、sourceRowNumber 和 dictionaryVersion。实际运行名单 G3 采用 `data/runtime/pl_roster_20260925_082335.csv`，不能误选离线 `pl_roster_from_save.csv`。

34 个直接命名数值字段已获字典批准，115 个字段保留原值且待解释，不把未知数字编码设为 0 或按现实位置猜义。187 次只读比较 POST 覆盖全部 546 人的 34 字段及默认六项雷达；重复 ID、4 人、未知属性、现实 ID 冒充游戏 ID 的错误码边界也核验。能力筛选另从源数据计算综合能力、抢断与潜力条件，核对全部分页结果。结果在 `game-audit-summary.json`、`game-field-audit.csv`、`game-position-evidence.csv`。

现实位置从同一来源核对，不把 FPL MID 和 PL Forward 等跨来源定义差异当作错误。`real-position-source-api-evidence.csv` 核对 API 的 FPL 优先/PL-only 回退位置；中文展示函数单独执行 13 项检查，其中 8 项覆盖本包全部位置词汇，另测复合位置、空值、未知值及 FC 数字码。结果 `position-label-verification.json`；FC 数字码显示未标注而非猜测位置。

## 口径与封面人物

PL 与 FPL 助攻、分钟、出场定义分别保留；PL 赛季空值不是 0，FPL 汇总不能直接覆盖 PL 字段。622 个共用 ID 的来源差异完整列在 `source-definition-differences.csv`；其中有值的助攻差异 123、分钟差异 386 属来源/定义比较，不列为同口径 API 数据错误。FC identityMappingVersion 为 UNMATCHED_V1，照片的 display-only 映射不能证明业务身份，FC 能力、比赛、名单和统计不填现实字段。

20 队封面人物按修正后的 FPL_GOALS 球队榜第一名、同分按现实 ID 稳定排序独立重算。人物仍保持原 20 队的候选第一名；恢复历史球队积分不会在本包改变这些封面人物。具体源期、修复后与投影见 `team-cover-leaders.csv`、`team-cover-leaders-after-repair.csv`、`team-cover-repair-impact.csv`。这只是榜单人物证据，不代表照片裁切视觉验收。

## 可重复运行与主 Agent 集成检查

从 FootballCloud 项目目录执行：

```text
python tools/audit_integrity_20261009.py --offline
python tools/audit_integrity_20261009.py --refresh --game-audit --applied-manifest audit/integrity-20261009/same-day-repair-applied.json
python tools/audit_integrity_20261009.py --catalog-audit --refresh-catalog --game-audit --applied-manifest audit/integrity-20261009/same-day-repair-applied.json
node audit/integrity-20261009/data/verify-position-labels.js
```

`--offline` 仅源审计，不证明当前 API；`--refresh` 全部实时读取，数据修复后必须用它；`--refresh-catalog` 只在其他已核验数据未改动的目录部署核对中使用，刷新季名单/关系和健康接口，其余请求复用带观察时间的缓存。缓存位于本审计自身 data/api-cache，不覆盖历史审计。

主 Agent 应重点保留以下回归：精确 packageHash、playerId、matchId 规则覆盖；来源分组与所有原指标不变；隐藏新旧队直接对阵不会误认；6 个过期观察为 NOT_APPLICABLE 且不变为出场；跨包无规则不会套用；380 场球队侧进球守恒；所有 29,747 条行键保持；551 关系重复导入幂等、原 1,506 来源关系不变；20 队季名单正确分页去重；同名/媒体显示 ID 不生成现实–FC 业务匹配。
