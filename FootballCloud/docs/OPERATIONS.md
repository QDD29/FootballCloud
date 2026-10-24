# 本机运行与恢复

工程目录为 [本说明的上一级](../README.md)。下文命令均从该源码目录运行，路径相对源码目录；文档链接相对本文件。源码使用 Java 8 / Java EE 7。MyEclipse 可导入现有 Maven 多模块工程；项目 JRE 与容器使用 `.local/runtime.json` 的 `java`，不直接采用全局 PATH 中的 Java。

## 本机配置与历史基线

|组件|本机路径来源|历史与当前边界|
|---|---|---|
|JDK8|`runtime.json → java`|作者历史8u504；本机已有MyEclipse附带8u112，实际构建/容器JDK以配置与验证记录为准|
|Maven|`runtime.json → maven`；依赖仓库 `mavenRepository`|本机仓库使用项目 `.m2`，不复制作者TEMP路径|
|Tomcat9|`runtime.json → tomcatHome / tomcatBase`|本机9.0.24安装已确认，应用base在项目 `.runtime/tomcat`|
|WildFly10|`runtime.json → wildflyHome / wildflyBase`|本机安装已确认，应用base在项目 `.runtime/wildfly`|
|MyEclipse / PowerDesigner|本机安装核对与桌面课程目录（见主索引）|已有MyEclipse与PowerDesigner16.5；安装存在不等于课程操作已验收|

本轮为项目单独配置 MySQL 5.7.44，端口 **3307**，保留原有 MySQL 8.0.46 的3306。程序目录读取 `mysqlHome`；配置文件读取 `mysqlDefaultsFile`（项目 `.runtime/mysql/my.ini`），数据目录读取 `mysqlDataDirectory`（项目 `.runtime/mysql/data`）。`mysqlPort` 必须与数据源、启动和数据库客户端一致。不要将私有配置或凭据复制到报告、提交或截图。

上述是本机配置约定，不代表应用已部署成功；当前构建、启动和导入结果以 [项目统一进度](../../项目统一进度.md) 为准。首次配置步骤见 [环境配置指南](AI_SETUP_GUIDE.md)。

## 访问与账号

- 开发门户：<http://127.0.0.1:8088/football-portal/>。
- 独立验收门户：<http://127.0.0.1:8098/football-portal/>，配置见 `TEST_ENVIRONMENT.md`。
- 初始管理员用户名 `admin`，随机密码保存在 `.local/admin-password.txt`。管理台创建的新账号首次登录必须改密，改密后原会话全部吊销。
- 平台 ADMIN 不自动取得其他人的私人空间或模拟球队管理权。空间所有者邀请成员；场景所有者分配球队管理者。创建场景时可明确选择自己管理全部球队。
- 三种上下文分别标为 REAL、GAME、SIMULATION。模拟费用只接受用户填写的 GBP 定点金额，不发生支付，也不按能力值估价。

## 构建和部署

在工程目录的 PowerShell 7 运行：

```powershell
./tools/build_peer.ps1 -Goal verify
```

构建脚本以退出码结束，先确认构建成功，再在单独的PowerShell调用中部署：

```powershell
./tools/deploy.ps1 -SkipBuild
```

最后运行启动器并检查真实健康接口：

```powershell
./tools/start_all.ps1
```

`build_peer.ps1` 从本机配置读取JDK、Maven、原始REAL/FC包及 `mavenRepository`。第一次离线使用前需要项目 `.m2` 依赖完整；`-Offline` 可要求全程离线构建。脚本只设置当前进程JAVA_HOME。旧 `build.ps1` 保存作者固定路径，不作为本机入口；部署显式使用 `-SkipBuild`，先单独完成上述构建。

产物：`football-portal/target/football-portal.war` 和 `football-paas/target/football-paas.ear`。上述流程先单独确认构建成功，再用 `-SkipBuild` 部署；部署脚本核验 `.local/*.pid` 对应Java命令确属 `.runtime` 项目实例，备份现有产物到 `.runtime/backups/<时间>/`，然后替换并启动。其默认构建入口也已改为build_peer.ps1。脚本输出“启动”不代表健康，须再查：

```powershell
Invoke-RestMethod http://127.0.0.1:8088/football-portal/api/v1/health
```

