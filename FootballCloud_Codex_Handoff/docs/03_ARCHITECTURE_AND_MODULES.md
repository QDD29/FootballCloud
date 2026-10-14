# 03 · 架构、模块与代码边界

## 1. 分层职责

| 层次 | 职责 | 禁止 |
|---|---|---|
| 浏览器 | 页面、图表、筛选、交互与状态显示 | 直接访问数据库，可信权限判断，重复核心计算 |
| SaaS/Tomcat | Servlet控制器、JSP、会话接入、门户工厂、DTO转换、远程客户端 | DAO/JPA依赖，解析源CSV，计算转会归属 |
| PaaS/WildFly | 授权、业务组件、领域规则编排、事务、接入发布 | 依赖页面DOM、绕过规则跨域改表 |
| 数据访问 | 分领域JPA实体、Repository、持久化查询 | 向门户暴露实体或连接 |
| 数据资源 | MySQL、原始文件、资源和审计记录 | 被前端按任意路径公开 |

真实链路：浏览器HTTP → Tomcat控制器/门户外观 → EJB远程代理 → WildFly业务组件 → JPA → 容器JNDI数据源 → MySQL。

本地/远程接口是进程边界，不是由服务器是否在同一台机器决定。首期一个WildFly应用承载多个业务组件，不为每个模块再开服务进程。

## 2. Maven模块

| 模块 | 主要内容/公开输出 | 允许依赖 | 主要测试 |
|---|---|---|---|
| football-contracts | 远程接口、DTO、分页、错误码、来源元数据 | 基础兼容API，不含业务实现 | 序列化与契约兼容 |
| football-domain | 领域对象、值对象、规则、状态机、Repository端口 | Java基础库，必要验证抽象 | 统计、来源、转会等单元测试 |
| football-ingestion | REAL/GAME/CatalogSupplement适配器，输出规范观察记录 | domain中的接入类型和必要解析库 | 表头、编码、重复、空值、ID |
| football-persistence | 分领域JPA实体、Repository实现、数据库迁移 | domain、容器持久化API | JPA/MySQL集成 |
| football-services | EJB组件、授权、用例编排、事务、发布 | contracts、domain、ingestion、persistence | 业务、权限、远程与事务 |
| football-portal | Servlet/JSP、服务客户端、页面、JS、图表、门户工厂 | contracts、匹配容器的客户端库 | 页面、交互、图表、E2E |
| football-paas | EAR装配和部署描述 | services及必需运行模块 | 部署与真实健康检查 |
| football-integration-tests | 容器、数据库、契约、端到端回归 | 被测接口与测试工具 | 全量集成与隔离 |

Maven reactor父项目只负责版本和装配，不放业务代码。最终产物为一个门户WAR和一个业务EAR。具体目录遵循现有工程结构，不因文件名示例机械重建整个仓库。

## 3. 包级领域划分

建议各相关模块内采用`catalog`、`real`、`game`、`simulation`、`identity`、`personal`、`provenance`、`ingestion`等清楚包名。

- real：现实比赛和统计，只依赖目录与现实来源。
- game：游戏球员、属性、快照和已确认关联，不依赖模拟写入。
- simulation：固定场景中的市场、报价和归属；仅通过只读接口使用目录/游戏资料。
- identity：可信用户、空间与球队操作授权。
- personal：收藏与阵容，不改源数据。
- provenance/ingestion：原始记录、校验、映射、审查、发布。

这是模块内职责划分，不新增八套微服务或部署容器。

## 4. 业务组件目录

