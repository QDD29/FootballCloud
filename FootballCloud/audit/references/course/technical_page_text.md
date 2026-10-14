# C0云服务工程概述（Overview）20260910.pdf

PDF 页数：72。下列为文档标注页码所对应 PDF 页序（从1开始）。

## PDF 页 46

• 云服务工程 （面向服务设计模式）：
本课程涵盖在云计算平台进行服务计算软件开发所必须具备的知识和技能
ü云服务工程基本概念，
ü面向服务（
SOA
）设计模式与方法，
ü云服务工程开发编程语言基础（
Java/C#
），
ü云服务工程开发基础的规范与标准（
specification
），
ü云服务工程设计概念（针对多租户、共享、可管理、可扩展、安全、统一身份认证与授权、共
享数据资源、 等问题），
...
ü云服务工程的实现技术方法，
ü以及进行云服务系统完整的生命周期的开发。
• 重点介绍 SaaS、PaaS、IaaS 服务相关概念，SaaS/PaaS 结构设计方法和策略，以及服
务契约(Contract)、服务端点(Endpoint)、服务绑定(Binding)、服务托管(Hosting)、 服
务交易(Transaction)等相关技术。从工程实施的角度指导，如何基于 J2EE/MyEclipse，
C#/Visual Studio平台 + IIS/TOMCAT/JBOSS/Weblogic + MySQL /SQLServer 来配置
和搭建云服务工程的开发环境和平台，进行 SaaS、PaaS 服务组件的设计、开发、编码、
编译、配置、部署的实现。

## PDF 页 52

• 掌握以云计算，包括SaaS、PaaS、IaaS为服务平台的新一代计算环境和平台，理解以云
计算支撑环境与平台为基础进行企业级软件应用开发的核心概念和模式（即一个企业级应
用由客户层组件程序、 SaaS 层服务组件程序、PaaS层服务组件程序、IaaS 资源服务层
组件服务组件程序等组成），以及服务网络(Internet of Services)概念。
• 掌握以Java/J2EE开发环境与平台、C#/.Net Framework 开发环境与平台、MySQL/MS
SQLServer 作为数据库，进行云计算开发环境与平台搭建、配置方法， 以及对云服务软
件开发环境的知识，掌握Java/J2EE 开发环境与语言、C#/.Net Framework 开发环境与
语言、IIS/TOMCAT/JBOSS/Weblogic 中间件服务器技术。
• 掌握面向服务模式（SOA）为核心软件设计的方法论：掌握以分布式、SaaS层、PaaS 层
、IaaS层、SOA组件、连接件、接口、契约、绑定、输入/输出模块、边界模块、约束条
件等中间件容器架构为软件设计规范和方法的设计工程基础理论，和认识世界的方法。

# C1云服务工程概述与基础20260917 (1).pdf

PDF 页数：91。下列为文档标注页码所对应 PDF 页序（从1开始）。

## PDF 页 87

SCA设计域：业务服务案例
接口规范
n

## PDF 页 89

SOA系统设计总结
分布式计算环境和基础设施
n
服务互操作与集成
n Web
ü服务概念、服务描述发现绑定集成协议栈、服务互操作、服务编制
/
编排
面向服务的计算基础知识
n
üSOA 概念、模式、协议栈、体系架构、分析设计方法
系统分析设计示例
n SOA
ü业务模型、业务价值链
(
组织和业务处理模型
)
、
IT
解决方案
(
信息基础设施和数据资源构建
)
、业务
域体系结构设计
分析设计示例
n SCA Design of SCA
ü服务合约接口设计
Design of Service Contract Interface
ü安全模式设计
Design of Security Pattern
ü绑定模式设计
Design of Binding Pattern
ü例外设计
Design of Exceptions
ü集成和装配模式设计
Design of Integration & Composition Pattern

# 1 云计算平台和环境的搭建、配置、与部署机制20260924 (1).pdf

PDF 页数：117。下列为文档标注页码所对应 PDF 页序（从1开始）。

## PDF 页 9

实验一 实验二 实验三 实验四 实验五
1 使 用
1 使 用 PowerDesigner 设 计
1 远程访问PaaS组件
PowerDesigner 绘 图 1 创建Web 项目，运
PaaS层开发环境与平
1 使 用 台。 的远程接口。
模拟云服务总体开发 用
PowerDesigner 设 计 2 在 PaaS 2 使用JNDI连接数据
和应用环境。 CloudServiceFactory
云服务工程实施方案 Application 中 创 建 库。
2 搭建PaaS中间件环 设计模式编写SaaS层
。 PaaS组件。 3 使用JPA机制操作数
境。 用 户 页 面 。
2 SaaS Web编程基本 3 PaaS组件API的设计 据库。
3 搭建J2EE PaaS集成 2 可选（创新）：AI 与定义。
技术。即前端用户门 4 综 合 集 成 。
开发环境与平台 辅助编程 4 PaaS组件API的实现
户的设计与开发。 5 可选（创新）：AI
4 可选（创新）：AI 。
辅助编程内容集成
辅助编程环境 5 PaaS组件的本地/远
程接口开放。
云服务场景 课程大作业

## PDF 页 10

实验四：后台逻辑层面编程->WildFly中间件容器（逻辑代码接
实验五：数
接口
口开放）
JNDI 据库
JPA
实验三：SaaS Web编程->Tomcat中间件容器（页面部署发布
）
实验二：细化总体环境设计（PowerDesigner）+SaaS Web编
程（页面实现）
大作业：加入场景（医疗云、
实验一：总体环境设计（PowerDesigner）+环境安装配置 用能云、抗疫云、企业云或教
育云等）

## PDF 页 19

