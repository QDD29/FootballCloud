# 主 Agent 冻结交接：课程符合性审计

保存时间：2026-10-09 14:56（Asia/Hong_Kong）。这是本轮停止时的冻结证据，不是另一份持续维护进度。唯一持续入口仍为 `D:\云服务工程项目\项目统一进度.md`。

停止收尾补记：A/C 已保存自身 `PROGRESS_CHECKPOINT.md`；B 在被 interrupt 后由主 Agent 根据已落盘结果代存同名文件。三个子 Agent 均已停止。B 最终 `build-result.json` 与 `maven-verify.log` 已核实 exit 0 / BUILD SUCCESS，结束时间14:53:19；这是停止前已完成的隔离构建，非停止后补跑。B 的内存契约探针留下 expectedVersion 潜在不一致，尚待复核。根残余会话18454 Ctrl+C后exit1；本轮 OCR/渲染均exit0。停止收尾查询本轮目录相关命令进程没有残留；正式服务未停止。

## 停止指令与范围

- 用户最新指令：保存主 Agent 与子 Agent 的进度，然后停止全部 Agent。审计未完成，不能写成验收通过。未经用户恢复指令不继续审计、测试或生成结论。
- 前一条范围修订：**实际实验报告和 PowerDesigner 原生模型不要看**。继续遵守：不再检查这些实际成果；已提前生成的相关提取件不用于当前合规结论，不因排除而判“缺失”。老师的 DOC 作业模板和课件中的建模要求仍属于要求基线。
- 本轮仅审计，允许审计文件、核对脚本和隔离测试；未授权业务源码、正式数据库、部署配置或实际报告整改。既有未提交改动必须保留。
- 原请求全文：`C:\Users\19148\.codex\attachments\81321d4a-0b57-47db-956e-f5efccb02d76\已粘贴的文本.txt`。
- 本轮目录：`D:\云服务工程项目\FootballCloud\audit\course-20261009_143808`；项目规则已完整读过 `FootballCloud\AGENTS.md`。

## 原资料清点与读取状态

指定资料目录实际恰为五份，清单、大小、修改时间、SHA256 在 `source/manifest.json`。页数合计 368：PDF 280 页、PPT 84 页、DOC 4 页。

| 编号 | 文件 | 页数 | 主 Agent 实际进度 |
|---|---|---:|---|
| S1 | 1 云计算平台和环境的搭建、配置、与部署机制20260924 (1).pdf | 117 | 原生文本全部读；全部页面联系表实际查看；关键小字原图放大复核尚待补齐 |
| S2 | 学号_姓名_班级一Cloud Service Enginee (1).doc | 4 | 本轮 Word COM 只读正文、表格及各 StoryRanges 已读；4 页转换复核完成，4 张页面图尚未由主 Agent 查看 |
| S3 | C0云服务工程概述（Overview）20260910.pdf | 72 | 原生文本全部读；主 Agent 图像实际查看到第 36 页，其余未完成；A 已看全部 72 页 |
| S4 | C1+2SOA设计基础和云计算开发环境与平台20261001.pptx | 84 | 主 Agent 读全部原序段落及备注，输出截断处补读；全部 84 页直接 PPT 导图完成，主 Agent 图像尚未查看 |
| S5 | C1云服务工程概述与基础20260917 (1).pdf | 91 | 主 Agent 原生文本全部读；全部渲染和 OCR 完成，主 Agent 图像尚未查看 |

PPT 隐藏页 14、37、40、81；原幻灯片顺序与导出页序分开。A 检查到 2 组 SmartArt、无嵌入对象，含外部网页和不可用的 E: 链接 PPT；详细记录在 A 的 `pptx-object-inventory.json`。主 Agent 仍须复核 SmartArt/链接影响，不能把 XML 提取等同实际看图。

`source/coverage-extraction.json` 是初始提取状态，尚未统一更新为完整阅读覆盖表。各页图像在 `source/S*/`，根联系表在 `source/contacts/`。OCR 文件已生成，但不表示全部 OCR 内容已逐行复核。停止前会话 17970 已返回 exit 0，S5 OCR complete；渲染会话 8420 已返回 exit 0。

