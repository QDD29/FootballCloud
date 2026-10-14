# C 子审计交付

完成允许范围的环境、IDE配置、部署包与交付ZIP核对及证据复核。未修改源码、部署配置或正式数据库，未控制正式服务，不派生Agent。实际实验报告、截图内容、PowerDesigner原生模型及旧范围提取件继续排除D，不用于结论。

主要报告：C_ENV_DELIVERY_AUDIT.md。机器可读交付：stack-findings.json、stack-specification-crosswalk.json、requirement-evidence-crosswalk.json、evidence-index.json、remediation-and-questions.json、model-findings.json、report-findings.json、screenshots-findings.json。

36个证据编号的绝对路径和行号全部存在/有效，验证结果reference-validation.json为all_valid true。REQ使用A候选清单，适用性仍由主Agent作最终复核。安装版本A、IDE操作D、用户排除报告/模型D分别保留，不能按复合栏目自动提升A或以排除认缺项。

最新服务证据：restarted-process-ports-20261009_175152.json，观测17:51:53+08。Tomcat9628(8088)、WildFly27644(8080/9990)、MySQL28088(3306)，两个Java服务真正JDK8u504；数据源enabled/pool test均true，见restarted-datasource-test.txt。17:36无监听仅用户忘记启动时点，非项目缺陷，旧快照未覆盖。C不以GET成功代替全业务验收，主Agent运行链另外记录。

补齐规范对照：JavaEE API7 provided；Servlet描述符3.1、TomcatAPI4.0；JSP容器2.3但portal webapp无.jsp；EJB3.2；JPA2.1/Hibernate5.0.7；JTA1.2/JTA PU；JDBC驱动5.1.49/JDBC4.2；FootballDS READ_COMMITTED配置。JSP/JTA独立业务并非从理论列表自动强制。WildFlyServlet jar文件/Implementation-Title3.1与ManifestSpecification3.0本身不一致，保留原字段，门户使用Tomcat不受该标签直接判缺陷。

待主Agent整合：MySQL5.7替代5.6、Java进程级变量替代全局指定操作、AI选做原Cloud/MyEclipse路线适用、70节点实部署范围待老师；当前ZIP内容过时已按hash证实，应给重打包建议不自行整改。B负责新构建class与部署比较，C不重复。主Agent/A反向审查完成前不声称整个课程审计完成。
