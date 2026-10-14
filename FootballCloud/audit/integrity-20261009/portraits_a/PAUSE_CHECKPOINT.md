# A 组暂停断点

2026-10-09，按用户“保存断点并暂停全部工作”停止。未启动新任务，没有修改共享映射、数据库、原始资源包或统一进度。恢复时从保存结果接续，不重置。

## 已保存结果

- 68 个独占稳定 ID：`tasks.json`。
- `results.json` 保留每人来源、原图路径、尺寸、SHA256、身份依据、检索记录与状态。
- `ready-manifest.json` 当前 57 条 `visually_verified_candidate`，均由 A 实际 view_image 看过原图/联系表。主 Agent 负责最终裁切、展示映射、部署及验收；候选数不等于最终验收数。
- 59 人有原图，9 人尚未找到照片；已有原图中 Alfie Pond、Alfie Brooks 两条暂未 ready。
- 新增真人原图联系表为 `contact-1.jpg` 至 `contact-4.jpg`；后续新增组均另逐张 view_image，审查方法记录 results。
- 最近 ready 新增：Bradley Burrowes 清晰 Villa 标准单人头像替换模糊 Commons；Kadan Young Villa 标准头像替换 Annecy 错配图；Alexei Rojas 哥伦比亚足协 PDF page59 中间实名头像；Lino Sousa Bristol Rovers 全图；Garang Kuol Sparta 主图（不用低头签约照）；Sadi Carlisle 原文件恢复完整头顶；Travis Villa 标准头像；Forest Bott/Willows/Whitehall/Cuiabano 官方完整单人图。

## 尚未完成

无图 9 人：Jenson Jones（232356）、Harrison Dudziak（499173）、Coby Ebere（504296）、Zain Silcott-Duberry（530121）、Martin Sherif（536241）、Callum Bates（547801）、Joe Knight（567121）、Callan McKenna（568791）、Jaydon Jones（571087）。均为 REAL:PL:PLAYER 命名空间。

- 主 Agent 已接手 Everton 三人 Coby/Martin/Callum 的官方动态页检索；恢复先协调、读取主结果，不重复切页。
- Jenson/Jaydon：Sunderland/UEFA 既有实名线索，尚缺可下载图；可浏览当前官方球队目录。
- Harrison：Arsenal 当前 `/academy/players/harrison-dudziak` 多次暂态重置，尚未取得 portrait；2025-12 Braintree 租借及 Bundesliga 实名 DOB2006-01-09 为后续线索。
- Zain：Rochdale 当前官网403，Sheffield Wednesday 2026-02 签约为下一条官方源。
- Joe：Sutton 官方 `https://www.suttonunited.net/official-knight-joins-on-loan/` SSL EOF，Stevenage 官方同条租借新闻可继续。
- Callan：Queens Park 旧签约页当前返回缺姓名壳，下一路径 Bournemouth/足协/实名 Sky 资料。
- Alfie Brooks（491460）：Telford 双人图右侧绿 keeper 是候选，需独立复核 Wolves→Telford 身份链和脸部原生清晰度；不能只凭姓名认定，仍未 ready。
- Pond（517179）：原图1000×667少量顶部头发出框，仍 `requires_better_original`。Chesterfield 官方新签约公告已确认，但旧 assetcdn 原图503/10054未成功。主 Agent 新获用户授权可基于已证实本人参考图仅AI补全头顶，须标AI辅助；是否已生成由主结果核对，A未调用生成。

Pond 已交主 Agent 的 exact 参考原图：`D:\云服务工程项目\FootballCloud\audit\integrity-20261009\portraits_a\originals\REAL_PL_PLAYER_517179.jpg`。实名报道 `https://crewe.nub.news/news/local-sport/crewe-complete-first-2026-signing-as-another-defender-departs-284058`，lead `https://nub.news/api/image/719883/article.jpeg`，caption明确 Alfie Pond21岁中卫 Wolves→Crewe，credit Crewe Alex。原图本人穿蓝色 Millwall 队服指镜头，A及主均已看过。

## 动态来源证据

