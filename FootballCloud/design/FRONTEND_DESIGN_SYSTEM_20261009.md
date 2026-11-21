# Football Cloud 前端设计规范

本文件保留 2026-10-09 的设计与交付记录。页面和样式源码体现当前实现；下方当时的文件分工、端口、命令及进度位置用于追溯。当前开发流程见[开发、测试与运维](../docs/DEVELOPMENT_AND_TESTING.md)。

本文件记录本轮技术规范；完成项和验证只写入工作区「项目统一进度.md」。

Design Read：面向足球爱好者的数据产品，采用清爽克制的体育编辑式布局，保留 FC、绿茵云、Football Cloud、紫色品牌与轻玻璃导航。

DESIGN_VARIANCE=6 / MOTION_INTENSITY=4 / VISUAL_DENSITY=5。

## 技术和规则

保留原生 HTML/CSS/JS、现有 API/路由/认证以及 Maven/Tomcat。无新运行依赖，不迁移框架。taste-skill 的品牌与首页原则用于内容展示，数据表格和业务表单保留适合数据产品的密度。沿用本地真实照片与人工裁切参数，不造数据，不修改后端。

共享规范在 assets/design-system.css，html.fc-design 命名空间，data-theme=light/dark。基础色变量 --fc-bg/surface/surface-soft/glass/text/muted/line/accent/accent-hover/accent-soft/on-accent/success/danger/warning/shadow。正文16px，次级14px，标签12-13px，标题28-38px，比分48-72px。系统 Segoe UI + Microsoft YaHei UI，无新增字体下载。数字 tabular-nums。

内容最大宽1600px，桌面边距32px，小桌面24px，模块间距24px。卡片20px圆角、控件10px，导航胶囊，照片保持既有裁切。层级内容0、导航20、提示40、原生dialog top layer。白色内容表面、灰色页面、紫色选择态；深色采用炭灰与浅紫。动效150-220ms，仅状态反馈，减少动态效果模式静止。

## 文件所有权

- 主 Agent：index.html、design-system.css、theme.js、app.js 最终集成、共享路由/请求/认证/媒体、构建部署与最终浏览器验收。
- A (gpt-6.1-sol/high)：real.js、real-glass.css；可新建 assets/real-polish.css，后加载；全部现实页面。
- B (gpt-6.1-sol/high)：game-glass.css、可新建 assets/ability-polish.css；app.js 的能力代码提出完整候选 audit/frontend-20261009/app.ability-proposal.js，由主 Agent 比较集成，不直接写 app.js 或 index.html。
- C (gpt-6.1-sol/medium)：personal.js、simulation.js、admin.js、assets/workspace-polish.css；index.html 建议交主 Agent。

页面样式统一用 html.fc-design #real-view / #game-view / #personal-view 等作用域。不要覆盖媒体裁切 transform/object-position；不修改媒体映射。不要递归派生 Agent。共享文件改动发送主 Agent。每位 Agent 交付修改清单、实际命令结果、待集成事项。

所有页面检查长名字、空/加载/错误、键盘焦点。保留功能入口与字段顺序，中文位置、榜单「数量」、首页「进球榜」、2-3人比较。1024/1280/1440/1920宽验收，浅深两主题。缺头像以诚实占位呈现。

## 维护与运行

最终样式顺序：app.css → glass.css → real-glass.css → material-prototype.css → portrait-crops.css → design-system.css → real-polish.css → game-glass.css → workspace-polish.css。前三层保留既有结构，design-system和模块样式是本轮规范入口。theme.js在首屏绘制前解析系统/本地主题偏好，页面工具栏依次切换跟随系统、浅色、深色。无网络字体请求。

前端无需安装或打包工具，直接编辑 webapp；用 PowerShell 7 (pwsh) 执行项目已有脚本，避免 Windows PowerShell 5.1 将无BOM中文脚本路径误读：

```powershell
cd FootballCloud
node tools/test_comparison_race.cjs
node tools/test_player_detail_race.cjs
node tools/test_motion_spring.cjs
pwsh -NoProfile -File tools/build.ps1 -Goal package -PortalOnly
pwsh -NoProfile -File tools/deploy_portal.ps1 -SkipBuild
pwsh -NoProfile -File tools/start_all.ps1
```

离线缓存齐备时可向build.ps1追加 `-Offline`。本轮为build.ps1增加可选 `-PortalOnly`（Maven `-pl football-portal -am`），全量构建默认行为保留。deploy_portal默认调用门户构建，先保存旧WAR/展开目录，只替换本地Tomcat门户，不部署新后端。打开 http://127.0.0.1:8088/football-portal/#home。

开发性能检查独立放在tools/frontend-audit，固定devDependency Lighthouse 13.5.0与package-lock.json，不进入WAR。参照 [Lighthouse官方CLI文档](https://github.com/GoogleChrome/lighthouse/blob/main/readme.md)，需Node22+和Chrome：

```powershell
cd tools/frontend-audit
npm ci --ignore-scripts
npm run audit
```

报告保存audit/frontend-20261009。CLI以桌面预设、headless Chrome审计性能/可访问性/best practices。数值为本地实验室结果，不能视为真实用户INP。

数据展示规则：球队技术统计原PL_R3、球员逐场原FPL_R2、比分原R1；API字段和口径完全保留，界面用简短中文表达。不把无数据绘制为0。比较的差值范围是已提供数值最大值减最小值，不是球员总能力评分。图表三种颜色只用于区分球员，品牌动作统一紫色。

头像：media.js、media-display-map.js、portrait-crops.js/css与原PNG保持不变；外层尺寸可调整，内层窗口继续由fcMedia计算。真实球员不能借用其他球员照片。默认使用现有文字动作和符号，无新增图标库或手绘SVG图标；雷达SVG是实际数据图表。
