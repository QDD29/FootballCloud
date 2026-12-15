# 开发、测试与运维

[团队开发](#团队开发与提交流程) · [构建](#构建) · [无服务回归](#无服务回归) · [独立验收](#独立验收环境) · [部署](#服务部署迁移与数据库恢复) · [数据库迁移](#迁移链) · [备份恢复](#备份与恢复)

维护规则见 [AGENTS](../AGENTS.md)，模块定位见 [架构](ARCHITECTURE.md)。构建命令从 `FootballCloud/` 执行，Java版本和路径取本机私有配置。

## 团队开发与提交流程

新老组员从最新的 main 新建任务分支，在分支上开发并按变更范围测试。推送分支后向 main 提交 PR，记录变更和验收结果，审阅后通过合并提交保留原始作者、时间和内容。详细命令与个人分支的使用说明见[团队开发流程](../../README.md#团队开发流程)。

## 构建

```powershell
./tools/build_peer.ps1 -Goal verify
./tools/build_peer.ps1 -Goal verify -Offline
```

只有已完整缓存依赖时使用Offline；`-SkipTests`表示未执行测试，不能报告为测试通过。`-PortalOnly`构建门户及其依赖；`build.ps1`是保留旧调用参数的兼容入口，实际委托build_peer，不再提供另一套路径配置。

生成 `football-portal/target/football-portal.war` 和 `football-paas/target/football-paas.ear`。Maven默认发现单元测试，不自动代表已执行真实HTTP、MySQL、浏览器或重启验收。`RealApiIT`等集成类须按独立环境配置显式调用。

校验型CSV、TSV、原包和历史迁移的字节不能因Windows换行转换而变化。仓库 `.gitattributes` 为这些路径保留原字节；不要通过修改manifest哈希或弱化断言解决检出问题。

## 无服务回归

```powershell
python tools/check_repository.py
Get-ChildItem tools/test_*.cjs | ForEach-Object {
  & node $_.FullName
  if ($LASTEXITCODE -ne 0) { throw "回归失败：$($_.Name)" }
}
```

Node控制器回归使用VM/DOM夹具验证竞态、分页、分析、合同、交易台和存档交互，不写数据库，也不等于浏览器E2E。JS语法另用 `node --check <文件>`。仓库检查覆盖权威Markdown相对链接、模块依赖、HTML/CSS资源、目录manifest及第三方校验和；冻结审计和原始资料内的历史链接按证据原文保留。

## 保行为重构验收

用原版和候选版分别构建 Java 8 WAR、EAR，保存提交号和产物 SHA-256。将同一份公开数据和验收种子导入两个空的独立测试库，核对发布清单、初始行数和实例端口。按同一顺序回放请求。正在使用的开发库只供读取公开数据。

从工程根目录执行以下检查。仓库检查会比对 Maven 模块、共享接口、持久化配置、迁移、原始资料和受保护的门户资源，并检查课程组件仍接入真实门户入口。

```powershell
./tools/build_peer.ps1 -Goal verify -Offline
python -B tools/check_repository.py --refactor-baseline 815a990
python -B tools/compare_refactor_replay.py <基线清单.json> <候选清单.json> --pixel-proof <像素对照.json>
```

两份清单各自指向实测 JSON，路径相对于清单本身。使用下列键保存对应报告。凭据、隔离库和带会话的请求留在本地。

| 键 | 报告内容 |
| --- | --- |
| `http` | 路径、状态码、响应、Cookie 和缓存检查。仅替换本次请求生成的请求号、令牌等动态值。 |
| `trade`、`lineup`、`training`、`injury` | 隔离交易、阵容复制、训练及伤病回放各自的 `checks`。保留结果、金额、业务状态和来源版本。 |
| `browser` | 固定浏览器场景的 `observations`、`calls`、`errors` 和 `screens`。浏览器版本、主题、视口、字体与输入数据一致。 |
| `liveBrowser`、`marketDraft` | 实际部署的可见内容、交互、写入状态和草稿回放。训练的预览时间使用实际响应进行核对。 |
| `database`、`restart` | 业务表的行数和状态分布，以及重启后的训练、回执、伤情和任务恢复断言。 |

像素对照文件记录差异截图的文件名 `file`，以及原版重复截图中未复现的差异像素数 `outsideBaselineRepeats`。为每张差异截图核对像素位置。页面文字、位置、样式、焦点和操作差异单独处理。交叉部署时各测一次上一版 WAR 配候选 EAR、候选 WAR 配上一版 EAR。每批在 PR 中记录通过、失败及跳过的项目。

## 独立验收环境

完整HTTP脚本可能创建账号、阵容、报价、发布、故障夹具或停启服务，必须先读脚本。不得对现有开发库运行写入验收。`verify_analytics.py`和`verify_discovery.py`主要为只读查询，其余按各脚本边界判断。

独立环境通过 `prepare_test_runtime.py` 读取开发配置，备份开发数据并仅导入新空测试schema，拒绝非空目标和已有容器目录；不是自动清库工具。`--phase clone/files`用于分阶段准备。脚本需要完整运行配置、管理员配置及受限账号相应权限，先核对testDatabase。

```powershell
python tools/prepare_test_runtime.py
./tools/test_runtime.ps1 -Action start
./tools/test_runtime.ps1 -Action status
```

测试base为 `.runtime/wildfly-test`、`.runtime/tomcat-test`，私有配置为 `.local/test-runtime.json` 和portal-test.properties。默认门户8098，WildFly默认8090，管理10090；实际值读取测试配置，最近历史实例WildFly使用18090。脚本检查PID归属，停止仅限测试base。

```powershell
$env:FOOTBALL_API_BASE_URL='http://127.0.0.1:8098/football-portal/api/v1'
python tools/verify_lineup_saves.py
python tools/verify_trade_prd.py
./tools/test_runtime.ps1 -Action stop
```

这些写入脚本固定或校验隔离端口，不应通过改端口保护将其指向正式环境。`deploy_test.ps1`备份并替换测试产物，不构建、不迁移数据库、不改开发实例。

## 验证要求

| 变化 | 应核验 |
|---|---|
| 文档、清理、路径 | diff、链接、保留文件哈希、脚本语法、资源引用 |
| 领域/API/查询 | 单元、原包适配、契约、授权、同源口径与缺失 |
| 交易/存档 | 并发、版本、幂等、预算、事务回滚、复制隔离、重启 |
| 发布/导入 | ZIP安全、失败隔离、重复导入、冻结版本、回退不改三域 |
| UI | Node回归、实际浏览器、桌面/窄屏、来源图复核 |

跨域验证包括模拟前后REAL/GAME和原包不变，FC重导入不改现实统计，发布回退不清用户数据。源CSV→DB→DTO→图表核对实际数值；不能用实现本身生成全部期望值。

记录真实命令、退出码、时间、环境和范围。PASS、FAIL、NOT_RUN分别陈述，历史证据注明日期；不得删除失败断言或把代码存在、CLI构建当作运行与课程全部完成。

新提交使用精简中文，按目录、工具、文档和配置等真实变化分组；不重写原历史，不制造无意义改动刷新最后提交。并行开发仅在用户要求时开展，共享POM/DTO/迁移由主负责人统一管理。


## 自动同步与训练助理验收

新增无服务回归为 `FplSnapshotTest`、`SyncPolicyTest`、`SyncStoreTest`、`FplPublicationTest`、`TrainingAssistantTest`，以及 `node tools/test_data_sync_ui.cjs`、`node tools/test_training_assistant_ui.cjs`。仅在需要只读核对官方来源时显式执行 `FplLiveContractTest`：Maven 参数 `-pl football-services -am -Dtest=FplLiveContractTest -Dsurefire.failIfNoSpecifiedTests=false -Dfpl.live=true test`。该检查只抽样一名球员，不等同全量同步、持久化、定时或重启验收。

如本机工作副本的目录补充 CSV 因换行导致与 Git 原始清单的字节不一致，应保留原清单并按实际差异排查。历史验收曾用 Git 原始 blob 在忽略目录中生成独立校验副本，通过 -DcatalogDataRoot 指定该副本。仓库检查应按本次实际结果记录。Python 临时目录受限时，可选择本机可写的临时目录。

以下样例供独立测试环境使用。执行后记录本次实际结果，不将历史结果当作本次通过：

| 样例 | 操作 | 预期 |
|---|---|---|
| 定点全自动更新 | 管理员启用定时和自动发布，把时间设为几分钟后、等待0分钟，不点立即同步 | 到时自动获取全量数据，校验通过后自动激活；用户设置中可看到新时间与版本 |
| 发布前干预 | 等待设10分钟，立即同步；READY时点击暂停发布，再撤回或恢复 | 暂停/撤回期间不会自动发布；恢复后按新的等待时间处理 |
| 发布后更正 | 已发布批次查看球员，修改web_name或first_name并填写原因 | 新建暂停草稿，原始来源及旧版本保留；发布新草稿后公开资料更新，旧模拟存档不变 |
| 人工覆盖与来源恢复 | 更正后再同步；随后恢复后续同步来源值，再立即同步 | 同赛季人工更正先保留，恢复后生成来源值版本；换赛季不会将同季内id的更正应用到其他球员 |
| 同步故障与重复 | 在隔离环境模拟来源不可达/字段缺失；恢复后对未变化来源再次同步 | 故障不切换当前发布；来源未变化不新增公开版本；并发点击只启动一个获取任务 |
| 普通用户权限 | 普通用户/访客打开用户设置；普通用户尝试POST /admin/sync/runs | 可读新鲜度，不能改定时或发布数据；管理员接口返回403 |
| 训练助理计划 | 本队球员输入“安排三天的传球训练，并解释依据”，应用到预览 | 回答带现有依据，服务器预览为PASSING/MEDIUM；应用后未开始，仍须点击开始并确认 |
| 活动训练与隔离 | 有活动训练时索要新方案；请求中切换球员/账号/存档 | 活动训练不会重复开始；迟到回复不覆盖新对象，REAL/GAME公开数据不变 |
| 模型失败 | 未配置模型或使用失败的测试配置请求训练方案 | 明确显示错误并恢复发送按钮；原有手动训练仍可用 |


### 阵容翻页与筛选手工回归（2026-11-05）

刷新并登录后进入“我的空间→新建阵容”，使用FC来源：

1. 首页添加6人，点击下一页，确认显示第2页及另一组候选，再添加5人；首发应为11/11，先前6人保留。返回上一页，已选球员不能重复添加，移除后可重新选择。
2. 选择“中后卫”，应自动返回首页并只显示包含CB位置的球员；选择Arsenal并将总评下限设为80，当前快照应为5人，无区间错误。其他版本以其原始数据为准。
3. 清除位置、球队和总评分数，输入Haaland，应按姓名刷新；无匹配姓名应显示空结果，调整条件后恢复。筛选不应清空已选首发。
4. 填写存档名、球队名和初始预算，首发11人后提交；成功应出现在“我的阵容”，打开后名单及预算一致。重复点击不能创建两个存档。此步骤由用户在自己的业务流程中确认，自动写入测试须在独立环境。

## 服务部署、迁移与数据库恢复

命令从 `FootballCloud/` 执行。已有配置优先复用，首次环境见[启动指南](GETTING_STARTED.md)。不向Git或报告复制本机凭据、数据库转储、会话和私有配置。

## 配置与启停

`.local/runtime.json`提供安装路径、容器base、数据库/schema/端口及数据路径；portal.properties提供远程EJB连接。`.runtime`包含容器、MySQL数据/日志、上传、staging和备份；`.m2`及模块target为可再生成缓存与产物。

启动顺序为MySQL → WildFly → Tomcat。`start_all.ps1`核对端口和PID归属，已运行则复用；占用不匹配时拒绝覆盖。端口读取私有配置和XML，默认或历史端口不能混写为通用要求。

```powershell
./tools/runtime.ps1 -Action status
./tools/start_all.ps1
./tools/stop_project_service.ps1 -Service tomcat
./tools/stop_project_service.ps1 -Service wildfly
```

只停止属于本项目base的进程。不要结束所有Java/MySQL，也不要为端口冲突重装软件。

## 构建与部署

```powershell
./tools/build_peer.ps1 -Goal verify
./tools/deploy.ps1 -SkipBuild
```

构建成功后再部署。EAR与WAR分别在 `football-paas/target/football-paas.ear` 和 `football-portal/target/football-portal.war`。仅前端修改可单独构建后使用 `deploy_portal.ps1 -SkipBuild`；测试部署用 `deploy_test.ps1`。

部署备份旧产物到 `.runtime/backups/<时间>/`，核对PID归属再替换和启动。之后请求实际门户 `/api/v1/health`，要求data.status=UP，并检查活动发布和关键查询。进程启动、端口开放或容器欢迎页都不足以证明业务链成功。

Tomcat日志见 `.runtime/tomcat/logs/console.err`；WildFly见 `.runtime/wildfly/log/server.log`。按requestId关联两层；驱动部署失败、JNDI、EJB认证和数据库错误应读取具体日志，不改成静态业务兜底。

## 迁移链

迁移目录为 `football-persistence/src/main/resources/db/migration/`，**当前链为 V001–V020**。已发布的主线迁移文件按原名和校验和保留。JPA仅validate，不自动迁移。

| 范围 | 内容 |
|---|---|
| V001 / V002 | 初始40表、模拟初始化证据和唯一约束 |
| V003–V010 | 模拟财务合同、审计、交换条款、现金方向、俱乐部策略、租借工资及资料 |
| V011 / V012 | 文件名/SHA256迁移记录、交易规则配置快照 |
| V013 | 独立阵容存档、一档一场景与创建幂等约束 |
| V014 | 对话 Agent、模型配置与执行记录 |
| V015 | 买入谈判任务与状态 |
| V016 | 球员训练会话与能力增益 |
| V017 | 球员伤病与康复表 |
| V018 | 允许个人阵容伤情没有模拟场景或俱乐部 |
| V019 | FPL 同步设置、来源快照、发布控制与人工更正 |
| V020 | 俱乐部与球员推荐，成员复用独立的组织工作空间 |

当前configure_peer生成的peer-bootstrap.sql包含完整 V001–V020，并在每份执行后登记原文件SHA256。仅对新库执行一次，之后不重复迁移DDL。旧版本生成物可能只含V001/V002：先核对结构、原SQL摘要与已执行情况，登记基线历史，再依次应用缺失迁移。按迁移账本逐项核对，已执行的迁移只复核原校验和。

已有主线库按账本补齐尚未登记的伤病 V017、V018，并执行 V019。已有 v261111 库的 V017 同步迁移全名为 V017__football_sync.sql。先补主线 V017、V018，再以常规 migrate 命令指定 V019__football_sync.sql。工具核验旧同名记录、原 SQL 校验和、两张同步表的字段、索引和设置行，再沿用原执行时间登记 V019；同步数据和旧账本行留存。发现缺表、结构差异或账本不匹配时，先核对备份和实际结构。

已有 V019 的数据库备份后，使用下方命令指定 `V020__club_scouting.sql`，再部署配套的 EAR 和 WAR。

每次明确指定一份迁移及目标：

```powershell
python tools/database.py migrate --target development --sql-file football-persistence/src/main/resources/db/migration/V003__trade_finance_contracts.sql
```

新空schema也可由database.py init显式创建开发/测试库，再从V001按序逐份migrate；这是另一条首次路径，不能与peer-bootstrap重复执行。init需要本机私有mysql-admin.ini和未使用的库/用户，不作为已有环境日常命令。

database.py对已登记同SHA文件跳过、不同SHA拒绝，禁止DROP/TRUNCATE/DELETE。未登记的旧DDL不能直接重跑，先检查information_schema、旧日志和备份，核实后登记文件SHA；工具不自动判断结构等价或修复部分失败DDL。MySQL DDL非全事务，失败需停在具体迁移保留现场。

## 数据导入与发布回退

管理台登记REAL/GAME/CATALOG包 → 导入 → 审查 → 发布版本 → 创建清单 → 激活。普通 Git 检出使用管理台完成首次发布。publish_initial_data.py 依赖历史交付 MANIFEST.sha256，仅用于持有该原始清单且核对过的初始环境，遇到活动发布或待审问题会停止；未知包使用人工审查。原ZIP/CSV保持只读，重新导入不删除个人/模拟状态。

回退发布只激活历史清单，带expectedVersion与幂等键。它不等于代码回滚或数据库恢复。账号改密后工具所读本机密码文件需与实际账号一致，密码不打印。

## 备份与恢复

一致性备份使用mysqldump的 `--single-transaction --skip-lock-tables --skip-add-locks --skip-add-drop-table`，凭据通过本机私有配置提供。保存时间、来源schema、版本、文件SHA256和迁移记录，备份不入Git。恢复先验证来源并使用新空隔离库，不能覆盖现有非空库。

`recover_trade_backup.py`专门针对2026-10-19固定40表备份：默认离线核验和计划，`--self-test`仅纯逻辑；只有 `--restore-isolated`才写新隔离schema。它仅重放到V012、51表，**不含V013存档恢复**，也不切换运行配置、不停止服务或删除恢复库。当前实际恢复演练尚未完成，不能把它当作当前完整版本的一键恢复。

代码回滚优先保留加性schema，核验配套EAR/WAR兼容。整库恢复会丢失备份后写入，实际切库前须另备当前数据并核对丢失范围，先在隔离环境验证。历史本机备份路径只是证据，不代表新电脑拥有该文件。

## 历史Release与重新打包

根目录 `release/20261013/`专门保留2026-10-13原始MANIFEST、PACKAGE_CONTENTS、UPLOAD_CONTENTS、parts-manifest和合并/校验工具；清单内容保持原样，不描述当前整理分支。

1. 从私有Release下载part001、part002至同一新目录，将release/20261013下的merge_release.py和parts-manifest.json复制到该目录。
2. 在下载目录运行 `python merge_release.py`，逐卷和完整ZIP哈希均须通过，已有输出拒绝覆盖。
3. 解压到新目录，运行原包内 `python verify_package.py`；或用仓库历史校验器：

```powershell
python ../release/20261013/verify_package.py --root "<原Release解压根目录>"
```

源码ZIP不含所有历史Release大型参考与构建产物。当前源码校验使用 `tools/check_repository.py`，不能用旧包manifest校验新Git工作树。

生成新的完整包用 `python tools/package_project.py --name <新包名>`，先完成本机配置、当前构建和驱动准备。它读取当前源码与课程输出、生成新清单并验证ZIP，不覆盖旧包；其本地Surefire摘要不代表异机部署通过。新包输出在仓库 `交付包/`，由Git忽略。


## 自动同步上线

新库使用 V001–V020 引导 SQL。已有库升级前先备份，按完整文件名核对缺项，应用到 V020 后再部署。

数据库 `max_allowed_packet` 至少64M（configure_peer 新配置已写入），为完整赛季快照预留空间；每次有变化的发布保留来源和有效 JSON，数据库空间随历史批次增长，不自动删除。服务器需能通过 HTTPS 访问 `fantasy.premierleague.com`，无需 FPL API Key。后台按来源请求节流并对临时网络错误有限重试；完整同步可能持续数分钟。定时任务依赖 WildFly 运行，主机关机期间不会获取；重启把中断获取标失败，保留旧公开版本，错过的计划补执行一次。

迁移后在数据管理核对默认04:00、Asia/Shanghai与10分钟发布等待，先手动同步检查完整数据再按需要调整自动开关。管理员可随时暂停计划/自动发布、暂停或撤回未发布批次、创建更正版本、恢复来源覆盖或通过原发布清单回退。手动切换活动清单后，旧待发布批次不会自动覆盖该选择。

---

## 球员训练模块本机验收（2026-10-29）

以下为当时的环境和命令记录，路径、端口和迁移状态仅适用于当次验收。当前环境请使用本文前面的构建、隔离验收及迁移流程。

训练模块在 E 盘使用独立 `football_training_test_YYYYMMDDHHMMSS` 数据库、独立 `fc_train_...` 账号、WildFly `18090/19991` 与门户 `18098`。私有参数记录在忽略的 `.local/training-test-runtime.json`；测试库只包含从开发库只读复制的公开来源表及在测试库新建的账号/存档。现有开发库为 `football_cloud_jr_integ`、门户 `18088`。切勿把含测试账号、备份或本机路径的 `.local`、`.runtime` 加入 Git。

```powershell
# 从整合副本根目录执行；先完成测试数据库准备和 V016 迁移，再构建、复制公开来源并暂存测试容器。
& '..\FootballCloud-environment\build.ps1' -ProjectRoot '.\FootballCloud' -Goal verify -Offline
python FootballCloud\tools\seed_training_sources.py
python FootballCloud\tools\prepare_training_runtime.py
& 'FootballCloud\tools\test_training_runtime.ps1' -Action start
python FootballCloud\tools\verify_training.py
node FootballCloud\tools\test_training_ui.cjs
& 'FootballCloud\tools\test_training_runtime.ps1' -Action stop
& 'FootballCloud\tools\test_training_runtime.ps1' -Action start
python FootballCloud\tools\verify_training_restart.py
```

准备器一次性运行，不覆盖已有测试库或容器。`verify_training.py` 在发请求或写库前核对 localhost、端口和测试 schema；只在隔离库中调整训练截止时刻以覆盖完成路径，生产接口没有改时功能。开发库应用 V016 前须用 `backup_training_dev.py` 在 E 盘生成完整备份并验证清单，再提供隔离验收报告调用 `migrate_training.py --target development`；仅新增表，不重建旧库。构建和测试临时目录须指向 `FootballCloud-environment/temp`，不要把默认缓存写入 C 盘。
