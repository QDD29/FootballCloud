# 绿茵云 Football Cloud · Codex 文字交接包

> 版本：文字交接版 v1.0。用途：指导本地 Codex 完成代码、联调、部署和验收。
> 本包仅整理本对话最新需求与上一轮实施方案，不包含源码、原始课件、数据包、截图或已经完成的运行证据。
> 文中的数据数量是上一轮审计基线，仍需本地重新核验。本包没有访问用户 D 盘，没有查看本地 JXR 原图，也没有运行本机服务。

## 1. 你需要交给 Codex 什么

把以下三类内容交给本地 Codex 即可，不需要再复制整段聊天历史。

| 类别 | 交付方式 | 是否在本包内 |
|---|---|---|
| 最新软件需求、规则、架构、接口、分工与验收 | 交给它整个 `FootballCloud_Codex_Handoff` 文件夹 | 是，全部为 Markdown |
| 原始课程资料、现实英超数据、FC 数据、FC 界面截图 | 允许它只读访问你的本地现有文件；已知路径见启动文件与数据说明 | 否，本地已有，不必再次打包 |
| 现有代码与现有环境 | 在真实工程根目录启动 Codex，由它检查仓库、软件、配置与端口 | 否，不创建假工作区或假环境 |

原 Cloud 工程、课程资料绝对路径尚未明确的，交由 Codex 在已授权目录中定位；确实找不到时记录缺口。不要把原始数据目录当作源码目录。

## 2. 放置方式

推荐将本文件夹放在实际代码工程的根目录下，保持名称和内部结构不变，例如：

`<真实工程根目录>/FootballCloud_Codex_Handoff/`

然后在真实工程根目录启动本地 Codex。若还没有代码工程，由 Codex 先检查现有目录，再选择不覆盖已有文件的工程目录。

项目唯一规则源为 [FootballCloud/AGENTS.md](../FootballCloud/AGENTS.md)。本交接目录的 AGENTS.md 为跳转入口；规则统一在项目根目录维护。当前状态见 [项目统一进度](../项目统一进度.md)。

## 3. 直接发送的启动提示

> 请先读取 `FootballCloud/AGENTS.md`、工作区根目录的 `项目统一进度.md` 和本交接包 README，再按当前任务读取专题文档。结合当前用户要求检查代码、运行环境、数据及相关原图，持续实施、联调和验证。用户要求并行时按统一规则分配子 Agent，并记录实际执行结果。

如果交接文件夹改名，启动提示中的相对路径也要同步改。

## 4. 文档分类与阅读顺序

### A. 入口与全局规则：主 Agent 首先读取

| 文件 | 用途 |
|---|---|
| [CODEX_START.md](CODEX_START.md) | 完整启动指令、资源路径、必须交付的功能和继续执行原则 |
| [统一项目规则](../FootballCloud/AGENTS.md) | 模块化、来源隔离、多 Agent、修改权限、验证和完成判据 |

### B. 范围、课程与技术设计

| 文件 | 用途 |
|---|---|
| [01_SCOPE_AND_DECISIONS.md](docs/01_SCOPE_AND_DECISIONS.md) | 首期范围、明确不做、三类数据、多联赛能力下限 |
| [02_COURSE_AND_ENVIRONMENT.md](docs/02_COURSE_AND_ENVIRONMENT.md) | 课程技术分类、本机审计、进程端口与部署约束 |
| [03_ARCHITECTURE_AND_MODULES.md](docs/03_ARCHITECTURE_AND_MODULES.md) | Maven 模块、组件、依赖方向、表与文件所有权 |
| [05_DATABASE_MODEL.md](docs/05_DATABASE_MODEL.md) | 现实、游戏、模拟、来源和用户数据模型、约束与事务 |
| [06_API_CONTRACTS.md](docs/06_API_CONTRACTS.md) | 门户接口、远程组件、输入输出、错误、版本和幂等 |

