# 原始数据

两类只读输入按来源分别保存，原始ZIP文件名、内部目录和CSV内容不变。

| 目录 | 用途 |
|---|---|
| [FC数据](FC数据/README.md) | GAME属性快照、球员球队与联赛媒体资源；不能补写现实统计 |
| [英超现实数据](英超现实数据/README.md) | REAL英超原始ZIP及解压CSV；PL与FPL来源口径分别保留 |

原目录 `球员球队联赛资源数据/` 对应 `原始数据/FC数据/`，`足球云数据/` 对应 `原始数据/英超现实数据/`。历史审计记录及 `release/20261013/` 清单中的旧路径描述当时快照，按此映射查找当前文件；原清单继续用于校验原Release。

项目内 `config/runtime.example.json`、首次配置和维护工具已使用新路径。已有私有 `FootballCloud/.local/runtime.json` 应同步修改 `gameZip`、`realZip`、`realDirectory`，绝对路径按本机仓库位置填写；运行中的容器应在下次正常启动时读取新配置。

资源用途与许可边界见[完整用途说明](../RESOURCE_USAGE.md)，数据口径见[API与数据](../FootballCloud/docs/API_AND_DATA.md)。
