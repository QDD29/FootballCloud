# B 子 Agent 冻结交接（主 Agent 代存）

2026-10-09（Asia/Hong_Kong）。用户明确要求保存后停止全部 Agent。B 已被主 Agent interrupt 停止；此文件由主 Agent 根据 B 已发送消息及已落盘证据代存，不能假称 B 已完成最终报告。唯一持续维护入口仍为工作区 `项目统一进度.md`。

## 范围与恢复

B 负责源码、架构、模式、契约、隔离测试，只写本目录。用户明确恢复前不再执行任何审计或测试。实际实验报告和 PowerDesigner 原生模型已被用户排除，不检查或据此判断。原项目业务源码、target、部署配置及正式数据库不得为本审计改写。

## 已保存的证据

- `ARCHITECTURE_CANDIDATES.md`：架构及模式阶段候选结论，仍需主 Agent 核对引用与统一矩阵。
- `static-results.json`、`source-inventory.json`、`source-numbered.txt`：107 Java 文件（89 生产）、8 模块依赖、关键源码编号、哈希和静态检索。
- `isolated-src/`：复制的隔离源码/产物（B 消息称 1416 文件约 327MB）；`m2-cache/` 是隔离本地 Maven 缓存。原始输入数据只读，测试临时文件/内存仓储与正式库区分。
- `run_build.ps1`、`prepare_isolation.py`、`run_additional_checks.ps1`、`static_scan.py`：本轮实际脚本；恢复运行前重新审阅边界，不盲跑。
- `maven-version.log`：实际 JDK 8u504 与 Maven 3.9.16。
- `build-sandbox-result.json`、`maven-verify-sandbox.log`：初轮沙箱49项测试0失败0跳过，但 EAR ZipFS ReadOnlyFileSystemException。不得将此异常直接判源码不能打包。
- `ear-diagnostic-result.json`、`ear-diagnostic.log`：沙箱外隔离 EAR package 成功（B 报 14:50:27），先前沙箱版本结果另存。
- **`build-result.json`、`maven-verify.log`：最终隔离完整 verify 已完成，exitCode 0、BUILD SUCCESS，2026-10-09 14:52:01–14:53:19 +08。主 Agent 停止收尾时亲自读取结果 JSON 和日志末尾确认；完整测试分类/数量尚待最终复核。** 原始数据参数只读，默认 Surefire 不执行 RealApiIT。
- `real-it-result.json`、`real-it.log`：B 报单独沙箱外只读 RealApiIT 1例、0失败/错误/跳过，14:49:55。与默认单元构建分开；该 IT 非默认 verify 自动覆盖。
- `node-test-results.json`：B 报三项 Node 回归通过。
- `WorkspaceMemberContractProbe.java`、`run_contract_probe.ps1`、`contract-probe.log`：B 已生成独立内存契约探针。主 Agent 收尾时看到日志表明 frontend body 更新既存 MEMBER 得 INVALID_INPUT/expectedVersion，而加入 expectedVersion=3 对照得到200 active=true。**此候选问题尚未由主 Agent 阅读探针源码和页面调用完整复核，不得直接写成最终现网复现结论。** 日志中文编码有乱码，保留原件。

## 当前阶段结论（未完成反向复核）

- CloudServiceFactory 被 ApiServlet.init 实际创建，service().execute 进入远程调用；它缓存 FootballRemote JNDI 代理，属于服务定位职责，不是按类型/上下文生产业务服务的 produce 工厂。navigation 为静态角色列表；B 搜索前端未见 /navigation 消费者，app.js928–931是静态菜单显示控制。
- 生产代码未找到课程形态 Cloud/ICloudService/produce/PortalBuilder/UserFacade 定义。必须结合实质职责和老师形式要求判断，不因名称缺失直接等同所有功能缺失。
- 8 模块依赖无环，门户无 DAO/JPA/JDBC/业务实现直接依赖；40 entities、7 repositories。
- FootballRemote 采用 execute(ApiRequest)->ApiResponse；FootballFacade @Stateless 且 NOT_SUPPORTED，分发到8个 @EJB 组件。JPA 2.1、JTA、JNDI 数据源 `java:/jdbc/FootballDS`；具体操作事务仍需逐条矩阵。
- 现有 workspace membership、个人 owner 过滤、scenario 隔离确实存在，不能说没有任何租户隔离；组织/部门/onboarding 完整生命周期缺少对应行为证据。
- 教材示例/强制要求、足球领域替代、完整接口契约的验收范围需与 A/主 Agent 合并，不在此定最终 A–F。

