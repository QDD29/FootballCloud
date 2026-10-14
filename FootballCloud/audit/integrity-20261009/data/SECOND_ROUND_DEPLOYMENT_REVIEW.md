# 第二轮数据目录与姓名搜索验收

2026-10-09，data_audit，只读原始包、共享代码、父审计文件与 API；只写本组 data 目录。

## 已部署目录

执行 `python tools/audit_integrity_20261009.py --catalog-audit --refresh-catalog --applied-manifest audit/integrity-20261009/same-day-repair-applied.json`。2026-10-09T02:30:31Z 的总结为 0 问题、0 API 错误，证据固化在 `post-season-roster-deployment-summary.json`。

- 20 队 SEASON_ROSTER 与同发布/赛季 SOURCE_GROUPING、SEASON_ASSOCIATION、MATCH_APPEARANCE 的球员并集精确一致，逐队去重通过。
- 季名单并集覆盖 884 名现实球员，含原先球队页遗漏的 219 名 FPL-only 球员。
- 551 条正分钟 MATCH_APPEARANCE 玩家/球队集合完整；原始 1,506 条关系完整字段保持不变。
- 319 条已审归属修正源值检查通过，380 场双方进球守恒通过，剩余 pending=0，6 条零分钟过期观察 NOT_APPLICABLE。
- 当前发布 release-25cc7b9b-1559-4b1a-a1fe-9920adffa232 在审计前后保持稳定。

## 搜索与分页

执行 `python audit/integrity-20261009/data/verify-deployed-search.py`。578 次 GET、1,634 项断言、0 失败。完整请求响应及断言分别保存在 `deployed-search-responses.json`、`deployed-search-verification.json`。

Casemiro → REAL:PL:PLAYER:61256；Morato → REAL:PL:PLAYER:485047；Beto → REAL:PL:PLAYER:486385；Savinho/Savio/Sávio → REAL:PL:PLAYER:510281；CASEMIRO 的大小写检索同样正确。

以每页 7 条独立核验全部 20 队 `/players?teamId&seasonId` 与 SEASON_ROSTER 列表集合及去重。同时逐队测试 a、o、Casemiro、Morato、Beto、Savinho 六个关键词组合，验证每页条数、各页 total 恒定、全集 count=total、球员 ID 无重复、球队与关键词过滤正确相交。预期昵称来自经审核的搜索名称资源，球队集合来自独立季名单路由。

## 原有 19 条姓名证据补充

`existing-alias-supplement.json` 为 19/19 昵称确认，原始父审计 JSON 的 SHA256 再核相同，未改动父台账。17 条通过英超官方档案的精确 REAL 来源码 canonical URL 与页面标题确认常用名。Savinho 的 PL 标题当前使用 Sávio，补充曼城签约公告明确关联全名与昵称；Kroupi 的 PL 标题使用 Junior Kroupi，补充洛里昂本人页同时使用 Eli Junior Kroupi 与 Junior Kroupi，并区分其父亲 Eli。

19 条 PL 原始 HTML 以 gzip 和 SHA256 保存在 `official-alias-pages/`；洛里昂全文同样保存。曼城网页直连 HTTP 403，但 web 工具实际读取成功，保存 `510281-club-web-review.json` 短摘录与明确采集限制，未伪装为已下载全文。

这些证据仅支持搜索别名与展示姓名。仍保留 Kroupi 历史 `ROOT_REVIEWED_DISPLAY_ONLY`、businessIdentityConfirmed=false，不创建 FC/REAL 业务身份、合并能力或变更历史球队。当前官方档案的球队可能属于后续赛季，绝不用于改写 2025-26 归属。此补充没有重新进行照片视觉审查。

复现昵称核验：`python audit/integrity-20261009/data/collect-alias-supplement.py --retry`。网络失败单独留痕，已手工读取成功的曼城官方证据作为显式补充保留。
