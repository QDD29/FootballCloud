# 服务部署、迁移与数据库恢复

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

迁移目录为 `football-persistence/src/main/resources/db/migration/`，**当前链为 V001–V019**。已发布的主线迁移文件按原名和校验和保留。JPA仅validate，不自动迁移。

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

当前configure_peer生成的peer-bootstrap.sql包含完整 V001–V019，并在每份执行后登记原文件SHA256。仅对新库执行一次，之后不重复迁移DDL。旧版本生成物可能只含V001/V002：先核对结构、原SQL摘要与已执行情况，登记基线历史，再依次应用缺失迁移。按迁移账本逐项核对，已执行的迁移只复核原校验和。

已有主线库按账本补齐尚未登记的伤病 V017、V018，并执行 V019。已有 v261111 库的 V017 同步迁移全名为 V017__football_sync.sql。先补主线 V017、V018，再以常规 migrate 命令指定 V019__football_sync.sql。工具核验旧同名记录、原 SQL 校验和、两张同步表的字段、索引和设置行，再沿用原执行时间登记 V019；同步数据和旧账本行留存。发现缺表、结构差异或账本不匹配时，先核对备份和实际结构。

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

新库使用 V001–V019 引导 SQL。已有库升级前先备份，按完整文件名核对缺项，应用到 V019 后再部署。

数据库 `max_allowed_packet` 至少64M（configure_peer 新配置已写入），为完整赛季快照预留空间；每次有变化的发布保留来源和有效 JSON，数据库空间随历史批次增长，不自动删除。服务器需能通过 HTTPS 访问 `fantasy.premierleague.com`，无需 FPL API Key。后台按来源请求节流并对临时网络错误有限重试；完整同步可能持续数分钟。定时任务依赖 WildFly 运行，主机关机期间不会获取；重启把中断获取标失败，保留旧公开版本，错过的计划补执行一次。

迁移后在数据管理核对默认04:00、Asia/Shanghai与10分钟发布等待，先手动同步检查完整数据再按需要调整自动开关。管理员可随时暂停计划/自动发布、暂停或撤回未发布批次、创建更正版本、恢复来源覆盖或通过原发布清单回退。手动切换活动清单后，旧待发布批次不会自动覆盖该选择。
