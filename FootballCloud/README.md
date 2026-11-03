# FootballCloud Maven 工程

项目总览和文档导航见[仓库README](../README.md)。工程保留八个独立模块，由[父POM](pom.xml)统一构建；产物为Tomcat WAR与WildFly EAR。

```powershell
./tools/build_peer.ps1 -Goal verify
```

构建读取本机 `.local/runtime.json`，首次配置见[启动指南](docs/GETTING_STARTED.md)。开发前读取[维护规则](AGENTS.md)；日常工具见[tools](tools/README.md)，当前实现、验证和待办见[状态](docs/PROJECT_STATUS.md)。
