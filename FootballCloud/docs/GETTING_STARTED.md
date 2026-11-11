# 环境配置与启动

适用 Java 8 / javax Java EE 7 / Maven / Tomcat 9 / WildFly 10 / MySQL 5.7。已有环境从“日常使用”开始；新电脑先完成软件、私有配置、空库迁移和数据发布。运行环境不随 Git 仓库分发。

## 团队获取完整版本

已有 Git 工作区先保留自己分支上的开发改动，再更新主分支：

```powershell
git fetch origin
git switch main
git pull --ff-only origin main
cd FootballCloud
```

新成员将整个仓库克隆到自己的工作盘，再进入工程目录。不要只下载 `football-portal`，运行还需要其他 Maven 模块和兄弟目录 `原始数据/`。在自己的功能分支开发并推送后向 `main` 提交 PR，团队共用主分支的完整功能。

GitHub 账号用于拉取/推送；MySQL 账号用于连接自己的数据库；网站账号用于登录页面，三者分别配置。新成员运行下方 `configure_peer.py` 时通过 `--db-user` 指定自己的数据库用户名，工具生成独立数据库密码和网站初始管理员密码，不需要复制其他成员的私有目录。

将仓库、JDK/容器、MySQL 数据目录、Maven 缓存放在自己的非 C 工作盘。执行工具和测试前，可把临时目录固定到工程目录：

```powershell
New-Item -ItemType Directory -Path .m2/temp -Force | Out-Null
$env:TEMP = (Resolve-Path .m2/temp).Path
$env:TMP = $env:TEMP
$env:PYTHONDONTWRITEBYTECODE = '1'
$env:MAVEN_OPTS = '-Djava.io.tmpdir="' + $env:TEMP + '"'
```

临时目录只是本机缓存，不提交到 Git；`.m2` 已由仓库忽略；初次配置完成后也可改用 `.runtime/temp`。不要先创建 `.runtime` 再运行首次配置器，它会将其视为已有环境并拒绝覆盖。

## 目录与软件

保留仓库内 `FootballCloud/` 与 `原始数据/` 的兄弟关系。前者是 Maven 工程；后者下的 `FC数据/` 和 `英超现实数据/` 是只读原始输入，不能当缓存清理。

从旧目录结构升级时，同步修正已有 `.local/runtime.json` 的 `gameZip`、`realZip`、`realDirectory`，具体位置见[原始数据说明](../../原始数据/README.md)。不要重新初始化数据库。

| 软件 | 项目基线 | 核对方法 |
|---|---|---|
| JDK | 8；源码与目标 1.8 | 指定安装下的 `bin/java.exe -version` |
| Maven | 3.9.x | 指定安装下的 `bin/mvn.cmd -version` |
| Tomcat | 9，历史验证 9.0.24 | 厂商版本说明和实际 Java 进程 |
| WildFly | 10.0.0.Final，Java EE 7 | `jboss-modules.jar` 及标准配置 |
| MySQL / JDBC | 5.7.x / Connector/J 5.1.49 | 客户端版本、启动后的服务版本与端口 |
| 工具 | Python 3.10+、PowerShell；开发建议 7 | Python 版本及 `$PSVersionTable` |

网站由 WAR 直接提供，无需 npm 安装或 Node 开发服务器。Node 用于开发回归。MyEclipse 2017 和 PowerDesigner 16.5 的课程实操另见 [课程要求](COURSE_REQUIREMENTS.md)。

## 首次生成配置

命令从 `FootballCloud/` 执行。将以下环境变量设为已核对的本机安装目录；不要复制其他电脑的安装路径或凭据。驱动放在本机可读位置，通过 `FOOTBALL_JDBC_JAR` 指定。

```powershell
python tools/configure_peer.py --java "$env:FOOTBALL_JDK_HOME" --maven "$env:FOOTBALL_MAVEN_HOME" `
  --wildfly "$env:FOOTBALL_WILDFLY_HOME" --tomcat "$env:FOOTBALL_TOMCAT_HOME" `
  --mysql "$env:FOOTBALL_MYSQL_HOME" --driver "$env:FOOTBALL_JDBC_JAR" `
  --mysql-port 3307 --database football_cloud_peer --db-user football_peer --check-only
