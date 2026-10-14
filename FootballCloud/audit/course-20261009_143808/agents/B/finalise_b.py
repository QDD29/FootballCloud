from pathlib import Path
import json, datetime

owned=Path(__file__).resolve().parent
root=owned.parents[3]
assert root.name=='FootballCloud', root
def ref(path, start, end=None, claim=''):
    p=root/path
    assert p.is_file(),p
    lines=p.read_text(encoding='utf-8-sig').splitlines()
    assert 1<=start<=len(lines) and (end is None or start<=end<=len(lines)),(p,start,end,len(lines))
    return {'path':str(p),'line_start':start,'line_end':end or start,'claim':claim,'quoted_lines':lines[start-1:(end or start)]}
portal='football-portal/src/main/java/cloud/football/portal/'
svc='football-services/src/main/java/cloud/football/service/'
persist='football-persistence/src/main/java/cloud/football/persistence/'
web='football-portal/src/main/webapp/'
contract='football-contracts/src/main/java/cloud/football/contracts/'
findings=[]
def add(id,title,kind,grade,requirements,evidence,scope,limits,fix=None,artifacts=()):
    findings.append({'id':id,'title':title,'kind':kind,'proposed_course_classification':grade,'requirements':requirements,'evidence':evidence,'verified_scope':scope,'verification_limits':limits,'minimum_remediation':fix,'artifacts':[str(owned/a) for a in artifacts]})

add('B-F01','已有 MEMBER 的前端添加/恢复请求缺 expectedVersion','confirmed_functional_defect','B',[],[
ref(web+'assets/personal.js',352,356,'POST member body lacks expectedVersion'),
ref(svc+'identity/IdentityServiceBean.java',20,20,'Existing non-OWNER membership update invokes Requests.version'),
ref(svc+'support/Requests.java',6,6,'Missing version raises INVALID_INPUT')],
'Unchanged compiled business method with MemoryIdentity; inactive existing MEMBER version 3 rejects frontend payload; version=3 control returns 200 active=true.',
'No production write, HTTP/session/CSRF/UI runtime or EJB/JPA container exercise; first-time member insertion is unaffected. expectedVersion is a project contract, not a separate teacher-prescribed field.',
'Expose authorized member/version read DTO; frontend send actual version for update/reactivation; define same-state idempotent semantics. Validate new/repeated/inactive/stale/unauthorized in isolation.',
['WorkspaceMemberContractProbe.java','run_contract_probe.ps1','contract-probe.log'])

add('B-F10','CloudServiceFactory 实际执行，但课程 Cloud/produce 抽象缺失','partial_course_pattern','B',['REQ-PATTERN-001','REQ-PATTERN-003','REQ-PATTERN-004','REQ-PATTERN-005'],[
ref(portal+'ApiServlet.java',6,7,'Factory initialized'),ref(portal+'ApiServlet.java',14,15,'Factory used by navigation and normal remote requests'),
ref(portal+'CloudServiceFactory.java',3,10,'JNDI proxy cache and role menus, not Cloud context domain production'),
ref(contract+'FootballRemote.java',3,3,'Single generic execute interface')],
'Eight production source trees scanned: no Cloud/ICloudService type or produce method; same-name factory is real service locator used in portal.',
'S1 p9 experiment 3 expressly requires factory usage; S4 s41 exact context/produce mechanism is course pattern evidence. A must determine mandatory depth and alternative forms. Four illustrated teacher business domains are not all mandatory for football.',
'Document football Cloud context and service selection responsibilities; implement or explicitly justify equivalent typed abstraction while keeping factory in actual request chain.',
['static-results.json','source-numbered.txt'])

add('B-F03','PortalBuilder/UserFacade 门户组合未实现，导航端点未被前端使用','partial_course_pattern','B',['REQ-PATTERN-002','REQ-PATTERN-006'],[
ref(portal+'CloudServiceFactory.java',10,11,'Hard-coded navigation construction'),ref(portal+'ApiServlet.java',14,14,'Local /navigation branch'),
ref(web+'index.html',30,44,'Hard-coded visible navigation'),ref(web+'assets/app.js',928,931,'Role-based hiding')],
'No PortalBuilder/UserFacade production type; no frontend /navigation consumer; page has visual components but no proven course builder/facade assembly.',
'Does not assert exact class names are compulsory: S3 p21-22/S4 s47-49 behavior equivalence must be evaluated from originals. Identity service/user profile alone is not builder proof.',
'Make a real user/workspace portal context and component assembly path, or demonstrate an equivalent implemented architecture against each course behavior.',
['static-results.json','ARCHITECTURE_CANDIDATES.md'])

