# 原图、页面实现与复核映射

更新于2026-09-25。此表把游戏参考图、平台页面和实现文件分开记录。逐张原图的包内路径、SHA-256、预览副本及 `VIEWED` / `CONVERTED_NOT_VIEWED` 状态见[本地参考图清单](../../FootballCloud/audit/references/fc界面/UI_REFERENCE_MAP.md)。原图包共有66张JXR；转换清单登记并在磁盘核实了44张2560×1440 PNG，其余22张没有全尺寸PNG，其中个别图以 `review/*.jpg` 查看副本打开。PNG/JPEG存在不表示已看，未实际查看的图仍标为未查看。

实现功能、接口和仍待浏览器复核项以[页面实现与验证范围](../../FootballCloud/docs/UI_IMPLEMENTATION.md)为准。浏览器观察另列在本文末尾；没有可引用的截图文件路径时，不将口头观察伪装成截图证据。

| 页面 | 已查看的参考 | 实现路径 | 对应关系与差异 |
|---|---|---|---|
| UI01 首页 / 全局入口 | 原图#1 `review/01.jpg`：赛程、待办和新闻卡区域 | `FootballCloud/football-portal/src/main/webapp/index.html`、`assets/app.js`、`assets/app.css`、`assets/real.js` | 参考其信息分区；产品首页展示当前已发布REAL信息，不能伪造原图新闻或未提供数据。 |
| UI02 赛事、赛程与排名 | 原图#25 `review/08.jpg`：赛事轮次和赛程；原图#29：德甲积分表；原图#32 `review/epl-standings-final.jpg`：英超积分表（实现后补充复核） | `index.html`、`assets/real.js`、`assets/app.css` | 英超参考表列有位置、球队、赛、胜平负、进失球、净胜球、积分和下一轮。页面数据覆盖由当前发布资料决定；样图不是当前发布数据的验收证明。 |
| UI03 球队与名单 | 原图#5 `review/02.jpg`：游戏球队首发/替补和球员面板；原图#15 `review/33.jpg`：球员属性页 | `index.html`、`assets/real.js`、`assets/app.js`、`assets/app.css` | 游戏名单图只作布局参考。REAL球队、球员、名单及其来源身份必须来自REAL发布数据，不能把GAME队伍归属当作现实归属。 |
| UI04 REAL球员资料 / 逐场表现 | 原图#58 `previews/fc界面/18_球员比赛概况页面_01_尼科威廉姆斯_总览.png` | `index.html`、`assets/real.js`、`assets/app.css` | 图中是游戏球员比赛概况；只参考名单、热区与统计并排组织，不把GAME评分当作现实数据。其余球员比赛分项图为已转换但未查看。 |
| UI05 FC目录与筛选 | 没有专门的FC目录图；组合参考原图#15球员属性页和原图#22 `review/03.jpg`筛选卡 | `index.html`、`assets/app.js`、`assets/app.css` | 筛选卡来自游戏转会市场，不代表实际目录字段；只呈现接口/字典确认的筛选。原图#22是本地已看图，不是浏览器截图。 |
| UI06 FC能力详情 | 原图#15 `review/33.jpg`、#17 `review/35.jpg`、#18 `review/36.jpg` | `index.html`、`assets/app.js`、`assets/app.css` | 玩家属性卡与发展计划页的分组示例；产品值、解释状态及来源由GAME快照和字典提供，缺失或待解释数值不补零。上述JPEG是查看副本，无全尺寸PNG。 |
| UI07 FC能力比较 | 没有专用比较截图；参考UI06属性组与直接字段 | `index.html`、`assets/app.js`、`assets/app.css` | 比较是平台扩展，按同一快照最多三人逐属性并排；无综合评分。雷达只绘制已批准且有值的直接属性，不将缺项画为0。 |
| UI08 日历 | 原图#34 `previews/fc界面/10_日程表页面_01_10月26日月历.png` | `index.html`、`assets/real.js`、`assets/app.css` | 图示游戏赛季日历；平台日历显示REAL发布比赛，空日期不生成比赛，赛季范围由数据决定。 |
| UI09 比赛中心 / 比赛统计 | 原图#52 `review/match-overview-final.jpg`：比赛总览（实现后补充复核）；原图#25赛程行 | `index.html`、`assets/real.js`、`assets/app.css` | 总览参考图将主客比分置于上方，中间并列比较控球、射门、xG、传球、抢断等数值，边侧圆环表达成功率。平台只显示REAL发布数据中有来源的指标；缺失项不补造。 |
| UI10 积分榜与数据榜单 | 原图#32 `review/epl-standings-final.jpg`：英超排名（实现后补充复核）；原图#29德甲排名；原图#40 `previews/fc界面/13_球员数据页面_01_欧冠最佳射手.png` | `index.html`、`assets/real.js`、`assets/app.css` | 参考表格列包括位置、球队、赛、胜平负、进失球、净胜球、积分和下一轮；欧冠射手榜是独立赛事口径。平台依接口的赛事范围和统计口径显示，不把示例赛事混为英超。 |
| UI11 收藏 | 没有对应游戏截图；平台自有功能 | `index.html`、`assets/personal.js`、`assets/app.js`、`assets/app.css` | 收藏是账号私有CRUD；按保存的来源类型和版本返回REAL/GAME详情，不复用游戏转会收藏语义。 |
| UI12 阵容方案 | 原图#5 `review/02.jpg`：游戏首发球场与替补/属性面板 | `index.html`、`assets/personal.js`、`assets/app.css` | 平台是用户保存的REAL/GAME/SIMULATION方案，不声称真实首发；11个首发槽、14个可选替补，恢复已保存阵型与版本。 |
| UI13 市场候选 | 原图#22 `review/03.jpg`：球员搜索和筛选；原图#20 `review/shortlist-final.jpg`：左侧候选名单、右侧所选球员属性与游戏财务（实现后补充复核） | `index.html`、`assets/simulation.js`、`assets/app.css` | 参考图属于游戏候选与财务展示；平台筛选和详情只使用当前场景真实候选、获准GAME属性及服务端提供的信息，不推断球探分、现实合同或跨联赛覆盖。 |
| UI14 报价 | 原图#21 `review/04.jpg`：我的报价列表和详情 | `index.html`、`assets/simulation.js`、`assets/app.css` | 原图是游戏报价表；平台展示模拟场景的草稿、审批、接受/拒绝和成交动作，状态由后端允许操作决定，需确认的交易保留确认。 |
| UI15 转会历史 | 原图#23 `review/05.jpg`：所有俱乐部的历史列表；原图#24我的俱乐部历史未查看 | `index.html`、`assets/simulation.js`、`assets/app.css` | 仅呈现场景模拟交易与租借/回归历史，不与现实赛季转会混成一类。 |
| UI16 数据管理 | 无游戏参考图；平台自建 | `index.html`、`assets/admin.js`、`assets/app.css` | 导入、审查、发布及版本流程按管理权限与真实批次状态呈现。已有HTTP资源/队列检查，浏览器视觉复核不由该HTTP证据替代。 |
| UI17 账号与授权 | 无游戏参考图；平台自建 | `index.html`、`assets/personal.js`、`assets/admin.js`、`assets/app.js`、`assets/app.css` | 登录、工作空间成员、俱乐部经理授权与管理账号取平台身份接口；不照搬游戏编辑器身份资料页。 |

## 浏览器复核记录

以下分为原图补充复核和浏览器页面观察，两类证据不可互换。本次负责人/Astra在实现后于2026-09-25实际打开了三张原图副本：

- `review/match-overview-final.jpg`（原图#52比赛总览）、`review/epl-standings-final.jpg`（原图#32英超积分表）、`review/shortlist-final.jpg`（原图#20游戏候选名单）。详细观察与VIEWED状态已回填本地原图清单；这是实现后补充复核，不代表设计前已查看。

以下浏览器项为主负责人此前明确报告的已实际查看范围；本任务未重新运行浏览器，也未收到对应浏览器截图文件，因此此处只记录报告范围，不声称独立复现：

- REAL比赛统计与Salah球员详情。
- FC Kepa属性页与三人比较。
- 个人阵容11名首发的保存与重开流程。
- SIM报价和历史页面。

《[页面实现与验证范围](../../FootballCloud/docs/UI_IMPLEMENTATION.md)》进一步记录了负责人执行的其他交互与待复核点。原图查看状态、HTTP检查、浏览器页面观察是三类证据；不能相互代替。
