# 本机运行复现证据 · 2026-10-16

本目录是该次操作的冻结证据；持续状态只维护在工作区 [项目统一进度](../../../项目统一进度.md)。汇总见 [summary.json](summary.json)。

- 构建：build.log、build-summary.json；真实HTTP集成：real-api-it.log；实时读取、原ZIP抽样与收藏往返：live-api.json。
- 首次部署/启动：deploy.log、startup.log；首次数据发布：initial-publication.json、import.log。
- 完整重启与再启动：restart-verification.json、startup-reuse.log、service-status.log。
- 浏览器：首页home.jpg、能力比较ability.jpg；浏览器控制台错误/警告0。
- 配置工具保护：peer-setup-verification.json；文档相对路径和链接检查：document-relative-links-check.json。
- 原始交付缺件清点：package-presence-20261015.json为前一天只读快照，缺失清单主要为历史二进制证据；本轮运行依赖与WAR/EAR已重新构建，不把这份旧清点当成现状。

日志包含当时真实安装/运行路径以便追溯；当前使用说明采用相对路径。口令只在本机私有.local文件，不在本目录。原数据包和必要staging继续作为导入溯源保留；没有复制第二套业务数据。
