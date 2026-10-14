# C 子 Agent 停止断点

> 恢复后补记：用户明确继续，C已在2026-10-09恢复并完成允许范围环境子审计。最新交付见C_ENV_DELIVERY_AUDIT.md、evidence-index.json、requirement-evidence-crosswalk.json、stack-specification-crosswalk.json、remediation-and-questions.json。17:36未启动快照保留；用户自行启动后17:51:53新快照已有四端口及三个项目进程，DS启用与连接池测试成功，不将忘记启动归为项目缺陷。原始报告/原生模型及旧提取件继续排除。以下为停止时原断点，不是当前停工指令。

状态：2026-10-09（Asia/Hong_Kong），收到用户“保存主 agent 及所有子 agent 进度，然后停止全部”指示后停止。此文件仅为本轮停止断点，不替代唯一统一进度入口。没有后续自动继续、服务启停或新验证。

## 文件所有权与恢复入口

本子 Agent 唯一写入目录：`D:\云服务工程项目\FootballCloud\audit\course-20261009_143808\agents\C`。

已形成主要交付：`C_ENV_DELIVERY_AUDIT.md`、`stack-findings.json`、`model-findings.json`、`report-findings.json`、`screenshots-findings.json`、`commands-and-boundaries.json`。这些是停止时的阶段审计结果，未完成主Agent与A反向复核，不作为整轮最终完成报告。

恢复时先读取本文件、`USER_SCOPE_EXCLUSIONS.json`、项目唯一 `FootballCloud/AGENTS.md` 和 `项目统一进度.md` 最新顶部，再读本子任务报告。需用户明确恢复授权；停止前后历史测试与状态不能默认沿用。

## 必须持续保留的用户排除范围

用户此前明确：**“实际实验报告和 PowerDesigner 原生模型不要看”**。已停止实际报告正文、身份信息、嵌图/截图、PowerDesigner原生模型内部内容和导出图判定；所有相关模型/报告/截图项标 **D 未验证：用户排除本轮实际内容审查**。

限制到达前生成的 `actual-report-extraction.json`、`actual-report-text.txt`、`models-inspection.json`、`report-media/`、`report-contact-*.jpg`、`supplemental-delivery-inventory.csv` 保留过程记录，**不得纳入当前结论、不得继续读取、不得复制到最终证据链**。`inspect_artifacts.py` 已加入立即退出声明禁用。详见 `USER_SCOPE_EXCLUSIONS.json`；恢复审计不自动撤销此范围限制。

老师原始 DOC 模板的 source/S2 仍可作原始要求依据，与学生实际报告区分。

## 已完成且仍属允许范围的核验

