# 原始数据

| 目录 | 用途 |
|---|---|
| [FC数据](FC数据/README.md) | FC26 球员能力快照与媒体资源原包。 |
| [英超现实数据](英超现实数据/README.md) | 英超比赛、球队和球员统计，分别保留 PL 与 FPL 口径。 |

| 原包 | 用途 |
|---|---|
| [FC26 能力与媒体 ZIP](<FC数据/FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip>) | 2026-05-25 版 FC26 能力和媒体输入。 |
| [英超 2025–26 统计 ZIP](英超现实数据/英超2025-26真实数据.zip) | 英超赛程、球队与球员统计输入。 |

两类 ZIP 与解压 CSV 是只读输入。配置、数据口径和历史目录映射见 [数据来源与处理](../FootballCloud/docs/API_AND_DATA.md) 与 [部署和运维](../FootballCloud/docs/DEVELOPMENT_AND_TESTING.md#服务部署迁移与数据库恢复)。原交付路径映射见 [目录整理提交](https://github.com/QDD29/FootballCloud/commit/921483d)。[资源使用说明](../资源使用说明.md)

英超解压目录内的上游 README 保留原始英文，描述的是上游数据项目的覆盖范围、结构和更新流程。足球云随仓库提供的原包与本项目的同步能力，以本目录实际文件和[数据来源、处理与发布](../FootballCloud/docs/API_AND_DATA.md)为准。
