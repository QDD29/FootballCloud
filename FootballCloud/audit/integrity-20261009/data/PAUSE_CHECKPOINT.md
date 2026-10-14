# 2026-10-09 数据核对组暂停断点

用户经主 Agent 明确要求立即保存并暂停全部工作。本文件为本组唯一暂停写入；没有启动新搜索、验证、生产修改或数据库操作。

## 已完成的数据审计

- 全量真实源 ZIP/CSV/API：884 球员、20 球队、380 场比赛、29,747 FPL 逐场源记录，原始内容只读。逐场原始归属与 API 已支持“保留 source 原值、验证已审应用修正”双口径。
- 历史归属修复建议 319 条已由主 Agent 事务应用，313 确认实际归属 + 6 不适用的零分钟过期观察；全部源 hash、指标、source grouping 不变，380 场双方进球守恒通过。已应用台账由主 Agent 保管，不覆盖。
- 551 个正分钟球员/球队 MATCH_APPEARANCE 对已由主 Agent 回填。完整保留原 1,506 条关系；不由出场日期推断合同或模拟初始归属。
- 部署后 SEASON_ROSTER 全 20 队去重并集名单、219 名 FPL-only、分页 total/count 全通过。搜索独立执行 578 次 GET / 1,634 断言零失败，Casemiro、Morato、Beto、Savinho/Savio/Sávio/CASEMIRO 及全队关键词分页通过。
- FC 546×149 原字段与 ZIP 核对、187 比较请求、中文位置核对已完成，现实与 GAME 业务身份隔离。19 条既有昵称/全名补证全部有官方来源；仅搜索/展示用途。

主要文件：`tools/audit_integrity_20261009.py`、`data/REPORT.md`、`data/SECOND_ROUND_DEPLOYMENT_REVIEW.md`、`data/post-season-roster-deployment-summary.json`、`data/existing-alias-supplement.json`、`data/deployed-search-verification.json`、`data/deployed-search-responses.json`。

## 头像交叉复核已落盘

### A 组 53 条

- `data/portraits-a-cross-review.json`：52 verified，1 临时 hold（GAME:FC26:PLAYER:82350 George Hemmings，仅待动态官方签约照姓名/UUID绑定留档；图片本身视觉通过，主 Agent 已实际见过旧 DOM，但当时未保存快照）。
- 53 个原文件哈希已复验零差异；5 张原图联系表已全部实际打开，5 张裁切预览均已实际查看；`cropPreviewReviewed=true`，`finalCircularRenderReviewed=false`。
- 新 Bradley Burrowes、Kadan Young、Travis Patterson 标准头像清晰完整。来源证据读 `portraits_a/villa-dom-evidence-20261009.json`，明确为来源组实际浏览器 DOM，本组独立读文件匹配 UUID，不冒称本组重新操作了浏览器。
- Alysson 已独立 GET 英超官方 653481 页面，精确 ID/name/Villa/头像 key 匹配。证据 `data/portraits-a-alysson-exact-pl.json`、`data/portrait-a-cross-source-pages/653481-pl.html.gz`。GAME82968 与 REAL653481 不合并业务身份。
- Alexei Rojas 已实际打开足协 PDF page59，确认中间绿色门将与 ALEXEI ROJAS / Arsenal / DOB28-09-2005 对应；旁边 Luis Mena/Jordan García 排除。
- Dominic Sadi 新完整原文件 hash `289e5e5e18a031d3266beba5494f77786853c29b64991de5075a317c507e80bf` 已通过；旧截发 derivative hash `c75cb484f1f19e7ce7be96b76ede317503923a56e3e6b1654f28db6a3cc087da` 只在历史 hold 中保留（`REAL_PL_PLAYER_550596-previous-clipped-interview.png`）。Alfie Pond hash `2528091866d1e6662d48c84b77c554ce021da7c9faa0e498dfe431634b598185` 仍截发 hold，可作已确认本人 AI 辅助参考，不能当完整摄影头像。
- Harry Howell 官方 Brighton 嵌入页面当前用 Leicester 球衣照，Name/DOB 与本人匹配；仅说明媒体当前来源，不能改 FC Brighton source grouping。

### B 组报告当前 64 条

