package cloud.football.persistence.simulation;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.*;
@Stateless public class TrainingRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public TrainingSession find(String id,boolean lock){return lock?em.find(TrainingSession.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(TrainingSession.class,id);}
 public List<TrainingSession> history(String scenario,String player){return em.createQuery("select t from TrainingSession t where t.scenarioId=:s and t.playerId=:p order by t.startedAt desc,t.id",TrainingSession.class).setParameter("s",scenario).setParameter("p",player).getResultList();}
 public TrainingSession active(String scenario,String player,boolean lock){
  TypedQuery<TrainingSession> query=em.createQuery("select t from TrainingSession t where t.activeKey=:key",TrainingSession.class).setParameter("key",scenario+"|"+player);
  if(lock)query.setLockMode(LockModeType.PESSIMISTIC_WRITE);
  List<TrainingSession> rows=query.getResultList();return rows.isEmpty()?null:rows.get(0);
 }
 public TrainingBonus bonus(String scenario,String player,String code,boolean lock){String id=TrainingBonus.key(scenario,player,code);return lock?em.find(TrainingBonus.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(TrainingBonus.class,id);}
 public List<TrainingBonus> bonuses(String scenario){return em.createQuery("select b from TrainingBonus b where b.scenarioId=:s order by b.playerId,b.attributeCode",TrainingBonus.class).setParameter("s",scenario).getResultList();}
 public List<TrainingBonus> bonuses(String scenario,String player){return em.createQuery("select b from TrainingBonus b where b.scenarioId=:s and b.playerId=:p order by b.attributeCode",TrainingBonus.class).setParameter("s",scenario).setParameter("p",player).getResultList();}
 /** Caller holds the scenario write lock and the registration belongs to this transaction. */
 public void interruptForDeparture(String scenario,String player,String oldClub,String newClub,long now){
  if(oldClub==null||oldClub.equals(newClub))return;
  TrainingSession active=active(scenario,player,true);
  if(active==null)return;
  if(!oldClub.equals(active.clubId))throw new IllegalStateException("Active training club differs from registration");
  active.status="INTERRUPTED";active.activeKey=null;active.completedAt=now;active.actualJson=null;
  em.flush();
 }
 public void save(TrainingSession value){em.persist(value);} public void save(TrainingBonus value){em.persist(value);} public void flush(){em.flush();}
}
