import json,csv
from pathlib import Path
out=Path(__file__).parent
rows=[]
def add(id,src,loc,quote,meaning,attribute,stage,accept,conflict='',relations=''):
 rows.append(dict(requirement_id=id,source_id=src,locator=loc,quote=quote,context=loc,interpretation=meaning,attribute=attribute,applicable_stage=stage,acceptance=accept,relations=relations,ambiguity=conflict))
def r(id,loc,q,m,a='明确强制',accept='',conflict=''):
 add(id,'S2',loc,q,m,a,'实验一',accept or m,conflict)
r('REQ-REPORT-001','封面','学号： 姓名： 班级： 小组成员：','填写学生身份、班级、小组成员、日期及报告题目；保留教师评分评语区','指定栏目')
r('REQ-REPORT-002','一/评分标准','每个实验项目的每一项，按老师要求，完成实验结果，并把实验结果的截图进行拷贝','每项实操结果对应截图，不能以网站截图代替IDE/模型/数据库截图','评分项',conflict='90–99等是等级区间，不能凭空分配具体单项扣分')
r('REQ-REPORT-003','一/实验目的','要求学生能按理论教学要求，实现云服务工程开发与运行平台与环境','实验一含安装配置部署实操与报告；不是只有软件安装')
r('REQ-LAB-001','二/1.1','安装并打开PowerDesigner','安装完成且实际打开PowerDesigner工具','指定操作')
r('REQ-MODEL-001','二/1.2','使用PowerDesigner 进行 IaaS 服务器集群建模，绘制智慧XX云服务工程应用场景图','使用指定工具形成当前领域应用场景模型',accept='原生可编辑模型可打开并对应当前足球领域；截图可追踪到模型',conflict='DOC智慧XX允许领域替换；S1医疗案例无需照抄业务')
for i,(q,m) in enumerate([
 ('基础设层（高性能服务器+高速通讯网络+大规模的存储设备+动态分配技术）','场景模型包含基础设施与上述四要素'),
 ('虚拟化技术层','场景模型包含虚拟化层及其与基础设施/平台关系'),
 ('云计算平台层（IaaS+PaaS+SaaS）','场景模型包含三个云平台层并区别职责'),
 ('XXX云服务环境层（云服务组件集合+云服务接口）','场景模型含领域环境、组件集合及接口'),
 ('因特网','场景模型展示Internet通信关系'),
 ('用户（服务对象/客户+服务提供者/业务人员+服务监管者/管理机构人员+服务接口开发人员）','模型区分四类用户/角色及其访问关系')],2): r(f'REQ-MODEL-{i:03}','二/1.2',q,m)
r('REQ-MODEL-008','二/1.3','按需提供 70 台 IaaS 服务器','70节点及按需资源供给的模型/结果要求',accept='70节点计数、配置、连接可核对；图示N=70须说明实例范围',conflict='章节为建模、并要求绘制分布式计算逻辑，但措辞产生/按需提供/实体虚拟服务器可能包含实部署；应问老师实节点是否必交')
for i,(q,m) in enumerate([
 ('Intel i5 3.2GHz (3.2*2^10*2^10 次运算)','每节点CPU规格模型为Intel i5 3.2GHz'),
 ('Memory 4G','每节点4GB内存'),('100G Storage','每节点100GB存储'),
 ('Ipv4 Ipv6 网络','每节点IPv4和IPv6能力'),('Window OS','每节点Windows操作系统'),
 ('防火墙（反入侵+防病毒）','每节点防入侵、防病毒、防火墙机制'),('安全机房','安全机房环境'),
 ('70台服务器通过网络节点进行互联互通。','70节点经网络节点互通')],9): r(f'REQ-MODEL-{i:03}','二/1.3',q,m,conflict='模型交付明确；实部署程度同REQ-MODEL-008')