### C. 数据与核心业务

| 文件 | 用途 |
|---|---|
| [04_DATA_SOURCES_AND_IMPORT.md](docs/04_DATA_SOURCES_AND_IMPORT.md) | 已有数据基线、外部 ID、统计口径、导入发布与追溯 |
| [07_FC26_ATTRIBUTES.md](docs/07_FC26_ATTRIBUTES.md) | FC 属性白名单、未知编码、独立目录、匹配与可视化 |
| [08_MULTI_LEAGUE_AND_TRANSFERS.md](docs/08_MULTI_LEAGUE_AND_TRANSFERS.md) | 外部联赛补充包、市场、报价、永久转会、租借与历史 |

### D. 页面、协作、开发与验收

| 文件 | 用途 |
|---|---|
| [09_UI_AND_REFERENCE_WORKFLOW.md](docs/09_UI_AND_REFERENCE_WORKFLOW.md) | 页面功能、原图查看、图表与缺失状态 |
| [10_AGENT_COLLABORATION.md](docs/10_AGENT_COLLABORATION.md) | Astra/Sol/Luna 分工、路径所有权、并行和合并流程 |
| [11_IMPLEMENTATION_PLAN.md](docs/11_IMPLEMENTATION_PLAN.md) | P0—P8 阶段、依赖、产物、验证条件和阻塞处理 |
| [12_TEST_AND_ACCEPTANCE.md](docs/12_TEST_AND_ACCEPTANCE.md) | 自动化、数据库、跨联赛、FC 图表、权限、恢复与最终验收 |

### E. 实施时填写，不是已经完成的记录

| 文件 | 用途 |
|---|---|
| [项目统一进度](../项目统一进度.md) | 任务状态、环境与模型实际可用性、阻塞、测试和审查记录 |
| [TASK_TEMPLATE.md](workflow/TASK_TEMPLATE.md) | 给子 Agent 的输入、契约、路径权限和完成标准模板 |
| [UI_REFERENCE_MAP.md](workflow/UI_REFERENCE_MAP.md) | 原图—页面—数据—实现—复核映射表；初始全部未查看 |

## 5. 怎样给不同 Agent 提供上下文

Astra 通读入口与专题文档，先定义契约，再按模块分派。子 Agent 必须读 AGENTS、任务卡、相关专题和当前契约，不必每次吞入所有课程原文和所有聊天记录。

数据 Agent 重点读 04/05；FC Agent 读 04/05/06/07；市场与转会 Agent 读 05/06/08；前端 Agent 读 06/07/09 和实际原图；测试 Agent 读 12 与被测业务专题。共享规则不能由子 Agent 自行简化。

## 6. 仍然存在的资料缺口

跨联赛目录补充包尚未提供，须在实施期间取得并核验；不能把两包中的欧战统计当成其他联赛目录。FC 完整枚举字典、原 Cloud 工程、本机软件实际版本和全部原图均需本机核查。

用户指定 Astra、6-Sol、6-Luna 作为目标模型分工。本包不保证账号具备这些模型或特定调用方式，不预填未经核验的 API 模型标识。实际可用性由本地记录，不能假装已启用。

## 7. 优先级与文档维护

运行工具和组织的安全约束优先。课程明确软件约束与用户最新业务要求同时满足；两者若有真正冲突，报告具体冲突。其后依次为本交接包、经 Astra 审定的版本化契约、旧讨论稿。数据事实以实际来源为依据，不以方案文字覆盖原数据。

本包中“西甲、德甲各至少 2 队、每队至少 5 名球员”“GBP 模拟费用”“三人能力比较”等是首选实施范围，不是老师规定。实现细化可以补充规则，但不得无说明缩减范围或改换架构。

这些 Markdown 是开发依据，不是课程报告任务。实施后应交付真正源码、构建产物、部署与验证结果，不能以文档齐全替代软件完成。
