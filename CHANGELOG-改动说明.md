# FootballCloud 改动说明（初版 → 当前版本）

> 对比基线：`b787db5`（更新团队分工，钱雨童 QDD29 最后提交，2026-11-21）
> 当前版本：`6024e8a`（wispGold 最新提交，2026-12-01）
> 改动范围：49 个文件，+5044 行 / -2937 行

## 一、总体方向

把界面从「游戏化」改造成「球探与教练组的工作台」，并新增战术适配能力。核心是三条主线：

1. **视觉去游戏化** —— 紫色主色换成深靛蓝、去掉玻璃拟态和装饰元素
2. **文案术语专业化** —— 游戏用词改成教练/经理用语
3. **功能补强** —— 新增体系适配页、阵容结构视图、登录闸门，并优化交易/比赛/球员卡片细节

---

## 二、详细改动清单（按提交时间）

### 1. 界面去游戏化改造与交易台体验优化（`10a92e0`，11-29）

**配色改造（P0）**
- 主色从紫色 `#7041bd` 换成深靛蓝 `#1d4d7c`
- 浅色背景 `#f5f5f8→#f4f5f7`，文字 `#252331→#1b1f24`，深色模式同步调整
- 手法：写脚本按 HSL 扫描，把色相 248–308°（紫）统一转到 210°（靛蓝），保留原明度/饱和度
- 涉及 `design-system.css`、`glass.css`、`real-glass.css`、`game-glass.css`、`material-prototype.css` 等十几个样式文件

**登录闸门（新增）**
- 新增 `auth-gate.js` / `auth-gate.css`
- 首屏 `<dialog>` 弹窗，支持注册 / 登录 / 「先浏览公开数据」/ 右上角 ✕ 关闭
- 会话内 skip 记录在 `sessionStorage`，登录后自动关闭

**阵容结构视图（新增）**
- 模拟市场新增「阵容结构」入口
- 五指标卡（阵容人数 / 平均年龄 / 平均能力 / 薪资总额 / 身价总额）+ 位置深度表 + 年龄结构条 + 合同表 + 结论建议
- 新增 `squad-structure.css`
- 后端 `TradeRosterServiceBean` roster 接口补字段：position / age / contractEndAt / contractYears / annualSalary / simulatedValue 等

**交易台体验**
- 移除「交易 Agent」入口（前端删除 `agent.js`/`agent.css` 引用，后端 `/agent` 接口保留）
- 修复条款空行 bug（空类型条款不再误报「转售分成须大于 0」）
- 新增四步引导步骤条（选球员 → 定对象 → 填条件 → 保存草稿）+ 字段帮助文案

### 2. 导航按「看判做」重组 + 术语统一（`a41f382`，11-29）

- 首页从「游戏主菜单」改为「工作台」，导航重组为「看 / 判 / 做」逻辑
- 术语替换：
  - 「模拟市场」→「转会与合同」
  - 「存档」→「阵容方案」
  - 「收藏」→「考察名单」
  - 「我的空间」→「我的工作台」
  - 「总评 / 潜力」→「综合评分 / 成长空间」
- 首页标题改为「工作台」，分「分析判断」等栏目

### 3. 工作台三栏对齐 + 细节优化（`82f8b98` / `0456116`，11-29）

- 去掉导航和工作台的解释性小字
- 阵容合同表球员可点开资料
- 交易页去掉逐页串行预载（性能优化）
- 工作台三栏改为内容高度并对齐页头

### 4. 新增体系适配页（`dbd08e4`，11-29）

- 新增 `tactics.js` / `tactics.css` / `tactics-model.js`（约 800 行新代码）
- 功能：把阵容属性与英超逐场表现折算成各阵型（4-2-3-1 / 4-1-4-1 / 4-1-3-2）的适格度
- 支持按阵容方案 / 模拟场景 / 代表球队评估

### 5. 球员卡 + 比赛记录优化（`854cc50` / `316dfd8`，11-29）

- 球员卡补队内同位置对照，禁用按钮时说明阻塞原因
- 比赛球员记录改为两队分栏、队内分首发与替补，去掉跨队分页

### 6. 战术页球场底纹 + 位置卡头像（`b67f682` / `6024e8a`，12-01）

- 战术页首发位置图改为真实球场底纹，补场地标线与草皮条纹
- 首发位置卡补球员头像，缺图时退回姓名首字母

---

## 三、文件改动总览

### 新增文件（9 个）
| 文件 | 用途 |
|---|---|
| `auth-gate.js` / `auth-gate.css` | 登录闸门 |
| `squad-structure.css` | 阵容结构视图样式 |
| `tactics.js` / `tactics.css` / `tactics-model.js` | 体系适配页 |
| `tools/test_match_players_layout.cjs` | 比赛球员布局回归测试 |
| `tools/test_player_compare.cjs` | 球员对照回归测试 |
| `tools/test_tactics_model.cjs` | 战术模型回归测试 |

### 主要修改文件
- **前端核心**：`index.html`（导航/术语/资源版本号）、`simulation.js`（+3499 行，交易与阵容结构）
- **样式**：`game-glass.css`、`material-prototype.css`、`injury.css`、`design-system.css`、`real-polish.css`、`glass.css`、`real-glass.css` 等大面积配色与布局调整
- **交互**：`real.js`、`injury.js`、`personal.js`、`player-profiles.js`、`trade-desk.js`、`app.js`
- **后端**：`TradeRosterServiceBean.java`（roster 接口补阵容字段，只读，无写入）

---

## 四、验证情况

- 前端回归测试：`tools/` 下的 Node 测试脚本（`test_market_workspace.cjs`、`test_trade_extras_ui.cjs`、`test_tactics_model.cjs` 等）
- 本轮新增 3 个回归测试文件，覆盖比赛布局、球员对照、战术模型
- 部署验证：Tomcat 9（8088）→ WildFly 10（8080）→ MySQL（3307），门户 `/football-portal/` 返回 200

---

## 五、已知遗留（未做）

- 首页插图 `assets/artwork/football-cloud-welcome.png` 仍含紫色球场，与深靛蓝配色不搭，需重新出图
- 球队页 4 列大卡片仍偏「卡牌图鉴」风格
- 球员/球队详情页的「卡面」式展示尚未完全改为「档案」式
