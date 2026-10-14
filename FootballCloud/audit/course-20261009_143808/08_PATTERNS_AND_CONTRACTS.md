# 课程模式与契约专项

原文：S1p9实验三；S3p21设计及p22实施；S4s41/47/49；S5p87接口规格。具体名称不能单独判成败，判断下面行为。

|对象|存在与实际调用|实质行为|结论与矩阵|
|---|---|---|---|
|Cloud上下文|八模块生产源码未检得同名类型|ApiRequest/发布版本/Actor提供请求状态的一部分；不是统一领域云上下文|B，REQ-PATTERN-003|
|ICloudService|未检得；FootballRemote与DomainEndpoint真实存在|通用远程execute及本地域handle，不等于课件的领域服务族抽象|B，REQ-PATTERN-004；具体形式E|
|CloudServiceFactory|ApiServlet:init和业务service调用真实存在|JNDI定位、缓存单一代理；失效后清缓存，无本地假成功|父项B；不能判完全无工厂调用|
|produce|未找到对应真实生产/选择行为|领域路由是Facade内路径分派；并不生产课程领域云服务|C，REQ-PATTERN-005-PRODUCTION|
|PortalBuilder|未检得；HTML静态导航与app.js角色显隐在运行|Factory的navigation端点也不被前端消费，未形成用户上下文驱动的门户装配|C，REQ-PATTERN-006-BUILDER|
|UserFacade|FootballFacade为业务分派；Identity/me负责身份|有用户功能但不是课程PortalBuilder配合的用户门户外观|B，REQ-PATTERN-002/006|
|组织/租户|WorkspaceMember/Scenario/ClubManager及权限真正参与源码路径|共享库逻辑空间隔离；没有完整组织注册/部门/岗位/生命周期|B；跨租户动态D，REQ-ARCH-005/006/008|

搜索范围为当前八模块src及构建中的项目class（B static-results/source-inventory），并非整个电脑任何文件。源码决定性引用：D:\云服务工程项目\FootballCloud\football-portal\src\main\java\cloud\football\portal\CloudServiceFactory.java:7；D:\云服务工程项目\FootballCloud\football-portal\src\main\java\cloud\football\portal\ApiServlet.java:15；D:\云服务工程项目\FootballCloud\football-services\src\main\java\cloud\football\service\FootballFacade.java:8；D:\云服务工程项目\FootballCloud\football-portal\src\main\webapp\assets\app.js:928；D:\云服务工程项目\FootballCloud\football-services\src\main\java\cloud\football\service\identity\IdentityServiceBean.java:6。本轮动态证据见HTTP及browser目录；它证明现有路径，不能证明缺失模式已运行。

服务契约有execute(ApiRequest)->ApiResponse、Serializable DTO和v1包络、域错误码、分页、ID命名空间；身份由后端令牌解析，普通写请求有CSRF/Origin、权限再次校验。登录及公开比较POST是例外，不笼统声称所有POST受CSRF。细节与行号见agents/B/B_SOURCE_AUDIT.md。

明确契约缺陷：REQ-API-002-MEMBER，原表单缺expectedVersion导致已有MEMBER更新被拒；探针无EJB容器/数据库，所以不将200对照称现网恢复成功。后端version/悲观锁/幂等回执与状态机确实存在；前端未知结果后缺持久key和commands查询为B-F02静态差距，未认定重复成交。

FootballPU为JTA；Facade NOT_SUPPORTED，领域EJB默认REQUIRED；导入异步NOT_SUPPORTED，业务导入与REQUIRES_NEW批次记账分开。中断恢复标FAILED，不是自动续跑。写事务、竞争、崩溃恢复动态D。通用JSON合同可运作，不强制改成每业务一个Java方法，但应补逐端点前后置、权限、事务、幂等、非功能与版本兼容性；S5表为理论评估依据，具体必做来自S1 API要求。

四类教学服务“至少包括”不能被足球可选题一句抹去，也不能不经确认要求四行业全量业务。Q02先确认范围，再按真实行为实现，不建空壳。