门户只通过 `CloudServiceFactory → FootballRemote.execute` 访问 WildFly，不含 JPA/DAO。WildFly 的 `FootballPU` 通过 `java:/jdbc/FootballDS` 使用 MySQL，启动时仅 `validate`，不会自动删改表。事务隔离固定 READ_COMMITTED，场景命令保持悲观行锁与 @Version；幂等回执和业务修改处于同一事务。

## 启停和故障定位

```powershell
./tools/runtime.ps1 -Action status
./tools/stop_project_service.ps1 -Service wildfly
./tools/runtime.ps1 -Action wildfly
```

同样支持 Tomcat。项目MySQL使用配置的3307，原有3306实例保留；本项目不自动停止其他数据库服务。已有进程占用端口时脚本拒绝覆盖。新启动均隐藏窗口。

门户日志 `.runtime/tomcat/logs/console.err`，业务日志 `.runtime/wildfly/log/server.log`。API 响应携带 `meta.requestId` 与 `X-Request-ID`，可在两层日志按请求号检索。依赖停止时返回明确 `503 SERVICE_UNAVAILABLE`，没有静态业务数据兜底。

## 初始化、迁移和恢复

已有本机不要重复初始化。新环境使用 `configure_peer.py --mysql-port 3307` 生成配置，拒绝覆盖已有 `.local/.runtime`；已配置环境先检查实际文件。旧 `prepare_runtime.py` 及 `database.py init` 带作者环境假设，不作为本机通用入口。JDBC驱动为 `mysql-connector-java-5.1.49.jar`，置于项目WildFly deployments；不要更换未知驱动后直接重装服务器。

实际迁移顺序：V001 建立40张表，V002 增加模拟初始归属说明和同场景主体唯一索引。迁移脚本在 `football-persistence/src/main/resources/db/migration`，使用 `database.py migrate --sql-file <路径>`，每份只应用一次。脚本拒绝 DROP/TRUNCATE/DELETE；修复错误不能靠重新初始化清库。

备份与恢复采用新空库：`mysqldump --single-transaction --skip-lock-tables --skip-add-drop-table --skip-add-locks`。验收实例准备脚本实际演示了只读源库、检查目标为空、导入新库并核对表数。不要把数据库备份提交 Git（含账号摘要及私人工作空间）。恢复至已有非空库需要另行明确方案。

## 导入、发布与回退

管理台上传 REAL/GAME/CATALOG ZIP，或用 `tools/publish_initial_data.py` 接入已授权本地两包。原包只读，上传按随机 UUID 保存。解压禁止路径穿越并限制条目及总解压大小。哈希+解析规则构成导入幂等键；显式 reprocess 会建立新批次和新版本。

REAL 的303条球队归属异常保留原行、隔离不可靠球队字段，需维护人员审查后发布。GAME 保存149个原字段，其中34项直接数值通过解释白名单，其他编码仅显示原码。没有可靠人工确认的现实—游戏身份关联不会挂接现实页面。

流程为 VALIDATING → IMPORTING → READY / REVIEW_REQUIRED / FAILED → PUBLISHED → ReleaseManifest → 激活。失败批次及未发布数据版本不能通过公开查询或比较请求读取。启动恢复将残留 VALIDATING/IMPORTING 标为 FAILED，并要求显式重新处理；不会猜测完整性而自动发布。迟到 worker 不能覆盖已终结状态。

回退是重新激活历史发布清单，带 expectedVersion 和幂等键，不删除现实、游戏、用户或模拟记录。已经被发布清单或场景引用的身份匹配版本冻结；纠错建立新匹配版本。场景固定基准数据、身份规则和模拟时间，不随门户切版漂移。

## 验收脚本

`verify_real_api.py`、`verify_game_api.py`、`verify_simulation.py` 为实际 HTTP。默认8088，独立验收先设置：

```powershell
$env:FOOTBALL_API_BASE_URL='http://127.0.0.1:8098/football-portal/api/v1'
python tools/verify_real_api.py
python tools/verify_game_api.py
python tools/verify_simulation.py
python tools/verify_transfer_edges.py
```

`verify_transfer_edges.py` 强制只在8098验收环境执行，其 QA 唯一键冲突夹具用于验证真实事务回滚。`verify_restart.py prepare/outage/check` 需要与受控停启脚本配合。发布回退脚本也拒绝在开发门户运行。实际结果保存 `audit/integration/`；完整进度与未完成门禁在交接包 `workflow/PROGRESS.md`，不要把脚本存在等同测试已通过。
