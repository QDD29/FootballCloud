# 足球云工程

通过 [父 POM](pom.xml) 使用 Java 8 统一构建，产出 Tomcat WAR 和 WildFly EAR。首次使用见 [启动指南](docs/GETTING_STARTED.md)。

| 模块 | 用途 |
|---|---|
| [football-contracts](football-contracts/README.md) | 远程服务接口与请求响应契约。 |
| [football-domain](football-domain/README.md) | 足球业务规则与计算。 |
| [football-ingestion](football-ingestion/README.md) | 英超与 FC26 数据解析导入。 |
| [football-integration-tests](football-integration-tests/README.md) | 跨模块接口与工程架构验证。 |
| [football-paas](football-paas/README.md) | 组装 WildFly 业务部署包。 |
| [football-persistence](football-persistence/README.md) | JPA 实体、查询与数据库迁移。 |
| [football-portal](football-portal/README.md) | Tomcat 门户与浏览器交互。 |
| [football-services](football-services/README.md) | 足球业务服务、授权与事务。 |

[目录与文件用途索引](docs/目录索引.md) · [开发工具](tools/README.md) · [团队分工](../README.md#团队分工) · [工程维护规则](AGENTS.md)
