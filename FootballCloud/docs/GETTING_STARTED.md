# 环境配置与启动

适用 Java 8 / javax Java EE 7 / Maven / Tomcat 9 / WildFly 10 / MySQL 5.7。已有环境从“日常使用”开始；新电脑先完成软件、私有配置、空库迁移和数据发布。运行环境不随 Git 仓库分发。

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
- `.local/peer-bootstrap.sql`：新库、受限应用用户、完整 **V001–V013** 结构与逐文件SHA256迁移记录。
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

## 日常使用与端口

双击仓库根目录 `启动足球云.cmd`，或在工程内运行 `./tools/start_all.ps1`。已有服务通过归属检查后复用，不会重建数据库或重复导入。

新配置默认门户 8088、WildFly HTTP 8080、管理 9990；MySQL 采用首次配置参数。协作者最近一次历史环境使用门户18088、WildFly18080、MySQL3307。实际值以私有配置、容器XML和启动器输出为准，历史地址不能当作所有电脑的固定端口。

```powershell
./tools/runtime.ps1 -Action status
```

确认实际门户端口后，打开 `http://127.0.0.1:<门户端口>/football-portal/` 并查询同源 `/api/v1/health`。更改端口必须同步 provider、容器配置和验收地址；不要结束其他项目的 Java/MySQL 进程。故障定位和备份见 [运维](OPERATIONS.md)。
