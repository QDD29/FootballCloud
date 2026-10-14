# 头像补齐当前状态（2026-10-08 第二轮）

当前 **762 / 884 人**已有头像；本轮继续新增 **24 人**（英超、Chelsea、Manchester United、Spurs、Liverpool、Crystal Palace 官方个人页/图片资源），累计比最初新增245人。仍有122人未补齐，具体失败证据和名单见本目录 `final-coverage.json`、`remaining-missing.csv`；不能把请求失败理解为全网无图。

第二轮记录在 `../20261008-portraits-round2/`，网络组与俱乐部组均保留逐人profile、图片URL、身份依据、尺寸、SHA256及失败原因。官方页面中发现的疑似同名错图、背面摆拍、赞助商logo均未进入展示映射。所有成功资源保存本地，浏览器不依赖外网加载。

第二轮合并可重跑 `tools/merge_portraits_round2.py`，再运行 `tools/finalize_player_portraits_20261008.py`。后者会重建展示映射，不会写数据库或修改原数据。

以下是第一轮完成时记录，数字保留作历史对照。

# 2026-10-08 球员头像补充

本次按用户批注 3 补充现实球员头像，保留原 FC 资源优先展示，不写数据库，不创建现实与游戏业务身份关联。

## 覆盖结果

- 本地 PL/FPL 合并现实球员目录：884 人。
- 原有展示头像：517 人。
- 从原资源包重新核实并启用：40 人。
- 新增官方头像展示：181 人。
- 最终有头像：738 人（83.48%），净新增 221 人。
- 仍无可用头像：146 人。最后一轮请求中，95 人受连接重置等网络错误影响，51 人官方端点返回 403 等不可用响应。这个分类不代表这些球员在全网都没有照片。

## 身份与图片来源

本地 40 人使用唯一的规范化全名，并核对 `stats_with_images.csv` 中球队 ID 与已审核球队映射下的 PL/FPL 赛季球队一致。原来的映射主要依据当前阵容，部分在游戏历史比赛统计中存在的转出球员因此遗漏。本次只启用已有 PNG，不根据名字猜测未知人物。

线上图片通过原始 PL `playerId` / FPL `player_code` 精确定位英超官方 CDN；不使用 FPL `element`，也不把 FC ID 当 PL ID。官方身份例证：[Aaron Anselmino 官方球员页](https://www.premierleague.com/en/players/622758/aaron-anselmino/overview)，其 ID 为 622758。

共下载 219 个唯一 PNG。38 人同时找到了有充分证据的本地头像，展示优先使用本地图，因此线上新增展示数为 181。下载源 URL、原始来源文件、尺寸、字节数、SHA-256 均在 JSON 中；图片保存在 `football-portal/src/main/webapp/assets/media/real-heads/`。照片保持原始内容，球衣只属于照片拍摄时状态。图片版权属于其提供方。

## 审计与重试

- `final-coverage.json`：最终覆盖率、40 条本地证据、181 条官方映射及未解决项。
- `remaining-missing.csv`：146 人名单与具体 HTTP/网络错误。
- `download-audit.json`：官方新地址初次下载、低并发重试及旧地址补充后的最终下载结果。
- `new-cdn-audit.json`：尝试旧版地址前的结果快照。
- `tools/supplement_player_portraits_20261008.py`：可再次下载；`--retry` 保留已成功记录并只重试缺口，`--legacy` 使用英超旧官方路径。
- `tools/finalize_player_portraits_20261008.py`：重建本地优先展示映射与报告，可重复执行。

## 验证

所有下载 PNG 经 Pillow 完整解码，检查格式、尺寸、非空像素、SHA-256 重复；219 个下载文件没有重复占位图。已直接查看 Anselmino 标准透明头像。Node 语法检查通过；738 个球员映射均解析到本地存在的文件；未知 ID 和错误命名空间仍返回空值，由页面正常显示缩写占位。未执行数据库写入、部署或全量业务测试。