1. 已读唯一规则、统一进度顶部、用户完整请求；历史结论仅用作检索。
2. 当前真正运行进程：MySQL PID26096来自 `D:\FootballCloudRuntime\mysql-5.7.44-recovered-20261005\bin\mysqld.exe`；WildFly PID11908与Tomcat PID22996均来自Temurin JDK8u504。进程base指向当前FootballCloud `.runtime`。证据：`process-snapshot.json`。
3. 监听：Tomcat127.0.0.1:8088、WildFly127.0.0.1:8080/9990、MySQL127.0.0.1:3306。证据：`listening-ports.json`。
4. 版本：java/javac1.8.0_504，显式Maven3.9.16 Java8u504，Tomcat9.0.24，运行MySQL5.7.44。版本命令输出保存。全局User/Machine JAVA_HOME、CLASSPATH均空；默认Oracle javapath文件VersionInfo25.0.2，默认java命令本轮未及时返回，已停止查询，不声称其运行验证成功。证据：`versions-command-output.txt`、`java-environment.json`。
5. MyEclipse2017安装及最近workspace真实Tomcat9/WildFly10 runtime配置存在；IDE默认自带JDK8u112、EMBEDDED Maven。最近workspace仅Servers工程，不能证明当前FootballCloud导入/构建/IDE发布，也不能推断所有其他工作区不存在。证据：`ide-servers.xml`、`ide-runtime.prefs`、`ide-jdk.prefs`、`ide-maven.prefs`、`ide-project-list.json`、`active-artifact-metadata.csv`。
6. PowerDesigner仅安装核验：注册表16.5.3982，真实安装路径 `D:\PowerDisgner`，PdShell16.exe版本16.5.0.3982。另名 `D:\PowerDesigner 16.5` 为安装素材，不是实际安装目录。打开/模型内容仍排除。证据：`software-registry.json`。
7. 既存target门户WAR与正式部署WAR SHA256一致：`113df51438897b814b7e59cc811748f5a1a197110d4c1ccf6fc904346d9fa090`。target业务EAR与正式部署EAR一致：`1a86b9829341682a287e45446dd2a810baa41d1fe8c944816c0fc9637c7c70e5`。这不是C本轮新构建。portal index/app/media源码=WAR=正式exploded目录。证据：`deployment-hashes.json`、`packaging-inspection.json`。
8. 项目class major52；Jackson较高字节码均module-info或META-INF/versions，不能据此简单误判Java8不兼容。JDBC manifest5.1.49/JDBC4.2。证据：`packaging-inspection.json`。
9. 本轮只读数据库SELECT成功：5.7.44、40表全InnoDB/utf8mb4_unicode_ci；schema外键元数据为空；新CLI连接默认REPEATABLE-READ，与WildFly DS明确配置READ_COMMITTED区分。密码只MYSQL_PWD子进程环境内存，没有密码命令参数/文件/日志。证据：`database-metadata.json`。无正式库修改。
10. 旧20260929交付ZIP SHA256 `39dec6acc90caaa093b78252febd541710ac8a2ca2b41eb2aa90b054140a19e5` 与伴随sha256一致；1653 entries。包内index/app/media/架构文档与当前不同；根POM/FootballFacade相同。只证交付包过时，不声称所有代码过时。证据：`delivery-zip-inspection.json`、`delivery-zip-entries.txt`。
11. 读取当前WildFly既存启动日志，真实加载FootballDS/FootballPU/RemoteEJB和当前EAR；启动日志原日期13:35，不能写成本轮重新启动。证据：`wildfly-current-relevant-log.txt`。
12. 老师S1环境关键页文本与p19、20、30、31图像已实际查看；S2原DOC body/structure全文读过，老师模板单独问题/实验总结栏目未见明确要求，不能把惯例升级强制。

## 未完成项与边界

- 没有新构建源码；B/source_b 正在隔离构建，曾通知49tests0fail0skip、GET集成测试PASS，但C未亲自复核其新产物。
- 未完成“B本轮新构建类字节码与当前正式部署”逐条hash比对。B已获正式包路径：`.runtime/tomcat/webapps/football-portal.war` 与 `.runtime/wildfly/deployments/football-paas.ear`。停止后不得继续运行比对；用户恢复后才衔接。
- 主Agent负责HTTP/浏览器当前运行，C未发起HTTP或浏览器验证。
- 五教材全部理解与强制要求完整矩阵属于A/主Agent；C报告不声称完整覆盖五份。
- 仍需主Agent/A将C-观察编号映射统一REQ编号、审查版本替代口径、反向复核“符合”充分性。
- MySQL5.6→5.7.44、p30全局Java变量→项目进程变量、70台逻辑建模还是实体部署等适用解释仍待老师确认。
- 实际报告、截图、原生模型不会因恢复而自动进入范围；继续保留用户排除D。
- 未启动/停服/迁移/写入正式库，未改源码、部署配置、旧报告或统一进度。C本轮仅写所属审计目录。

## 命令和异常

默认沙箱CIM读失败、MySQL10013失败；提升权限只读查询后成功。bundled Python无pymysql，采用原mysql.exe环境内存凭据。Maven版查询前一次Access is denied但随后返回版本，没有视为构建通过。默认Oracle java查询停止，不当作运行通过。详细已保存 `commands-and-boundaries.json`；完成的工具脚本为 `inspect_packaging.py`、`query_metadata.py`、`write_findings.py`。不再运行任何脚本。
