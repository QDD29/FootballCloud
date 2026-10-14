# 最终独立数据与来源互审（2026-10-09）

本报告由 C 数据核对组完成；业务接口刷新于 2026-10-09T06:14:54.585029+00:00，门户随后仅调整 Dixon 裁切与缓存。主组确认最终门户备份为 `.runtime/backups/20261009-142129-portal`，业务数据未变，因此未重复无变化接口测试。

## 全量数据刷新

执行：`python tools/audit_integrity_20261009.py --refresh --catalog-audit --game-audit --applied-manifest audit/integrity-20261009/same-day-repair-applied.json`。退出码 0，断言 1,817,712 项，`totalIssues=0`、`apiErrors=[]`、`sameDefinitionApiComparisonFailures=0`。详见 `final-deployment-full-refresh-summary.json` 和当前 `summary.json`。

- 884 现实球员、20 球队、380 唯一比赛；比赛详情与球员详情双入口的 29,747 逐场源行、760 球队侧源行及 665 PL 赛季源行全量一致。380 组主客有序配对各一次；积分榜按比赛独立复算通过。
- 319 条经审归属修复（313 官方日期窗口确认、6 零分钟过期观察不适用）已纳入期望值；3,509 项原值与指标守卫通过；修复后的 380 场球队侧进球守恒均通过，待归属行 0。源包仍保留原始 303 条异常作为问题证据，不能把 summary 中源基线异常计数误认为现数据库未修。
- 551 组正分钟球员/球队 MATCH_APPEARANCE 与当前 API 精确一致；原始 1,506 源关系保持。20 队 SEASON_ROSTER 去重集合覆盖 884 人，包含此前遗漏的 FPL-only 名单；14 人多队经历新增 15 组历史球队证据。
- 9 类全局榜单、20 队进球榜、逐场到赛季汇总通过；PL 与 FPL 定义差异继续分别表达，未当作同口径错误。
- FC 546 人 × 149 源字段 = 81,354 属性单元原值一致；187 比较请求覆盖全体 546 人，GAME/REAL 业务身份隔离保持。34 字段已有核定解释，115 字段原编码保留；未猜测未知 FC 位置编码。现实位置中文覆盖 884/884。

## 图片来源与独立互审

`portraits-a-cross-review.json` 66/66、`portraits-b-cross-review.json` 68/68 当前真实照片记录通过：逐张原图或原图联系表实际打开，逐原文件 hash 绑定对应人物与来源；本轮增量完整原图逐张打开。当前全部建议裁切联系表已看，最后 Sherif/Joe/Callan/Malcom/Zyan/Murray/Finn/Laffey 及 Dixon 宽发裁切均留有具体观察与建议。

当前 `final-media-ledger-cross-review.json` 对主组最终 136 条台账作只读交叉检查：134 摄影照片显示记录 + 2 AI 衍生显示记录。原图与展示副本 hash、裁切尺寸/边界、源图审批 hash、命名空间以及审核对象集合全部通过，错误 0。台账 SHA256：`08b636d0a3c122330a636ec903ada988cbb01ef2738d4cdfe6d8cc63e6b58668`。

`generated-review.json` 对 Pond 和 Brooks 分别审阅真实参考、生成结果及展示副本。参考身份已确认；生成相似性仅为人工视觉判断，头发与高清细节为 AI 衍生，不宣称真实摄影或生物识别验证。摄影计数为 0、AI 计数为 2；源码 `AI_DERIVED` 的 alt/title 明示已核。Brooks 明确使用官方双人图右侧绿色门将，未误用左侧 Freddie Cook。

旧 Laffey 细飞发出框、旧 Murray/Finn/Malcom 低质照片和旧模糊 Bradley 均仅保留历史审查证据，当前已替换；旧 Sadi 裁发衍生图也已被完整原图替代。Pond 旧裁发摄影仅作已确认身份参考，不作为新增真实头像通过。

本组仅检查本地矩形裁切及来源，不声称独立操作浏览器或复核最终圆形 CSS 渲染。主组另报告最终 913 资产 HTTP/解码/hash/crop 失败 0、REAL/GAME 缺头像 0、浏览器实际页面检查通过；A/B 负责 20 队联系表目视，本报告未把其他组检查冒充本组执行。

所有新增/修改仅在 `audit/integrity-20261009/data/**` 及此前归属本组的审计工具；原始包、数据库、共享媒体与生产源码未由本组修改。
