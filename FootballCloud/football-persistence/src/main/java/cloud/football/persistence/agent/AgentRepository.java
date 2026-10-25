package cloud.football.persistence.agent;

import javax.ejb.Stateless;
import javax.persistence.*;
import java.util.*;

@Stateless
public class AgentRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public AgentSettings settings(String owner){return em.find(AgentSettings.class,owner);}
 public AgentRun run(String id,boolean lock){return lock?em.find(AgentRun.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(AgentRun.class,id);}
 public AgentApproval approval(String id){return em.find(AgentApproval.class,id);}
 public List<AgentRun> runs(String owner,String lineup){return em.createQuery("select r from AgentRun r where r.ownerId=:o and r.lineupId=:l order by r.updatedAt desc",AgentRun.class).setParameter("o",owner).setParameter("l",lineup).setMaxResults(50).getResultList();}
 public List<AgentMessage> messages(String run){return em.createQuery("select m from AgentMessage m where m.runId=:r order by m.sequenceNumber",AgentMessage.class).setParameter("r",run).setMaxResults(300).getResultList();}
 public List<AgentStep> steps(String run){return em.createQuery("select s from AgentStep s where s.runId=:r order by s.sequenceNumber",AgentStep.class).setParameter("r",run).setMaxResults(300).getResultList();}
 public List<AgentEvidence> evidence(String run){return em.createQuery("select e from AgentEvidence e where e.runId=:r order by e.retrievedAt",AgentEvidence.class).setParameter("r",run).setMaxResults(100).getResultList();}
 public void save(Object entity){em.persist(entity);}
 public void remove(Object entity){em.remove(entity);}
 public void flush(){em.flush();}
}
