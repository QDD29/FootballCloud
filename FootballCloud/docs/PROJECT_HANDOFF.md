# 足球云完整项目交接说明

版本：2026-10-13（Asia/Hong_Kong）。本文件提供接收、运行、维护与后续开发入口。最新持续进度位于解压根目录的项目统一进度.md。

## 1. 接收步骤

1. 将ZIP完整解压到新的可写目录，保持FootballCloud、FootballCloud_Codex_Handoff、足球云数据、球员球队联赛资源数据及老师资料的兄弟关系。
2. 在解压根目录执行python verify_package.py，所有文件校验通过后读取START_HERE.md。
3. 阅读FootballCloud/AGENTS.md、项目统一进度.md、本文、AI_SETUP_GUIDE.md和TECHNICAL_ARCHITECTURE.md。
4. 已有作者环境复用配置；新电脑按AI指南生成独立.local/.runtime、应用凭据和空数据库。不要将作者绝对路径直接复制到组员电脑。
5. 完成首次配置、构建/部署、数据导入及发布后，再使用启动足球云.cmd作为日常入口。

## 2. 包内内容

- 八模块Maven工程全部当前源码，包括尚未提交Git的工作成果。
- 完整前端HTML/CSS/JS、队徽、联赛图标、球员头像、裁切与映射、媒体署名页。
- SQL迁移、增量核对规则、构建/部署/启停/配置工具及测试源码。
- 现实英超数据目录及原ZIP、FC26原ZIP、原界面资源ZIP和老师五份原资料。
- 本次重新构建的football-portal.war、football-paas.ear和Connector/J 5.1.49。
- 当前课程审计、前端与数据专项报告、图片来源和交付说明。重复渲染/OCR/隔离编译缓存等按清单排除。
- 根目录清单、文件校验器及本次交付验证结果。

第三方JDK/Maven/Tomcat/WildFly/MySQL程序、Maven缓存和作者本机数据库不随包复制。按AI_SETUP_GUIDE准备运行环境。私人账号/凭据、会话、收藏及模拟交易历史不作为组员共享资源；原始数据可重新导入，319条修正规则已随源码固化。

## 3. 当前产品

核心为2025/26英超：20队、884现实主体、380比赛、29747逐场球员记录；能力目录546人/149原字段；列表、详情、赛程、日历、榜单、能力比较、收藏、阵容、模拟市场及管理发布已实现。

前端2026-10-09已完成taste-skill改版，紫色品牌和轻玻璃导航，系统/浅色/深色主题。1430条球员目录头像覆盖，134条本轮新真实照片与2条AI辅助图补齐136条缺口；AI两人为Alfie Pond、Alfie Brooks，有标识。数据任务全量核对结果在audit/integrity-20261009。

这些是保存的历史专项验收结果；本次打包检查与异机验收分别记录。其他联赛及真实业务身份确认按后续范围继续开展。

## 4. 运行职责与凭据

浏览器访问Tomcat8088；Tomcat通过EJB客户端连接WildFly8080；WildFly使用JPA/JTA和java:/jdbc/FootballDS访问配置的MySQL端口。作者历史默认3306；当前本机项目MySQL5.7使用3307，保留原有3306实例，具体读取 `.local/runtime.json` 的 `mysqlPort`。9990为管理端口。本机部署结果见 [项目统一进度](../../项目统一进度.md)。

数据库管理员、受限数据库应用账号、EJB通信账号、网页admin是不同账号。configure_peer生成新机所需应用/EJB/admin随机密码，保存在.local。操作者在本机输入数据库管理员密码，不将凭据写入文档或共享包。作者cloudQYT为课程演示账号，football_app为作者环境应用账号；新机独立配置。

## 5. 首次启动检查表

|步骤|成功结果|
|---|---|
|解压校验|verify_package.py失败0|
|软件检查|JDK8/Maven3.9/Tomcat9/WildFly10/MySQL5.7路径和版本明确|
|configure_peer --check-only|路径与清洁厂商配置检查通过|
|configure_peer|生成新机.local/.runtime，尚未执行数据库SQL|
|新空库SQL|新库、应用用户、40表和V001/V002执行完成|
|构建或复制artifacts|target内WAR/EAR存在|
|deploy.ps1 -SkipBuild|驱动、数据源、EAR/WAR部署，容器启动|
|start_all.ps1|调用链health.data.status为UP|
|本机admin登录|账户正常，按要求首次改密|
|REAL/GAME导入发布|管理台审查完成，创建清单并激活|
|目录检查|现实884/球队20/比赛380、能力546|
|头像与网页|主要页面、比较与media-credits正常|

数据发布必须有活动清单；仅UP不代表已导入。新环境发布ID不同，用/releases/active查询。旧publish_initial_data.py审查理由为历史303条说明，首次导入优先网页管理台，逐项看当前问题。空库、账号和迁移勿重复初始化。

## 6. 日常启动与维护

日常：双击根目录启动足球云.cmd，或项目内tools/start_all.ps1。已有服务检查归属后跳过。

前端修改：新机用tools/build_peer.ps1 -Goal package -SkipTests，之后独立调用tools/deploy_portal.ps1 -SkipBuild；查health、刷新缓存、验证页面。后端修改：先verify，再deploy.ps1 -SkipBuild。完整详细命令在AI_SETUP_GUIDE。

build脚本含exit，各步骤应独立调用并检查退出码。作者tools/build.ps1和部分历史审计脚本包含本机绝对路径，新机使用build_peer或读脚本后适配。

原数据和老师资料保持只读；共享文件主Agent整合。更新规则只改AGENTS.md，进度只改根项目统一进度.md。检查脚本有只读/写入/故障注入不同类别，先读后运行。

## 7. 重点维护位置

|问题|入口|
|---|---|
|HTTP/认证/共享前端|ApiServlet、assets/app.js|
|EJB连接|CloudServiceFactory、.local/portal.properties|
|服务路由|FootballFacade与各ServiceBean|
|现实归属|RealImportService、HistoricalAttribution、historical-attribution.tsv|
|姓名搜索|CatalogRepository、PlayerSearchAliases、player-search-names.tsv|
|媒体和裁切|media.js、media-display-map.js、portrait-crops.*、media-credits.html|
|数据库|persistence.xml、db/migration V001/V002|
|部署|configure_peer.py、write_wildfly_config.py、deploy*.ps1、start_all.ps1|

## 8. 后续事项

2026-10-09课程审计指出工厂produce与PortalBuilder实质缺口、成员更新expectedVersion、部分契约/组织映射与IDE实操待补。MySQL5.7替代材料5.6、四领域替换、70节点与原Cloud等需要按审计确认。实际报告和PowerDesigner原生模型当轮用户排除，不能据未审直接判不存在。

新机完整端到端尚需接收方执行；已有验收库在作者恢复后缺失，完整写入验收应建立新的隔离环境。现有源包、发布和模拟数据分别管理。生产公网化、TLS、负载与高可用属于后续任务。

## 9. 验收记录

接收AI应记录软件版本与路径、端口、数据库迁移、构建计数、健康、活动发布、目录计数、图片和页面观察、失败及后续事项。记录不含密码。保存当前机器的真实结果，不把作者历史结果当作新机完成。
