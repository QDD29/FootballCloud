# 当前项目状态与历史版本

## 当前整合范围

- 门户通过 Tomcat、WildFly 远程 EJB 与 JPA／JNDI 访问 MySQL。英超统计、FC26 能力和模拟存档各自独立。
- 模拟市场与独立存档支持球员选取、谈判、交易和预算。个人空间可训练、查看伤情并在到期后确认康复。
- 英超现实负荷按球员最近场次及可选截止轮次计算。球队总览与个人档案使用同一球员时间线；个人伤情保存在存档内。
- FPL 同步支持定时、访问检查、待审和历史发布；由离线发布转入 FPL 较窄口径时先由管理员审核。训练助理沿用训练预览和确认，自助注册使用现有授权流程。

## 当前迁移

统一链为 V001–V019。V017、V018 对应伤病，V019 对应同步。配置、备份和预先使用旧同步迁移的数据库升级见 [运维指南](OPERATIONS.md)。

## 历史验证与当前验收

- [11 月上旬团队版本](https://github.com/QDD29/FootballCloud/blob/13c54ed/FootballCloud/docs/PROJECT_STATUS.md) 记录阵容、交易和训练的历史部署验收。
- [FPL 与训练助理分支记录](https://github.com/QDD29/FootballCloud/blob/ba8b734/FootballCloud/docs/PROJECT_STATUS.md) 保存同步、注册、训练助理及界面验证。
- [体能健康提交](https://github.com/QDD29/FootballCloud/blob/2482f0e/FootballCloud/docs/PROJECT_STATUS.md) 保存原风险评分和康复验收。
- 当前整合的实际检查结果记录在本次 PR。各项课程要求与证据入口见 [课程核查](COURSE_REQUIREMENTS.md)。
