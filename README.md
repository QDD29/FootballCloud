# 绿茵云 FootballCloud

面向课程本地环境的足球数据与模拟交易平台。Java 8 / javax Java EE 7 / Maven，Tomcat 9门户 → WildFly 10远程EJB → JPA/JNDI → MySQL。保留现实统计REAL、FC属性GAME、独立存档SIMULATION三域隔离。

当前实现包括英超赛程、球队球员、榜单、FC能力筛选和比较、2D/3D分析、收藏、独立阵容存档、球员训练与训练助理 Agent、交易 Agent，以及合同、工资、预算、交换、租借、分期和附加条款模拟。支持离线包与英超官方 FPL 定时同步（需配置运行环境及 V017 迁移）；模拟操作不改现实事实、不发生实际支付。

## 开始使用

已有本机配置：双击 `启动足球云.cmd`，或在 `FootballCloud/` 执行 `./tools/start_all.ps1`。新电脑先按[环境配置与启动](FootballCloud/docs/GETTING_STARTED.md)准备软件、独立配置、迁移和数据发布。私有配置位于 `.local/`，不随仓库提供。

```powershell
cd FootballCloud
./tools/build_peer.ps1 -Goal verify
```

门户位于实际配置端口的 `/football-portal/`；新配置默认8088，协作者最近历史实例使用18088。不要把某台电脑端口或旧验收结果当作当前环境事实。

## 文档

| 入口 | 内容 |
|---|---|
| [环境启动](FootballCloud/docs/GETTING_STARTED.md) | 软件、首次配置、空库与日常启动 |
| [架构](FootballCloud/docs/ARCHITECTURE.md) | 八模块职责、请求链及常用源码定位 |
| [功能与使用](FootballCloud/docs/FEATURES_AND_USAGE.md) | 查询、分析、个人存档与交易操作 |
| [API与数据](FootballCloud/docs/API_AND_DATA.md) | 接口入口、原始数据、口径和资源 |
| [开发与测试](FootballCloud/docs/DEVELOPMENT_AND_TESTING.md) | 构建、静态校验、回归和隔离验收 |
| [运维](FootballCloud/docs/OPERATIONS.md) | 部署、迁移、备份、恢复和Release |
| [当前状态](FootballCloud/docs/PROJECT_STATUS.md) | 本次验证、历史证据与待完成事项 |
| [课程要求](FootballCloud/docs/COURSE_REQUIREMENTS.md) | 约束、实验成果与课程差距 |
| [维护规则](FootballCloud/AGENTS.md) | 工程、数据、协作与记录规范 |

## 目录

```text
FootballCloud/       八模块Maven工程、tools、config、docs、design、audit、目录补充数据
原始数据/
  FC数据/            GAME属性快照与资源原包
  英超现实数据/      REAL原始ZIP与CSV
release/20261013/    历史完整交付包恢复脚本与原始清单
启动足球云.cmd       已配置环境的日常启动入口
```

目录内业务原始输入、媒体来源、第三方LICENSE和必要课程审计保留。教师参考资料及实验二环境图已按用户要求从整理分支移除，可从原协作者分支或历史Release恢复。工具分类见[工具入口](FootballCloud/tools/README.md)，关键证据见[审计入口](FootballCloud/audit/README.md)。

历史[私有Release](https://github.com/QDD29/FootballCloud/releases/tag/delivery-20261013)包含当时完整分卷及大型参考资源；它与当前Git源码是不同快照。恢复和校验步骤见运维文档，不对当前源码运行旧包清单校验。

资源**非商用、非盈利，仅用于学术研究**；保留原权利人、来源、署名和许可，详见[资源用途声明](RESOURCE_USAGE.md)。用途声明不替代第三方授权。课程完成状态与应用功能分别记录。
