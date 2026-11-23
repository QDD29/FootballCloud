# 当前项目状态

基线为 2026-11-21 合入 PR #10 后的 main。项目接口和实现以当前代码及[技术架构与 API 契约](ARCHITECTURE.md)为准。

## 2026-11-23 非 Agent 功能复测

以本地分支 `coach-workbench-20261123` 的 `f0063b0` 为测试基线，单独执行。Agent 用例、端点和外部模型调用跳过。本轮记录之外的代码与测试夹具未修改。

- Java 8 / Maven 报告共 2,271 项，其中 2,270 项通过，1 项官方数据在线契约按默认配置跳过。首次 verify 在 EAR 打包遇到沙箱写入限制，随后单独完成离线打包，八个模块及 WAR、EAR 均成功。
- 34 个业务前端脚本语法检查通过。仓库检查通过，覆盖八模块、19 份迁移和 1,177 个 Web 资源。原版 Node 回归 33 项通过、2 项失败。`test_metric_bindings.cjs` 的 VM 片段漏加载 `matchMetric`，在内存中补加载生产函数后原断言全部通过。`test_workspace_pagination.cjs` 仍依赖已移除的数字输入框，原夹具需跟进胶囊分页。球员目录胶囊分页已在实际浏览器验证。
- 隔离 Tomcat 19188、WildFly 19180 和 MySQL 19406 上通过 56 项 HTTP 断言，包含目录与分析 36 项、业务冒烟 20 项。验证了 884 名赛季球员、546 名能力档案、比赛与球队统计、分析口径、健康模型、账号和权限、十一人阵容、预算、手动报价及成交、训练预览与历史、到期限制、报告归档和方案复制。测试期间活动发布版本一致。
- Chrome 在 1440px 和 390px 各通过六项检查，覆盖首页配图、记分牌、球队翻转、球员档案与胶囊分页、榜单前三名和散点悬停提示。页面脚本异常、资源缺失和助教请求均为 0。首次窄屏分页检查沿用了上一尺寸的页码状态，改用与视口对应的页面会话后通过。
- 本机结果保存在 Git 忽略的 `target/non-agent-retest/`。尚未重放独立的长周期到期完成、完整伤病康复、在线同步和重启验收。

## 2026-11-23 暂停点 · 教练工作台与三类助教

用户已要求暂停。主任务与三个子任务均已保存，后续收到恢复指令再继续。开发工作区为 `FootballCloud-coach/FootballCloud`，分支为 `coach-workbench-20261123`，基于本轮从 GitHub 获取的 `origin/main` 提交 `b787db5`。正式数据库、部署和远端分支均未写入。

| 负责人 | 已落盘的实现 | 验证与未完成事项 |
|---|---|---|
| 主任务 | 复核课程八模块与 Tomcat → 远程 EJB → WildFly → JPA/JNDI → MySQL 调用边界。生成四张 PNG。训练提交与历史返回专项报告，使用既有训练证据 JSON 保存归档；同一助教端点生成个性化报告，严格校验五天课表与服务器指标并提供降级。引援助教提示、谈判风险与意向备忘录接入原服务。 | Maven 最近一次 verify 在 `AgentSafetyTest.explicitReadOnlyMessageAlwaysBlocksTradeAndConfirmation` 发生 1 个错误，后续模块跳过。优先复核 `AgentDialogue.informationQuestion` 对含“分析/评估”的复合授权语句的判定，保留原权限断言。更早一轮的 5 个谈判测试使用旧提示词识别对手，已改为按工具 schema 识别；最近一轮未再报告这 5 个失败。修复后的数值兼容测试与最终代码仍需重新构建。 |
| workspace_ui | 首页 Bento、全局词样式与导航、工作台、引援工作桌、悬浮层/遮罩、焦点处理、骨架、分页器、四图接入。主要文件为 `index.html`、`coach-shell.js`、`coach-workbench.css`、`app.js`、`theme.js` 及工作台模块。 | 8 项相关 Node 测试通过。独立静态 Chrome 在 1440、1024、390、320 像素验证无横向溢出，导航、悬浮球、抽屉层级与 Escape 通过，静态资源错误为 0。该测试未连接业务 API。最后的 simulation.js 分页与两项样式微调待复跑。 |
| data_ui | `coach-formatter.js`、`coach-data.css`、`real.js`、`player-profiles.js`、`analytics.js` 已实现名称映射、赛程、翻转、战力徽章、领奖台、中位数分区、球员悬浮提示与胶囊分页。 | 分析、真实数据浏览、球员档案三项 Node 回归通过。隔离浏览器组件核过中文名、0:0 比分、翻转背面与溢出属性。实际 526px 下布局比视口窄 15px，检查脚本误将负差值当作失败。390/1440px 正式数据页、悬浮提示与领奖台浏览器核验待完成。 |
| report_ui | `training.js`、`coach-report.js`、`coach-report.css` 及对应测试已实现提交后立即展示、异步模型优化、防竞态、归档、历史重看和打印。 | 7 项 Node 回归通过。真实 Chrome 验证 526px 下长内容滚动、标题焦点、body 挂载和层级；两页 PDF 保留报告结尾且未混入背景。发现并已在后端修正 75.0 与 75 的 JSON 数值等价校验，专项回归已写入，最终集成待跑。 |

