# 开发构建与回归测试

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

本机工作副本目录补充CSV存在CRLF与Git原始清单字节不一致时，不能改清单或放松导入校验。本轮使用Git原始blob生成忽略目录中的独立校验副本，并通过 `-DcatalogDataRoot=<副本目录>` 测试目录导入；原CSV保留。普通仓库检查仍会明确报告这些现有哈希不一致。默认Python临时目录若受限，先将TEMP/TMP指向项目内可写临时目录。

以下样例在后续配置的**独立测试环境**执行；本轮尚未执行数据库和真实模型写入验收：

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
