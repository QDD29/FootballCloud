# 课程材料技术要求核读

## PDF来源与提取

已读取本目录中的3份PDF，按PDF技能通过pdfplumber抽取明确相关页，并用Poppler渲染18个关键页到 `rendered_pages/`。文本摘录：`technical_page_text.md`；渲染清单：`render_manifest.json`。PDF页码按文件页序（从1起）。

- C0《C0云服务工程概述（Overview）20260910.pdf》共72页：p46、p52。强调SaaS/PaaS/IaaS、SOA、服务契约/端点/绑定/托管/事务及系统生命周期；环境示例包括J2EE/MyEclipse、Tomcat/JBoss/WebLogic与数据库。
- C1《C1云服务工程概述与基础20260917 (1).pdf》共91页：p87、p89。p89讲服务互操作/集成与SCA服务契约接口、安全、绑定、异常和集成组合模式。它是教学内容，不能推出本项目必须部署UDDI等注册中心。
- 实验1《1 云计算平台和环境的搭建、配置、与部署机制20260924 (1).pdf》共117页：p9-10安排实验2 SaaS Web/门户、实验3 CloudServiceFactory与Tomcat、实验4 PaaS组件/API/本地远程接口、实验5远程访问/JNDI/JPA/综合集成。p19-20及p42-43给出Java基线JDK8、MyEclipse 2017、Tomcat9、WildFly10、Maven、MySQL；p89给Tomcat欢迎页截图的课程报告步骤。p30/32/35是旧版本安装路径/配置截图，执行时以已存在兼容环境为准。
- 实验1 p68-70的70节点图是PowerDesigner的示例模型，不能解释成实际部署了70台服务器；PowerDesigner/课程报告与代码运行分开登记。

这些材料规定课程架构背景和实验安排；具体依赖协议仍以工程已选Java EE路线及当前容器兼容为准。

## 模板DOC缺口

《学号_姓名_班级一Cloud Service Enginee (1).doc》是旧式DOC文件，不是DOCX。尝试Windows Word COM只读抽取失败，系统返回0x80070520（Word COM未能取得登录会话）。本环境没有可用的Word/LibreOffice/antiword提取器。故未声称已读取模板；模板第3-5页的既有摘要仅来自交接文档，需以后在有DOC读取器的环境补审。
