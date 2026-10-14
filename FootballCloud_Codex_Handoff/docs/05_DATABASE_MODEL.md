# 05 · 数据库与事务模型

## 1. 通用原则

单个MySQL实例即可；一个专用业务库内以catalog_/real_/game_/sim_/meta_/usr_表族划分职责。表前缀不是隔离的全部，Repository、组件接口、权限与测试共同保证边界。

内部主键独立生成，API以字符串表示ID，避免浏览器整数精度问题。外部标识带命名空间和作用域。所有事实可追溯，空值有语义。现实/GAME快照不可变，SIM和用户数据通过受控命令修改。

JPA映射与数据库功能适配现有版本，不默认MySQL支持部分唯一索引或新型JSON类型；原始记录可采用受控文本列。数据库迁移由Astra统一编号，执行前确认专用库和备份边界。

## 2. 赛事、目录与现实归属

| 实体 | 必需信息 | 约束/语义 |
|---|---|---|
| Competition | id、code、name、type、地区 | type=LEAGUE/CUP/HYBRID，不把英超写死 |
| Season | competitionId、label、start/end可空、ruleSetId | 同赛事赛季标签唯一 |
| Stage | seasonId、type、order、standingsApplicable | 联赛/小组/淘汰分别处理 |
| Round/Group/Tie | 阶段、轮次/分组/对阵、回合 | 首期只用必需部分；杯赛可无积分表 |
| Team | id、name、aliases | 不用名称做唯一身份 |
| Player | id、displayName、profileCompleteness | 不要求每位收录者都有比赛或完整资料 |
| SeasonTeam | seasonId、teamId、来源版本 | 同赛季同队唯一 |
| PlayerProfileObservation | playerId、字段、值、来源、观察日期 | 不同来源冲突可并存 |
| MembershipObservation | playerId、teamId、seasonId、associationType、observedAt、validFrom/To可空、状态 | 赛季关联、观察日名单、已证实区间分别表达 |
| RealTransferFact | player、from/to、type、occurredAt、fee可空、来源证据 | 当前无可靠明细时不填；不由模拟成交生成 |

非空有效区间采用[validFrom, validTo)半开区间；未知边界不假设赛季第一天/最后一天。多个观察记录冲突时保留，不强行压成一个currentTeam。

## 3. 现实比赛与统计

| 实体 | 必需信息 | 关键约束 |
|---|---|---|
| Match | season/stage、home/away、kickoffUtc、sourceGameweek、状态 | 主客不同且属于该赛季；标准时间来自可靠字段 |
| MatchResultObservation | match、比分、状态、来源版本 | 未完成不默认0:0 |
| TeamMatchStat | match、team、指标/数值、来源版本 | 同来源版本+比赛+球队唯一；球队必须是比赛双方 |
| PlayerMatchStat | player、match、sourceGroupingTeam、matchTeam可空、归属状态、核心指标、来源 | 同来源版本+球员+比赛唯一 |
| PlayerSeasonStat | player、season、范围、指标定义、来源/算法版本、值 | 不同指标口径分别存储 |
| TeamSeasonStat | team、season、定义、来源/算法、值 | 不能把个人零封相加当球队零封 |
| StandingSnapshot/Entry | publication、stage、ruleVersion、team、胜平负/进失球/积分/名次 | 每快照每队唯一；来自选定赛果 |
| StandingAdjustment | 球队、赛季、调整、证据 | 只有有可靠依据时创建，不猜扣分 |
| MetricDefinition | code、显示名、单位、来源定义、对象、aggregationRule | 区分FPL/PL，定义版本化 |
| ExtendedMetricValue | 所属统计记录、定义、值、质量和来源 | 只存已定义指标；不接受任意SQL字段 |

常用查询指标用明确列和索引；扩展指标表承载其余可解释字段，原始未解释字段留原始记录。不要把149个游戏字段加进real_player_stats。

积分计算对选定版本已完成比赛执行，规则另存。遇到规则不足的同分排名显示并列/待处理，不用球队姓名伪造确定名次。

## 4. FC游戏属性独立结构

| 实体 | 必需信息 |
|---|---|
| GamePlayer | id、productCode、externalPlayerId、displayName、来源作用域 |
| GameTeam | id、productCode、externalTeamId、name |
| GameSnapshot | id、product=FC26、gameDate、exportBatch、gameBuild可空、sourcePackage、dictionaryVersion |
| GameRosterSnapshot | snapshot、gamePlayer、gameTeam、号码原值等 |
| GameAttributeDefinition | rawCode、displayName、valueType、unit、interpretationStatus、evidence、version |
| GameAttributeValue | gamePlayer、snapshot、definition、rawValue、numericValue可空、quality |
| PlayerIdentityMatch | gamePlayer、realPlayer、状态、证据、reviewer、版本、有效性 |
| Asset | ownerType/ownerId、来源、kind、相对路径、hash、availability |

唯一约束：gamePlayer+snapshot+attributeDefinition。解释状态采用APPROVED/PENDING/UNSUPPORTED；读取为数字不等于业务含义已确认。

只有APPROVED字段进入图表。rawValue保留原码，不能将未知preferredfoot翻译成某只脚。属性定义改变建立新版本；不静默修改历史显示含义。

PlayerIdentityMatch状态：UNMATCHED/CANDIDATE/CONFIRMED/REJECTED。仅CONFIRMED公开挂接现实资料。一个相同游戏身份版本不允许同时确认到不同现实主体；发现歧义先撤销公开关联，保留历史证据。

未匹配GamePlayer独立存在并可展示。资产关联必须使用相应命名空间，不能凭数字碰撞发错头像。

