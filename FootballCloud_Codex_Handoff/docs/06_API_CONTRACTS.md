# 06 · API与组件契约

> 这是实施契约草案v1，不是已运行API的声明。Astra在开始并行写实现前冻结DTO和错误码；调整需同步调用方和契约测试。

## 1. 总体边界

浏览器只调用Tomcat同源`/api/v1`；Tomcat转换为WildFly远程组件调用。门户不公开JPA实体。内部组件通过本地接口组合，DAO不作为远程服务。

EJB是首选绑定，不代表课程已指定唯一协议。变更绑定不应改变领域输入输出与规则。

## 2. 通用输入输出

| 字段 | 约定 |
|---|---|
| id | API统一字符串；不得混用现实/游戏/模拟ID |
| releaseId | 当前组合发布清单；查询开始后固定，不在同一请求内切版本 |
| realPublicationId/catalogPublicationId/gameSnapshotId | 对应独立数据版本；不得相互替代 |
| scenarioId | 所有模拟读写必须指定且校验空间权限 |
| page/pageSize | 统一从1开始；默认20、最大100为项目配置值 |
| sort | 仅允许白名单字段，禁止原始SQL片段 |
| expectedVersion | 更新/状态命令的乐观版本前提 |
| idempotencyKey | 交易与重要变更的请求幂等标识 |
| requestId | 门户到业务组件的链路追踪号 |
| source/metricDefinition | 来源、字段口径、转换规则版本 |
| availability | AVAILABLE/PARTIAL/NOT_PROVIDED/NOT_APPLICABLE/PENDING_REVIEW |
| warnings | 缺失、来源范围、归属和未解释字段提示 |

返回结构含data、meta、warnings；分页结果额外含page/pageSize/total。质量状态属于业务数据，不用伪数值或HTTP错误替代所有缺失情况。

时间输出ISO格式并说明时区；模拟时间独立字段。金额采用固定精度十进制文本与currency/feeBasis，不用浮点金额。不能把用户提供的userId/role作为可信身份。

## 3. 身份与权限

| 门户接口 | 输入 | 输出/规则 | 组件 |
|---|---|---|---|
| POST /session | username、password | 登录成功及当前会话；不暴露密码摘要 | IdentityService |
| DELETE /session | 当前可信会话 | 吊销/退出 | IdentityService |
| GET /me | 当前会话 | 用户、空间、授权球队 | IdentityService |
| POST /me/password | 当前密码、新密码 | 修改成功并按策略更新会话 | IdentityService |
| 管理员用户/成员维护接口 | 用户/空间/角色命令、版本 | 新建、停用和成员管理，审计 | IdentityService |

会话首选服务器端不透明标识；门户向业务层传递可验证的会话凭据，业务层重新确定actor。cookie保护、CSRF、输出转义、登录限流由Astra结合现有库实现；GET不产生报价或发布副作用。

## 4. 目录、比赛和统计

| 门户接口 | 主要输入 | 输出 | 组件 |
|---|---|---|---|
| GET /competitions | scope、capability | 赛事、类型、实际覆盖 | CatalogService |
| GET /seasons | competitionId | 赛季及规则/版本信息 | CatalogService |
| GET /stages | seasonId | 阶段、积分适用性、轮次/分组能力 | CatalogService |
| GET /teams | seasonId、关键词、目录版本、分页 | 球队列表 | CatalogService |
| GET /teams/{id} | seasonId、版本 | 资料、赛季参与、覆盖 | CatalogService |
| GET /teams/{id}/players | seasonId、associationType、目录版本 | 赛季收录/观察名单及其语义 | CatalogService |
| GET /players | 关键词、球队/联赛、确认位置、分页 | 现实球员目录及完整度 | CatalogService |
| GET /players/{id} | 数据版本 | 现实资料、来源和可用统计入口 | CatalogService |
| GET /matches | season/stage、日期、球队、源Gameweek、分页、现实版本 | 赛程赛果 | RealMatchService |
| GET /matches/{id} | realPublicationId | 比分、双方技术统计、球员记录、归属质量 | RealMatchService |
| GET /standings | season/stage、realPublicationId | 计算表、规则、来源；杯赛不适用可正常返回状态 | RealStatisticsService |
| GET /leaderboards | metricDefinitionId、season、team可选、范围、版本 | 排名、覆盖、口径和警告 | RealStatisticsService |
| GET /players/{id}/statistics | season、版本、定义范围 | 逐场/累计及来源 | RealStatisticsService |

