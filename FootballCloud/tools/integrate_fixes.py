from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
services=ROOT/'football-services/src/main/java/cloud/football/service'
def replace(path,old,new):
 p=services/path;s=p.read_text(encoding='utf-8')
 if old not in s:raise RuntimeError('Missing integration target: '+path+' '+old[:70])
 p.write_text(s.replace(old,new),encoding='utf-8')
replace('simulation/TransferServiceBean.java','String[] p=r.path.split("/");TransferOffer probe=repo.offer(p[2]);','String[] p=r.path.split("/");if(p.length<3||p.length>4)throw new DomainException("INVALID_INPUT","报价路由无效");TransferOffer probe=repo.offer(p[2]);')
replace('simulation/TransferServiceBean.java','TransferOffer o=repo.offer(probe.id);','TransferOffer o="GET".equals(r.method)?repo.offer(probe.id):repo.lockedOffer(probe.id);')
replace('simulation/TransferServiceBean.java','if(action.equals("PUT")){','if(action.equals("PUT")){Requests.method(r,"PUT");')
replace('simulation/TransferServiceBean.java','if(action.equals("DELETE")){','if(action.equals("DELETE")){Requests.method(r,"DELETE");')
for file in ['identity/IdentityServiceBean.java','personal/PersonalServiceBean.java','simulation/ScenarioServiceBean.java','simulation/TransferServiceBean.java']:
 replace(file,'@Stateless public class','@Stateless @LocalBean public class')
replace('personal/PersonalServiceBean.java','if(r.method.equals("GET"))return Json.ok(r,view(p,actor));repo.lock(p);','identity.requireWorkspace(actor,p.workspaceId);if(r.method.equals("GET"))return Json.ok(r,view(p,actor));repo.lock(p);')
replace('personal/PersonalServiceBean.java','if(r.method.equals("GET"))return Json.ok(r,repo.lineups(actor.id));','if(r.method.equals("GET")){List<Object> plans=new ArrayList<Object>();for(LineupPlan plan:repo.lineups(actor.id)){try{identity.requireWorkspace(actor,plan.workspaceId);plans.add(view(plan,actor));}catch(DomainException e){if(!e.code.equals("FORBIDDEN"))throw e;}}return Json.ok(r,plans);}')
replace('simulation/ScenarioServiceBean.java','if(r.parameter("position")!=null)','if(r.parameter("overallMin")!=null||r.parameter("potentialMin")!=null||r.parameter("attribute")!=null)throw new DomainException("ATTRIBUTE_UNINTERPRETED","此场景尚未固定已确认的FC能力关联");if(r.parameter("position")!=null)')
# Validate selected GAME base by public snapshot endpoint; no side effect in GET.
replace('simulation/ScenarioServiceBean.java','@EJB private SimulationRepository repo;','@EJB private cloud.football.service.game.GameServiceBean game;@EJB private SimulationRepository repo;')
replace('simulation/ScenarioServiceBean.java','s.gameSnapshotId=r.parameter("gameSnapshotId");','s.gameSnapshotId=r.parameter("gameSnapshotId");if(s.gameSnapshotId!=null){ApiRequest check=new ApiRequest();check.method="GET";check.path="/game/attribute-definitions";check.query.put("snapshotId",s.gameSnapshotId);check.requestId=r.requestId;game.handle(check,a);}')
print('Integrated review fixes')
