# 足球云完整项目与交接 · 2026-10-13

完整解压后运行 python verify_package.py，确认所有清单项SHA256通过。保留源码、数据、交接目录的兄弟关系。

## 优先阅读

1. [完整交接说明](FootballCloud/docs/PROJECT_HANDOFF.md)：接收、产品、职责、维护和验收。
2. [运行环境配置与启动](FootballCloud/docs/AI_SETUP_GUIDE.md)：新机软件、数据库、凭据、部署和首次数据导入。
3. [技术架构](FootballCloud/docs/TECHNICAL_ARCHITECTURE.md)：八模块、EJB/JNDI/JPA、数据隔离、媒体和业务流程。
4. [项目规则](FootballCloud/AGENTS.md)、[唯一进度](项目统一进度.md)。
5. [功能说明](FootballCloud/docs/FUNCTIONAL_SPECIFICATION.md)、[人类操作手册](FootballCloud/docs/USER_MANUAL.md)。

当前工作源码（含未提交成果）、本地资源、原始业务数据、参考图ZIP、老师五份原资料、工具/迁移和本轮重新构建的WAR/EAR/JDBC随包交付。各文件与排除目录在PACKAGE_CONTENTS.json中列明。

本轮Maven verify -RealData -Offline成功：49测试，0失败/错误/跳过。新机配置生成、XML、Realm摘要、迁移包含及拒绝覆盖已隔离验证；新电脑实际运行尚需接收方完成。仅重新构建，不改变作者当前部署。

不含作者.local/.runtime、数据库、账号/会话/私有空间、Git历史、Maven缓存和第三方JDK/Maven/容器/MySQL安装程序。依据指南使用兼容版本，生成本机凭据并从原包导入新库。历史部署与数据库恢复记录引用作者路径，不作为新机初始化步骤。

日常可双击启动足球云.cmd；第一次先按AI_SETUP_GUIDE完成配置。初次发布优先使用网页管理台；319条归属规则与姓名搜索资源已随服务源码。两条AI辅助头像有标识和署名信息，资源用途与许可见原说明。

当前课程审计包含工厂produce/PortalBuilder等差距及待确认项，详见audit/course-20261009_143808。当前功能与课程全部合规分开记录。