add('B-F04','工作区成员/模拟范围隔离存在，完整组织业务线模型缺失','partial_architecture','B',['REQ-ARCH-005','REQ-ARCH-006'],[
ref(svc+'identity/IdentityServiceBean.java',7,11,'Active membership, owner checks, personal workspace creation'),
ref(persist+'identity/WorkspaceMember.java',3,8,'String workspace membership with version'),
ref(svc+'simulation/SimulationAccess.java',6,11,'Workspace/scenario/club/player/manager checks'),
ref(persist+'simulation/SimulationRepository.java',11,19,'Scope-filtered queries')],
'Production source implements logical workspace isolation, scenario owner and club managers; no Organization/Workspace entity or complete organizational directory/lifecycle/business-line product resource model.',
'Current production cross-tenant write tests not run; no claim of independent database/schema tenants. A should confirm which org semantics apply to chosen football topic.',
'Define real organization/workspace lifecycle and resource ownership scope if required; validate cross-workspace reads/writes and member revocation in isolated container/database.',
['static-results.json'])

add('B-F05','远程 EJB/JNDI 与 JPA/JTA 分层及门户实体隔离可追溯','implemented_architecture','A',['REQ-ARCH-001','REQ-ARCH-002','REQ-ARCH-003','REQ-ARCH-004','REQ-API-004','REQ-API-005'],[
ref('football-portal/pom.xml',1,1,'WAR dependencies'),ref('football-paas/pom.xml',1,1,'Two EJB modules in EAR'),
ref(portal+'CloudServiceFactory.java',7,7,'Remote naming lookup'),ref(svc+'FootballFacade.java',4,6,'Remote stateless EJB dispatch facade'),
ref('football-persistence/src/main/resources/META-INF/persistence.xml',2,2,'JTA managed datasource and 40 entities'),
ref(persist+'identity/IdentityRepository.java',3,4,'Stateless JPA repository')],
'Static module graph acyclic, zero portal persistence/domain/service/JDBC/EntityManager imports; fresh build project classes match deployed WAR/EAR; explicit RealApiIT read passed this round.',
'Grade A recommendation covers layer/remote/data access behaviors evidenced here, not all write transactions, all APIs or multi-machine/cloud platform operation. Current 14 GET server evidence is owned by parent.',None,
['static-results.json','artifact-comparison.json','real-it.log','real-it-result.json'])

add('B-F06','Java8 本轮隔离构建通过，与部署项目 class 全量一致','verified_build','A',['REQ-STACK-001'],[
ref('pom.xml',3,4,'Java8 and eight modules')],
'Temurin 1.8.0_504/Maven 3.9.16 offline verify exit0. WAR all2460/project7 and EAR all1175/project97 class bytes match deployed archives; all project major52. 1416 source inputs unchanged.',
'Whole archives differ in build metadata and should not be described as whole-hash equal. IDE use not verified here. Build is isolated, does not deploy or connect to DB.',None,
['maven-version.log','maven-verify.log','build-result.json','artifact-comparison.json'])

add('B-F07','49 项 verify 包含 1 skip；目录 fixture 原项独立补验通过','verification_accounting','A',[],[
ref('football-services/src/test/java/cloud/football/service/catalog/CatalogImportServiceTest.java',20,25,'Assume skip if relative catalog fixture absent'),
ref('pom.xml',12,12,'Surefire configuration')],
'Default 49 tests = 48 executed+1skipped, zero failures/errors. Isolation originally omitted fixture outside src. Seven fixture inputs copied into owned isolation; direct unchanged method completed with memory repository, no Assume skip.',
'Independent supplement 1pass is not a rewritten Maven verify 49/0skip. Explicit RealApiIT 1pass and Node three scripts separate. Default verify does not run *IT.',None,
['maven-verify.log','catalog-fixture-inputs.json','catalog-fixture-probe.log','catalog-fixture-probe-result.json','CatalogFixtureProbe.java','node-test-results.json'])

