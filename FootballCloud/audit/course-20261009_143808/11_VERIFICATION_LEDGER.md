# 本轮命令、日志与验证账本

本目录脚本是实际执行记录入口，复跑前仍需审查路径与副作用。本轮未改正式源码/数据库/部署。原始文件已最终SHA复验；源码1416输入守卫见B artifact-comparison。

|阶段|真实动作/命令|结果|证据和限制|
|---|---|---|---|
|资料|PDF提取/Poppler渲染/OCR；PPT COM逐84页及ZIP对象；DOC Word COM|完整正文/图像覆盖；DOC新PDF导出失败|source/manifest、source/S2/conversion-verification，A对象库存；未执行外链|
|静态|B static_scan.py、source inventory、源码逐行读取|八模块无循环，门户无JPA/DAO直接依赖，模式检索有明确边界|agents/B/static-results.json、source-numbered.txt|
|隔离构建|B run_build.ps1，离线Maven verify -f isolated-src/pom.xml，独立m2-cache|14:53:19 exit0；49 tests/0failure/0error/1skip（48实际执行）|build-result.json、maven-verify.log、Surefire XML；没有重新部署|
|最初沙箱失败|同隔离构建在EAR ZipFS写入限制；RealApiIT连接权限失败|后经审阅提升执行成功|sandbox日志保留；不能把环境权限拒绝算代码失败|
|补skip|run_catalog_fixture_probe.ps1，复制7fixture后直接原JUnit方法|17:38:37单例实际通过，无Assume跳过|catalog-fixture-inputs/result/log；内存repo，不能改写verify原1skip|
|独立只读IT|run_additional_checks.ps1 显式RealApiIT|14:49:55 1例通过|real-it-result.json/log；默认verify不包含*IT|
|前端回归|三项Node VM/mock脚本|三个exit0|node-test-results.json；不是浏览器全覆盖|
|契约探针|run_contract_probe.ps1|已有MEMBER缺version->INVALID_INPUT；version3->200|contract-probe.log；内存repo，不写现网|
|构建部署关系|compare_artifacts.py；C archive/hash读取|WAR2460/EAR1175 class全部一致；1416输入未变|不是新旧整包hash相同；C既存target/deploy整包hash相同|
|启动前读取|readonly_http.py|沙箱Permission10013、随后17:34连接拒绝|两个带时间旧结果；用户忘启动，非项目故障|
|当前HTTP|readonly_http.py；readonly_details.py|17:42和17:54共20GET，预期200/400/401/404均记录|results.json/detail-results.json；Tomcat根404单列，不等于应用坏|
|跨容器日志|readonly_details.py筛本轮requestId|25条匹配日志摘录，含门户和WF对应|request-id-log-chain.json；门户提前拒绝的重复查询不必出现WF|
|当前服务|C进程端口查询、DS enabled/test-connection-in-pool|17:51三进程四端口、DS success|restarted-process-ports-20261009_175152.json、restarted-datasource-test.txt|
|浏览器|本轮CUA首页/比赛/球员/能力详情读取与截图|已实际显示数据、雷达图；采集warn/error为空|evidence/browser/*.png/*.txt/console.json；未登录写入|

未执行：正式导入、账号/授权更新、模拟成交、并发故障注入、停服恢复、数据库迁移/重建、IDE实际部署、学生报告/原生模型打开。已有历史测试不混入本轮。只读GET与连接池测试可能产生正常服务日志/连接，并非业务整改。