```

检查成功后，用相同参数去掉 `--check-only` 再执行一次。工具拒绝覆盖已有 `.local` 或 `.runtime`，不执行 SQL、不启动服务。WildFly 输入必须是干净厂商配置。生成物包括：

- `.local/runtime.json`：安装路径、Maven 缓存、端口、数据路径及随机应用/EJB凭据。
- `.local/portal.properties`、`admin-password.txt`：门户远程连接和网站初始密码。
- `.local/peer-bootstrap.sql`：新库、受限应用用户、完整 **V001–V017** 结构与逐文件SHA256迁移记录。
- `.runtime/`：项目自己的容器 base、MySQL 配置和空数据目录。

配置字段说明见 [模板](../config/runtime.example.json)，模板本身不能直接复制为可执行配置。已有 `.local` 不要删除后重跑生成工具。

## 新空环境的数据库

先核对已有数据库和端口归属。仅对新生成、确认为空的 `mysqlDataDirectory` 执行 MySQL 初始化。管理员在本机保管临时密码并设置自己的管理员凭据；不要把初始化输出放进仓库或聊天。

```powershell
$cfg = Get-Content -LiteralPath .local/runtime.json -Raw -Encoding UTF8 | ConvertFrom-Json
& (Join-Path $cfg.mysqlHome 'bin/mysqld.exe') "--defaults-file=$($cfg.mysqlDefaultsFile)" --initialize --console
./tools/runtime.ps1 -Action mysql
```

由本机操作者使用管理员密码提示，将 `peer-bootstrap.sql` 执行到新环境，不使用 `--force`。它使用普通 CREATE，目标库和用户必须不存在。DDL 失败会留下部分对象，保留现场，不清库重跑。

```powershell
$OutputEncoding = [Text.UTF8Encoding]::new($false)
Get-Content -LiteralPath .local/peer-bootstrap.sql -Raw -Encoding UTF8 |
  & (Join-Path $cfg.mysqlHome 'bin/mysql.exe') --host=127.0.0.1 "--port=$($cfg.mysqlPort)" `
    --user=root --password --default-character-set=utf8mb4 --batch
if ($LASTEXITCODE -ne 0) { throw '基础结构创建失败；检查具体错误' }
```

本工具现在生成完整迁移链，不要在执行bootstrap后再重复迁移DDL。旧版本生成的bootstrap可能只含V001/V002，按 [迁移说明](OPERATIONS.md) 核对记录并增量升级。已经运行的数据库不要执行本节初始化。

## 构建与首次发布

各步骤检查成功后再进行下一步：

```powershell
./tools/build_peer.ps1 -Goal verify
./tools/deploy.ps1 -SkipBuild
./tools/start_all.ps1
```

首次联网需取得 POM 锁定依赖；缓存齐全后可加 `-Offline`。构建读取 `java`、`maven`、`mavenRepository`、`gameZip`、`realDirectory`，不会更改全局 Java。部署前 MySQL 必须已运行、迁移完成。

首次登录 `admin`，密码仅见本机 `.local/admin-password.txt`。在管理台分别导入 REAL 与 GAME → 审查问题 → 发布 → 创建清单 → 激活。健康 UP 只证明调用链可用，不代表已有业务数据。使用 `/api/v1/releases/active` 读取本机发布 ID，不能复制作者 UUID。数据源、统计口径和原包说明见 [API与数据](API_AND_DATA.md)。

## 成员完整体验步骤

先完成当前数据库的 **V001–V017** 和 REAL/GAME 数据发布并激活清单。使用同源 `/api/v1/releases/active` 核对活动发布后，再按下面顺序体验：

| 功能 | 入口和前置条件 |
|---|---|
| 比赛、球队、榜单 | 公开页面，选择已有赛季和筛选条件 |
| 球员、FC 能力与分析 | 球员目录打开详情或加入比较；分析页选择指标，查看图表与名单 |
| 我的空间 | 本机网站账号登录；新建自己的阵容，选择 11 名不同首发，替补可空 |
| 模拟市场 | 在已启用的本人存档中选人、报价、谈判、签约和结算；从列表查看归属历史及财务流水 |
| 球员训练 | 存档卡“球员训练”，选择本队球员和方向，预览后选择 1/3/7 天；按现实时间到期后手动完成 |
| 收藏和复制存档 | 球员/球队详情收藏；在我的阵容中查看、编辑或另存为 |
| 交易 Agent / 买入谈判 | 首次改密并重新登录；打开“交易 Agent → 模型设置”，填写本人的供应商、模型名与 API Key，保存后选择本人存档 |
| 管理功能 | 本机管理员导入、审查、发布资料，创建账号并设置角色 |