add('B-F08','后端身份/权限及门户 CSRF 有真实实施；全面越权验证未覆盖','implemented_security_with_runtime_boundary','D',['REQ-API-006'],[
ref(portal+'ApiServlet.java',8,11,'Origin, CSRF, session-token conversion and two exceptions'),
ref(portal+'ApiServlet.java',16,18,'Session rotate and invalidate'),ref(svc+'identity/IdentityServiceBean.java',6,6,'Token digest/expiry/revoke/active checks'),
ref(svc+'identity/IdentityServiceBean.java',23,23,'Login lock and 32-byte random token'),
ref('football-domain/src/main/java/cloud/football/domain/identity/Passwords.java',4,10,'PBKDF2 and token hashing'),
ref(svc+'support/Requests.java',9,11,'Backend auth/maintainer/admin guards')],
'Static implementation inspected, backend authorization separate from UI. Login and public comparisons POST are explicit CSRF exceptions.',
'Not all permission combinations, revocation races, cross-tenant writes or browser cookies were exercised this round; local http-remoting is not proof of public TLS.',
'Complete isolated role/workspace/CSRF negative tests against deployed container if security behavior must be experimentally demonstrated.',
['source-numbered.txt'])

add('B-F09','领域写操作有事务/锁/版本/回执设计，容器并发与回滚待验','unverified_runtime_quality','D',['REQ-API-006'],[
ref(svc+'FootballFacade.java',4,4,'Outer NOT_SUPPORTED'),ref(svc+'simulation/TransferServiceBean.java',13,13,'Scenario lock for writes'),
ref(svc+'simulation/TransferServiceBean.java',21,27,'Offer lock, permissions, receipt-before-version'),
ref(svc+'simulation/TransferServiceBean.java',36,42,'Flush/result/receipt and ownership transition'),
ref(svc+'simulation/TransferServiceBean.java',53,56,'Idempotency canonical request hash and receipt'),
ref(persist+'simulation/SimulationRepository.java',5,8,'Pessimistic locks'),
ref(persist+'simulation/CommandReceipt.java',4,9,'Receipt persistence schema')],
'Source defaults REQUIRED for domain EJB/repository; write-state/events/receipt share business invocation. Pessimistic locks plus version checks prevent many conflicts.',
'Memory tests/probe cannot prove JTA rollback/deadlock/competing commits/exactly-once behavior in WildFly/MySQL. Outer remote facade is not one long transaction.',
'Use isolated container/database for two-client races, rollback injection, duplicate key and same key/different payload checks.',
['source-numbered.txt'])

add('B-F02','浏览器没有保留命令 key 或读取命令回执以恢复未知结果','static_contract_gap','B',[],[
ref(web+'assets/simulation.js',339,343,'Action generates new randomKey'),ref(web+'assets/simulation.js',370,382,'Clock action uses new randomKey'),
ref(svc+'simulation/TransferServiceBean.java',18,18,'Commands receipt endpoint requires commandType'),
ref(svc+'simulation/TransferServiceBean.java',53,56,'Server receipt hash and idempotency')],
'No frontend /commands consumer; retries after ambiguous timeout cannot consult original receipt using a preserved key.',
'No production write or induced timeout; this is not proof of duplicate financial/registration mutation because state/version guards also apply. Teacher did not separately mandate this endpoint.',
'Retain command key across uncertain completion; query receipt with commandType; render definitive result before creating a new command.',
['static-results.json'])

add('B-F11','导入恢复为标失败而非续跑，发布与异步边界需准确陈述','implemented_pipeline_with_runtime_boundary','D',['REQ-ARCH-004'],[
ref(svc+'provenance/PublicationServiceBean.java',23,30,'Dedup/READY and locked active publication receipt'),
ref(svc+'provenance/PublicationServiceBean.java',33,33,'Nontransactional asynchronous dispatch'),
ref(svc+'provenance/ImportWorker.java',6,6,'Asynchronous NOT_SUPPORTED worker'),
ref(persist+'provenance/PublicationRepository.java',21,26,'Independent recovery/finish transactions'),
ref(svc+'provenance/ImportRecovery.java',16,18,'Startup marks interrupted import failed')],
'Hash/version guards, READY publish and failed-interrupted batch bookkeeping are real source; asynchronous import and final accounting not one cross-thread long transaction.',
'No current crash/restart write tests; no claim of automatic resumable import. Existing restart/import scripts were inspected, not executed against formal DB.',
'When runtime proof required, isolate DB/server and test failure at each import/bookkeeping boundary.',
['source-numbered.txt'])

