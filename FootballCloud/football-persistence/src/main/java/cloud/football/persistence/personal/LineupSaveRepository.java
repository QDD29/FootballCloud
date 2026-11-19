// 用途：处理模拟阵容存档和跨存档复制所需查询。
package cloud.football.persistence.personal;

import javax.ejb.Stateless;
import javax.persistence.*;
import java.util.*;

@Stateless public class LineupSaveRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public LineupSave find(String id) { return em.find(LineupSave.class,id); }
 public LineupSave activatedFrom(String owner,String id) { List<LineupSave> rows=em.createQuery("select s from LineupSave s where s.ownerId=:o and s.activatedFromLineupId=:p",LineupSave.class).setParameter("o",owner).setParameter("p",id).getResultList();return rows.isEmpty()?null:rows.get(0); }
 public LineupSave command(String id) { List<LineupSave> rows=em.createQuery("select s from LineupSave s where s.commandId=:c",LineupSave.class).setParameter("c",id).getResultList();return rows.isEmpty()?null:rows.get(0); }
 public LineupSave byScenario(String scenarioId) { List<LineupSave> rows=em.createQuery("select s from LineupSave s where s.scenarioId=:s",LineupSave.class).setParameter("s",scenarioId).getResultList();return rows.isEmpty()?null:rows.get(0); }
 public void save(LineupSave save) { em.persist(save); }
 public void persist(Object entity) { em.persist(entity); }
 public void flush() { em.flush(); }
 public void advancePlanVersion(LineupPlan plan) { em.lock(plan,LockModeType.PESSIMISTIC_FORCE_INCREMENT); }
 public void lockAndRefreshPlan(LineupPlan plan) { em.refresh(plan,LockModeType.PESSIMISTIC_WRITE); }
 public <T> List<T> snapshot(Class<T> type,String scenarioId) { return em.createQuery("select e from "+type.getSimpleName()+" e where e.scenarioId=:s",type).setParameter("s",scenarioId).getResultList(); }
}