DOC 转换的特殊来源：本轮 Word COM 新提取了正文和结构（`source/S2/body.txt`、`structure.json`），新 PDF 导出曾挂起；两个本轮专用 Word 进程已按进程名和启动时间检查后停止。随后从旧审计复制历史转换 PDF，在确认原 DOC SHA256 未变后，将其全文与本轮新提取正文逐字规范化比对，差异仅自动项目符号及编号，见 `conversion-verification.json`。副本 `verified-prior-conversion.pdf` 并非本轮新转换成功；4 张 PNG 是本轮由该核验副本渲染。不沿用旧审计结论。残余转换命令会话 18454 在用户停止时尝试中断，具体退出状态见工具记录/统一进度。

## 已识别的重要要求与歧义（尚非最终判定）

- S1 p9、p10、p19/20、p43 与 S2 模板支持 Java 8 / MyEclipse 2017 / Tomcat 9 / WildFly 10 / JPA、JNDI、MySQL 的主路线；不能将所有理论 API（JMS、WSDL、UDDI、BPEL 等）升级为必须实现。
- S1 p13 蓝色图像文字包含成果交付日期 **2026.10.7**，原生文本提取漏掉。A 对括号原文最新修正为“试填模板”。是否按时提交不能用修改时间推断。
- S1 p24 指 MySQL 5.6，实际为 5.7.44；S1 p43、S2 仅写 MySQL。需保留出处并提出版本替代验收问题。S1 p30/p32/p35 下载文件名和标题路径的 JDK/Tomcat/JBoss 示例自相矛盾，不机械选一个定罪。
- S2 明确 IaaS 70 台按需提供及 i5 3.2GHz、4G 内存、100G 存储、IPv4/IPv6、Windows、防火墙/杀毒等规划条件；逻辑建模、仿真与必须真实部署的边界需老师确认。本轮实际原生模型已排除。
- S2 指定 MyEclipse Maven、Startup/Shutdown、数据库连接/详情、Tomcat/WildFly Runtime、IDE 启动 Console 和欢迎页等操作证据；安装软件、CLI 构建不替代 IDE 实操。
- S3 p21/22、S4 p41/47/49 涉及 Cloud / ICloudService / CloudServiceFactory.produce / PortalBuilder / UserFacade 及多组织租户。足球领域可依据 S3 p69 文体选题，但不能据此自动免除 S4 p41 企业/教育/医疗/政府服务建模要求；领域替换和精确接口形式需老师确认。
- S3 p69：团队 10–11 人、负责人和学术副组长、5–6 小组每组 1–2 人、9 月 15 日前反馈选题分工；行政/团队交付另行标范围，不因源码不能证明而判缺失。p65 是课程评分结构，不能编造本项目分数。
- S1 AI 在 p9/p43 是可选，p116 含 AI 验收描述，宜条件适用并确认；S2 未明确要求“问题解决/总结”独立栏目，不虚构必交格式；模板封面实验号 6 与五实验安排存在冲突。

## 源码与环境：已获证据、待总复核

主 Agent 已完整读当前 `ApiServlet.java`、`CloudServiceFactory.java`、`FootballFacade.java`，具体行号在 B 的编号源码和报告。确认当前工厂进入 ApiServlet.init/service 真调用，不能沿用“工厂完全未运行”的旧说法；实际职责是缓存远程 EJB JNDI 代理的定位器，navigation 是硬编码角色菜单。未据名称直接认定语义满足课程 produce/Builder/UserFacade。

B 的当前静态证据：8 模块依赖无环；门户不直接引用实体/DAO/JDBC；107 Java 文件（89 生产），40 实体、7 repository；FootballRemote 采用通用 execute(ApiRequest)->ApiResponse；FootballFacade @Stateless、NOT_SUPPORTED，路由到 8 个 @EJB 服务；JPA 2.1/JTA 和 `java:/jdbc/FootballDS`。workspace membership、owner 过滤与 scenario 隔离确有实现，不能说“完全没有租户隔离”；完整组织/部门/onboarding 尚无同等实现。根仍需亲自复核关键事务、契约及 class 与部署对应关系。

B 在 `agents/B/isolated-src` 和私有缓存隔离构建，没有覆盖原项目 target 或部署。消息结果：首轮沙箱 verify 49 测试全过但 EAR ZipFS ReadOnlyFileSystemException；沙箱外单独 EAR package 成功（14:50:27），只读 RealApiIT 1 例通过（14:49:55），3 项 Node 回归通过。停止前完整隔离 verify 最终状态及可能新发现，以 B 的冻结交接与本轮日志为准，主 Agent 未逐项确认前不宣称全套成功。

