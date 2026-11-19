# 课程要求与验收证据

课程约束与应用功能分别验收。Java 8 / javax Java EE 7 / Maven、Tomcat 9 SaaS门户、WildFly 10 PaaS业务、远程EJB、JNDI/JPA/MySQL链路保留；MyEclipse 2017与PowerDesigner 16.5的实操不能由CLI日志替代。

## 资料与成果

用户已明确要求从整理分支删除“老师下发的参考资料和作业”及“output/实验二/01_PaaS服务模式环境图”，共12个文件。这些文件不参与应用构建或运行；原件仍可从未修改的协作者分支或历史Release恢复。完整读取范围、要求及逐项证据保留在 [课程审计](../audit/course-20261009_143808/01_AUDIT_REPORT.md) 和同目录05_TRACEABILITY_MATRIX.csv；矩阵分类不是通过率或扣分计算。

课程补充说明中提到的 `文档/01_课程云服务开发环境与架构说明.md`、`文档/02_实验二图模型与工程文档制作清单.md` 是外部课程资料的相对定位，未作为仓库现有文件伪造链接。按实际授权位置取得后再核对。

## 实现对应与未完成项

| 要求 | 当前对应 | 边界 |
|---|---|---|
| SaaS/PaaS/EIS分层、SOA契约 | WAR → FootballRemote → EAR/EJB → JPA/JNDI → MySQL | 单机分进程不等于多机云集群 |
| 工厂与门户装配 | CloudServiceFactory已参与真实请求 | 当前主要是服务定位器，ICloudService/produce、PortalBuilder/UserFacade实质行为仍待补 |
| 组织、岗位、角色与治理 | 用户、空间成员、存档、球队管理权限 | 不等于完整租户组织/部门岗位模型 |
| 实验二门户 | 原生HTML/CSS/JS页面与授权 | Bootstrap CSS、jQuery实质使用及Header/ServicePortfolio/ContentNav/WorkPlace/Footer对应尚需课程适配 |
| MyEclipse导入、编译、部署与Console | 保留Maven工程 | 需实际IDE操作取证，不能用命令行构建替代 |
| PowerDesigner、PRM/BRM/SRM/TRM/DRM及UML/SOA/SCA | 源码与课程审计依据保留，环境图已按用户要求移除 | 原生模型和报告需另行核对，历史审计排除范围不作为“不存在”结论 |
| 70节点模型、网络与安全 | 历史材料列明逻辑建模要求 | 是否要求实际运行70台由老师确认；不能称已部署 |
| 原Cloud工程 | 现有FootballCloud及远程服务适配 | 同名类或部署目录不代替原Cloud源码核验 |

课程示例中的WCF/.NET、SQL Server、WebLogic及所有注册中心不是必须全部叠加。MySQL具体小版本、四领域服务替换和示例数量应按老师明确要求区分。不得因此改用Spring Boot、Jakarta或Tomcat10。

## 历史证据的使用

2026-10-09审计保留原资料哈希、逐页阅读、124行追溯矩阵、实际命令及待确认事项。它是该日期的审计结果，不是当前全部课程完成声明；旧成员更新expectedVersion、命令超时恢复等发现需根据最新源码重新核验。

已移除环境图的PNG/SVG、依据、生成脚本及取证文件。图像导出不等于PowerDesigner原生模型或真实部署截图；删除图件不代表课程要求已完成。报告、截图和原生模型的后续验收需提供真实来源和工程对应，不能填造安装、运行或教师确认记录。

## 11 月 19 日课件复核

本轮核查覆盖老师目录的 11 份资料。课件原件位于课程工作区；以下用原资料标题与页码定位。

| 依据 | 要求及项目现状 |
|---|---|
| 9 月 24 日《平台和环境》9–11 页 | 实验一至五与大作业整合路线，项目已有 Tomcat、WildFly、EJB、JNDI、JPA 和 MySQL。PowerDesigner 原生文件、MyEclipse 实操和各人截图按报告核验。 |
| 11 月 19 日《实验三》7 页 | 实验二包含需求模型、企业模型、UML OO 模型及 Bootstrap、jQuery。现有交互主要由原生 HTML、CSS 和 JS 实现。 |
| 同课件 8、35–42、85–88、115 页 | 核对工厂、五区门户建造者和用户资料外观，以及注册和 Tomcat 实操取证。自助注册覆盖部分要求；三个模式的实际装配留待课程整改。 |
| 《C0 云服务工程概述》65、69 页 | 大作业占总成绩 70%，内含团队 20%、设计文档 30%、个人设计及实施 50%。选题范围包括体育。 |