| 组件 | 输入→输出 | 依赖 | 主要错误/测试 |
|---|---|---|---|
| CatalogService | 赛事/赛季/主体条件→目录和覆盖 | 目录Repository、发布版本 | 范围不支持、对象不存在；部分目录测试 |
| RealMatchService | 版本/比赛条件→赛果和单场数据 | 现实Repository、目录读取 | 版本不存在、归属待核对；主客与时间测试 |
| RealStatisticsService | 指标定义/范围→统计和计算说明 | 现实领域规则、现实Repository | 口径不支持、分母0；聚合/隔离测试 |
| GameAttributeService | FC主体/快照/字段→能力与比较 | 游戏Repository、字段字典、匹配只读 | 字段未知、快照不兼容；原值映射测试 |
| IdentityService | 凭据/会话→可信身份与授权 | 身份Repository、受控安全实现 | 登录失效、无权限；越权测试 |
| PersonalService | 身份+收藏/阵容命令→结果 | 身份、目录只读、个人Repository | 所有权、重复球员、版本冲突 |
| SimulationMarketService | 场景/筛选→候选和模拟归属 | 场景Repository、目录/游戏只读 | 场景不支持、位置未知；筛选边界 |
| SimulationTransferService | 报价/处理命令→状态/归属历史 | 转会领域规则、模拟Repository、身份 | 归属变更、租借中、已占用；并发和事务 |
| ImportPublicationService | 文件/批次/审查命令→任务与发布 | 适配器、质量规则、来源Repository | 格式错误、冲突、任务失败；幂等/回退 |
| ProvenanceService | 事实引用→来源链 | 来源Repository、资源清单 | 来源不可见、资源不存在；权限和追溯 |

组件之间使用公开本地接口，Tomcat使用远程契约。远程DTO与JPA实体分离，不把懒加载代理、数据库连接、文件句柄或异常堆栈传给浏览器。

## 5. CloudServiceFactory落点

工厂用于构建FootballCloud门户、角色可用服务目录、导航与工作区外观，并组装服务访问入口。登录状态和权限通过Identity组件取得。

工厂不能替代业务授权；导航隐藏不等于后端拒绝。工厂不处理CSV、积分、转会或数据库读写。缺老师原Cloud工程时按上述职责实现适配层，记录待对齐，不创建空壳冒充完成。

## 6. 依赖和表写入规则

门户只依赖contracts；domain不依赖JPA/Servlet/文件系统。现实统计不依赖GameAttributeService或SimulationTransferService。

每个Repository只写自己领域的表，跨领域用例通过受控业务组件编排。来源发布可以创建规范数据，但不得顺带修改个人或模拟状态。

不使用可传任意表名的通用DAO跨域写入。模块图与Maven依赖由测试检查，发现循环必须调整职责，不能用反射或静态全局对象绕开。

## 7. 工程与事务规则

所有公开用例写明输入、前置条件、结果、副作用、权限、异常和测试。查询无隐藏写入；若必须处理过期等状态，使用显式命令，不在普通详情GET中悄悄成交或变更归属。

业务事务由WildFly组件管理。大文件导入分批暂存，发布切换短事务；转会成交和归属历史同事务。纯领域规则可脱离容器单测，实际容器行为另做集成测试。

统一错误码由contracts定义，底层异常映射为可解释错误并保留服务端请求号。不要把未知/空表当成功覆盖，禁止吞异常。

## 8. 配置、日志与可维护性

数据目录、数据源名、服务地址、超时、文件大小限制、测试库、显示时区、指标策略均配置化。业务常量有名称，不散落Magic Number。

日志包含请求ID、任务/批次、业务操作、耗时和结果；不含密码、令牌、个人敏感全量数据。关键状态变化写审计事件。

每个模块只维护必要的简短说明和测试入口。避免为了“分层”制造无行为的多级转发类；抽象应对应真实边界或可替换规则。

## 9. 并行开发所有权

Astra拥有根POM、contracts、核心domain规则、全局配置、迁移分配和装配。子Agent按领域路径授予独占写权限；持久化虽然在同一Maven模块，仍按`real/game/simulation/personal`包分配文件所有权。

新增公开DTO、指标定义或数据库字段先提出影响，Astra更新契约后再继续并行。具体执行见10号文档。