## 未完成项

1. B 新构建 class 与当前正式部署逐类哈希对比未完成。C 已确认当前 target WAR/EAR 整包与正式部署相同，但它不是 B 新构建产物，不能互换证据。
2. 主 Agent 尚需 API GET /navigation、匿名 /me 和 /admin/users、players/matches 请求 ID 在 Tomcat/WildFly 日志关联。本轮根 HTTP 沙箱拒绝，未重跑；B 的单独 IT 不能覆盖全部。
3. 读取内存契约探针及源码核实潜在 expectedVersion 前后端不一致；明确探针环境，不写成正式库写操作验收。
4. 将全部静态路径/行号、测试证据映射统一 REQ 矩阵；审查事务/幂等/并发/权限和服务契约，形成最终模式专项报告并交 A 反向复核。

## 停止收尾

主 Agent 已停止 B Agent。最终 verify 在用户停止之前已结束。停止收尾以提升权限只读查询 Win32_Process，筛选本轮审计目录关联的 java/python/powershell/cmd 命令，未发现残留审计进程（查询进程自身排除）；没有停止 Tomcat/WildFly/MySQL 正式服务。根 OCR/渲染已完成，挂起转换命令已中断。恢复时仍须重新查状态，不延用旧 PID 当当前事实。
# 恢复后最终补记（2026-10-09）

本节优先于下方冻结时的旧状态描述。B 工作已完成，最终交付：`B_SOURCE_AUDIT.md`、`findings.json`（14 项、56 个校验存在且行号在范围内的原源码位置）、`ARCHITECTURE_CANDIDATES.md`（五类图）。唯一写入范围仍为 agents/B；原业务源码、target、配置、正式 DB、现网服务均未改动。本轮由父 Agent 指定 GPT-6.1-Sol/high，子 Agent 无独立模型自省接口。

关键账本纠正：成功完整 Maven verify 是 **49 tests / 0 failures / 0 errors / 1 skipped**，即 48 项执行；早先“0 skip”的口头消息不准确。CatalogImportServiceTest 因隔离复制漏了 src 外 fixture 而 Assume 跳过。恢复后仅在 owned isolation 复制 7 个 fixture（catalog-fixture-inputs.json hash），对未修改的原测试方法以 memory repository 直接运行，catalog-fixture-probe-result.json exit0、日志 PASS 且无 Assume；这 1 项独立补验成功不修改原 verify 的 skip。显式只读 RealApiIT 1 项成功、3 Node 脚本成功与 verify 分开计算。

artifact-comparison.json 已于 17:36 比对新隔离 WAR/EAR 与正式部署归档：WAR 2460 class、EAR 1175 class 均逐个字节相同，包括项目 7/97 class；无缺失/额外/不同；各 2 个重点资源配置一致。输入 guard 为 1416 个、changed=[]。归档整体 hash 不等同，不把 class 一致冒称整包一致。

expectedVersion 合同探针：personal.js:354 未带 expectedVersion → IdentityServiceBean.java:20 已有非 OWNER 分支 → Requests.java:6 拒绝；内存已有 inactive MEMBER version3 原 body 得 INVALID_INPUT，带 version3 对照得200。未执行生产写接口或浏览器/EJB/JPA 容器。B-F01 为确定合同问题；B-F02 是浏览器命令 key/回执未知结果恢复静态缺口，**不是已证实重复成交**。

沙箱与重跑：首 EAR 失败为 ZipFileSystem.checkWritable/ReadOnlyFileSystemException，首日志保留；获准隔离重跑 EAR 和完整 verify 成功。首次 RealApiIT Permission denied: connect 被工具输出观察，首 raw 日志被成功重跑覆盖，不能虚称独立留存；服务器停止导致的 ConnectionRefused 不认作课程缺陷。无需重复 verify。

当前无已知未结束的本轮 Maven/测试进程，无需终止网站或 DB。剩余主 Agent 整合事项：A 原文强制等级、现网最新14GET、全局矩阵与最终报告。B 的运行未覆盖项为真实容器写入/跨租户/并发/回滚/幂等网络未知结果/导入崩溃恢复；必要时恢复从本目录隔离工程和 scripts 入手，须继续避开默认正式 DB/8088 写验证。实际实验报告及 PowerDesigner 原生模型仍按用户排除不审阅。

