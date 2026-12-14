# 绿茵云 FootballCloud

面向云服务工程课程的足球数据与球队经营平台。可查询英超比赛和球员数据，查看 FC26 能力、分析球员负荷，经营独立阵容存档，并使用模拟交易、训练和助理功能。

## 启动与架构

已完成配置后，双击 [启动足球云.cmd](启动足球云.cmd)。首次使用见[环境配置、启动与功能使用](FootballCloud/docs/GETTING_STARTED.md)。按本机配置端口访问 `/football-portal/`。

```text
浏览器 → Tomcat 9 门户 → WildFly 10 远程 EJB → JPA／JNDI → MySQL
```

后端使用 Java 8 和 Java EE 7。现实统计、FC26 能力和模拟存档分别保存；模拟操作只影响自己的存档。[架构与模块](FootballCloud/docs/ARCHITECTURE.md) · [课程要求与差距](FootballCloud/docs/COURSE_REQUIREMENTS.md)

## 团队开发流程

`main` 是团队共用的完整版本。新老组员都可以继续开发，每项任务从最新的 `main` 新建一个分支。

- **新组员**接受仓库邀请后，用自己有写权限的 GitHub 账号克隆仓库。按任务建分支即可。
- **原六位组员**继续在新任务分支上开发。下方六个「账号＋姓名」分支以各自的历史交付为基础，后续目录说明通过新增提交补充，原始提交记录仍可查看。已有尚未合并的工作，先保留原分支，再核对它与 `main` 的差异。

### 1. 从最新主线建分支

首次下载，在 PowerShell 执行以下命令。已有本地仓库的组员直接进入仓库根目录，先用 `git status` 确认手头的改动已妥善保存。

```powershell
git clone https://github.com/QDD29/FootballCloud.git
cd FootballCloud
```

每次开始新任务时，先抓取远端更新。下面以完善球员筛选为例，实际使用时换成自己的账号和任务名称。

```powershell
git fetch origin
git switch -c feature/zhaoyangwang48-player-filter origin/main
```

### 2. 本地构建和测试

首次运行按 [环境配置、启动与功能使用](FootballCloud/docs/GETTING_STARTED.md) 配置自己的环境。在仓库根目录运行：

```powershell
.\FootballCloud\tools\build_peer.ps1 -Goal verify
```

启动本地项目，实际操作一遍改动涉及的功能。按改动范围补跑相应的前端回归或接口验收，见 [开发与测试](FootballCloud/docs/DEVELOPMENT_AND_TESTING.md)。

### 3. 推送任务分支并提 PR

先核对改动，只暂存本次任务涉及的文件。将下面的文件路径替换为实际路径，并把推送的分支名替换为自己的任务分支。

```powershell
git status --short
git add -- "本次修改的文件路径"
git diff --cached --stat
git commit -m "完善球员筛选条件"
git push -u origin feature/zhaoyangwang48-player-filter
```

在 GitHub 选择 **Compare & pull request**，目标分支（`base`）选 `main`，来源分支（`compare`）选自己的任务分支。写清改动、测试步骤和结果，请组员审阅。后续修改继续提交并推送到同一分支，PR 会自动更新。

审阅通过后，由维护者选择 **Create a merge commit**。GitHub 会在 `main` 的 Git 历史里保留每条原始提交的 SHA、作者、时间和内容。可通过 PR 的 **Commits** 查看逐条提交，通过 **Files changed** 查看整体改动。

## 团队分工