- `villa-dom-evidence-20261009.json`：Brad Burrowes、Kadan Young、Travis Patterson 实际浏览器姓名/alt/src/profile/租借关系。
- `villa-b-dom-evidence-20261009.json`：B 四条 Leon Routh/TJ Carroll/Ben Broggio/Rhys Oakley 实际实名 DOM；已通知 C。Ben 在 Loaned Out区，无可见资料链接，不猜路径。
- `forest-dom-evidence-20261009.json`：A Bott/Willows/Whitehall/Cuiabano，以及 B Jimmy Sinclair/Lamin Sillah 的实际 DOM 图源；已通知 B。Forest academy 2400x2400变体404，但浏览器准确发布2400x1350 URL成功下载1350平方，必须优先准确发布URL。
- B 已复制 Bradley 清晰 A 原图并保留旧 Commons，Tom 同源缓存 `../portraits_b/596054-club.html` 可供交叉来源审核。
- Alexei PDF原件 `pages/fcf-u20-media-original.pdf`，完整第59页 `fcf-rojas-page-59.png`，嵌入原图 xref691 与稳定系统 ID 原图都保存。足协明确 Arsenal、DOB28/09/2005、Basildon、184cm；A与C均实际核对页59中间绿衣keeper为Alexei。
- Harry Howell 当前官网播放器球队与 FC 快照队可能不同，官网姓名+DOB2008-04-20身份核对后，当前俱乐部与 FC 快照必须独立，不回填业务队伍。

### 暂停前最后已实际取得的 Hemmings 证据（尚未补入旧 JSON）

CUA 已重新打开 `https://www.avfc.co.uk/news/2024/april/05/hemmings-signs-pro-contract/`，只读 DOM 成功返回：

标题 `HEMMINGS SIGNS PRO CONTRACT`，日期 `5 APRIL 24`，作者 Aston Villa Football Club。正文明确 George Hemmings 签首份职业合同，January加入学院，来自 Nottingham Forest，U18 midfielder。主图 alt 为 `Hemmings signs pro contract`，实际 src 为 `https://images.gc.avfcservices.co.uk/fit-in/3200x3200/c9f89cb0-f32f-11ee-8a4b-15e8b160c6e7.webp`。该 UUID 与已保存 GAME:FC26:PLAYER:82350 原图完全相同。另 inline图src `https://images.gc.avfcservices.co.uk/fit-in/1440x1440/6c98d840-f330-11ee-8a4b-15e8b160c6e7.jpg`，尚未下载。

C 可使用本断点中的这条最新实际 DOM 绑定复核 Hemmings；该取得动作在用户暂停消息前已完成。Alysson C已直接取得官方PL653481 exact姓名/Villa/photo653481绑定，不需重搜。

## 工具与浏览器状态

- Python3.13、requests、Pillow、PyMuPDF可用；pypdf未装，不需安装。普通启动警告不影响结果。Network受限，公开官网读取/下载需沿用 approved `require_escalated`。
- 没有仍运行的 shell session；最后 Forest 下载和 ready9 写入都结束，57 ready已落盘。
- CUA browser ID `2`（A 自己的会话）；tab1旧Rewards连接失败页、tab2停在上述Hemmings公告、tab3停在 `https://www.nottinghamforest.co.uk/teams/b-team/zyan-blake`（main暂空，未拿到照片）。主的其它浏览器会话独立。
- 当前 REPL bindings：`browserA`、`teamTab`（tab2）、`forestTab`（tab3）；恢复可能清理，不凭旧绑定假定页面仍存在，按文档读取状态。浏览器默认后台；不少页面首次goto/AX超时但实际导航成功，下一次单项 DOM读取常能成功。不要组合太多读取导致60s超时丢输出。
- Zyan为 B 剩余检索：官方BTEAM名卡及 /teams/b-team/zyan-blake 链接已看到，图src仍lazy空；后续回BTEAM可让该卡加载，或旧合同公告取实名原图。A负责发源URL给B，不写B文件。

## 恢复下一步

先向主/C通知本断点里的最新Hemmings绑定，再与主协调 Everton3/Pond状态。A继续9缺口、AlfieBrooks独立身份复核，Pond真实原图优先。B仍需Zyan、Villa Mohamed Koné等时只同步公开源；B已自己查ASEC/Annecy，不重复。全部68处理完再交叉复核B候选。

只用 A-owned scripts/audit路径；所有下载保持原始字节，替换前保留旧原件。不要重跑旧 `portraits_a_review_20261009.py` / `ready2` 等会覆盖当前审核状态的旧脚本。新脚本每次读取保存results，应串行运行所有写同一个results/ready的脚本，不能并发保存。当前最新保存脚本为 `portraits_a_ready9_20261009.py`，不要无条件重跑整个检索入口覆盖已找到结果。

本任务暂停，等待用户明确恢复；不继续新搜索、下载、修改、验证或派生任务。
