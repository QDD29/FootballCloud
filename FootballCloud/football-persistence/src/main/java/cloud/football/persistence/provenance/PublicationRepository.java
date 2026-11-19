// 用途：读写导入批次、激活版本与来源信息。
package cloud.football.persistence.provenance;
import javax.ejb.*;import javax.persistence.*;import java.util.*;
@Stateless public class PublicationRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public SourceArtifact artifact(String id){return em.find(SourceArtifact.class,id);}public ImportBatch batch(String id){return em.find(ImportBatch.class,id);}
 public ImportBatch byKey(String key){List<ImportBatch> r=em.createQuery("select b from ImportBatch b where b.importKey=:k",ImportBatch.class).setParameter("k",key).getResultList();return r.isEmpty()?null:r.get(0);}
 public List<ImportBatch> batches(){return em.createQuery("select b from ImportBatch b order by b.createdAt desc",ImportBatch.class).getResultList();}
 public List<ValidationIssue> issues(String batch){return batch==null?em.createQuery("select i from ValidationIssue i",ValidationIssue.class).getResultList():em.createQuery("select i from ValidationIssue i where i.batchId=:b",ValidationIssue.class).setParameter("b",batch).getResultList();}
 public ValidationIssue issue(String id){return em.find(ValidationIssue.class,id);}
 public ReleaseManifest release(String id){return id==null?null:em.find(ReleaseManifest.class,id);}public List<ReleaseManifest> releases(){return em.createQuery("select r from ReleaseManifest r order by r.createdAt desc",ReleaseManifest.class).getResultList();}
 public List<String> realPublicationIds(String catalogPublicationId,String gameSnapshotId,String identityMappingVersion){
  String query="select distinct r.realPublicationId from ReleaseManifest r where r.catalogPublicationId=:catalog and r.identityMappingVersion=:identity and r.realPublicationId is not null and "+(gameSnapshotId==null?"r.gameSnapshotId is null":"r.gameSnapshotId=:game");
  TypedQuery<String> result=em.createQuery(query,String.class).setParameter("catalog",catalogPublicationId).setParameter("identity",identityMappingVersion);
  if(gameSnapshotId!=null)result.setParameter("game",gameSnapshotId);
  return result.getResultList();
 }
 public ActiveRelease active(boolean lock){return lock?em.find(ActiveRelease.class,"active",LockModeType.PESSIMISTIC_WRITE):em.find(ActiveRelease.class,"active");}
 public ReleaseReceipt receipt(String id){return em.find(ReleaseReceipt.class,id);}
 public void flush(){em.flush();}
 public void save(SourceArtifact x){em.persist(x);}
 public void save(ImportBatch x){em.persist(x);}
 public void save(ValidationIssue x){em.persist(x);}
 public void save(ReleaseManifest x){em.persist(x);}
 public void save(ActiveRelease x){em.persist(x);}
 public void save(ReleaseReceipt x){em.persist(x);}

 @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW) public int recoverInterrupted(){
  return em.createQuery("update ImportBatch b set b.status='FAILED', b.errorMessage=:reason, b.finishedAt=:now, b.version=b.version+1 where b.status in ('VALIDATING','IMPORTING')")
   .setParameter("reason","部署重启中断导入；旧版本隔离且不可发布，请使用reprocess=true创建新批次")
   .setParameter("now",System.currentTimeMillis()).executeUpdate();
 }
 @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW) public void finish(String id,String status,String counts,String error){
  int updated=em.createQuery("update ImportBatch b set b.status=:status, b.countsJson=:counts, b.errorMessage=:error, b.finishedAt=:now, b.version=b.version+1 where b.id=:id and b.status='IMPORTING'")
   .setParameter("status",status).setParameter("counts",counts).setParameter("error",error)
   .setParameter("now",System.currentTimeMillis()).setParameter("id",id).executeUpdate();
  if(updated!=1)throw new IllegalStateException("Import completion rejected: batch is not IMPORTING: "+id);
  if("REVIEW_REQUIRED".equals(status)){ValidationIssue i=new ValidationIssue();i.id="issue-"+UUID.randomUUID();i.batchId=id;i.code="HISTORICAL_MEMBERSHIP_QUARANTINED";i.detail="部分球员逐场球队不属于比赛双方；球员记录保留，球队归属字段隔离。请审查计数及比赛详情中的PENDING_REVIEW记录。";i.evidence="counts.pendingAttribution";save(i);}
 }
}