每台电脑的数据库和活动发布独立。仓库已有核实的球员关联清单，初始数据发布不会自动把 440 组身份关联加入新库；复现合并球员目录按[身份核实与发布说明](../audit/player-identity-remaining-20261102/README.md)处理。管理台可在新映射版本中确认关联并创建、激活新发布清单；批量工具 `publish_player_identities.py` 默认只读计划，实际发布前要求同一清单的隔离验收回执，不复制其他电脑的回执。未发布关联仍可使用两类资料及其他功能，球员入口会分别显示。

若要在新库复现当前 440 组关联，先按[开发与验证](DEVELOPMENT_AND_TESTING.md)准备隔离测试环境，并在本机私有密码文件保留当前管理员密码。以同一份原始数据完成初始发布后，先发布首批 36 组，再发布后续 404 组；每批先在隔离环境通过验收，再在本机环境发布：

```powershell
python tools/publish_player_identities.py --target test --manifest audit/player-identity-merge-20261102/verified-manifest.json --apply
python tools/publish_player_identities.py --target local --manifest audit/player-identity-merge-20261102/verified-manifest.json --apply
python tools/publish_player_identities.py --target test --manifest audit/player-identity-remaining-20261102/verified-manifest.json --apply
python tools/publish_player_identities.py --target local --manifest audit/player-identity-remaining-20261102/verified-manifest.json --apply
```

以上用于新库按批次首次发布；已有 440 组关联的环境保留当前清单，不重复执行。原公开数据和已有存档不会由身份发布工具重写。3 组证据冲突的球员继续分别显示。

Agent 的模型配置按网站账号保存；API Key 使用本人可用的服务和网络连接，服务器在项目自己的 WildFly data 目录保存加密主密钥。个人配置和密钥不随 `git pull` 分发。普通查询、手动交易及训练不需要模型 Key，Agent 对话及模型谈判需要模型配置成功后体验。

已有环境升级先备份数据库并核对已执行迁移；若停在 V013，按顺序补齐 V014（Agent）、V015（买入谈判）、V016（训练），见[迁移与部署](OPERATIONS.md)。不要重跑首次空库初始化。已运行实例更新代码后重新 `verify`、部署再启动，单纯拉取源码不会自动替换服务里的 WAR/EAR。

## 日常使用与端口

双击仓库根目录 `启动足球云.cmd`，或在工程内运行 `./tools/start_all.ps1`。已有服务通过归属检查后复用，不会重建数据库或重复导入。

新配置默认门户 8088、WildFly HTTP 8080、管理 9990；MySQL 采用首次配置参数。协作者最近一次历史环境使用门户18088、WildFly18080、MySQL3307。实际值以私有配置、容器XML和启动器输出为准，历史地址不能当作所有电脑的固定端口。

```powershell
./tools/runtime.ps1 -Action status
```

确认实际门户端口后，打开 `http://127.0.0.1:<门户端口>/football-portal/` 并查询同源 `/api/v1/health`。更改端口必须同步 provider、容器配置和验收地址；不要结束其他项目的 Java/MySQL 进程。故障定位和备份见 [运维](OPERATIONS.md)。


## 复用已有MySQL服务

若使用本机已运行的MySQL，在私有runtime.json中设置 `mysqlExternallyManaged: true`，并填写实际mysqlPort、mysqlDefaultsFile和mysqlDataDirectory。仅创建FootballCloud专用schema和受限应用账号，不能对已有数据目录执行initialize。一键启动先用项目账号连接指定schema验证，再复用数据库服务；不会启动第二个MySQL实例或控制已有服务。网站账号由应用管理，数据库连接账号由初始化SQL管理。

已有完整JDK8可继续使用java字段；若本机较新Java8运行时与编译器分别安装，可额外配置javaCompiler为Java8的javac.exe完整路径。build_peer会显式调用该编译器，运行容器仍使用java指定的Java8；不要用旧证书库导致HTTPS错误，也不要关闭证书验证。
