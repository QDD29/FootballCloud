<!-- 最新交付说明：2026-10-13 -->

最新完整交付先读 [交接说明](docs/PROJECT_HANDOFF.md)、[AI环境配置与启动](docs/AI_SETUP_GUIDE.md)、[技术架构](docs/TECHNICAL_ARCHITECTURE.md)。当前状态见 [统一进度](../项目统一进度.md)。


# 绿茵云 Football Cloud

面向本地课程环境的完整 Java 8 / Java EE 7 多模块工程。真实调用链为浏览器 → Tomcat 门户 → CloudServiceFactory → WildFly 远程 EJB → JPA / JNDI → MySQL。门户没有数据库连接或静态业务数据兜底。

本期以英超为核心，其他联赛保留目录适配接口，未导入其他联赛的真实目录。详见 [范围变更](docs/SCOPE_UPDATE_20260925.md)。

## 完整交付文档（2026-09-29）

- [技术架构说明](docs/TECHNICAL_ARCHITECTURE.md)：部署链、模块、数据、权限、事务和实现边界。
- [给组员AI的环境配置与启动指南](docs/AI_SETUP_GUIDE.md)：新电脑配置、数据库、构建、后端启停及验收。
- [功能说明书](docs/FUNCTIONAL_SPECIFICATION.md)：各模块能力、输入输出和角色边界。
- [人类用户操作手册](docs/USER_MANUAL.md)：浏览、登录、阵容、模拟交易和维护操作。
- [项目统一进度](../项目统一进度.md)：已实现、已验证、课程缺口和接手断点。
- [数据关联与问题报告](docs/DATA_LINKAGE_REVIEW_20260928.md)：来源差异和图片覆盖。

共享包不含本机私密配置/数据库；组员先读AI指南，不直接运行旧的硬编码路径初始化脚本。

## 使用

当前本机开发门户使用18088、WildFly内部18080；原8080/8088所在范围被Windows保留。端口从私有runtime配置读取，启动器保留课程Java8容器链。

- [本机门户](http://127.0.0.1:18088/football-portal/)：赛事、赛程、积分、球队与球员、FC 游戏属性、个人空间、模拟转会、数据管理。
- [健康检查](http://127.0.0.1:18088/football-portal/api/v1/health)：真实查询 WildFly / JPA / MySQL。
- 初始管理员用户名 `admin`，密码只保存在本机 `.local/admin-password.txt`。登录后可创建账号与私人空间；普通新账号首次登录须改密。
- [独立验收门户](http://127.0.0.1:8098/football-portal/)使用独立数据库。不要把 QA 测试记录当成真实转会。

REAL 现实数据、GAME 游戏属性、SIMULATION 模拟归属与费用彼此隔离。当前包包含 380 场比赛、884 个现实球员主体及 546 名 FC 球员。303 条历史球队异常保留原行并隔离不可靠字段；未知 FC 编码保留原码，不猜位置或惯用脚。

## 构建与运行

在工程根目录使用 **PowerShell 7**（脚本及路径含中文）：

```powershell
./tools/build.ps1 -Goal verify -RealData
./tools/deploy.ps1 -SkipBuild
./tools/runtime.ps1 -Action status
```

构建使用已经安装的 JDK 8 和 Maven，路径集中在 `tools/build.ps1`，不修改全局 Java。MyEclipse 可按 [运行说明](docs/OPERATIONS.md) 导入 Maven 工程。运行实例在 `.runtime`，现有教学 CloudPortal / CloudCore 保持原样。

产物：`football-portal/target/football-portal.war`、`football-paas/target/football-paas.ear`。发布脚本备份本项目旧产物后受控启停，数据库只做显式迁移，不自动建表或重置。已有环境不要重新运行初始化脚本。

## 工程与证据

课程要求以 [2026-09-28 全量资料复核](docs/COURSE_COMPLIANCE_20260928.md) 为核对基线：核心 Java 部署链符合课程主线，但领域工厂/门户装配、PowerDesigner 模型和 MyEclipse 实操等仍有缺口，不能将业务验收通过视为课程要求全部完成。

|目录|职责|
|---|---|
|football-contracts / football-domain|远程契约与独立领域规则|
|football-ingestion|只读 REAL、FC、可扩展目录解析|
|football-persistence|JPA 实体、Repository、V001/V002 迁移|
|football-services|身份、个人、目录、现实、游戏、模拟、发布 EJB|
|football-portal / football-paas|Tomcat WAR 与 WildFly EAR|
|football-integration-tests / tools|规则及实际 HTTP、容器、数据库验收|
|audit|数据审计、原图映射、实际验收结果|

- [项目统一进度](../项目统一进度.md)
- [部署、迁移、导入与恢复](docs/OPERATIONS.md)
- [独立验收环境](docs/TEST_ENVIRONMENT.md)
- [API 契约](docs/CONTRACT_V1.md)
- [项目统一进度](../项目统一进度.md)
- [原图读取和页面映射](audit/references/fc界面/UI_REFERENCE_MAP.md)

`.local`、`.runtime`、数据库备份及原图转换大文件均忽略 Git。未执行或未通过的检查保留明确状态；脚本存在不等于验收通过。