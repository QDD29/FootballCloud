# 数据来源、处理与发布

本文说明来源、数据边界、身份及发布。接口路径与权限见[技术架构与 API 契约](ARCHITECTURE.md)，运行状态见[当前状态](PROJECT_STATUS.md)。

## 接口约定与定位

接口入口和错误处理见[技术架构与 API 契约](ARCHITECTURE.md#接口约定与定位)。

## 三域与数据库

| 域 | 内容 | 可写边界 |
|---|---|---|
| REAL | 现实目录、赛程、比分、PL/FPL原字段与统计 | 经版本化导入、审查和发布 |
| GAME | FC球员、名单、149字段、字典和快照 | 独立游戏导入与快照 |
| SIMULATION | 归属、报价、合同、工资、估值、财务、义务和事件 | 授权存档内显式业务命令 |

`catalog_ / real_ / game_ / sim_ / meta_ / usr_`表族配合Repository、权限和测试维护隔离。`FootballPU`使用 `java:/jdbc/FootballDS`，只validate。当前统一迁移链为 V001–V019；V011迁移记录表按文件名和SHA256登记。应用不自动执行迁移。

`sim_injury`（V017/V018）存个人阵容的伤情康复状态：唯一键为阵容与球员，`scenarioId/clubId` 可空以兼容现实阵容存档；每条含等级、状态、开始与到期时间。伤情不写现实域，也不进入公开发布。

ReleaseManifest固定现实、目录、FC快照、身份映射版本；公开读取只见已发布版本。回退重新激活旧清单，不删除用户/模拟数据。模拟场景固定初始化版本，不受活动发布切换影响。

## 原始数据链路

英超原始数据目录中的英文 README 保留上游项目原文，描述的是上游数据集；足球云使用的原包范围与处理口径以本节和实际输入为准。

原包与解压CSV保持只读，原始目录说明继续保留。路径相对于仓库根目录：

| 输入 | 路径 / 用途 |
|---|---|
| REAL | `原始数据/英超现实数据/英超2025-26真实数据.zip`及同名目录 |
| FC | `原始数据/FC数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip` |
| 目录补充 | `FootballCloud/data/catalog-supplement-v1/`，格式与来源保留，不代表已激活 |
| 界面参考 | 原Release中 `fc界面.zip`，用于设计取证，不是业务导入或启动依赖 |

现实来源按列名读取，不能固定列号：R1为fixtures，R2为FPL合并逐场，R3为20队球队单场文件，R4为20队球员赛季文件。R1.code、R2.fixture_code、R3.matchId关联比赛；R2.player_code与R4.playerId按同源证据关联，FPL element另存。R1球队编号与其他来源编号需用同场主客关系建立映射。

当前包的历史核验基线为380比赛、760队次、29,747逐场球员源行、665个PL赛季记录，目录并集884球员；FC完整属性546球员、20队、149原字段。它们是特定包的数量，不是未来数据必须满足的硬编码规则。

## 统计与归属

- 赛果与积分来自R1已完成比赛；同场主客两个R3文件不能重复生成比赛。
- FPL逐场进球、分钟、助攻、正分钟出场与PL归档分别保留。FPL零封是FPL口径，BPS/积分/价格/转会计数不是真实评分、身价或交易。
- 历史来源最初识别303条球队异常；后续精确包规则为319条：313条确认历史球队、6条零分钟不适用。`HistoricalAttribution`核对包SHA、球员、比赛和旧值，保留原字段，生成可靠MATCH_APPEARANCE关系。
- 零分钟记录仍保留，可能含牌。正分钟出场数不自动等同其他来源appearances。Hickey的PL分钟685与FPL679、PL进球/助攻空与FPL零值是口径差异，不应强行补平。
- 空值、0、不适用、待核对分别表达。R3时间未带时区，标准开球取R1 UTC，不统一减一小时。

分析指标来源互不拼接；每90分钟使用同一来源、指标与分钟均已知的记录作为分子/分母，分母为0返回缺失。REAL有42项指标，GAME有34项获准数值字段；缺失坐标排除并说明，已知0保留。

## FC解释与身份

546×149原始单元保留，34项直接数值通过APPROVED白名单。加速、终结、短传、盘带、站立抢断、耐力可作为直接雷达轴，不称游戏原生六大总分。数值原样展示，不逐人归一化，不将缺轴补0。

FC26 特定版本的已知位置码通过 FC26-POSITIONS-1 解码，已知惯用脚、生日及入队日期码通过 FC26-BIO-1 解码；其他版本与未知码保留未知。skillmoves 及其他未确认复合字段保留原值。runtime统计中的587名英超球员不等于546人都有完整属性，不能为额外41人复制能力。

REAL与GAME身份状态分UNMATCHED/CANDIDATE/CONFIRMED/REJECTED；同名、头像别名或数字碰撞不能确认业务身份。未匹配FC球员仍可独立查看；只有CONFIRMED挂接现实资料。已被发布或场景引用的匹配版本冻结，纠错建立新版本。

## 导入、资源与授权

上传登记artifact → VALIDATING → IMPORTING → READY / REVIEW_REQUIRED / FAILED → PUBLISHED → ReleaseManifest → 激活。原包哈希加解析/规则版本构成幂等键，显式reprocess创建新批次。启动恢复把残留运行批次标FAILED，不能猜测完整性自动发布。ZIP限制路径、条目、解压大小，不执行包内Lua/EXE。

媒体映射、裁切、原图、来源台账与 `media-credits.html`完整保留。2026-10-09历史验收为1430条目录头像、913独立资产，含明确标识的Alfie Pond、Alfie Brooks两条AI辅助头像；历史数量不替代本次资源检查。展示关联不能修改业务身份。

资源用途见根目录 [声明](../../资源使用说明.md)。非商用、非盈利、仅用于学术研究的用途声明不替代第三方许可。Plotly的LICENSE及来源/SHA随本地资源保留。数据审计、原图哈希、AI来源和数据库恢复证据见 [审计入口](../audit/README.md)。


自动同步以官方 FPL `code` 延续原 REAL:PL 的全局球员/球队/比赛来源编号，FPL 季内 `id` 仅用于接口调用与逐场关联，不跨赛季当作身份。赛季来自官方赛事首轮截止日期。来源下载不占数据库事务；新现实/目录版本、发布批次、清单及活动指针同事务提交，保留当前 FC 快照与确认映射。全部源 JSON、有效快照和更正原因存入 `meta_sync_run`；状态/历史摘要查询不载入大型快照。新版本仅包含来源当前赛季，旧赛季在历史发布中保留。

设置 PUT 与批次写入携带 `expectedVersion`；手动 publish 另传 `activeVersion`。correct 携带 `kind`（matches/players/performances）、`recordId`、`fields`、`reason`；逐场 recordId 为 `elementId:fixtureId`。records 可传 `kind/playerId/query/page/pageSize/original=true`。自动任务遇活动清单改变会暂停该批次。新数据源是 FPL，不会填造 PL_R3/R4 的缺失字段。模拟存档不自动升级来源。


打开网站更新：`GET /data-status` 的meta额外提供本会话csrfToken，包含访客；`POST /data-status/check` 使用该CSRF令牌触发限频后台检查，可传retry=true。公开入口只能请求检查，不能指定数据源、强制发布、更改配置或绕过管理员暂停。正常访问15分钟冷却，失败重试1分钟冷却；共享数据库租约防止多标签并发。GET不启动导入，写入口仍校验Origin和CSRF。状态摘要提供lastStatus/lastMessage/publicationHeld/publishAt，供网页轮询、提示故障及刷新活动发布。


### 当前供应商模型目录

模型目录请求与响应见[技术架构与 API 契约](ARCHITECTURE.md#当前供应商模型目录)。