**模型验证。** 用户授权的项目密钥可访问 OpenAI 官方模型目录中的 `gpt-6.1-terra`。自动审批拒绝向外部发送完整生产提示词与工具定义，相关材料未发送。使用独立编写的三道虚构题，按 `reasoning.effort=high`、`service_tier=priority` 请求，三次均收到 HTTP 429 `credit_balance_exhausted`，未获得生成结果。没有在途外部请求。

**隔离环境。** 已将停机的课程验收库复制到本工作区忽略目录，配置独立本机数据库 19406、WildFly 19180、Tomcat 19188。为兼容 MySQL 5.7 的中文路径，临时映射 W: 后启动了测试数据库。暂停时已通过核对 PID、可执行文件和端口后正常停库，并释放 W:。未启动新版 WildFly/Tomcat。保留本机忽略目录中的配置、数据和 QA 结果；这些内容与凭据均未纳入提交。恢复时先核对 W: 是否空闲，仅在需要时为当前工程重建映射。

**恢复顺序。** 修复上述只读授权识别并跑完整 Maven verify、Node 及语法检查；核对启动后完整新 WAR/EAR、真实 HTTP 三类助教及降级、归档的幂等与权限；完成布局、旧术语与来源标识的逐项审计，复核旧数据。此暂停点尚未完成交付验收。

## 当前整合范围

- 门户通过 Tomcat、WildFly 远程 EJB 与 JPA／JNDI 访问 MySQL。英超统计、FC26 能力和模拟存档各自独立。
- 模拟市场与独立存档支持球员选取、谈判、交易和预算。个人空间可训练、查看伤情并在到期后确认康复。
- 英超现实负荷按球员最近场次及可选截止轮次计算。球队总览与个人档案使用同一球员时间线；个人伤情保存在存档内。
- FPL 同步支持定时、访问检查、待审和历史发布；由离线发布转入 FPL 较窄口径时先由管理员审核。训练助理沿用训练预览和确认，自助注册使用现有授权流程。
- SaaS 课程适配已接入局部 Bootstrap CSS、jQuery、领域云工厂、门户建造者和用户资料外观。现有页面布局、业务接口和 WildFly 实现继续使用原工程。对应的代码入口见 [架构](ARCHITECTURE.md) 和 [课程核查](COURSE_REQUIREMENTS.md)。

## 当前迁移

统一链为 V001–V019。V017、V018 对应伤病，V019 对应同步。配置、备份和预先使用旧同步迁移的数据库升级见[开发、测试与运维](DEVELOPMENT_AND_TESTING.md#迁移链)。

## 近期合并与验收

- [PR #5](https://github.com/QDD29/FootballCloud/pull/5) 合入实验二、三的门户技术及设计模式适配。[PR #6–#9](https://github.com/QDD29/FootballCloud/pull/9) 分批合入接口入口、查询与导入、门户代码和核心写入的保行为整理。
- [PR #10](https://github.com/QDD29/FootballCloud/pull/10) 合入体能健康存档绑定、失败状态、人数和模拟名单修复，校正四个验收脚本，并修复交易 Agent 与 Luna 接口问题。
- PR #10 合并前，Java 8 离线 verify 通过 2,825 项、跳过 1 项 FPL 联机探测；56 项 Node 回归和仓库检查通过。隔离验收覆盖体能健康存档切换及操作、交易到期流程，以及 Luna 的部分球探、租入和交换流程。
- DeepSeek 使用模拟响应验证工具调用及球探流程，未完成真实密钥联机验收。Kimi 和其他供应商的具体模型能力应以相应配置的实际验收结果为准。

## 历史验证与当前验收

- [11 月上旬团队版本](https://github.com/QDD29/FootballCloud/blob/13c54ed/FootballCloud/docs/PROJECT_STATUS.md) 记录阵容、交易和训练的历史部署验收。
- [FPL 与训练助理分支记录](https://github.com/QDD29/FootballCloud/blob/ba8b734/FootballCloud/docs/PROJECT_STATUS.md) 保存同步、注册、训练助理及界面验证。
- [体能健康提交](https://github.com/QDD29/FootballCloud/blob/2482f0e/FootballCloud/docs/PROJECT_STATUS.md) 保存原风险评分和康复验收。
- SaaS 课程适配以 `fcc3e6f` 为基线。Java 8 全模块 `verify`、56 项 Node 回归和仓库检查通过。隔离 Tomcat、WildFly 与 MySQL 的 22 项 HTTP 用例结果一致。固定夹具浏览器对比覆盖 15 组场景，用户侧布局、内容、事件和操作请求记录一致。截图存在少量栅格像素差异。
- 各项课程要求与证据入口见 [课程核查](COURSE_REQUIREMENTS.md)。
