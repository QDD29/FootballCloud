from pathlib import Path
import json,datetime,hashlib
R=Path(__file__).resolve().parents[1]; workspace=R.parents[2]
review=R/'agents/A/REVERSE_REVIEW.md'
if not review.exists():raise RuntimeError('Reverse review required before finalization')
summary=json.loads((R/'audit-summary.json').read_text(encoding='utf8'))
summary.update(status='completed within user-defined scope; actual reports and PD models excluded',completed_at=datetime.datetime.now().astimezone().isoformat(),reverse_review='agents/A/REVERSE_REVIEW.md',final_validation='evidence/deliverable-validation.json')
(R/'audit-summary.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf8')
report=R/'01_AUDIT_REPORT.md'
text=report.read_text(encoding='utf8')
text+='\n\n最终反向复核已完成：A确认104母项完整纳入124行，四处分类/复合项问题已修正，详见agents/A/REVERSE_REVIEW.md。主Agent复核决定性原图、源码和运行证据，并完成字段/路径/原件及源码未改校验。范围内审计完成不等于课程整体通过；D/E继续保留。\n'
report.write_text(text,encoding='utf8')
progress=workspace/'项目统一进度.md';text=progress.read_text(encoding='utf-8-sig')
start=text.index('本节为当前状态入口。'); end=text.index('### 课程审计停止断点',start)
new='''本节为当前状态入口。**2026-10-09 课程符合性审计已完成并通过要求提取Agent的反向复核；没有实施业务整改。**实际实验报告和PowerDesigner原生模型按用户要求排除。下方停止/恢复记录保留历史，不是当前停止指令；此前数据与头像验收不代替本次课程结论。

### 课程审计最终交付 · 2026-10-09（Asia/Hong_Kong）

- 总报告：[01_AUDIT_REPORT.md](D:/云服务工程项目/FootballCloud/audit/course-20261009_143808/01_AUDIT_REPORT.md)；完整矩阵：[05_TRACEABILITY_MATRIX.csv](D:/云服务工程项目/FootballCloud/audit/course-20261009_143808/05_TRACEABILITY_MATRIX.csv)。审计目录01–14覆盖全部14类交付物，保留五类架构图、命令日志及原始资料提取。
- 五份教师资料368页/幻灯片完整正文/全部页面图像/PPT备注与隐藏页已覆盖；104独立母项加20原子验收子项，共124行23字段。A21/B22/C3/D69/E3/F6，父子项重叠，不按行数计算通过率或课程得分。OCR已生成但未声称逐文件全文读完；联系图不等于每页细字全放大。DOC新PDF导出失败，使用同原件SHA/正文核验一致的历史派生PDF重新渲染，限制如实记录。
- 已证：Java8u504、Tomcat9.0.24、WildFly10.0.0.Final以及EJB/JNDI/JPA/MySQL真实只读链。门户不直连DAO，八模块无依赖环。MySQL5.7.44与课件5.6替代待老师确认；IDE安装及Runtime配置有证据，当前工程IDE实操仍D。
- 明确差距：领域工厂produce实质缺失、PortalBuilder装配行为缺失；已有MEMBER更新前端缺expectedVersion已内存复现。组织治理映射与契约部分符合；后端回执已有，前端未知命令结果恢复待补，不冒称发生重复成交。旧20260929 ZIP重点文件与当前不同，交付一致性需确认。
- 隔离verify14:53:19退出0，49测试/0失败/0错误/**1跳过**（实际48执行）；跳过原测试独立fixture补验1通过，不改写verify原结果。显式只读RealApiIT1通过、Node三项VM/mock回归通过。新WAR2460/EAR1175 class逐个与部署一致；不宣称新旧整包hash相同。
- 用户说明先前忘启动后已启动：17:42–17:54共20GET、真实浏览器比赛/球员/能力页面及两容器requestId链验证完成；17:51数据源连接池success。启动前连接拒绝不是项目缺陷。Tomcat根404/应用200与WildFly根200分开记录；没有为截图更改部署或停机。
- 五原件SHA和1416源码输入最终复验无变更。本轮未改正式源码、业务数据库、部署配置、实际报告或原生模型。所有模型/实际报告内容结论D用户排除，不因未审判缺失；事务回滚/并发/恢复、跨租户已认证写入等未本轮实测，保留D。
- A反向复核：[REVERSE_REVIEW.md](D:/云服务工程项目/FootballCloud/audit/course-20261009_143808/agents/A/REVERSE_REVIEW.md)。四处分类/复合项已修正；最终结构校验见evidence/deliverable-validation.json。B/C最终报告在同目录agents/B、agents/C。
- 后续：先按13确认MySQL替代、指定模式形制/四领域、70节点、原Cloud及时间口径；按12建议另轮实施真实工厂/Builder、成员契约修复、IDE隔离验收和交付一致性整理。本次审计完成不代表课程全部符合。

'''
progress.write_text(text[:start]+new+text[end:],encoding='utf8')
paths=[p for p in R.glob('*') if p.is_file() and (p.name[:2].isdigit() or p.name in ['README.md','audit-summary.json'])]
paths += [p for p in (R/'evidence').rglob('*') if p.is_file()]
paths += [review,R/'agents/B/B_SOURCE_AUDIT.md',R/'agents/B/findings.json',R/'agents/C/C_FINAL_HANDOFF.md',R/'agents/C/C_ENV_DELIVERY_AUDIT.md']
index=[dict(path=str(p.relative_to(R)),bytes=p.stat().st_size,sha256=hashlib.sha256(p.read_bytes()).hexdigest()) for p in paths]
(R/'FINAL_DELIVERY_HASHES.json').write_text(json.dumps(index,ensure_ascii=False,indent=2),encoding='utf8')
print('completed; indexed',len(index),'files; progress',progress)
