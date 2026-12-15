package cloud.football.persistence.identity;
import javax.ejb.Stateless;import javax.persistence.*;import java.util.*;
@Stateless public class IdentityRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public UserAccount find(String id){return em.find(UserAccount.class,id);}
 public UserAccount byName(String name){List<UserAccount> v=em.createQuery("select u from UserAccount u where u.username=:n",UserAccount.class).setParameter("n",name).getResultList();return v.isEmpty()?null:v.get(0);}
 public long count(){return em.createQuery("select count(u) from UserAccount u",Long.class).getSingleResult();}
 public List<UserAccount> users(){return em.createQuery("select u from UserAccount u order by u.username",UserAccount.class).getResultList();}
 public void save(UserAccount u){em.persist(u);} public void save(UserSession s){em.persist(s);} public void save(WorkspaceMember m){em.persist(m);}
 public void flush(){em.flush();}
 public UserSession session(String hash){return em.find(UserSession.class,hash);}
 public void lock(UserSession s){em.refresh(s,LockModeType.PESSIMISTIC_WRITE);}
 public void revokeAll(String uid){em.createQuery("update UserSession s set s.revoked=true where s.userId=:u").setParameter("u",uid).executeUpdate();}
 public void lock(UserAccount u){em.refresh(u,LockModeType.PESSIMISTIC_WRITE);}
 public WorkspaceMember member(String workspace,String user){return em.find(WorkspaceMember.class,workspace+"|"+user);}
 public List<WorkspaceMember> memberships(String user){return em.createQuery("select m from WorkspaceMember m where m.userId=:u and m.active=true and m.workspaceId not like 'org-%'",WorkspaceMember.class).setParameter("u",user).getResultList();}
 public void audit(String actor,String op,String object,String request){AuditEvent e=new AuditEvent();e.id=UUID.randomUUID().toString();e.actorId=actor;e.operation=op;e.objectId=object;e.requestId=request;e.recordedAt=System.currentTimeMillis();e.result="SUCCESS";em.persist(e);}
}
