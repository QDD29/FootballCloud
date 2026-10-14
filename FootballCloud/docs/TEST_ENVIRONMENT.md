# 独立本地测试环境

测试环境使用 `football_cloud_acceptance_20260925`、`.runtime/wildfly-test` 和 `.runtime/tomcat-test`。开发库、`.runtime/wildfly`、`.runtime/tomcat` 及其进程不参与测试环境启停。测试实例只监听本机地址。原空库 `football_cloud_test_20260925` 的初次导入在受限用户不具备 `DROP`/`LOCK TABLES` 权限时停止，留下 1 张部分导入的表；该库保持原样，准备脚本不会清理或使用它。

首次准备：

```powershell
python tools/prepare_test_runtime.py
powershell -ExecutionPolicy Bypass -File tools/test_runtime.ps1 -Action start
powershell -ExecutionPolicy Bypass -File tools/test_runtime.ps1 -Action status
```

准备脚本若发现验收库不存在，使用现有本地管理员凭据创建新库并给 `football_app` 授予同原测试库范围的权限；若已存在，必须 **没有任何表**，否则拒绝再次克隆且不清库。它以 `mysqldump --single-transaction --skip-lock-tables --skip-add-locks --skip-add-drop-table` 只读备份开发库，静态扫描备份只含允许的建表、插入及会话设置语句且没有 DROP/TRUNCATE/LOCK TABLES，再导入空验收库并核对表数。备份保存在 `.runtime/backups/test-seed-*.sql`。中途失败的部分导入不会自动清理，应由维护者检查后另行处理。凭据只从 `.local/runtime.json` 和已有本地数据库初始化配置读取，经临时 MySQL 配置文件传给客户端；脚本结束删除临时配置，不在命令行或正常输出展示密码。准备脚本也支持 `--phase clone` 和 `--phase files`，后者只用于数据库已克隆但文件准备尚未完成的恢复场景。

配置与已部署 EAR/WAR 从开发实例复制到新的 server base；不复制开发实例的 `data`、`tmp`、`log`、Tomcat `work` 或展开目录。WildFly 测试数据源连接测试库并使用 `TRANSACTION_READ_COMMITTED`。WildFly HTTP 端口 **8090**，管理端口 **10090**（socket-binding offset 10，管理端口基值 10080）；Tomcat HTTP 端口 **8098**，门户 EJB provider 指向 **8090**。测试目录、上传/暂存目录和 PID 文件都与开发实例分开。

运行 API 验收时在当前 shell 设置：

```powershell
$env:FOOTBALL_API_BASE_URL='http://127.0.0.1:8098/football-portal/api/v1'
python tools/verify_game_api.py
```

测试完毕可运行 `powershell -ExecutionPolicy Bypass -File tools/test_runtime.ps1 -Action stop`，它只会停止 PID 命令行含测试 server base 的 Java 进程。`.local/test-runtime.json` 记录准备时的测试端口、部署包 SHA-256 与备份路径；`.local/portal-test.properties` 保存测试门户私密连接配置，两者均不提交。新 EAR/WAR 完成构建后，可运行 `powershell -NoProfile -ExecutionPolicy Bypass -File tools/deploy_test.ps1`：它只停启测试实例、备份旧包、核验 exploded portal 的绝对路径后移动至备份，再复制已构建包并检查 API 健康；不会构建、迁移数据库或改动开发实例。准备脚本不会覆盖已有测试目录。

2026-09-25 18:51 构建部署后，目标 EAR/WAR 与开发 8088、验收 8098 两套实例的对应包 SHA-256 完全一致，两套 API `/health` 均返回 `UP`；WAR 内 `assets/app.js` 与当前源码字节一致。该构建的 14 份 Surefire XML 汇总 41 项测试、0 失败、0 错误、0 跳过。此前 GAME HTTP 验收 25/25 在 18:16 版本通过，安全边界验收 15/15 在 17:49 版本通过；这两套 HTTP 脚本没有在 18:51 版本重跑。门户 CSP 与 `X-Content-Type-Options: nosniff` 曾在先前版本核验，最终浏览器复验由主负责人另行记录。当前备份、进程 ID、包哈希和检查时间见 `audit/integration/test-runtime.json` 与 `audit/integration/delivery-audit.json`，HTTP 分项原始结果见 `audit/integration/game-api.json` 和 `audit/integration/security-api.json`。
