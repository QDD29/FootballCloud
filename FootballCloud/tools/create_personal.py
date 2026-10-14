from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
def write(p,s):
 p=ROOT/p;p.parent.mkdir(parents=True,exist_ok=True)
 if p.exists():raise RuntimeError(str(p))
 p.write_text(s,encoding='utf-8')
write('football-persistence/src/main/java/cloud/football/persistence/personal/Favorite.java','''package cloud.football.persistence.personal;
import javax.persistence.*;
@Entity @Table(name="usr_favorite",uniqueConstraints=@UniqueConstraint(columnNames={"ownerId","type","subjectId"})) public class Favorite {
 @Id @Column(length=80) public String id;
 @Column(length=80,nullable=false) public String ownerId;
 @Column(length=20,nullable=false) public String type;
 @Column(length=160,nullable=false) public String subjectId;
 @Column(length=120,nullable=false) public String dataVersion;
 public long createdAt;
}
''')
write('football-persistence/src/main/java/cloud/football/persistence/personal/LineupPlan.java','''package cloud.football.persistence.personal;
import javax.persistence.*;
@Entity @Table(name="usr_lineup") public class LineupPlan {
 @Id @Column(length=80) public String id;
 @Column(length=80,nullable=false) public String ownerId,workspaceId;
 @Column(length=150,nullable=false) public String name;
 @Column(length=12,nullable=false) public String contextType;
 @Column(length=120,nullable=false) public String contextId;
 @Column(length=80) public String actingClub;
 @Column(length=15,nullable=false) public String formation;
 @Lob @Column(columnDefinition="LONGTEXT") public String slotsJson;
 @Column(length=1000) public String note;
 @Version public long version;
}
''')
write('football-persistence/src/main/java/cloud/football/persistence/personal/PersonalRepository.java','''package cloud.football.persistence.personal;
import javax.ejb.Stateless;import javax.persistence.*;import java.util.*;
@Stateless public class PersonalRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public List<Favorite> favorites(String owner){return em.createQuery("select f from Favorite f where f.ownerId=:u order by f.createdAt desc",Favorite.class).setParameter("u",owner).getResultList();}
 public Favorite favorite(String id){return em.find(Favorite.class,id);}public LineupPlan lineup(String id){return em.find(LineupPlan.class,id);}
 public List<LineupPlan> lineups(String owner){return em.createQuery("select p from LineupPlan p where p.ownerId=:u order by p.name",LineupPlan.class).setParameter("u",owner).getResultList();}
 public void save(Favorite f){em.persist(f);}public void save(LineupPlan p){em.persist(p);}public void delete(Favorite f){em.remove(f);}public void delete(LineupPlan p){em.remove(p);}
 public void lock(LineupPlan p){em.lock(p,LockModeType.PESSIMISTIC_WRITE);}public void flush(){em.flush();}
}
''')
write('football-services/src/main/java/cloud/football/service/personal/PersonalServiceBean.java','''package cloud.football.service.personal;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.domain.identity.Passwords;import cloud.football.domain.simulation.TransferRules;import cloud.football.persistence.personal.*;import cloud.football.persistence.simulation.*;import cloud.football.service.identity.IdentityServiceBean;import cloud.football.service.catalog.CatalogServiceBean;import cloud.football.service.game.GameServiceBean;import cloud.football.service.simulation.SimulationAccess;import cloud.football.service.support.*;
import javax.ejb.*;import com.fasterxml.jackson.databind.JsonNode;import java.util.*;
@Stateless public class PersonalServiceBean implements DomainEndpoint {
 @EJB private PersonalRepository repo;@EJB private CatalogServiceBean catalog;@EJB private GameServiceBean game;@EJB private SimulationRepository simulation;@EJB private SimulationAccess simAccess;@EJB private IdentityServiceBean identity;
 public ApiResponse handle(ApiRequest r,Actor actor){Requests.authenticated(actor);JsonNode b=Json.body(r);
  if(r.path.equals("/me/favorites")){if(r.method.equals("GET"))return Json.ok(r,repo.favorites(actor.id));Requests.method(r,"POST");String type=Requests.text(b,"type"),subject=Requests.text(b,"subjectId");String version=type.equals("GAME_PLAYER")?r.parameter("gameSnapshotId"):type.equals("MATCH")?r.parameter("realPublicationId"):r.parameter("catalogPublicationId");if(version==null)throw new DomainException("DATASET_INVALID","此类数据尚未发布");boolean exists=type.equals("GAME_PLAYER")?game.exists(version,subject):catalog.exists(version,type,subject);if(!exists)throw new DomainException("NOT_FOUND","收藏对象不存在");String id="favorite-"+Passwords.digest(actor.id+"|"+type+"|"+subject);Favorite f=repo.favorite(id);if(f==null){f=new Favorite();f.id=id;f.ownerId=actor.id;f.type=type;f.subjectId=subject;f.dataVersion=version;f.createdAt=System.currentTimeMillis();repo.save(f);}return Json.ok(r,f);}
  if(r.path.startsWith("/me/favorites/")){Requests.method(r,"DELETE");Favorite f=repo.favorite(r.path.substring(14));if(f==null||!f.ownerId.equals(actor.id))throw new DomainException("NOT_FOUND","收藏不存在");repo.delete(f);return Json.ok(r,Json.map("deleted",true));}
  if(r.path.equals("/me/lineups")){if(r.method.equals("GET"))return Json.ok(r,repo.lineups(actor.id));Requests.method(r,"POST");LineupPlan p=new LineupPlan();p.id="lineup-"+UUID.randomUUID();p.ownerId=actor.id;fill(p,b,r,actor);repo.save(p);return Json.ok(r,view(p,actor));}
  if(r.path.startsWith("/me/lineups/")){String[] parts=r.path.split("/");LineupPlan p=repo.lineup(parts[3]);if(p==null||!p.ownerId.equals(actor.id))throw new DomainException("NOT_FOUND","阵容不存在");if(r.method.equals("GET"))return Json.ok(r,view(p,actor));repo.lock(p);if(parts.length==5&&parts[4].equals("copy")){Requests.method(r,"POST");LineupPlan c=new LineupPlan();c.id="lineup-"+UUID.randomUUID();c.ownerId=p.ownerId;c.workspaceId=p.workspaceId;c.name=Requests.text(b,"name");c.contextType=p.contextType;c.contextId=p.contextId;c.actingClub=p.actingClub;c.formation=p.formation;c.slotsJson=p.slotsJson;c.note=p.note;repo.save(c);return Json.ok(r,view(c,actor));}TransferRules.version(p.version,Requests.version(b));if(r.method.equals("DELETE")){repo.delete(p);return Json.ok(r,Json.map("deleted",true));}Requests.method(r,"PUT");fill(p,b,r,actor);repo.flush();return Json.ok(r,view(p,actor));}
  throw new DomainException("NOT_FOUND","个人空间接口不存在");
 }
 private void fill(LineupPlan p,JsonNode b,ApiRequest r,Actor actor){p.name=Requests.text(b,"name");if(p.name.length()>150)throw new DomainException("INVALID_INPUT","名称过长");p.workspaceId=Requests.text(b,"workspaceId");identity.requireWorkspace(actor,p.workspaceId);p.contextType=Requests.text(b,"contextType");p.contextId=Requests.text(b,"contextId");p.formation=Requests.text(b,"formation");if(!Arrays.asList("4-2-3-1","4-1-4-1","4-1-3-2").contains(p.formation))throw new DomainException("INVALID_INPUT","阵型不支持");if(!Arrays.asList("REAL","GAME","SIMULATION").contains(p.contextType))throw new DomainException("INVALID_INPUT","阵容上下文无效");Scenario scenario=null;if(p.contextType.equals("SIMULATION")){scenario=simAccess.scenario(p.contextId,actor,false);if(!scenario.workspaceId.equals(p.workspaceId))throw new DomainException("INVALID_INPUT","场景与空间不一致");p.actingClub=Requests.text(b,"actingClub");simAccess.manager(scenario,p.actingClub,actor);}else p.actingClub=null;
  JsonNode slots=b.get("slots");if(slots==null||!slots.isArray()||slots.size()>25)throw new DomainException("INVALID_INPUT","阵容槽位无效");Set<String> players=new HashSet<String>(),positions=new HashSet<String>();int starters=0;for(JsonNode slot:slots){String player=Requests.text(slot,"playerId"),position=Requests.text(slot,"slot");boolean starter=slot.path("starter").asBoolean(true);if(!players.add(player)||!positions.add(position))throw new DomainException("INVALID_INPUT","球员和槽位不能重复");if(starter){if(!position.matches("S([1-9]|10|11)"))throw new DomainException("INVALID_INPUT","首发槽位为S1至S11");starters++;}else if(!position.matches("B([1-9]|1[0-4])"))throw new DomainException("INVALID_INPUT","替补槽位为B1至B14");boolean exists;if(p.contextType.equals("REAL"))exists=catalog.exists(p.contextId,"PLAYER",player);else if(p.contextType.equals("GAME"))exists=game.exists(p.contextId,player);else{SimulationPlayer sp=simAccess.player(scenario,player);Registration reg=simulation.registration(sp.id);exists=p.actingClub.equals(reg.playingClub);}if(!exists)throw new DomainException("INVALID_INPUT","球员不属于当前阵容上下文或球队");}if(starters!=11)throw new DomainException("INVALID_INPUT","首发必须恰为11人");p.slotsJson=slots.toString();p.note=b.path("note").asText("");if(p.note.length()>1000)throw new DomainException("INVALID_INPUT","备注过长");}
 private Map<String,Object> view(LineupPlan p,Actor a){JsonNode slots;try{slots=Json.MAPPER.readTree(p.slotsJson);}catch(Exception e){throw new IllegalStateException(e);}List<String> warnings=new ArrayList<String>();if(p.contextType.equals("SIMULATION")){simAccess.scenario(p.contextId,a,false);for(JsonNode slot:slots){String player=slot.get("playerId").asText();Registration reg=simulation.registration(player);if(reg==null||!p.actingClub.equals(reg.playingClub))warnings.add(player+"已不在本方案球队，原方案保留");}}return Json.map("id",p.id,"name",p.name,"workspaceId",p.workspaceId,"contextType",p.contextType,"contextId",p.contextId,"actingClub",p.actingClub,"formation",p.formation,"slots",slots,"note",p.note,"version",p.version,"warnings",warnings);}
}
''')
print('Personal persistence and endpoints written')
