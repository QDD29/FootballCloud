# 教师模板—实验报告与截图检查表

实际实验报告/PowerDesigner原生模型按用户要求排除。只保留原始要求与核验条件，D不是缺失。安装/当前独立运行证据可单列，不替代成果内容。

|编号|来源与栏目|验收条件|判定与边界|
|---|---|---|---|
|REQ-REPORT-001|S2 p1/封面|填写学生身份、班级、小组成员、日期及报告题目；保留教师评分评语区|D：用户明确排除实际实验报告和PowerDesigner原生模型；未核内容，不判不存在，也不沿用此前提取/旧报告相关结论。|
|REQ-REPORT-002|S2 p2/一/评分标准|每项实操结果对应截图，不能以网站截图代替IDE/模型/数据库截图|D：用户明确排除实际实验报告和PowerDesigner原生模型；未核内容，不判不存在，也不沿用此前提取/旧报告相关结论。|
|REQ-REPORT-003|S2 p2/一/实验目的|实验一含安装配置部署实操与报告；不是只有软件安装|B：平台实操部分已由当前Java栈/部署/查询证明；完整IDE指定操作D，实际报告内容D用户排除|
|REQ-LAB-001|S2 p2/二/1.1|安装完成且实际打开PowerDesigner工具|B：PowerDesigner16.5.3982安装已证；实际打开与截图未核|
|REQ-LAB-002|S2 p3/二/2.2–2.3|WCF与MyEclipse路线二选一；项目选择J2EE则按MyEclipse验收|A：项目实际选择J2EE/MyEclipse路线，模板明确与WCF二选一|
|REQ-LAB-004|S2 p3/二/2.3|实际MyEclipse安装成功界面截图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-005|S2 p3/二/2.3|MyEclipse Maven配置截图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-006|S2 p3/二/2.3|MyEclipse Startup/Shutdown配置截图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-007|S2 p3–4/二/2.4|真实数据库连接配置图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-008|S2 p4/二/2.4|真实数据库详情图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-009|S2 p4/二/3.1|Tomcat运行时欢迎页截图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-010|S2 p4/二/3.2|WildFly运行时欢迎页截图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-011|S2 p4/二/4.1|MyEclipse中实际配置Tomcat运行环境并截图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-012|S2 p4/二/4.1|由MyEclipse启动Tomcat并截Console|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-013|S2 p4/二/4.1|MyEclipse启动后真实Tomcat欢迎页|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-014|S2 p4/二/4.2|MyEclipse中实际配置WildFly Runtime并截图|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-015|S2 p4/二/4.2|MyEclipse启动WildFly并截Console|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-016|S2 p4/二/4.2|MyEclipse启动后WildFly欢迎页|D：实际报告截图排除；安装、CLI、Runtime配置及本轮网页均不能替代指定历史实操截图|
|REQ-LAB-017|S2 p4/二/3.3–3.4|VisualStudio SaaS及另一个智慧XXX内核环境是选做|F：模板标可选的Visual Studio SaaS/内核路线未选择|
|REQ-LAB-018|S1 p80|MyEclipse Startup and Shutdown自动启动项按图取消|D：IDE现有prefs不等于已逐菜单确认课件指定勾选项；未操作IDE|
|REQ-LAB-019|S1 p81|MyEclipse Maven选项按图取消|D：IDE现有prefs不等于已逐菜单确认课件指定勾选项；未操作IDE|
|REQ-REPORT-004|S1 p11|个人覆盖理论模式/SOA/SaaS/PaaS/IaaS并提交5次结果|D：用户明确排除实际实验报告和PowerDesigner原生模型；未核内容，不判不存在，也不沿用此前提取/旧报告相关结论。|
|REQ-REPORT-005|S1 p11|团队完整领域工程与人员分工|D：当前领域工程实现见ARCH/API；团队归属、分工及各人完整成果记录未取得，实际报告部分用户排除|
|REQ-REPORT-006|S3 p65|审计不自行估分；考勤/表现需外部实际记录|D：原文规则已提取；学生群昵称、考勤、评分、团队分工和反馈/提交记录未核验|
|REQ-REPORT-007|S3 p65|大作业内含团队考核、组设计文档、个人设计实施|D：原文规则已提取；学生群昵称、考勤、评分、团队分工和反馈/提交记录未核验|
|REQ-REPORT-008|S3 p67|课表大作业安排为12月24日|D：原文规则已提取；学生群昵称、考勤、评分、团队分工和反馈/提交记录未核验|
|REQ-REPORT-009|S1 p116|AI选做报告至少一次差异审查和人工修正证据|D：用户明确排除实际实验报告和PowerDesigner原生模型；未核内容，不判不存在，也不沿用此前提取/旧报告相关结论。|
|REQ-REPORT-010|S1 p114|交付截图和报告不得泄露真实密钥|D：用户明确排除实际实验报告和PowerDesigner原生模型；未核内容，不判不存在，也不沿用此前提取/旧报告相关结论。|
|REQ-REPORT-011|S1 p13/蓝色图中文字（已亲看原页图）|报告及提交记录可验证是否按模板并按时提交|D：用户明确排除实际实验报告和PowerDesigner原生模型；未核内容，不判不存在，也不沿用此前提取/旧报告相关结论。|
|REQ-REPORT-005-PACKAGE|S1 p11|当前源码与提交包一致性|B：20260929旧ZIP与当前index/app/media/架构说明hash不同；不是以日期推断|