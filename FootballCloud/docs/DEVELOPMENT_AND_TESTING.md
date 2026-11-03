# 开发、构建与验证

## 球员训练模块本机验收（2026-10-29）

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

维护规则见 [AGENTS](../AGENTS.md)，模块定位见 [架构](ARCHITECTURE.md)。构建命令从 `FootballCloud/` 执行，Java版本和路径取本机私有配置。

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
