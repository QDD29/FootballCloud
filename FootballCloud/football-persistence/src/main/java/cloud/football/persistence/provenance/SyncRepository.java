package cloud.football.persistence.provenance;
import javax.ejb.*;import javax.persistence.*;import java.util.*;
@Stateless public class SyncRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public SyncSettings settings(boolean lock){return lock?em.find(SyncSettings.class,"football",LockModeType.PESSIMISTIC_WRITE):em.find(SyncSettings.class,"football");}
 public SyncRun run(String id,boolean lock){return lock?em.find(SyncRun.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(SyncRun.class,id);}
 public List<SyncRun> runs(int offset,int size){return em.createQuery("select r from SyncRun r order by r.startedAt desc,r.id",SyncRun.class).setFirstResult(offset).setMaxResults(size).getResultList();}
 public List<SyncRun> summaries(int offset,int size){
  List<Object[]> rows=em.createQuery("select r.id,r.status,r.version,r.held,r.startedAt,r.finishedAt,r.publishAt,r.message,r.releaseId,r.parentId,r.completedPlayers,r.totalPlayers,r.sourceHash from SyncRun r order by r.startedAt desc,r.id",Object[].class).setFirstResult(offset).setMaxResults(size).getResultList();List<SyncRun> result=new ArrayList<SyncRun>();
  for(Object[] row:rows){SyncRun r=new SyncRun();r.id=(String)row[0];r.status=(String)row[1];r.version=(Long)row[2];r.held=(Boolean)row[3];r.startedAt=(Long)row[4];r.finishedAt=(Long)row[5];r.publishAt=(Long)row[6];r.message=(String)row[7];r.releaseId=(String)row[8];r.parentId=(String)row[9];r.completedPlayers=(Integer)row[10];r.totalPlayers=(Integer)row[11];r.sourceHash=(String)row[12];result.add(r);}return result;
 }
 public Long activeFetchedAt(String release){if(release==null)return null;List<Long> rows=em.createQuery("select r.finishedAt from SyncRun r where r.releaseId=:release",Long.class).setParameter("release",release).setMaxResults(1).getResultList();return rows.isEmpty()?null:rows.get(0);}
 public SyncRun latestSource(String excluded){List<SyncRun> rows=em.createQuery("select r from SyncRun r where r.id<>:id and r.sourceHash is not null order by r.startedAt desc,r.id",SyncRun.class).setParameter("id",excluded).setMaxResults(1).getResultList();return rows.isEmpty()?null:rows.get(0);}
 public List<SyncRun> due(long now){return em.createQuery("select r from SyncRun r where r.status='READY' and r.held=false and r.publishAt>0 and r.publishAt<=:now",SyncRun.class).setParameter("now",now).setMaxResults(10).getResultList();}
 public List<String> dueIds(long now){return em.createQuery("select r.id from SyncRun r where r.status='READY' and r.held=false and r.publishAt>0 and r.publishAt<=:now order by r.startedAt",String.class).setParameter("now",now).setMaxResults(10).getResultList();}
 public void save(SyncRun run){em.persist(run);}public void flush(){em.flush();}
}
