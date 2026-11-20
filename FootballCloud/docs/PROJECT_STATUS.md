# 当前项目状态与历史版本

## 当前整合范围

- 门户通过 Tomcat、WildFly 远程 EJB 与 JPA／JNDI 访问 MySQL。英超统计、FC26 能力和模拟存档各自独立。
- 模拟市场与独立存档支持球员选取、谈判、交易和预算。个人空间可训练、查看伤情并在到期后确认康复。
- 英超现实负荷按球员最近场次及可选截止轮次计算。球队总览与个人档案使用同一球员时间线；个人伤情保存在存档内。
- FPL 同步支持定时、访问检查、待审和历史发布；由离线发布转入 FPL 较窄口径时先由管理员审核。训练助理沿用训练预览和确认，自助注册使用现有授权流程。
- SaaS 课程适配已接入局部 Bootstrap CSS、jQuery、领域云工厂、门户建造者和用户资料外观。现有页面布局、业务接口和 WildFly 实现继续使用原工程。对应的代码入口见 [架构](ARCHITECTURE.md) 和 [课程核查](COURSE_REQUIREMENTS.md)。

## 当前迁移

统一链为 V001–V019。V017、V018 对应伤病，V019 对应同步。配置、备份和预先使用旧同步迁移的数据库升级见 [运维指南](OPERATIONS.md)。

## 历史验证与当前验收

- [11 月上旬团队版本](https://github.com/QDD29/FootballCloud/blob/13c54ed/FootballCloud/docs/PROJECT_STATUS.md) 记录阵容、交易和训练的历史部署验收。
- [FPL 与训练助理分支记录](https://github.com/QDD29/FootballCloud/blob/ba8b734/FootballCloud/docs/PROJECT_STATUS.md) 保存同步、注册、训练助理及界面验证。
- [体能健康提交](https://github.com/QDD29/FootballCloud/blob/2482f0e/FootballCloud/docs/PROJECT_STATUS.md) 保存原风险评分和康复验收。
- SaaS 课程适配以 `fcc3e6f` 为基线。Java 8 全模块 `verify`、56 项 Node 回归和仓库检查通过。隔离 Tomcat、WildFly 与 MySQL 的 22 项 HTTP 用例结果一致。固定夹具浏览器对比覆盖 15 组场景，用户侧布局、内容、事件和操作请求记录一致。截图存在少量栅格像素差异。
- 各项课程要求与证据入口见 [课程核查](COURSE_REQUIREMENTS.md)。