## 5. 来源、导入和发布

| 实体 | 关键字段/职责 |
|---|---|
| DataSource | 类型REAL_FPL/REAL_PL/GAME/CATALOG、说明、许可状态 |
| SourcePackage | sourceId、包hash、文件清单、源声明时间、覆盖、只读位置 |
| ImportBatch | package、adapterVersion、ruleVersion、状态、计数、错误 |
| SourceRecord | batch、相对文件、逻辑行号、外部键、原始内容/hash |
| ExternalIdMapping | namespace、entityType、scope、externalId、internalId、证据 |
| ValidationIssue | batch/record/field、severity、code、说明、解决状态 |
| ConflictRecord | 主体与可比指标、候选观察、选择、理由、审核人 |
| FieldProvenance | 公开字段/指标引用、选用sourceRecord、转换链和定义版本 |
| RealPublication | 现实规范版本、批次集、策略、状态 |
| CatalogPublication | 目录、赛季关联、覆盖与证据版本 |
| ReleaseManifest | realPublication、catalogPublication、gameSnapshot、identityMappingVersion、发布时间 |

命名空间映射唯一键为(namespace, entityType, scope, externalId)。导入幂等键包括包hash和解析/规则版本；不能阻止经授权的同包新规则重处理。

批次状态建议REGISTERED→VALIDATING→STAGED→REVIEW_REQUIRED/READY→PUBLISHED；失败为FAILED。失败记录不成为活动版本。发布清单切换必须原子完成，已有清单不原地改内容。

## 6. 用户和自建方案

| 实体 | 关键规则 |
|---|---|
| User | 账号唯一、密码摘要、状态、初始密码需更换；无明文密码 |
| Workspace | 工作空间、所有者和状态 |
| WorkspaceMembership | workspace+user唯一，角色 |
| UserSession | 不透明会话或现有安全等效结构、到期、吊销 |
| FavoriteTeam/Player/Match/GamePlayer | 分类型关联，所有者+对象唯一；明确外键 |
| LineupPlan | owner、workspace、name、contextType、固定数据版本或scenario、formation、version |
| LineupSlot | plan、role/slot、playerRef、starter/substitute | 
| AuditLog/PlatformNotification | actor、operation、object、requestId、time、result，来源于平台真实动作 |

阵容首发11人不能重复，槽位唯一，替补不能同时占首发；不要求实际球队战术合法性。现实参考/游戏/模拟上下文明确，不跨上下文混装不可解释身份。

转会后旧方案保留，读取时返回不再可用球员提示，由用户决定修改；没有隐式删除槽位或替换球员。

## 7. 模拟市场与转会模型

| 实体 | 核心字段 |
|---|---|
| SimulationScenario | workspace、owner、name、baseCatalogPublication、baseGameSnapshot可空、identityMappingVersion、simulationClock、ruleVersion |
| SimulationClub | scenario、sourceTeamRef、nameSnapshot、league/seasonRef |
| SimulationPlayer | scenario、originType/subjectRef、identityKey、displaySnapshot、initializationEvidence |
| SimulationRegistration | scenario、player、owningClub、playingClub、activeLoanId可空、reservedOfferId可空、version |
| SimulationMembershipHistory | scenario/player、owning/playingClub、validFrom/To、reason、transferRef |
| ClubManagerAssignment | scenario/club/user、权限、有效状态 |
| ShortlistEntry | scenario、actingClub、player、note；组合唯一 |
| TransferOffer | scenario/player、from/toClub与联赛快照、PERMANENT/LOAN、feeAmount、GBP、feeBasis、expiresAt、loanEndAt可空、status、version |
| Transfer | offer唯一、completedAt模拟时间、记录时间、类型、来源/目标及费用 |
| LoanAgreement | transfer、owner/borrower、start/end、status、returnedAt |
| TransferEvent | offer/transfer、before/after、actor、actingClub、模拟/系统时间、reason |
| CommandReceipt | actor/场景/命令类型/idempotencyKey、请求hash、结果引用 |

SimulationRegistration对(scenario, player)唯一，代表当前状态；历史表记录区间。独立保存owningClub和playingClub防止租借时误改合同归属。

场景中经过确认关联的同一主体只能有一个identityKey。候选匹配不合并；后续身份修订不自动追溯合并已活动场景，需单独迁移决定。

## 8. 事务、锁和幂等

首选适合单机小规模的可解释方案：所有改变同一场景转会状态或模拟时间的命令先锁场景行，再按固定顺序锁注册/报价记录。对外仍校验expectedVersion。这个场景级写入串行策略用于防止时间推进、到期释放与成交竞态，不是全库锁。

成交、归属区间更新、当前注册、状态事件和命令回执同一事务。失败回滚。取消或过期要释放reservedOfferId，不能留下永久占用。

幂等键作用域包含真实执行用户、场景和命令类型；相同键不同请求内容返回IDEMPOTENCY_CONFLICT，相同键同请求返回原结果。结果未知的超时先按命令ID查询，不再次无键成交。

小型模拟空间的时间推进与到期处理可以在一个受控事务中完成；限制单次工作量并记录结果。未来数据量增大再演进批处理，不先引入消息队列或分布式锁。

## 9. 数据边界验收

现实重导入不改变game_/sim_/usr_；游戏快照新增不改变real_；模拟转会不改变real_/game_和原包hash；发布回退不清空用户数据；所有跨域读取通过授权接口。

测试使用专用MySQL测试库，验证真实唯一约束、回滚、锁竞争与重启恢复。禁止只通过内存Repository测试就宣称JPA/数据库链路完成。
