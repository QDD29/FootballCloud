package cloud.football.service.simulation;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.persistence.simulation.*;import cloud.football.service.identity.IdentityServiceBean;import cloud.football.service.support.*;
import javax.ejb.*;
@Stateless public class SimulationAccess {
 public static final String FREE_AGENT="SIMULATION:FREE_AGENT";
 @EJB private cloud.football.persistence.personal.LineupSaveRepository lineupSaves; @EJB private SimulationRepository repo; @EJB private IdentityServiceBean identity;
 public Scenario scenario(String id,Actor a,boolean lock){Requests.authenticated(a);Scenario s=repo.scenario(id,lock);if(s==null)throw new DomainException("NOT_FOUND","场景不存在");identity.requireWorkspace(a,s.workspaceId);if(lineupSaves!=null){cloud.football.persistence.personal.LineupSave save=lineupSaves.byScenario(s.id);if(save!=null){if(!save.ownerId.equals(a.id))throw new DomainException("FORBIDDEN","存档仅供本人操作");if(lock&&save.archived)throw new DomainException("FORBIDDEN","已归档存档不能继续交易");}}return s;}
 public SimulationClub club(Scenario s,String id){if(FREE_AGENT.equals(id)){SimulationClub free=new SimulationClub();free.id=id;free.scenarioId=s.id;free.name="模拟自由球员";free.sourceTeamId=id;return free;}SimulationClub c=repo.club(id);if(c==null||!s.id.equals(c.scenarioId))throw new DomainException("INVALID_INPUT","球队不属于当前场景");return c;}
 public SimulationPlayer player(Scenario s,String id){SimulationPlayer p=repo.player(id);if(p==null||!s.id.equals(p.scenarioId))throw new DomainException("INVALID_INPUT","球员不属于当前场景");return p;}
 public void manager(Scenario s,String club,Actor a){club(s,club);ClubManager m=repo.manager(club,a.id);if(m==null||!m.active)throw new DomainException("FORBIDDEN","未授权代表此球队操作");}
 public boolean manages(String club,Actor a){ClubManager m=repo.manager(club,a.id);return m!=null&&m.active;}
 public void requireLegacySetup(Scenario s){if(lineupSaves!=null&&lineupSaves.byScenario(s.id)!=null)throw new DomainException("FORBIDDEN","存档自动管理球队权限，无需场景授权");}
 public void owner(Scenario s,Actor a){if(!s.ownerId.equals(a.id))throw new DomainException("FORBIDDEN","需要场景所有者权限");}
}