r('REQ-MODEL-017','二/1.3','绘制服务器集群的分布式计算和存储逻辑','可根据学习继续细化分布式计算存储逻辑','推荐')
r('REQ-MODEL-018','二/2.1','基于PaaS 模式 使用 PowerDesigner 基础软件的软件服务分析和设计环境','PaaS服务模式原生分析设计模型')
for i,(q,m) in enumerate([
 ('基础设施（硬件+操作系统+网络配置等）','PaaS模型含硬件/OS/网络基础'),
 ('运行时环境（.Net Frameword 或 J2EE Middleare）','PaaS模型含所选J2EE运行时'),
 ('软件开发平台（MyEclipse 或 Visual Studio）','PaaS模型含所选MyEclipse开发平台'),
 ('中间件（IIS+J2EE Web Middleware等）','PaaS模型含相应中间件职责及关系')],19):r(f'REQ-MODEL-{i:03}','二/2.1',q,m)
r('REQ-LAB-002','二/2.2–2.3','与2.3小节二选一 / 与2.2小节二选一','WCF与MyEclipse路线二选一；项目选择J2EE则按MyEclipse验收',conflict='S3通用课程双路线，与具体实验J2EE路线不冲突；不得强制全部.NET技术')
for i,(loc,q,m) in enumerate([
 ('二/2.3','MyEclipse安装成功界面截图','实际MyEclipse安装成功界面截图'),
 ('二/2.3','Maven 界面截图','MyEclipse Maven配置截图'),
 ('二/2.3','Startup and Shutdown 页面配置截图','MyEclipse Startup/Shutdown配置截图'),
 ('二/2.4','数据库连接页面配置图','真实数据库连接配置图'),
 ('二/2.4','数据库详情页面图','真实数据库详情图'),
 ('二/3.1','Tomcat 界面（127.0.0.1:8080 或 127.0.0.1:8088）','Tomcat运行时欢迎页截图'),
 ('二/3.2','WildFly界面（127.0.0.1:8080）','WildFly运行时欢迎页截图'),
 ('二/4.1','MyEclipse的Server Runtime Environments配置Tomcat界面','MyEclipse中实际配置Tomcat运行环境并截图'),
 ('二/4.1','使用MyEclipse打开Tomcat，Console 控制台截图','由MyEclipse启动Tomcat并截Console'),
 ('二/4.1','Tomcat 界面（127.0.0.1:8080 或 127.0.0.1:8088）','MyEclipse启动后真实Tomcat欢迎页'),
 ('二/4.2','MyEclipse的Server Runtime Environments配置WildFly界面','MyEclipse中实际配置WildFly Runtime并截图'),
 ('二/4.2','使用MyEclipse打开WildFly，Console 控制台截图','MyEclipse启动WildFly并截Console'),
 ('二/4.2','WildFly界面（127.0.0.1:8080）','MyEclipse启动后WildFly欢迎页')],4):r(f'REQ-LAB-{i:03}',loc,q,m,'指定操作')
r('REQ-LAB-017','二/3.3–3.4','（可选）','VisualStudio SaaS及另一个智慧XXX内核环境是选做','可选')
def s(id,src,loc,q,m,a,stage,accept='',conflict=''):
 add(id,src,loc,q,m,a,stage,accept or m,conflict)
for id,loc,q,m,c in [
 ('REQ-STACK-001','p19/20/30/43/116','JDK1.8；java 与 javac 均显示1.8','构建及运行使用Java8，java/javac版本可核对','p30混java_ee_sdk6u2下载名；1.8.0_341是路径/例图补丁，不足以判定每人必须该补丁'),
 ('REQ-STACK-002','p19/20/32/42/43/87–89','TOMCAT9.0；Tomcat9.0.24','Tomcat9系列；原Cloud AI路线具体9.0.24','p32下载Tomcat7.0.26却路径9.0.24；p88下载页图9.0.50；主版本9明确，补丁是否唯一须确认'),
 ('REQ-STACK-003','p19/20/35/43/90/104–110','Wildfly10.0(JBOSS)','WildFly10 J2EE业务容器','p35下载JBoss6.1但目录WildFly10且错写TOMCAT_HOME；p90/105/106明确WildFly10.0.0Final'),
 ('REQ-STACK-004','p19/20/37/43/73–81','MyEclipse2017','J2EE路线MyEclipse2017配置构建与部署','截图有2021界面复用；2017主要求明确，升级替代需确认'),
 ('REQ-STACK-005','p19/24/82–85','MySQL56；MySQL5.6','MySQL数据库及连接存储环境','S2只写MySQL未定版；S1指定5.6需保留版本差异，不能用技术兼容代替课程认可'),
 ('REQ-STACK-006','p19/82–85','SQLyog','按SQLyog工具操作数据库连接与详情截图','DOC没有指定SQLyog名称，等价GUI截图可行否需确认'),
 ('REQ-STACK-007','p19/20/81','MAVEN','Maven构建能力及IDE配置','S1 p81明确配置截图、全部勾选取消'),
 ('REQ-STACK-008','p43/46–50','PowerDesigner16.5','PowerDesigner模型工具','S3p71/S4s5/S5p90参考教程16.7；教程版本不是直接替代批准')]:s(id,'S1',loc,q,m,'指定操作','实验一',conflict=c)
