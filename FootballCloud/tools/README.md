# 构建、部署、测试与恢复工具

从工程目录执行。安装路径、数据位置、端口和凭据取 `.local/runtime.json`，配置不入Git。日常步骤见 [启动](../docs/GETTING_STARTED.md)、[运维](../docs/DEVELOPMENT_AND_TESTING.md#服务部署迁移与数据库恢复) 和 [测试](../docs/DEVELOPMENT_AND_TESTING.md)。

| 用途 | 工具 | 副作用 |
|---|---|---|
| 构建 | [build_peer.ps1](build_peer.ps1)、[build.ps1](build.ps1) 兼容入口 | 写入构建产物和依赖缓存 |
| 配置 | [configure_peer.py](configure_peer.py)、[write_wildfly_config.py](write_wildfly_config.py) | 首次生成私有配置和数据源设置 |
| 启停与部署 | [启动](start_all.ps1)、[状态与运行](runtime.ps1)、[停止](stop_project_service.ps1)、[完整部署](deploy.ps1)、[门户部署](deploy_portal.ps1) | 核对进程归属，部署时备份并替换产物 |
| 数据库 | database.py health/query/migrate | health/query只读；migrate显式DDL；init仅新空环境 |
| 隔离测试 | prepare_test_runtime.py、test_runtime.ps1、deploy_test.ps1 | 克隆到新空库及独立base，不是清空重跑工具 |
| 仓库检查 | [仓库校验](check_repository.py)、[用途索引](describe_repository.py) | 核对链接和受保护文件，生成或检查中文索引 |
| 前端回归 | test_*.cjs | Node VM/DOM夹具，无数据库 |
| HTTP验证 | verify_*.py、http_client.py | 逐个阅读；部分会建账号、报价、发布或注入故障，只在隔离环境执行 |
| 原始数据审计 | audit_data.py、audit_unified_data.py、audit_integrity_20261009.py | 读数据/API并输出审计；先核对输入及历史路径 |
| 数据首次发布 | publish_initial_data.py | 检查活动发布和待审问题；只用于明确核对的初始原包 |
| 数据恢复 | recover_trade_backup.py | 默认离线计划；--self-test纯逻辑；--restore-isolated才写新库 |
| 打包 | package_project.py | 生成新ZIP、清单和校验，读取本机配置及构建产物 |
| 建模支撑 | generate_schema.py、SchemaExport.java | 输出结构参考，不等于PD原生模型验收 |

## 媒体与历史数据维护

媒体处理需要Pillow，部分发现脚本另需requests；网站运行不依赖这些Python库。保留 `extract_media.py`、`analyze_portrait_crops.py`、`stage_portraits_20261009.py`、`integrate_portraits_20261009.py`、`write_media_credits_20261009.py` 及verify_media/verify_portrait工具。前者从原始索引提取媒体，后者使用已审来源和裁切台账再生成展示资源。`portraits_a_20261009.py`、`portraits_b_20261009.py`及round2基础发现工具保留，历史日期表示取证批次，不表示已废弃。

批次下载、resume、ready、单人adopt及源码create/replace脚本已清理；结果、来源原图、审批清单、裁切参数和最终台账仍保留。不要用脚本写入的历史人工评语冒充新一次视觉审查。

`prepare_attribution_rules_20261009.py`、`prepare_search_aliases_20261009.py`保留规则再生成能力。`repair_historical_attribution_20261009.py`、`repair_appearance_memberships_20261009.py`、`backup_integrity_database_20261009.py`是历史专用数据维护操作，含批次假设，运行前读脚本与最终证据，不能直接用于未知包或新库。普通运行不调用它们。

`rotate_local_credentials.py`、`repair_datasource.py`涉及账号或私有配置修改，仅在已明确选择相应维护流程时执行。Lighthouse工具位于frontend-audit，npm依赖仅用于本地开发审计，端口需与实际环境对应。
