# B · 五类实际架构图候选

本文件由本轮源码与POM还原，作为主Agent最终架构图的可编辑候选。物理进程版本、PID、数据库名称等以C的本轮运行证据补齐；图中的本机端口来自当前脚本并由主Agent运行核实。本机多进程不能据此称为多机云集群或70台IaaS节点。图仅描述实际实现，不冒充PowerDesigner原生交付模型。

## 1. 逻辑分层

```mermaid
flowchart TB
  browser[浏览器：原生 HTML/CSS/JavaScript]
  portal[Tomcat SaaS 门户 WAR：会话/CSRF/上传/HTTP JSON 转发]
  locator[CloudServiceFactory：缓存 JNDI 远程代理]
  facade[WildFly EJB FootballFacade：认证身份/发布上下文/路由]
  services[本地领域 EJB：Identity / Catalog / Real / Game / Personal / Scenario / Transfer / Publication]
  domain[纯 Java 规则：密码/积分榜/转会前置条件]
  ingestion[纯 Java 来源适配器：现实 CSV / FC26 ZIP / 目录补充]
  repositories[7 类领域 Repository EJB]
  jpa[JPA FootballPU / 40 实体]
  ds[JTA 管理数据源 java:/jdbc/FootballDS]
  mysql[MySQL / InnoDB]
  browser -->|同源 /api/v1| portal --> locator -->|FootballRemote.execute| facade --> services
  services --> domain
  services --> ingestion
  services --> repositories --> jpa --> ds --> mysql
```

证据：ApiServlet.java:4–20；CloudServiceFactory.java:7；FootballFacade.java:4–18；RealServiceBean.java:31–48；GameServiceBean.java:36–38；各Repository的@PersistenceContext；persistence.xml:2。门户源码/POM没有实体、DAO、JDBC或领域业务模块引用。这里的CloudServiceFactory不能自动视为课程produce领域云工厂。

## 2. 模块依赖（箭头=依赖）

```mermaid
flowchart LR
  portal[football-portal WAR] --> contracts[football-contracts JAR]
  services[football-services EJB JAR] --> contracts
  services --> domain[football-domain JAR]
  services --> ingestion[football-ingestion JAR]
  services --> persistence[football-persistence EJB JAR]
  ingestion --> domain
  persistence --> domain
  paas[football-paas EAR 聚合部署] --> services
  paas --> contracts
  paas --> domain
  paas --> ingestion
  paas --> persistence
  it[football-integration-tests JAR] --> contracts
  it --> domain
```

八个模块POM均已解析，依赖无环；结果见static-results.json。所有非根POM只有一行，精确定位为各模块pom.xml:1。Portal与Paas为两个独立部署单元，WAR不嵌在EAR内。

## 3. 真实读调用与写命令候选

```mermaid
sequenceDiagram
  participant B as 浏览器 app/real.js
  participant S as Tomcat ApiServlet
  participant F as CloudServiceFactory
  participant R as WildFly FootballFacade
  participant I as IdentityServiceBean
  participant P as PublicationServiceBean
  participant D as RealServiceBean
  participant Q as RealRepository/JPA
  B->>S: GET /api/v1/matches/{id}
  S->>F: service()
  F-->>S: 缓存的 FootballRemote 代理（首次JNDI lookup）
  S->>R: execute(ApiRequest + requestId + sessionToken)
  R->>I: resolve(token)
  R->>P: inject(request, actor) / active / checkPublished
  R->>D: handle(request, actor)
  D->>Q: match / teamStats / matchPlayers
  Q-->>D: 当前发布下实体
  D-->>R: JSON DTO envelope
  R-->>S: ApiResponse(status,json)
  S-->>B: HTTP JSON + X-Request-ID
```

RealApiIT本轮显式GET验证/matches、单场详情2份球队统计和20队积分榜，仅读链路。写命令源代码路径为simulation.js:339–347 → ApiServlet.java:9–10 → FootballFacade.java:14 → TransferServiceBean.java:21–36 → SimulationAccess.java:6/9 → SimulationRepository.java:5/8；写入事务、幂等与并发在本轮未实际触发。

## 4. 物理部署

```mermaid
flowchart LR
  browser[本机浏览器] -->|HTTP 127.0.0.1:8088| tc[Tomcat 9 / Java 8\nfootball-portal.war]
  tc -->|JNDI + EJB http-remoting\n127.0.0.1:8080| wf[WildFly 10 / Java 8\nfootball-paas.ear]
  wf -->|JNDI FootballDS / Connector-J\n127.0.0.1:3306| db[本机 MySQL 数据服务]
  admin[管理CLI] -.->|127.0.0.1:9990| wf
  zip[受控上传 ZIP / 源数据只读 ZIP] -->|登记/后台导入| wf
```

证据：tools/start_all.ps1:50–52、85–97；CloudServiceFactory.java:7；persistence.xml:2；正式paths .runtime/tomcat/webapps/football-portal.war 与 .runtime/wildfly/deployments/football-paas.ear由C本轮核实。浏览器所见静态资源与Tomcat门户同源，不需要浏览器直连数据库或WildFly。无证据可把这一节点描述为多机集群或虚拟机。

## 5. 数据访问与事务边界

```mermaid
flowchart TB
  r[FootballRemote execute] --> facade[FootballFacade\nNOT_SUPPORTED：无统一请求事务]
  facade --> resolve[IdentityService.resolve\n独立默认 REQUIRED]
  facade --> pubctx[PublicationService.inject\n独立默认 REQUIRED]
  facade --> write[TransferServiceBean.handle\n默认 REQUIRED 事务 T1]
  subgraph T1[同一业务命令事务]
    write --> auth[Workspace 与 ClubManager 权限]
    write --> locks[Scenario 悲观锁 → Offer refresh悲观锁\nexpectedVersion/@Version]
    locks --> rows[Offer/Registration/Transfer/Loan/History/Event]
    rows --> receipt[CommandReceipt 幂等回执]
  end
  rows --> em[JPA EntityManager\nFootballPU JTA]
  receipt --> em
  em --> ds[java:/jdbc/FootballDS → MySQL]
  facade --> dispatch[dispatchImport / ImportWorker\nNOT_SUPPORTED + Asynchronous]
  dispatch --> import[Real/Game/Catalog import\n各自 REQUIRED 事务 T2]
  dispatch --> finish[PublicationRepository.finish\nREQUIRES_NEW 事务 T3]
```

默认REQUIRED是源代码未显式覆盖的容器事务语义，不是本轮实测回滚证明。单业务命令的数据及幂等回执在同一领域Bean调用事务内，FootballFacade没有跨多个独立调用的总事务。故“用了JTA”与“所有跨域工作整段原子”必须分开。导入数据事务、批次状态完成事务明确分离；ImportRecovery启动后将中断批次标FAILED，不能描述为自动续跑。证据：FootballFacade.java:4/8/13；TransferServiceBean.java:13/21/26–56；SimulationRepository.java:5/8/33；PublicationServiceBean.java:33；ImportWorker.java:6；PublicationRepository.java:21–32；ImportRecovery.java:16–19。


## 本轮动态补证与边界

主Agent新GET业务及请求编号见 evidence/http/request-id-log-chain.json；同一ID分别出现Tomcat和WildFly日志。当前FootballDS连接池测试成功（agents/C/restarted-datasource-test.txt）。结合远程接口、独立进程/端口、JPA查询源码、部署字节码一致性，支持跨容器读取链；无SQL逐语句跟踪，不把该链说成已证明全部写事务。图为本轮审计重建，不冒充学生既有PowerDesigner成果。