C 的独立证据：Tomcat 8088 PID22996，WildFly 8080/9990 PID11908，MySQL 3306 PID26096；真实 Java 8u504，Maven 3.9.16，Tomcat 9.0.24，WildFly 10，MySQL 5.7.44。当前 target WAR/EAR 与部署整体哈希相同，源码门户 index/app/media 与部署一致。MyEclipse 2017 的服务器 Runtime 配置存在，已核 workspace 仅 Servers 项目，工程导入和 IDE 部署未证；IDE 默认 VM 8u112 与 CLI 8u504 有差异。系统 PATH 的 Java 25 不代表当前服务 Java 25。PowerDesigner 安装版本 16.5.3982，但实际模型内容和报告均排除。数据库元数据为 40 InnoDB 表、无 SQL 外键，新建连接默认 REPEATABLE-READ 不能替代 WildFly 事务隔离证据。

C 已生成的 actual-report-*、models-inspection.json、report-contact-* 等属于范围调整前资料，**禁止用其内容判当前报告/模型符合性，也不要恢复后再次打开**；参考 C 的 USER_SCOPE_EXCLUSIONS.json。

## 主 Agent 运行核查未完成

`scripts/readonly_http.py` 已阅读，14 条 GET，不登录不写库。默认沙箱运行全部 PermissionError 10013，结果在 `evidence/http/results.json`，这不是服务器不通的证据。原计划先留存沙箱拒绝结果再以获准方式只读重跑；用户已停止，因此未重跑。

尚未本轮实际浏览器页面验证，尚未完成请求 ID 串联 Tomcat/WildFly 日志、数据源/业务链路交叉证据。不能用历史前端验收或 C 的端口/health 代替。没有为本轮停服、重置正式库或覆盖部署。

## 子 Agent 所有权与冻结文件

三位子 Agent 由原请求明确授权，职责：A 要求提取与反向复核；B 源码架构模式与隔离测试；C 环境/交付。只写各自目录，共享矩阵/报告归主 Agent。

- `/root/requirements_a`：`agents/A/PROGRESS_CHECKPOINT.md`；候选 `requirement-candidates.json/.csv`（最后收到约 92 项，后续增项以文件为准），`pptx-object-inventory.json`、联系人图。
- `/root/source_b`：`agents/B/PROGRESS_CHECKPOINT.md`；`ARCHITECTURE_CANDIDATES.md`、`static-results.json`、`source-inventory.json`、`source-numbered.txt`、本轮 Maven/Node/RealApiIT 日志。
- `/root/delivery_c`：`agents/C/PROGRESS_CHECKPOINT.md`；`C_ENV_DELIVERY_AUDIT.md`、process/ports/deployment/database/IDE/version evidence、`USER_SCOPE_EXCLUSIONS.json`。

## 用户明确恢复后才执行的剩余工作

1. 先读唯一统一进度本轮停止节，再读本文件和三个子 Agent 冻结文件。沿用本轮目录，保留旧审计。检查任何 pending 会话是否已终止，勿启动旧脚本误写环境。
2. 主 Agent 补看 S2 4 页、S3 37–72、S4 全 84、S5 全 91 的页面图及关键页放大，核验 OCR 不确定版本/图箭头/代码；补读 SmartArt 和链接影响。将实际阅读状态逐页写清，未读不标已完成。
3. 统一 A 的独立要求、属性/阶段/原引文/冲突；复核 B/C 决定性原证据和源码行号。实际模型和报告仅列“用户排除，本轮未验证”。
4. 获授权恢复范围内完成只读 HTTP、浏览器及 requestId 日志链；区分本轮源码构建、当前 target、当前部署与历史测试。必要写入验证只允许明确隔离环境。
5. 生成完整要求—证据矩阵（A–F 判定、独立严重程度、证据编号、最低修复、验证方法、老师问题）；5 张实际架构图；栈/模式/建模要求/模板要求对照。不得先给笼统“整体基本符合”。
6. 在当前证据基线完成后再读旧审计结论逐项比较，不直接搬旧结论；旧 DOC 转换复用仅为读取手段，已单独标来源。
7. 交付原请求列出的 14 项审计成果，A 反向检查每条强制要求/每个 A 或 C 判定，主 Agent 核争议、检查文件保护，最后更新统一进度。**上述最终报告、共享矩阵和反向验收当前均未完成。**

使用技能：pdf、presentations、documents 已读；Python 为 bundled runtime，Poppler 已用；Word/PPT COM 只读需要沙箱外权限，PowerShell 5 含中文脚本用 UTF-8 BOM。命令和脚本均在本轮目录，不把提取成功当阅读完成。无需重新安装软件。
