# B 组暂停断点

日期：2026-10-09。按主 Agent 转达的用户要求，停止所有新搜索、下载、修改及验证；本文件仅保存断点。没有仍在运行的下载命令。

当前 `ready-manifest.json` 为 **67 / 68**，`results.json` 保留全部 68 个稳定 REAL ID。仅 Zyan Blake（PL 591894）尚未 ready；A 组正在处理 Forest 目录 lazy image，但已通知全局暂停，恢复后再续。B 未修改共享映射、数据库、部署或统一进度。

## 最新清晰替换（已逐张实际 view_image）

- **Carter Pinnington 577722**：最新 Liverpool 官方 West Brom 转会公告单人近脸，`originals/p577722-d85b98922a.jpg`，1920×1080，完整寸发/颈/充分上边距，脸约 500px。已更新 results 和 ready，旧比赛远景保存在 superseded_candidates。来源 https://www.liverpoolfc.com/news/carter-pinnington-joins-west-bromwich-albion 。主 Agent 已收到替换通知，需要重新裁切旧接入图。
- **Antonio / Antoñito Cordero 640108**：刚采用 Cadiz 官方个人赛季回顾访谈单人正面微侧脸照，`originals/p640108-7ef7078273.jpg`，1200×800，浅色无袖训练衣、站草坪、完整蓬松棕发，脸颈清楚。已更新 results 和 ready，旧 NUFC 背号图保存在 superseded_candidates。来源 https://www.cadizcf.com/noticias/antonito-cordero-el-apoyo-de-la-aficion-ha-sido-muy-importante-para-mi 。此替换刚完成，暂停发生在向主 Agent 单独发通知之前，恢复后请主 Agent / C 重新裁切审核。另一候选 `p640108-1aa81d7377.jpg` 是官方欢迎海报，头顶裁断，未采用。
- Franco Umeh 574398：`originals/p574398-6839c9fe95.jpg`，4860×3220，中央 Palace 红蓝衣带球，避开左右 Southampton 黄色对手，全头清楚。来源官方离队公告 https://www.cpfc.co.uk/news/announcement/franco-umeh-departs-palace-for-portsmouth/ 。已 ready。
- Malik Olayiwola 630668：`p630668-4b52908110.webp`，3200×2133，Everton 蓝衣、右侧单人，父 Agent 浏览器 DOM 来源 `../malik-official-dom.txt`。已 ready。
- Jimmy Sinclair 590040：`p590040-4782c177b6.webp`，1350 方；Lamin Sillah 687076：`p687076-6acd857baa.webp`，2400 方。Forest 实名动态证据已由 A 保存至 `../portraits_a/forest-dom-evidence-20261009.json`；C 已收到路径。已 ready。
- Yang Min-hyeok 623095：`p623095-077e49988e.jpg`，1600×2000，中央白色 Gangwon 球衣，全头。Commons 元数据 `623095-commons.json`，作者 Explicit，CC BY-SA 4.0，许可与文件页已在 ready，C 已核。已 ready。
- Charlie Stevens 658013：1853×2328 Poole 官方个人资料照片，前景右/中红白衣，避开左蓝衣对手。TJ Carroll 618027：1350 方 Villa 清晰标准头像，已清除旧 Commons 许可。Saheed Olagunju 601956：Chelsea 3618×2412 原图前景蓝衣。Murray Campbell 589117：NPL 实名 Chorley 黑白球衣972×546单人。四张此前逐张查看并 ready。

## 恢复后必核事项

1. Zyan Blake 591894：A 已见 Forest B TEAM 名字及 `/teams/b-team/zyan-blake`，lazy 图片 src 空，需恢复浏览器目录加载或官方合同公告原图。不要猜 CDN key。
2. Finn Geragusyan 610818：当前 ready 为 `p610818-a7281aebed.jpg` 1439×899，FastNews 明确本人 FFA NextGoal 采访，中央/右 Armenia 黑色训练衣、脸颈清楚，发顶轮廓极靠上沿约2px。父 Agent 最终裁切需确认完整性；继续优先更佳真实照。另 `p610818-34daa450d4.webp` 是名单/球衣徽章图，已明确拒绝；`p610818-eaf8dad4e4.webp` 是 Sunderland 大头本人，头顶源框裁断，已 held，不替换当前图。生日存在27/28Oct2007资料冲突，未凭猜测填补。
3. Malcom Dacosta 678552：当前 ready `p678552-f304f24890.jpg`，640×515，El Universo 明确姓名/球队照片，中央红黑 Bournemouth、黑头带/辫子完整，脸约55×80px，真实可辨但清晰度有限。父 Agent 已获更佳官方公开客户端页 https://www.afcb.co.uk/news/2025/april/24/malcom-pens-first-pro-contract/ ，可恢复浏览器实名取图；此前私有 next 服务401已停止，勿再请求。用户授权最终缺合适真人头像时父 Agent集中 imagegen，本照可作确认本人参考，但 B尚未生成任何AI图。
4. Cordero 最新正面照需父 Agent/C 接收；Carter、Franco 旧裁切需换图。
5. 5页 B contact-1..5 已实际查看，记录 `contact-review-final.json`；该联系表生成时间在最新 Carter/Cordero 替换之前。新两张原图已分别逐张看过，但恢复后需再生成更新联系表及相应 sha记录，不得把旧联系表冒充新快照。
6. 检查 Commons 署名页保留作者/许可/源链接；Redmond EXIF需转置后裁切。Josh Gracey来源正确为 Wolves `20240710-202425-wolves-academy-scholars-inducted`，该图紧接Josh姓名段；20250114firstpro为不同图片，不能混用。

## A 组交叉审查断点

已冻结当前 A ready 57 条至 `cross-a/frozen-manifest.json`，原图全数实际解码/哈希，**57/57 sha吻合**。B独占 `cross-a/index.json`、`cross-a/contact-1..5.jpg` 已生成；5页均实际 view_image，看见全是真实人物，没有明显跨人物借图或logo占位。Rowswell和Oriola REAL/GAME同人照片重复是已声明展示复用，不合并业务身份。

尚未形成最终全57逐源结论，不把联系表视觉检查等同全来源复核。独立浏览已确认 Schalke Darko回租/Burnley历史、Wolves Temple签约、Sparta Garang签约Newcastle历史、Brentford Ollie Shield实名、Cambridge Isaac Heath Everton转会、Carlisle Dominic Sadi Bournemouth采访；其他依照A已保存证据继续逐条源/图绑定核对。需重点终裁低脸像素 Ronnie Hollingshead、Kaden Braithwaite、Stephen Mfuni、Josh Nichols；Darko多人中央人物构图及 A新增加条目需独立补审。未修改 A 文件。

## 可直接接续的 B 脚本

- `tools/portraits_b_20261009.py`：主 discovery/sheets；勿运行 init、PL批量请求或review1（会重置/污染已保存结论）。download已重置替换图旧license和visual_review，superseded原数据保留。
- `tools/portraits_b_ready_20261009.py`：当前67已实际手动原图notes，Carter/Cordero已新构图。
- `tools/portraits_b_wave14_20261009.py`：本轮实名直接图、Yang cachedmetadata、Malcom、Franco/Finn、Carter新图、Cadiz Cordero；多数命令已完成，恢复避免重复下载/盲目尺寸重试。
- 早期 wave5..wave9 可查历史来源，均不重置 results/specs。全部写B独占路径。

暂停后不再进行任何任务动作，等待用户明确恢复。