| 成员 | GitHub | 个人分支 | 主要工作 | 原始提交与差异 |
|---|---|---|---|---|
| 钱雨童 | [QDD29](https://github.com/QDD29) | [qdd29钱雨童](https://github.com/QDD29/FootballCloud/tree/qdd29%E9%92%B1%E9%9B%A8%E7%AB%A5) | 基础门户与 Java EE 工程、英超和 FC26 数据、媒体资源、部署交付、课程核查与技术适配、全项目保行为重构、体能健康与 Agent 修复、验收脚本和仓库整理 | [初始交付](https://github.com/QDD29/FootballCloud/commit/da9c214) · [仓库整理](https://github.com/QDD29/FootballCloud/compare/33dcbbd...921483d) · [课程图件清理](https://github.com/QDD29/FootballCloud/commit/fc9843f) |
| 王朝阳 | [ZhaoyangWang48](https://github.com/ZhaoyangWang48) | [zhaoyangwang48王朝阳](https://github.com/QDD29/FootballCloud/tree/zhaoyangwang48%E7%8E%8B%E6%9C%9D%E9%98%B3) | 门户组件与导航重构、跨页搜索筛选、联赛球员 2D／3D 散点分析、阵容存档、球员转会模块 | [分析与模拟](https://github.com/QDD29/FootballCloud/commit/8e68688) · [交付区间](https://github.com/QDD29/FootballCloud/compare/2ffd249...33dcbbd) |
| 王子晞 | [King-of-Code666](https://github.com/King-of-Code666) | [king-of-code666王子晞](https://github.com/QDD29/FootballCloud/tree/king-of-code666%E7%8E%8B%E5%AD%90%E6%99%9E) | 交易与谈判 Agent开发与调式、自然语言选人、多模型、人工接管与成交确认、权限和防重复交易 | [Agent 接入](https://github.com/QDD29/FootballCloud/commit/33bf0cc) · [交易与谈判区间](https://github.com/QDD29/FootballCloud/compare/921483d...02f6c12) |
| 弓泽冉 | [Jianrandanqing](https://github.com/Jianrandanqing) | [jianrandanqing弓泽冉](https://github.com/QDD29/FootballCloud/tree/jianrandanqing%E5%BC%93%E6%B3%BD%E5%86%89) | 球员训练规则、接口与页面、球员和训练工作区、阵容与市场界面、组员启动指南 | [球员训练](https://github.com/QDD29/FootballCloud/commit/8b01edb) · [训练及工作区](https://github.com/QDD29/FootballCloud/compare/61d91a3...345da7c) · [市场与启动指南](https://github.com/QDD29/FootballCloud/compare/50b22f3...200bfbc) |
| 孙凌云 | [MenheraT](https://github.com/MenheraT) | [menherat孙凌云](https://github.com/QDD29/FootballCloud/tree/menherat%E5%AD%99%E5%87%8C%E4%BA%91) | FPL 同步与发布管理、训练助理、自助注册、界面优化和部署回归 | [同步、训练助理与注册](https://github.com/QDD29/FootballCloud/commit/ba8b734) |
| 许世达 | [xida-null](https://github.com/xida-null) | [xida-null许世达](https://github.com/QDD29/FootballCloud/tree/xida-null%E8%AE%B8%E4%B8%96%E8%BE%BE) | 两种范围的体能健康、逐场负荷评估、个人存档伤情记录与康复 | [体能健康与伤病康复](https://github.com/QDD29/FootballCloud/commit/2482f0e) |

个人分支指向各阶段的原始提交，并继承共同开发历史。根 README 中的固定提交和比较区间可直接查看作者、时间和文件差异。

### 历史分支阅读提示

- **王朝阳**的历史 README 中有 `8088` 和 `18088` 两种门户端口。实际访问地址以本机 `FootballCloud/.local/runtime.json` 的配置为准。
- **王子晞**的交易与谈判 Agent 详见 [交易 Agent 原始提交](https://github.com/QDD29/FootballCloud/commit/33bf0cc)、[谈判态度原始提交](https://github.com/QDD29/FootballCloud/commit/02f6c12)和[该分支的项目状态文档](https://github.com/QDD29/FootballCloud/blob/02f6c1249ee16502867faba7431549dca60549c9/FootballCloud/docs/PROJECT_STATUS.md#L362)。

## 协作时间线

日期按香港时间的 Git 原始作者时间或合并提交时间记录。

| 日期 | 工作与协作 | GitHub 记录 |
|---|---|---|
| 2026-10-14 | 钱雨童交付基础工程、部署环境和交接资料。 | [初始交付](https://github.com/QDD29/FootballCloud/commit/da9c214) |
| 2026-10-24 | 王朝阳交付分析、转会工作台和阵容存档，钱雨童在该版本上整理目录、工具和输入数据。 | [功能提交](https://github.com/QDD29/FootballCloud/commit/8e68688) · [整理区间](https://github.com/QDD29/FootballCloud/compare/33dcbbd...921483d) |
| 2026-10-24 至 10-27 | 王子晞接入交易助手，随后完善买入谈判、候选资料和三种谈判态度。 | [交易 Agent 区间](https://github.com/QDD29/FootballCloud/compare/921483d...02f6c12) |
| 2026-10-28 至 11-03 | 弓泽冉汇合阵容分支，完成训练模块、统一球员工作区和布局，王子晞将训练分支合入主线。 | [阵容合并](https://github.com/QDD29/FootballCloud/commit/61d91a3) · [PR #2](https://github.com/QDD29/FootballCloud/pull/2) |
| 2026-11-04 | 弓泽冉补齐训练与市场布局、首次启动指南，王子晞合入团队版本。 | [改版区间](https://github.com/QDD29/FootballCloud/compare/50b22f3...200bfbc) · [PR #3](https://github.com/QDD29/FootballCloud/pull/3) |
| 2026-11-11 | 孙凌云在 `v261111` 交付数据同步、训练助理和注册。 | [原始提交](https://github.com/QDD29/FootballCloud/commit/ba8b734) |
| 2026-11-19 | 许世达将健康风险及伤病康复提交到主线，功能记录标注为 11 月 18 日。 | [原始提交](https://github.com/QDD29/FootballCloud/commit/2482f0e) |
| 2026-11-20 | 钱雨童完成并合入实验二、三的门户技术与课程设计模式适配。 | [PR #5](https://github.com/QDD29/FootballCloud/pull/5) |
| 2026-11-21 | 钱雨童分批完成并合入接口入口、查询与导入、门户内部代码和核心写入的保行为重构。 | [PR #6](https://github.com/QDD29/FootballCloud/pull/6) · [PR #7](https://github.com/QDD29/FootballCloud/pull/7) · [PR #8](https://github.com/QDD29/FootballCloud/pull/8) · [PR #9](https://github.com/QDD29/FootballCloud/pull/9) |
| 2026-11-21 | 钱雨童完成并合入体能健康存档修复、验收脚本校正及 Agent 修复。 | [PR #10](https://github.com/QDD29/FootballCloud/pull/10) |

[分支与合并图](https://github.com/QDD29/FootballCloud/network) · [仓库活动](https://github.com/QDD29/FootballCloud/activity) · [主线提交](https://github.com/QDD29/FootballCloud/commits/main/)

## 目录与文档

| 位置 | 用途 |
|---|---|
| [FootballCloud/](FootballCloud/) | Maven 工程、配置、脚本和文档 |
| [原始数据/](原始数据/) | FC26 与英超原始输入 |
| [release/](release/) | 历史交付包清单和恢复脚本 |
| [资源使用说明](资源使用说明.md) | 数据和图片的用途、来源与署名 |
| [启动足球云.cmd](启动足球云.cmd) | 启动已配置的本机环境 |
| [.gitattributes](.gitattributes)、[.gitignore](.gitignore) | 保持关键文件字节稳定，排除私有配置和构建产物 |

七个主要文档入口如下。

| 文档 | 用途 |
|---|---|
| [项目 README](README.md) | 项目、团队和协作入口 |
| [环境配置、启动与功能使用](FootballCloud/docs/GETTING_STARTED.md) | 环境准备、启动、功能操作和常见问题 |
| [技术架构与 API 契约](FootballCloud/docs/ARCHITECTURE.md) | 八模块、调用链、接口、权限与错误 |
| [数据来源、处理与发布](FootballCloud/docs/API_AND_DATA.md) | 原包、数据口径、身份及发布 |
| [开发、测试与运维](FootballCloud/docs/DEVELOPMENT_AND_TESTING.md) | 开发流程、测试、部署与恢复 |
| [课程要求与验收证据](FootballCloud/docs/COURSE_REQUIREMENTS.md) | 课程依据与项目对应 |
| [项目当前状态](FootballCloud/docs/PROJECT_STATUS.md) | 当前功能、验收范围与已知限制 |

[目录与文件用途索引](FootballCloud/docs/目录索引.md) · [历史审计](FootballCloud/audit/README.md) · [工程维护规则](FootballCloud/AGENTS.md)