- `data/portraits-b-cross-review.json`：62 verified + 2 临时 hold（REAL590040 Jimmy Sinclair、REAL687076 Lamin Sillah，仅来源 DOM 补存等待）；64 个原文件与报告 hash 复验零差异，全部原图实际查看，6 张裁切预览实际查看并纠正后 `cropPreviewReviewed=true`。
- `data/portraits-b-cross-review-frozen-43.json` 保存旧 43 条审查，旧 Bradley 模糊 Commons 照仍是历史 hold；新版标准照已通过，不能将旧 hash hold 自动迁移到新 hash。
- Ben Broggio577731、Rhys Oakley643000、Leon Routh664015、TJ Carroll618027 已读 `portraits_a/villa-b-dom-evidence-20261009.json` 实名/alt/profile/published UUID，已解除临时 hold。
- 暂停前已实际读取 `portraits_a/forest-dom-evidence-20261009.json` 最新新增 Jimmy Sinclair / Lamin Sillah 实名、profile、图片 UUID：与本组已查看图一致。**尚未改报告解除这 2 个 hold**，恢复时可直接读已有记录并更新，不必重新搜索。
- Yang Min-hyeok623095 已读 `portraits_b/623095-commons.json` API：明确本人、FCSeoul/Gangwon 2024-06-26、Explicit、CC BY-SA4.0。原图已实际查看，头发完整。
- Malik Olayiwola630668 官方签约照已实际查看，完整清晰；读 `audit/integrity-20261009/malik-official-dom.txt` 实名/年龄/命名 alt。该文件当时只有页面 DOM 文本，没有 UUID/src/srcset；主 Agent 已在消息中明确实际读取图片属性 `8c1f87d0-f136-11f0-8365-6311baa98692`。报告区分留存文本与主 Agent 属性亲见消息，已请求主 Agent追加属性证据。恢复时检查是否已追加，勿冒称原文件已包含属性。
- Gracey 原始 ready 错源页已纠正为官方 20240710 scholars induction，真实签约事件是20250114；B已同步。Asher 的对手 Arsenal 文案错已更正 Forest。
- 多人/动作图均已标主体与需排除人物，裁切建议 `[x,y,w,h]` 按 EXIF transpose 后坐标。Redmond 原图 EXIF6必须转置。裁切完成头发的外部补边不能补回源图已缺失头发。

## 暂停前最后已取得、尚未并入报告的 B67

已保存冻结清单 `data/portraits-b-review-input-67.json`、预核 `data/portraits-b-source-precheck-67.json` 和原图联系表 `data/portraits-b-cross-contact-new-67-1.jpg`，四张均已实际打开查看，hash 一致。已独立只读获取三页完整来源到 `data/portrait-b-cross-source-pages/`，索引 `data/portraits-b-cross-source-fetches-67.json`。

- 新 REAL574398 Franco Umeh-Chibueze：官方 Palace departure 页与 exact665343fb图片绑定已独立 GET 通过；4860×3220实际图中红蓝 Palace 主体在中间，黄衣左右是对手；脸部足够裁切完整头颈。尚未写手工 fraction/报告条目。
- **替换 REAL577722 Carter Pinnington**：新原图 `portraits_b/originals/p577722-d85b98922a.jpg`，1920×1080，官方 Liverpool West Brom离队文章（2026-06-18）exact named image 已独立 GET 通过；图中近景寸发男子，脸约500px，比旧小脸动作照清晰。新图已实际打开联系表，**尚未改旧 crop fraction/报告 hash**。
- 新 REAL610818 Finn Geragusyan：FastNews FFA采访训练照（1439×899），独立 GET 页面命名+exact `01finngeragusian.jpg` 已通过；原图已实际查看，顶端边距极小（约2px），恢复应打开全原图进一步确认是否完整，保留外部补边和侧身风险，不断言缺失发顶可恢复。
- 新 REAL678552 Malcom DaCosta：ElUniverso明确实名照片/生日/俱乐部，原图640×515已实际查看，黑帽 Bournemouth 主体在中间，右黄衣是对手。原生脸约55×80px，明显小且帽子遮发，应标 **摄影头像质量 hold / 需要更清晰源**，身份依据可保留作参考。主 Agent 正找更佳官方图；不要把大幅放大视为清晰摄影原图。

**重要：不要直接运行 `build-portraits-b-cross-review.py` 处理当前67清单，直到增加3新条目且更新 Carter 的 crop note/fraction。脚本读取 B 当前 live manifest，旧 Carter fraction 属于旧动作图，新图需要重写坐标再实际看新预览。**

## 恢复后的明确下一步

1. 尊重用户暂停，只有明确恢复后继续。先读本断点，不重复已完成全量审计。
2. 检查 A 给 George Hemmings 保存的官方旧签约照 DOM 证据是否已出现；验证 UUID c9f89cb0-f32f-11ee-8a4b-15e8b160c6e7 后解除 A 唯一临时 hold。如只得到新标准照不同 key，不能当旧签约照绑定证据。
3. 使用已有 Forest DOM 证据解除 B Jimmy/Lamin 临时 hold；把证据路径/hash/实际匹配条目保存在报告。
4. 并入 B67：新增 Franco/Finn/Malcom；替换 Carter 的原文件 hash、来源、坐标。预览实际打开后才置 cropPreviewReviewed。保存旧 Carter 版本用于追溯，不覆盖已审应用/共享台账。
5. 检查 Malik 属性证据是否追加；再比当前 A/B manifest 的新增或 hash 改变，逐原图实际看，再核来源与裁切。
6. 主 Agent统一集成与部署；本组不动共享媒体、生产代码、映射、DB。AI辅助生成仅由主 Agent集中执行，单列AI来源，不计真实摄影照片，不建立 REAL/GAME业务身份。最终圆形头像需集成后目视验收。

所有工具/报告在本组拥有的 `audit/integrity-20261009/data/**`；本次没有新增共享文件修改。重复审查 helpers：`prepare-portraits-a-cross-review.py`、`build-portraits-a-cross-review.py`、`fetch-portrait-a-cross-sources.py`；B对应 `prepare-portrait-b-cross-review.py`、`build-portraits-b-cross-review.py`、`fetch-portrait-b-cross-sources.py`。仅在实际查看后才使用 `--reviewed` 标记，不能用脚本标记代替目视核验。