球队筛选依赖的历史归属不可靠时，要返回覆盖限制或拒绝不具备语义的分队统计，不能悄悄按当前球队归入。

## 5. FC 26接口

| 接口 | 输入 | 输出 |
|---|---|---|
| GET /game/snapshots | product=FC26 | 可用快照、游戏内日期、导出批次、构建号可空 |
| GET /game/attribute-definitions | snapshotId、group | 原字段、显示名、解释状态、单位、字典版本 |
| GET /game/players | snapshotId、关键词、gameTeamId、已确认位置/属性范围、分页 | 独立FC球员目录、能力摘要、匹配状态 |
| GET /game/players/{id}/attributes | snapshotId、属性组 | rawValue/numericValue、定义、quality、来源 |
| POST /game/player-comparisons | 同快照最多3个gamePlayerId、属性代码列表 | 对齐系列、实际值、缺失和快照提示 |
| GET /players/{id}/game-links | 现实playerId、映射版本 | 仅CONFIRMED的游戏关联 |
| 管理匹配候选/确认/拒绝接口 | 两端主体、证据、期望版本 | 审核结果与审计事件 |

比较接口是只读计算，不写业务状态。未知属性不能参与范围筛选/排序；返回ATTRIBUTE_UNINTERPRETED，不根据字段名自动解释。比较默认同一快照；首期不在一次比较中混合不同字典版本。

能力DTO不包含推算的六大总分。显示明确FC26标签。未匹配球员请求正常成功，不因为缺现实ID返回404。

## 6. 收藏和阵容

| 接口 | 输入 | 输出/规则 |
|---|---|---|
| GET /me/favorites | context/type、分页 | 当前所有者收藏 |
| POST /me/favorites | 对象类型和ID | 幂等增加；不存在或无权对象拒绝 |
| DELETE /me/favorites/{id} | 当前会话 | 仅删除本人收藏 |
| GET /me/lineups | context、分页 | 本人方案列表 |
| POST /me/lineups | name、context、版本/场景、formation、slots、note | 保存，首发重复与上下文校验 |
| GET /me/lineups/{id} | 当前会话 | 方案和过期球员提示 |
| PUT /me/lineups/{id} | expectedVersion、编辑内容 | 新版本或冲突 |
| POST /me/lineups/{id}/copy | 新名称 | 独立方案，保留来源上下文 |
| DELETE /me/lineups/{id} | expectedVersion | 本人删除 |

转会不自动修改旧方案。无权查询他人方案按统一策略返回403或隐藏存在性的404，不能泄露私人内容。

## 7. 场景、市场和转会

| 接口 | 主要输入 | 输出/调用方 |
|---|---|---|
| POST /scenarios | name、workspace、baseCatalog、baseGame可选、初始时间 | 固定版本的模拟场景 |
| GET /scenarios / GET /scenarios/{id} | 当前身份 | 有权访问的场景和覆盖 |
| GET /scenarios/{id}/clubs | 场景ID | 实际初始化球队、联赛和管理权限 |
| 场景球队管理授权接口 | club、user、授权命令、version | 仅场景所有者管理，审计 |
| GET /scenarios/{id}/market/players | league/club/position、originType、可选游戏属性、分页 | 可交易候选、模拟归属、资料质量 |
| GET/POST /scenarios/{id}/shortlist | actingClub、player、note | 读/增候选 |
| DELETE /scenarios/{id}/shortlist/{id} | actingClub | 有权删除 |
| POST /scenarios/{id}/offers | player、from/toClub、type、fee、expiresAt、loanEndAt可选 | DRAFT |
| PUT /offers/{id} | expectedVersion、草稿内容 | 仅DRAFT可改 |
| DELETE /offers/{id} | expectedVersion | 仅本人球队DRAFT可删除 |
| POST /offers/{id}/submit | expectedVersion、idempotencyKey | SUBMITTED |
| POST /offers/{id}/accept | 来源队身份、expectedVersion、key | ACCEPTED及待成交占用 |
| POST /offers/{id}/reject | 来源队身份、理由、version、key | REJECTED |
| POST /offers/{id}/withdraw | 目标队身份、version、key | WITHDRAWN |
| POST /offers/{id}/cancel | 双方之一的球队身份、理由、version、key | 已接受未成交取消并释放占用 |
| POST /offers/{id}/complete | 目标队身份、version、key | COMPLETED、转会及新归属 |
| GET /scenarios/{id}/offers | actingClub、inbox/outbox、状态、分页 | 有权查看的报价 |
| GET /scenarios/{id}/transfers | player/club/league/type/time、分页 | 模拟历史，不是真实交易 |
| GET /scenarios/{id}/players/{id}/memberships | 场景和球员 | 模拟归属时间线 |
| POST /scenarios/{id}/clock/advance | newTime、expectedVersion、key | 新时间、过期报价和到期租借结果 |
| GET /scenarios/{id}/commands/{key} | 当前身份 | 超时后查询命令真实执行结果 |