add('B-F12','泛型 DTO/错误合同存在，独立强类型领域合同缺少','partial_contract_design','B',['REQ-API-006'],[
ref(contract+'ApiRequest.java',3,7,'Serializable generic request'),ref(contract+'ApiResponse.java',3,6,'Generic status/json response'),
ref(svc+'support/Json.java',5,13,'Strict body, canonical JSON, response envelope'),
ref(svc+'FootballFacade.java',20,21,'Error cause unwrap and HTTP mapping')],
'Explicit request metadata/v1 routing, serialization UID, envelopes and error mapping; remote API is generic method/path/body/query DTO, domain payload uses Map/JSON.',
'S5 service contract/binding/assembly diagrams are theory/design examples unless A establishes explicit deliverable. Does not claim SCA runtime or per-domain type safety.',
'Document domain schema/version/error/transaction semantics and reflect actual payloads; use typed domain DTOs where required by course pattern.',
['source-numbered.txt'])

add('B-F13','模拟来源与归属规则由后端执行，未混写现实/游戏域','implemented_domain_boundary','A',[],[
ref(svc+'simulation/ScenarioServiceBean.java',18,20,'Fixed published snapshots copied into simulation'),
ref(svc+'simulation/TransferServiceBean.java',30,42,'Reserve on accept, change simulated ownership on completion'),
ref(svc+'real/RealServiceBean.java',63,83,'Statistics and standings backend computation'),
ref(svc+'game/GameServiceBean.java',237,250,'Server comparison scope/attribute checks'),
ref(svc+'real/HistoricalAttribution.java',17,25,'Hash/identity/precondition guarded history correction')],
'Backend read composition, comparisons, simulated membership and guarded historical attribution inspected; frontend cannot decide rules merely by changing display.',
'This is current implementation strength, not an invented teacher requirement for specific football features. Full production write/provenance tests not rerun.',None,
['source-numbered.txt'])

add('B-F14','用户及会员更新返回的新版本是否可见待容器验证','static_uncertainty','D',[],[
ref(svc+'identity/IdentityServiceBean.java',19,20,'Update returns view without explicit flush')],
'@Version entity modified and view constructed without explicit flush in these branches.',
'Do not report stale version as confirmed defect: provider/container timing not exercised by current memory probe.',
'Isolated HTTP/container update then compare returned version with subsequent GET; flush before constructing version-bearing DTO if needed.',
['source-numbered.txt'])

result={'schema_version':1,'agent':'B','report':str(owned/'B_SOURCE_AUDIT.md'),'model_settings':{'model':'gpt-6.1-sol','reasoning_effort':'high','source':'parent assignment; no independent runtime introspection'},'root':str(root),'generated_at':datetime.datetime.now().astimezone().isoformat(),'classification_semantics':'Recommendations for parent A/B/C/D/E/F course matrix; originals and current runtime determine final grades. B=functional/implementation partial; D=not demonstrated in stated runtime scope; A=verified within stated boundary.','excluded':'Actual experiment reports and PowerDesigner native model content; never read or evaluated.','findings':findings,'verification':{'maven_default':{'tests':49,'failures':0,'errors':0,'skipped':1,'executed':48,'exit_code':0},'catalog_separate_supplement':{'original_method_passed':1,'exit_code':0,'original_verify_skip_preserved':True},'real_it_separate':{'tests':1,'failures':0,'errors':0,'skipped':0,'read_only':True,'current_after_server_restart':False},'node':{'scripts_passed':3,'mock_vm_not_browser':True},'artifact_comparison':{'war_classes':2460,'ear_classes':1175,'project_war':7,'project_ear':97,'all_equal':True,'source_inputs':1416,'changed_source_inputs':0,'whole_archive_equality_claimed':False},'sandbox':'First EAR build ZipFileSystem.checkWritable sandbox failure raw preserved; approved isolated reruns succeeded. First IT Permission denied: connect observed but raw log overwritten by passing rerun; do not claim preserved first-IT raw log.'}}
(owned/'findings.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
print('Validated',len(findings),'findings and',sum(len(f['evidence']) for f in findings),'existing source locations; findings.json written')