PaaS 服务器集群
层：基础软件服务池，提供基础软件服务，包括
n PaaS
ü各种基础性的中间件服务器服务： Web 服务中间件服务： TOMCAT9.0，MAVEN，ANT，GIT，
Wildfly10.0(JBOSS)，Weblogic(可选), .Net Framework(可选), …….
ü开发环境与平台服务：JDK1.8，MyEclipse 2017, Visual Studio 2013/2015/2017/2019(可选
), ………
ü数据库及管理服务： MySQL56，SQLyog，SQL Server(可选),Navicat(可选), ………
ü网络配置与管理服务： 专线网关，NAT网关，VPN网关，路由表, ………

## PDF 页 20

搭建J2EE PaaS中间件环境
MyEclipse 2017
p
中间件
p
TOMCAT9.0
•
Wildfly10.0(JBOSS)
•
JDK 1.8
•
MAVEN
•
……..
•

## PDF 页 30

JDK 1.8 环境安装及配置
p Download java_ee_sdk-6u2-jdk-windows.exe from SUN
p Install java_ee_sdk-6u2-jdk-windows.exe
-- javac
虚拟机
-- JVM (Java )
-- javaw
-- javadoc
-- ……
Configuration for the Environment of JDK 1.8
1 JAVA_HOME c:\Program Files\Java\jdk1.8.0_341
2 CLASSPATH .;c:\Program Files\Java\jdk1.8.0_341\lib\dt.jar; c:\Program
Files\Java\jdk1.8.0_341\lib\tools.jar;
3 PATH: %JAVA_HOME%\bin

## PDF 页 32

Tomcat 配置
：
n Web Container Server Tomcat Configuration
p Download Tomcat apache-tomcat-7.0.26-windows-x86.zip
p Unzip apache-tomcat-7.0.26-windows-x86.zip into directory
D:\Programmer\Tomcat\apache-tomcat-9.0.24
p Setup TOMCAT’s Home Directory
TOMCAT_HOME: D:\env\apache-tomcat-9.0.24
Add Path
path D:\env\apache-tomcat-9.0.24\bin

## PDF 页 35

EJB Server 配置
：
n EJB Container Server EJB Configuration
p Download JBoss jboss-as-distribution-6.1.0.Final.zip
p Unzip jboss-as-distribution-6.1.0.Final.zip into directory
D:\Programmer\CloudComputing\wildfly-10.0.0.Final
p Setup TOMCAT’s Home Directory
JBOSS_HOME: D:\env\wildfly-10.0.0.Final
Add Path
path D:\env\wildfly-10.0.0.Final\bin

## PDF 页 42

AI辅助编程环境接入模式
开发环境 能力接入层 大模型服务
n VS Code / IDE ←→ AI ←→
编程智能体 调用模式 模型部署模式
AI API
• Codex、Claude Code • Continue等开发插件 • Ollama本地模型运行
• IDE插件或客户端接入 • 连接DeepSeek、千问等API • 个人电脑或服务器部署
• 支持代码理解、生成与修改 • 支持多模型灵活切换 • 支持局域网共享服务
• 模型通常运行于云端 • 按需调用模型服务 • 数据可控、适合私有环境
实验运行环境： 、 和原 工程负责实际编译与部署。
n JDK 8 Tomcat 9.0.24 Cloud

## PDF 页 43

小结
主题：云计算平台（ 、 、 ）和环境的搭建、配置与部署机制
n SaaS PaaS IaaS
实验课程综述：目标、任务、架构
p
搭建基于物理 虚拟机集群 层环境与配置
p / IaaS
ü用
PowerDesigner16.5
设计并展现
IaaS
层环境
搭建 集成开发环境与平台
p J2EE
üJDK1.8 ， PowerDesigner16.5 ， MyEclipse2017
搭建掌握 中间件环境
p J2EE PaaS
üTomcat9.0 ， WildFly10.0 ， MySQL
服务器上部署软件方法
p SaaS
ü在
MyEclipse
上部署运行
JRE
、
Tomcat9.0
、
WildFly10.0
可选： 编程环境搭建与配置
p AI
ü搭建
AI
编程工具环境，并配置与上述开发环境集成适配的参数

## PDF 页 68

使用 进行 服务器集群建模
PowerDesigner IaaS
2. 绘制IaaS服务器集群图

## PDF 页 69

使用 进行 服务器集群建模
PowerDesigner IaaS
2. 绘制IaaS服务器集群图，示例图：
服务器 网络通讯能力
-N IPV4
服务器 防病毒、防火墙安全机制
-N
服务器 计算资源
IaaS -N
（ ， ， ）
N=1 2 …. 70

## PDF 页 70

使用 进行 服务器集群建模
PowerDesigner IaaS
服务器集群的服务模式
2. 绘制IaaS服务器集群图，示例图：IaaS

## PDF 页 81

搭建掌握J2EE PaaS中间件环境
2. 基于 PaaS 模式 MyEclipse 2017 面向服务开发环境

## PDF 页 89

搭建掌握J2EE PaaS中间件环境
1. 基于PaaS 模式SaaS 门户开发环境与平台
进入bin文件夹，双击“startup.bat”文件，打
开浏览器，地址栏输入“127.0.0.1:8080”或
“127.0.0.1:8088”，出现Tomcat欢迎界面后，
截图作为结果放入实验报告中。随后双击
bin文件夹中的“shutdown.bat”文件，停止
Tomcat服务。
注：若想修改Tomcat端口，打开安装文件
夹 下 的 conf/server.xml 文 件 ， 将 其 中 的
<Connector port="8080" 字 段 修 改 为
<Connector port="8088"即可。

## PDF 页 93

搭建掌握J2EE PaaS中间件环境
2. 基于PaaS 模式智慧医疗核心业务内核开发环境与平台
