# 本机运行与恢复

工程目录：`D:\云服务工程项目\FootballCloud`。源码使用 Java 8 / Java EE 7。MyEclipse 可导入现有 Maven 多模块工程；把项目 JRE 配置为下列 JDK8，不使用机器 PATH 中的 Java25。

## 已核验环境

|组件|实际路径|
|---|---|
|JDK8|`C:\Users\19148\Desktop\云服务器\runtime\jdk8u504-b01`|
|Maven|`D:\大学\移动软件开发\SoftwareDeveloping\apache-maven-3.9.16\bin\mvn.cmd`|
|Tomcat9|`C:\Users\19148\Desktop\云服务器\runtime\apache-tomcat-9.0.24`|
|WildFly10|`C:\Users\19148\Desktop\云服务器\runtime\wildfly-10.0.0.Final`|
|MyEclipse|`C:\Users\19148\AppData\Local\MyEclipse 2017 CI`|

MySQL 5.7.44 位于本用户 TEMP 下的 `cloudlab-runtime/mysql-5.7.44-winx64`。准确路径在本机 `.local/runtime.json`。不要将该文件或其中的凭据复制到报告、提交或截图。

## 访问与账号

- 开发门户：<http://127.0.0.1:8088/football-portal/>。
- 独立验收门户：<http://127.0.0.1:8098/football-portal/>，配置见 `TEST_ENVIRONMENT.md`。
- 初始管理员用户名 `admin`，随机密码保存在 `.local/admin-password.txt`。管理台创建的新账号首次登录必须改密，改密后原会话全部吊销。
- 平台 ADMIN 不自动取得其他人的私人空间或模拟球队管理权。空间所有者邀请成员；场景所有者分配球队管理者。创建场景时可明确选择自己管理全部球队。
- 三种上下文分别标为 REAL、GAME、SIMULATION。模拟费用只接受用户填写的 GBP 定点金额，不发生支付，也不按能力值估价。

## 构建和部署

在工程目录的 PowerShell 7 运行：

```powershell
./tools/build.ps1 -Goal verify -RealData
./tools/deploy.ps1
```

`-RealData` 实际读取本地原包进行 REAL 和 FC 导入回归。依赖缓存位于本用户 TEMP 下 `footballcloud-m2`。第一次离线使用前需要缓存已存在；`-Offline` 可要求全程离线构建。脚本仅设置当前进程 JAVA_HOME。

产物：`football-portal/target/football-portal.war` 和 `football-paas/target/football-paas.ear`。部署脚本先构建成功，再核验 `.local/*.pid` 对应 Java 命令确属 `.runtime` 项目实例，备份现有产物到 `.runtime/backups/<时间>/`，然后替换并启动。脚本输出“启动”不代表健康，须再查：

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

同样支持 Tomcat。MySQL 3306 是已有本地实验实例，本项目不提供自动停止整个数据库的动作。已有进程占用端口时脚本拒绝覆盖。新启动均隐藏窗口。

门户日志 `.runtime/tomcat/logs/console.err`，业务日志 `.runtime/wildfly/log/server.log`。API 响应携带 `meta.requestId` 与 `X-Request-ID`，可在两层日志按请求号检索。依赖停止时返回明确 `503 SERVICE_UNAVAILABLE`，没有静态业务数据兜底。

## 初始化、迁移和恢复

已有本机不要重复初始化。`prepare_runtime.py` 拒绝覆盖已有配置；`database.py init` 拒绝重建已有库/用户。它们用于新的受控环境，路径需按目标机器先调整。JDBC 驱动为 `mysql-connector-java-5.1.49.jar`，置于项目 WildFly deployments；不要更换未知驱动后直接重装服务器。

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