s('REQ-LAB-018','S1','p80','所有勾选的项目全部去掉，不勾选任何项目','MyEclipse Startup and Shutdown自动启动项按图取消','指定操作','实验一')
s('REQ-LAB-019','S1','p81','所有勾选的项目全部去掉，不勾选任何项目','MyEclipse Maven选项按图取消','指定操作','实验一')
s('REQ-LAB-020','S1','p30','JAVA_HOME；CLASSPATH；PATH','JDK安装/环境变量配置并能在构建与运行使用','指定操作','实验一',conflict='路径是示例，可使用不同实际安装路径；CLASSPATH是否严格照配需与实际构建分开')
s('REQ-LAB-021','S1','p89','随后双击...shutdown.bat...停止Tomcat服务','Tomcat启动/验证/停止实验步骤','指定操作','实验一',conflict='本轮审计只读不为取证停正式服务；历史实操需证据')
s('REQ-LAB-022','S1','p103/110','选择Stop，停止Tomcat/关闭WildFly','在MyEclipse中启动验证并停止两服务','指定操作','实验一')
s('REQ-ARCH-001','S1','p9/10','实验三...Tomcat；实验四...WildFly；实验五...JNDI JPA','分层真实实现：Tomcat门户→WildFly业务接口→JNDI/JPA数据库','明确强制','实验三至五/大作业',accept='代码/配置/产物/跨容器业务实际调用共同证明')
s('REQ-PATTERN-001','S1','p9/实验三','创建Web项目，运用CloudServiceFactory设计模式编写SaaS层用户页面','课程工厂机制真实参与SaaS页面组装','明确强制','实验三/大作业',accept='工厂有职责/输入输出/调用者且进入运行链，不能只类名存在')
s('REQ-MODEL-023','S1','p9/实验二','使用PowerDesigner设计云服务工程实施方案','实验二详细实施方案模型','明确强制','实验二/大作业')
s('REQ-MODEL-024','S1','p9/实验四','使用PowerDesigner设计PaaS层开发环境与平台','PaaS开发环境模型与实现一致','明确强制','实验四/大作业')
s('REQ-API-001','S1','p9/实验四','在PaaS Application中创建PaaS组件','PaaS组件真实创建与实现','明确强制','实验四/大作业')
s('REQ-API-002','S1','p9/实验四','PaaS组件API的设计与定义','服务API契约可核查','明确强制','实验四/大作业',accept='操作签名/输入输出/错误条件及实现与文档对应')
s('REQ-API-003','S1','p9/实验四','PaaS组件API的实现','API实际业务实现','明确强制','实验四/大作业')
s('REQ-API-004','S1','p9/实验四','PaaS组件的本地/远程接口开放','本地/远程接口按场景开放','明确强制','实验四/大作业',conflict='斜线是否必须两种都有待确认，实验五远程明确')
s('REQ-API-005','S1','p9/实验五','远程访问PaaS组件的远程接口','门户跨容器真实远程访问服务','明确强制','实验五/大作业')
s('REQ-ARCH-002','S1','p9/实验五','使用JNDI连接数据库','业务数据源通过JNDI定位并使用','明确强制','实验五/大作业')
s('REQ-ARCH-003','S1','p9/实验五','使用JPA机制操作数据库','JPA持久化参与实际数据库操作','明确强制','实验五/大作业')
s('REQ-ARCH-004','S1','p9/实验五','综合集成','门户/组件/持久化贯通的综合集成','明确强制','实验五/大作业')
s('REQ-REPORT-004','S1','p11','每人都需要实现以上工作，将实现的结果放在1-5次实验报告中','个人覆盖理论模式/SOA/SaaS/PaaS/IaaS并提交5次结果','明确强制','实验一至五/个人成果',conflict='S2封面Lab#6与5次实验冲突，不可据其多造第6次任务')
s('REQ-REPORT-005','S1','p11','组织小组成员合作，完成在特定场景...下的完整云服务工程','团队完整领域工程与人员分工','明确强制','课程大作业')
s('REQ-REPORT-006','S3','p65','课堂表现与出勤占10%；实验...20%；课程项目设计...70%','课程评定类别及权重按原文记录','评分项','课程整体',accept='审计不自行估分；考勤/表现需外部实际记录')
s('REQ-REPORT-007','S3','p65','团队团队考核20%；项目小组成果（设计文档）30%；个人（项目系统设计及实施）50%','大作业内含团队考核、组设计文档、个人设计实施','评分项','课程大作业')
s('REQ-REPORT-008','S3','p67','12.24 ... 综合实验/大作业','课表大作业安排为12月24日','课程安排','课程整体',conflict='课程安排不能当精确文件提交截止；未给上传渠道/命名格式')
s('REQ-DOMAIN-001','S3','p69','E-旅游/文化/体育等','体育领域是可选领域，足球云有范围依据','明确选题范围','课程大作业',conflict='明确允许体育，不等同足球具体范围已获选题确认；不据此免除课程模式/组织建模')
s('REQ-ARCH-005','S3','p9/21/22','Multi-Tenants；Multi-Organizations；多租户管理服务与模型实施；多组织...实施','领域云需组织/租户服务模型与实施','课程核心内容','课程大作业',accept='组织身份、成员授权、租户隔离及运行路径；普通登录与20队目录不自动等价')
s('REQ-ARCH-006','S3','p18–22','E-Organization；E-BusinessLine；E-Product/Service/Resource','领域组织、核心业务线与产品资源服务模型/实现','课程核心内容','课程大作业')
s('REQ-PATTERN-002','S3','p21/22','门户构建者模式；用户门户外观设计模式实施','PortalBuilder及UserFacade实质职责','课程核心内容','课程大作业',accept='Builder按用户/上下文装配门户；Facade提供用户角色/服务访问统一外观，运行触发',conflict='原具体类形式见S4s47，但五材料无完整方法签名；行为等价形式需老师确认')
s('REQ-PATTERN-003','S4','原s41','Cloud...上下文引用机制','Cloud提供云环境上下文引用','建模理论/课程模式','课程大作业',conflict='缺原Cloud工程不能臆造其实现契约；S1p42明确原工程路线需查证')
s('REQ-PATTERN-004','S4','原s41','ICloudService...组件接口...Cloud提供上下文引用机制...领域云服务','领域云服务抽象接口语义','建模理论/课程模式','课程大作业',accept='接口/上下文/领域服务对应；命名同异不独自定结论')
s('REQ-PATTERN-005','S4','原s41','CloudServiceFactory...至少包括企业云、教育云、医疗云、政府云...produce','工厂produce具体领域云服务','建模理论/课程模式','课程大作业',conflict='至少四领域为理论Cloud框架定义；S1p9指定工厂而S3p69每组一个领域，不能直接把四行业业务全列足球必做，需确认工厂抽象支持要求')
s('REQ-PATTERN-006','S4','原s47/48','Header, Footer, ServicePortfolio, ContentNav, Workplace...PortalBuilder...UserFacade','门户结构及Builder/UserFacade定义','建模理论/课程模式','课程大作业')
s('REQ-API-006','S5','p35–38/57/87/89','服务合约接口设计...安全模式...绑定模式...例外...集成和装配','服务契约与接口/安全/绑定/异常/组合职责的评估依据','理论介绍/设计示例','通用理论/课程工程',conflict='不能把理论列的全部SOAP/UDDI/WSDL/WSFL/BPEL直接当足球项目必须协议')
s('REQ-ARCH-007','S4','原s65/67–72','客户端层...服务器端组件层...EJB层...企业信息系统层','J2EE多层技术职责及容器服务','理论介绍','J2EE路线',accept='门户不直接数据库；EJB承担商务逻辑、容器事务、安全、资源管理')
s('REQ-MODEL-025','S4','原s8–28/38–39','绩效/业务/技术/组件/数据参考架构；PowerDesigner十类模型','多维参考模型及PowerDesigner模型分类','理论介绍','通用理论',conflict='未见要求每人全部PRM/BRM/SRM/TRM/DRM和十类模型都提交；不得据理论列举判全部缺失')
s('REQ-MODEL-026','S4','原s32–36','用例图/类图/组件图/部署图/序列图/14种视图','UML建模方法学习和按需应用','理论介绍/学习安排','通用理论',conflict='备注s36明确并非所有图形都适用/需要；十四图全交无明确依据')
s('REQ-LAB-023','S4','原s7','MyEclipse负责原项目构建和部署；VS Code＋Cline负责AI对话、代码修改和差异审查','AI工具链仅辅助，原项目构建部署职责依课程工具链','可选路线内指定操作','AI选做',conflict='S1p42同时Codex/Claude客户端/API/Ollama路线可选，不能只限Cline')
s('REQ-LAB-024','S1','p9/43/112–116','可选（创新）：AI辅助编程环境；实验报告须包含环境、AI分析、差异审查和部署结果','AI选做及其证据闭环','可选；选后验收','AI选做',conflict='p116统一验收看似无条件，p9/43可选明确；是否所有学生都必须AI需确认')
s('REQ-LAB-025','S1','p112/116','先给出不修改文件的实施计划','AI首先读取分析工程，先计划后改','选做内指定操作','AI选做')
s('REQ-REPORT-009','S1','p116','包含一次差异审查和一次人工修正','AI选做报告至少一次差异审查和人工修正证据','选做内指定操作','AI选做')
s('REQ-LAB-026','S1','p42/116','原 Cloud 工程负责实际编译与部署；代码通过原工具链编译，部署后入口可访问','AI成果使用原Cloud与工具链编译部署验证','选做内指定操作','AI选做',conflict='原Cloud工程未附于五资料，适配/重建是否允许待确认；截图CampusCloud.class是例图不能独立强制类名')
s('REQ-REPORT-010','S1','p114','任何截图和实验报告都不得显示真实密钥','交付截图和报告不得泄露真实密钥','明确强制','所有截图及报告')
s('REQ-API-007','S1','p27','J2SE, JDBC, Servlet/JSP, EJB, JNDI...JTA','J2EE路线核心API范围','课程技术介绍','J2EE路线',conflict='EJB/JNDI/JPA有实验专门要求；Applet/Jmail/JMS/JTA均不能仅因列表就认必做独立业务；事务需检查实现职责')
s('REQ-DOMAIN-002','S1','p4–7；S3p59–63','课程设计项目选题（示例）','医疗/光伏/节能/企业/防疫为领域案例','示例/特定选题内要求','相应选题',conflict='其他领域具体功能不自动适用足球；体育选题有S3p69支持')
s('REQ-STACK-009','S1','p19；S4s53/54/57；S3p53','Weblogic(可选), .Net Framework(可选)...ANT...GIT','其他软件及协议按对应路线/教材示例解释','理论/可选','通用理论',conflict='不可要求足球同时Spring/WCF/OSGI/WebLogic/Hadoop/Ant全部采用')
s('REQ-REPORT-011','S1','p13/蓝色图中文字（已亲看原页图）','成果交付物：Cloud Service Engineering-Lab 1 Report（试填模板）；成果交付时间：2026.10.7','实验一按模板交报告，原给定交付日期2026-10-07','明确强制','实验一',accept='报告及提交记录可验证是否按模板并按时提交',conflict='用户排除实际报告，本轮不判断是否提交或逾期；不同于S3p67大作业课表安排')
s('REQ-TEAM-001','S3','p69','每个团队10-11人，每个团队确定一个选题','团队人数与唯一选题要求','课程组织要求','课程整体',accept='教师确认的团队名单及选题记录',conflict='S3写6团队，S5p4写5Team；总团队数冲突不等于本团队不合格')
s('REQ-TEAM-002','S3','p69','设置1名团队负责人；设置1名学术（副）组长；团队下设5-6个小组，每小组1-2人','团队负责人、学术副组长和小组分工结构','课程组织要求','课程整体',accept='团队组织与人员分工记录，不以业务账号角色替代')
s('REQ-TEAM-003','S3','p69/71','讨论确定团队构建、选题、人员分组分工方案，下周二（9月15日）前反馈','团队构建、选题及初步分工反馈期限2026-09-15，可后续优化分工','明确强制','课程整体',accept='团队方案与反馈记录；本轮未读取行政记录，不推断逾期')
s('REQ-COURSE-001','S3','p2','请把昵称设置为：实名+学号','课程群昵称格式','课程行政要求','课程整体',accept='课程群记录；源代码不能证明')
s('REQ-COURSE-002','S3','p65','考勤共计为15次，全勤60分，缺席1次扣8分，迟到与早退、病假、事假各扣4分','考勤评分细则','评分项','课程整体',accept='教师考勤记录；软件审计不估分')
s('REQ-COURSE-003','S3','p65','平时表现40分，考核点：积极主动合作、组织小组成员开展讨论、发言和提问','课堂参与合作表现评分','评分项','课程整体',accept='教师课堂记录与团队协作事实；源码不能证明')
s('REQ-COURSE-004','S3','p65','由考核环节1、2、3、4、5的平均成绩确定，占总成绩20%（含期中成绩，占总成绩的10%）','五环节实验评分与期中计入规则','评分项','实验一至五',accept='五环节各20分，按教师记录核算；不自行编制扣分权重')
s('REQ-ARCH-008','S4','原s45','任何机构基本信息（包括基本信息、记录、信息变动/更新、档案…..）的采集、录入，形成机构的数据目录；组织分类、量化管理；组织的认证、授权、上线','组织云目录及组织服务生命周期的设计依据','课程模式展开','课程大作业',accept='按足球领域说明组织目录、入驻及授权；是否全部企业组织步骤强制需教师确认',conflict='结合S3p21/22的组织模式实施要求；不把图中每类企业部门作为足球必做')
s('REQ-ARCH-009','S4','原s48','E-Product入库管理服务（分类、录入、采集、查询、….）；E-Product上架管理服务（定价、优惠、…….）；E-Product电子商务服务（查找/搜寻/过滤、查询、选择、订单、配送、…..）','电子商务线产品服务过程示例','特定业务线示例','选择电子商务业务线时',accept='已选择业务线应有契约/流程/实现对应；足球业务可适配为赛事、报名等领域服务',conflict='未给足球具体功能清单，不强制足球电商配送营销全部上线')
s('REQ-API-008','S4','原s80/SmartArt data1,data2；已单页视觉复核','Service Contract；Fault Contract；Data Contract；Message Contract；绑定、事务、编码、安全、信赖、传输','WCF服务端点Address/Binding/Contract及契约分类教学','理论介绍/特定路线','WCF路线/服务契约学习',accept='选WCF时按端点契约说明；J2EE可借鉴契约职责，不强制WCF部署',conflict='SmartArt正文抽取漏字，原XML与图共同补齐；二选一路线不能升级全部WCF技术必做')
s('REQ-COURSE-005','S3','p71','按照网页中的教程完成Java开发环境的配置和基础语法的学习','Java开发环境配置及基础语法学习安排','学习安排','课程整体',accept='实验实操和学习记录；链接仅学习参考，未提供的网页内容不新增课程硬要求')
# S2 精确分页：章节为原定位，页号来自同源校验后的四页Word派生PDF。
for x in rows:
 if x['source_id']=='S2':
  loc=x['locator']; page=1 if loc=='封面' else 2 if loc.startswith('一/') or loc in ('二/1.1','二/1.2') else 3 if loc.startswith(('二/1.3','二/2.1','二/2.2','二/2.3')) else '3–4' if loc=='二/2.4' else 4
  x['locator']=f'p{page}/{loc}'
  x['context']=x['locator']
  if x['requirement_id']=='REQ-REPORT-001':x['quote']='学号： 姓名： 班级： 小组成员： 2026年 月 日'
  if x['requirement_id']=='REQ-LAB-008':x['locator']='p4/二/2.4';x['context']=x['locator']
(out/'requirement-candidates.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding='utf-8')
with (out/'requirement-candidates.csv').open('w',newline='',encoding='utf-8-sig') as f:
 w=csv.DictWriter(f,fieldnames=rows[0].keys());w.writeheader();w.writerows(rows)
print(len(rows))
