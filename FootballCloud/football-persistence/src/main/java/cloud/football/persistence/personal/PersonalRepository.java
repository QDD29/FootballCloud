package cloud.football.persistence.personal;
import javax.ejb.Stateless;import javax.persistence.*;import java.util.*;
@Stateless public class PersonalRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public List<Favorite> favorites(String owner){return em.createQuery("select f from Favorite f where f.ownerId=:u order by f.createdAt desc",Favorite.class).setParameter("u",owner).getResultList();}
 public Favorite favorite(String id){return em.find(Favorite.class,id);}public LineupPlan lineup(String id){return em.find(LineupPlan.class,id);}
 public List<LineupPlan> lineups(String owner){return em.createQuery("select p from LineupPlan p where p.ownerId=:u order by p.name",LineupPlan.class).setParameter("u",owner).getResultList();}
 public void save(Favorite f){em.persist(f);}public void save(LineupPlan p){em.persist(p);}public void delete(Favorite f){em.remove(f);}public void delete(LineupPlan p){em.remove(p);}
 public void lock(LineupPlan p){em.lock(p,LockModeType.PESSIMISTIC_WRITE);}public void flush(){em.flush();}
}
