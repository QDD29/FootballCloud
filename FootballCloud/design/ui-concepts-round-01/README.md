# 足球云 · 第一轮 UI Concepts

共 4 个方向 × 3 个页面 = 12 张 image 生图设计稿。此轮仅做视觉探索，未修改前端实现。内置 image generation 模式，工具未暴露模型选择参数。

用户最新偏好：先看美感与创意，不在设计探索阶段过度抠数据小字。以下图片不是实时页面或功能验收截图；生成的队徽、人物、少量辅助文字为设计示意，落地时替换为真实资源。

## 四个方向

### Concept 01 — Apple Sports

![home](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-01/home.png)

![match](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-01/match.png)

![team](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-01/team.png)

### Concept 02 — VisionOS Glass

![home](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-02/home.png)

![match](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-02/match.png)

![team](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-02/team.png)

### Concept 03 — Apple TV Dark

![home](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-03/home.png)

![match](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-03/match.png)

![team](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-03/team.png)

### Concept 04 — Editorial Football

![home](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-04/home.png)

![match](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-04/match.png)

![team](D:/云服务工程项目/FootballCloud/design/ui-concepts-round-01/concept-04/team.png)

## 现状的八个主要问题

1. 238px 常驻侧栏占据横向空间，产品气质接近后台。
2. 首页复用比赛列表，缺少赛季内容的视觉焦点。
3. 大型筛选表单抢占首屏，比分和球队信息被推到下方。
4. 内容区、模块、字段多层卡片与边框重复包裹。
5. 正文大量使用 9–12px，小字号削弱可读性与层级。
6. 来源路径、UUID、AVAILABLE 等技术信息进入主要阅读路径。
7. 比赛、球队、球员详情共用字段块，缺少各自明确的视觉主角。
8. 青蓝渐变、字符图标和弱化的足球资产未建立统一英超视觉语言。

## 设计系统方向（本轮未写入代码）

- 主色 #37003C；强调 #00FF85，集中用于选中状态和少量关键动作。浅色背景暖白 #F7F7F2；深色背景炭黑 #19181C；文字白或深紫。俱乐部徽标是内容资产，可保留自身色彩。
- 字体采用 SF Pro / Inter 风格的无衬线；中文使用匹配的现代无衬线。常规正文 16px，辅助文字 13–14px，标题 56–88px，比分 120–160px。04 可采用更窄的大号展示字。
- 8px 间距体系；桌面内容宽度约 1280–1440px，上限 1600px；主模块间距 40–64px。
- 导航采用悬浮胶囊；焦点卡片圆角 20–28px。其余内容尽量直接排在背景上，以留白和细线分组。
- 玻璃用于导航、筛选及重点内容：半透明填充、背景轻模糊、单层柔影、细高光。02 材质更明显；04 更偏平面排版。
- 线性图标；数值对比和圆环优先，避免把全部数据变成进度条。关键数字可考虑轻量过渡，卡片 hover 仅微动，减少动态偏好时关闭装饰动效。
- 当前交付全为桌面设计图。平板未来重排为两列、手机未来折叠导航并改为单列；本轮未生成移动稿或进行响应式实现与验收。

## 功能与信息架构保留

现有 hash 入口为 #home、#competitions、#teams、#players、#game、#schedule、#leaderboards、#workspace、#market、#admin、#users。首页重组已有比赛、积分和球队数据；比赛入口整合赛事/赛季/阶段、列表/月历、日期/球队/轮次筛选；数据入口保留积分与分口径指标榜。

球队/现实球员详情保留收藏、赛季关联和来源。FC 保留快照、分组直接属性、雷达、2–3 人比较和匹配状态。我的空间保留登录、收藏、REAL/GAME/SIMULATION 阵容编辑。模拟市场保留场景、授权球队、候选、报价、审核、成交、历史、模拟时钟。管理和账号入口放入按角色显示的用户菜单。12 张图聚焦首页、比赛详情、球队详情，并非所有业务状态的完整设计规范。

## 本轮依据

读取了当前 index.html、app.css 的关键布局规则、app.js 导航和 real.js 数据/详情逻辑；Sol 对前端模块与真实 API 进行了只读审计。浏览器实际查看首页/赛程、Liverpool–Bournemouth 比赛详情、积分榜、球队目录与 Arsenal 详情、Bukayo Saka 现实详情、FC 目录与 James Milner 属性图，以及指标榜筛选。查看了本地 FC 原图的首页、比赛总览、球队阵容、积分榜与球员属性副本。

页面使用本地 2025/26 资料：Liverpool 4:2 Bournemouth；控球 61.2/38.8、射门 19/10、射正 10/3、球队 xG 2.21/1.70、传球 489/299。Arsenal 38 场、26 胜7平5负、71进球27失球、85分、净胜44。游戏和模拟数据不混入现实榜单。没有把未提供的事件分钟、射门坐标或首发阵型设计成已有数据。

所有 12 张最终图已实际查看。Concept 04 首页初稿发生渲染异常，已重新生成；Concept 02 首页已做一次时间文字校正。细小队徽/文字/图片细节仍为概念示意，不做像素级验收。

推荐：02 的玻璃材料 + 04 的排版节奏；如偏深色则选 03。等待用户选择视觉方向后再进入实现。

