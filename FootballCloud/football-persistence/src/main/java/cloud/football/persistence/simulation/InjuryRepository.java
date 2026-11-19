// 用途：按独立阵容存档读写伤情记录。
package cloud.football.persistence.simulation;

import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.*;

@Stateless public class InjuryRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;

 public InjuryRecord find(String id,boolean lock){
  return lock?em.find(InjuryRecord.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(InjuryRecord.class,id);
 }

 public List<InjuryRecord> byLineup(String lineupId){
  return em.createQuery("select i from InjuryRecord i where i.lineupId=:l order by i.finishesAt,i.id",InjuryRecord.class)
   .setParameter("l",lineupId).getResultList();
 }

 public InjuryRecord byPlayer(String lineupId,String playerId,boolean lock){
  List<InjuryRecord> rows=em.createQuery("select i from InjuryRecord i where i.lineupId=:l and i.playerId=:p",InjuryRecord.class)
   .setParameter("l",lineupId).setParameter("p",playerId).getResultList();
  return rows.isEmpty()?null:rows.get(0);
 }

 public void save(InjuryRecord value){em.persist(value);}
 public void remove(InjuryRecord value){em.remove(value);}
 public void flush(){em.flush();}
}
