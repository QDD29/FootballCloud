# 2026-10-18 查询与展示改进 · 冻结验证证据

持续状态见工作区 [统一进度](../../../项目统一进度.md)；本轮汇总见 [summary.json](summary.json)。

- build.log/build-summary.json：Java8全模块verify，65项测试，0失败/错误/跳过。
- discovery-api.json：verify_discovery.py执行的19项真实只读查询与比较检查，数据版本未切换，无业务测试数据写入。
- browser-checks.json：首页外公共查询、详情、直接分页、能力预览/布局/坐标和阵容选人浏览器结果；独立测试页已关闭，用户页面保留。
- ability-layout.jpg：用户最新要求的球员目录在比较上方；ability-preview.jpg：预览卡；three-player-comparison.jpg/three-player-radars.jpg：A/B/C三人比较；team-overview.jpg/player-overview.jpg：概览；ranking-location.jpg：原榜单定位。
- deploy.log：后台及门户首次部署；portal-final-deploy.log：最终顺序与交互补强后的门户部署；final-health.log：服务链路UP。
- 六项Node回归程序位于工程tools中，覆盖原竞态和新增多范围、预览、发现、工作区分页；全部通过。市场/报价分页的场景数据回归使用真实控制器+延迟请求fixture，没有新建QA场景或执行成交，不能据此宣称真实交易端到端验收。

原始包、私有配置和数据库未重新初始化。运行工具沿用原课程环境，无新依赖下载。回滚文件保留于工程.runtime/backups。