from/to均为本场景球队，联赛上下文从固定场景目录确认，不接受前端随意提供的联赛名称。接受不变归属，成交才变；详细前提见08号。

## 8. 导入和发布管理

上传接口接收允许类型文件，保存到受控暂存区，返回artifactId，不接受任意本机路径。后端根据受信配置读取该artifact。

| 接口 | 输入 | 输出 |
|---|---|---|
| POST /admin/artifacts | 文件及类型 | 受控artifactId/hash |
| POST /admin/imports | artifactId、adapterType、规则版本 | batchId、任务状态 |
| GET /admin/imports/{id} | batchId | 计数、校验、警告和进度 |
| GET /admin/conflicts | batchId、类型、分页 | 冲突候选及证据 |
| POST /admin/conflicts/{id}/resolve | 决定、理由、证据、version | 审查记录 |
| POST /admin/publications | 已就绪批次及策略 | 新独立数据版本 |
| POST /admin/releases | 各数据版本组成 | 新发布清单及原子切换 |
| POST /admin/releases/{id}/activate | 目标已有release、version、key | 更新/回退活动清单 |
| GET /provenance/{ref} | 有权公开事实引用 | 字段来源及口径；不泄露本机凭据路径 |

普通用户不得访问管理写接口。下载/资源接口根据allowlist发布图片，不公开原始目录。

## 9. 错误契约

| 错误码 | 常用HTTP | 含义 |
|---|---:|---|
| INVALID_INPUT | 400 | 参数、范围或格式错误 |
| UNAUTHENTICATED | 401 | 会话不存在/失效 |
| FORBIDDEN | 403 | 无空间/球队/对象权限 |
| NOT_FOUND | 404 | 对象不存在或按策略隐藏 |
| VERSION_CONFLICT | 409 | expectedVersion已过时 |
| IDEMPOTENCY_CONFLICT | 409 | 相同key请求内容不同 |
| OWNERSHIP_CHANGED | 409 | 模拟来源归属已变化 |
| TRANSFER_STATE_CONFLICT | 409 | 当前状态不允许动作 |
| PLAYER_RESERVED / ACTIVE_LOAN | 409 | 球员占用或租借限制 |
| UNKNOWN_MEMBERSHIP | 422 | 需要可靠归属但尚未确认 |
| UNSUPPORTED_METRIC / ATTRIBUTE_UNINTERPRETED | 422 | 口径未支持或字段不能解释 |
| DATASET_INVALID | 422 | 导入业务校验失败 |
| SERVICE_UNAVAILABLE | 503 | WildFly/数据库依赖不可用 |

NOT_PROVIDED/NOT_APPLICABLE可以在正常详情响应中表达，不都转换为404。系统异常对用户给请求号，完整堆栈只进受控日志。

## 10. 具体输入输出语义示例

能力查询：指定本次FC快照和一个实际gamePlayerId，返回APPROVED字段原始数值及来源。以CSV按同ID读出的值作为测试预期，不从现实表现再计算。

跨联赛报价：指定已导入德甲球员的simulationPlayerId、来源simulationClubId和英超目标simulationClubId、PERMANENT、用户输入GBP金额、到期模拟时间。服务回DRAFT及version；提交与接受是独立命令。

成交：输入offerId、当前expectedVersion和幂等键；输出transferId、COMPLETED、新registrationVersion、来源/目标队和审计事件。重发同键同内容回原结果；realPublicationId和gameSnapshotId不改变。

## 11. 契约冻结与测试

Astra拥有公共DTO和错误码。每个模块实现前约定必填、可空、枚举、授权、版本、超时和重试。禁止子Agent为解决本模块问题直接更改公共字段语义。

契约测试验证序列化、字段缺失、错误码、分页、版本引用和三域ID隔离；集成测试验证实际远程调用，而非只实例化同进程Service类。
