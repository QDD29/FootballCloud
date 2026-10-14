from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
def write(p,s):
 p=ROOT/p;p.parent.mkdir(parents=True,exist_ok=True)
 if p.exists():raise RuntimeError(str(p))
 p.write_text(s,encoding='utf-8')
entities={
'SourceArtifact':('meta_artifact','''@Id @Column(length=80) public String id;
 @Column(length=20,nullable=false) public String type;
 @Column(length=64,nullable=false) public String packageHash;
 @Column(length=1000,nullable=false) public String localPath;
 @Column(length=100) public String name;
 public long size,createdAt;'''),
'ImportBatch':('meta_import_batch','''@Id @Column(length=80) public String id;
 @Column(length=64,nullable=false,unique=true) public String importKey;
 @Column(length=80,nullable=false) public String artifactId;
 @Column(length=20,nullable=false) public String type,status;
 @Column(length=80,nullable=false) public String dataVersion;
 @Column(length=50,nullable=false) public String parserVersion,ruleVersion;
 @Lob @Column(columnDefinition="LONGTEXT") public String countsJson;
 @Column(length=1000) public String errorMessage;
 public long createdAt;public Long finishedAt;@Version public long version;'''),
'ValidationIssue':('meta_validation_issue','''@Id @Column(length=80) public String id;
 @Column(length=80,nullable=false) public String batchId;
 @Column(length=50,nullable=false) public String code;
 @Column(length=1000) public String detail,evidence,decision,reviewer;
 @Column(length=30,nullable=false) public String status="OPEN";
 @Version public long version;'''),
'ReleaseManifest':('meta_release','''@Id @Column(length=80) public String id;
 @Column(length=80) public String realPublicationId,catalogPublicationId,gameSnapshotId;
 @Column(length=80) public String identityMappingVersion;
 @Column(length=80,nullable=false) public String createdBy;
 public long createdAt;'''),
'ActiveRelease':('meta_active_release','''@Id @Column(length=20) public String id="active";
 @Column(length=80) public String releaseId;
 @Version public long version;'''),
'ReleaseReceipt':('meta_release_receipt','''@Id @Column(length=64) public String id;
 @Column(length=64,nullable=false) public String requestHash;
 @Lob @Column(columnDefinition="LONGTEXT") public String resultJson;''')}
for n,(table,fields) in entities.items():write('football-persistence/src/main/java/cloud/football/persistence/provenance/'+n+'.java','package cloud.football.persistence.provenance;\nimport javax.persistence.*;\n@Entity @Table(name="'+table+'") public class '+n+' {\n'+fields+'\n}\n')
write('football-persistence/src/main/java/cloud/football/persistence/provenance/PublicationRepository.java','''package cloud.football.persistence.provenance;
import javax.ejb.*;import javax.persistence.*;import java.util.*;
@Stateless public class PublicationRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public SourceArtifact artifact(String id){return em.find(SourceArtifact.class,id);}public ImportBatch batch(String id){return em.find(ImportBatch.class,id);}
 public ImportBatch byKey(String key){List<ImportBatch> r=em.createQuery("select b from ImportBatch b where b.importKey=:k",ImportBatch.class).setParameter("k",key).getResultList();return r.isEmpty()?null:r.get(0);}
 public List<ImportBatch> batches(){return em.createQuery("select b from ImportBatch b order by b.createdAt desc",ImportBatch.class).getResultList();}
 public List<ValidationIssue> issues(String batch){return batch==null?em.createQuery("select i from ValidationIssue i",ValidationIssue.class).getResultList():em.createQuery("select i from ValidationIssue i where i.batchId=:b",ValidationIssue.class).setParameter("b",batch).getResultList();}
 public ValidationIssue issue(String id){return em.find(ValidationIssue.class,id);}
 public ReleaseManifest release(String id){return id==null?null:em.find(ReleaseManifest.class,id);}public List<ReleaseManifest> releases(){return em.createQuery("select r from ReleaseManifest r order by r.createdAt desc",ReleaseManifest.class).getResultList();}
 public ActiveRelease active(boolean lock){return lock?em.find(ActiveRelease.class,"active",LockModeType.PESSIMISTIC_WRITE):em.find(ActiveRelease.class,"active");}
 public ReleaseReceipt receipt(String id){return em.find(ReleaseReceipt.class,id);}
 public void flush(){em.flush();}
''' + ''.join(' public void save('+n+' x){em.persist(x);}\n' for n in entities)+'''
 @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW) public void finish(String id,String status,String counts,String error){ImportBatch b=batch(id);b.status=status;b.countsJson=counts;b.errorMessage=error;b.finishedAt=System.currentTimeMillis();if("REVIEW_REQUIRED".equals(status)){ValidationIssue i=new ValidationIssue();i.id="issue-"+UUID.randomUUID();i.batchId=id;i.code="HISTORICAL_MEMBERSHIP_QUARANTINED";i.detail="部分球员逐场球队不属于比赛双方；球员记录保留，球队归属字段隔离。请审查计数及比赛详情中的PENDING_REVIEW记录。";i.evidence="counts.pendingAttribution";save(i);}}
}
''')
write('football-services/src/main/java/cloud/football/service/provenance/SafeArchives.java','''package cloud.football.service.provenance;
import cloud.football.domain.DomainException;import java.nio.file.*;import java.io.*;import java.util.*;import java.util.zip.*;import java.security.*;
public final class SafeArchives {
 private SafeArchives(){}
 public static String hash(Path p){try(InputStream in=Files.newInputStream(p)){MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);StringBuilder s=new StringBuilder();for(byte v:d.digest())s.append(String.format("%02x",v&255));return s.toString();}catch(Exception e){throw new DomainException("DATASET_INVALID","读取数据包失败");}}
 public static Path extract(Path zip,Path destination){long total=0;int count=0;Set<String> names=new HashSet<String>();try(ZipInputStream in=new ZipInputStream(Files.newInputStream(zip))){Files.createDirectories(destination);ZipEntry e;byte[] b=new byte[65536];while((e=in.getNextEntry())!=null){String name=e.getName().replace('\\\\','/');Path target=destination.resolve(name).normalize();if(name.startsWith("/")||name.contains(":")||!target.startsWith(destination)||!names.add(name)||++count>5000)throw new DomainException("DATASET_INVALID","ZIP路径或条目数量无效");if(e.isDirectory()){Files.createDirectories(target);continue;}Files.createDirectories(target.getParent());long size=0;try(OutputStream out=Files.newOutputStream(target,StandardOpenOption.CREATE_NEW)){int n;while((n=in.read(b))!=-1){size+=n;total+=n;if(size>200L*1024*1024||total>512L*1024*1024)throw new DomainException("DATASET_INVALID","ZIP展开大小超限");out.write(b,0,n);}}}return destination;}catch(IOException e){throw new DomainException("DATASET_INVALID","ZIP读取或安全展开失败");}}
 public static Path locateReal(Path root){try(java.util.stream.Stream<Path> walk=Files.walk(root,3)){return walk.filter(p->Files.isDirectory(p.resolve("fpl_scraper"))&&Files.isDirectory(p.resolve("pl_stats"))).findFirst().orElseThrow(()->new DomainException("DATASET_INVALID","未找到现实数据目录"));}catch(IOException e){throw new DomainException("DATASET_INVALID","无法检查现实数据目录");}}
}
''')
write('football-services/src/main/java/cloud/football/service/provenance/ImportWorker.java','''package cloud.football.service.provenance;
import cloud.football.persistence.provenance.*;import cloud.football.service.real.RealServiceBean;import cloud.football.service.game.GameServiceBean;import cloud.football.service.catalog.CatalogServiceBean;import cloud.football.service.support.Json;
import javax.ejb.*;import java.nio.file.*;import java.util.*;import java.util.logging.*;
@Stateless public class ImportWorker {
 @EJB private PublicationRepository repo;@EJB private RealServiceBean real;@EJB private GameServiceBean game;@EJB private CatalogServiceBean catalog;
 @Asynchronous @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED) public void execute(String batchId){ImportBatch b=repo.batch(batchId);SourceArtifact a=repo.artifact(b.artifactId);try{Map<?,?> counts;if(!SafeArchives.hash(Paths.get(a.localPath)).equals(a.packageHash))throw new IllegalStateException("Artifact changed after registration");if(a.type.equals("GAME"))counts=game.importZip(Paths.get(a.localPath),b.dataVersion,a.packageHash);else{Path root=SafeArchives.extract(Paths.get(a.localPath),Paths.get(System.getProperty("football.staging")).resolve(b.id));if(a.type.equals("REAL"))counts=real.importDirectory(SafeArchives.locateReal(root),b.dataVersion,a.packageHash);else counts=catalog.importDirectory(root,b.dataVersion,a.packageHash);}Object anomalies=counts.get("pendingAttribution");String status=anomalies instanceof Number&&((Number)anomalies).intValue()>0?"REVIEW_REQUIRED":"READY";repo.finish(b.id,status,Json.stringify(counts),null);}catch(Exception e){Logger.getLogger(getClass().getName()).log(Level.SEVERE,"Import failed batch="+batchId,e);repo.finish(b.id,"FAILED",null,"导入校验或持久化失败；批次未发布，请按批次号查看服务日志");}}
}
''')
write('football-services/src/main/java/cloud/football/service/provenance/PublicationServiceBean.java','''package cloud.football.service.provenance;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.domain.identity.Passwords;import cloud.football.domain.simulation.TransferRules;import cloud.football.persistence.provenance.*;import cloud.football.persistence.identity.IdentityRepository;import cloud.football.service.support.*;
import javax.ejb.*;import java.nio.file.*;import java.util.*;import com.fasterxml.jackson.databind.JsonNode;
@Stateless @LocalBean public class PublicationServiceBean implements DomainEndpoint {
 @EJB private PublicationRepository repo;@EJB private ImportWorker worker;@EJB private IdentityRepository audit;
 public Map<String,Object> active(){ActiveRelease active=repo.active(false);ReleaseManifest m=active==null?null:repo.release(active.releaseId);return m==null?Json.map("releaseId",null,"version",active==null?0:active.version):view(m,active.version);}
 public void inject(ApiRequest r){Map<String,Object> m=active();if(r.parameter("releaseId")!=null){ReleaseManifest selected=repo.release(r.parameter("releaseId"));if(selected==null)throw new DomainException("NOT_FOUND","发布清单不存在");m=view(selected,0);}for(String key:Arrays.asList("releaseId","realPublicationId","catalogPublicationId","gameSnapshotId","identityMappingVersion"))if(r.parameter(key)==null&&m.get(key)!=null)r.query.put(key,String.valueOf(m.get(key)));if(r.parameter("snapshotId")==null&&r.parameter("gameSnapshotId")!=null)r.query.put("snapshotId",r.parameter("gameSnapshotId"));if(r.parameter("mappingVersion")==null&&r.parameter("identityMappingVersion")!=null)r.query.put("mappingVersion",r.parameter("identityMappingVersion"));}
 public ApiResponse handle(ApiRequest r,Actor actor){if(r.path.equals("/releases/active")){Requests.method(r,"GET");return Json.ok(r,active());}Requests.maintainer(actor);JsonNode b=Json.body(r);
  if(r.path.equals("/admin/artifacts")){Requests.method(r,"POST");String type=Requests.text(b,"type");if(!Arrays.asList("REAL","GAME","CATALOG").contains(type))throw new DomainException("INVALID_INPUT","来源类型无效");Path path;String source=b.path("source").asText("");if(source.equals("BUNDLED_REAL")&&type.equals("REAL"))path=Paths.get(System.getProperty("football.real.zip"));else if(source.equals("BUNDLED_GAME")&&type.equals("GAME"))path=Paths.get(System.getProperty("football.game.zip"));else{String upload=Requests.text(b,"uploadId");if(!upload.matches("[a-f0-9-]{36}"))throw new DomainException("INVALID_INPUT","uploadId无效");path=Paths.get(System.getProperty("football.uploads")).resolve(upload+".zip");}try{long size=Files.size(path);if(size<=0||size>80L*1024*1024)throw new DomainException("DATASET_INVALID","包大小须在80MB以内");SourceArtifact a=new SourceArtifact();a.id="artifact-"+UUID.randomUUID();a.type=type;a.localPath=path.toString();a.packageHash=SafeArchives.hash(path);a.size=size;a.createdAt=System.currentTimeMillis();a.name=type+" ZIP";repo.save(a);return Json.ok(r,Json.map("id",a.id,"artifactId",a.id,"type",a.type,"packageHash",a.packageHash,"size",a.size));}catch(java.io.IOException e){throw new DomainException("DATASET_INVALID","上传文件不存在");}}
  if(r.path.equals("/admin/imports")){if(r.method.equals("GET"))return Json.ok(r,repo.batches());Requests.method(r,"POST");SourceArtifact a=repo.artifact(Requests.text(b,"artifactId"));if(a==null)throw new DomainException("NOT_FOUND","资料包不存在");String key=Passwords.digest(a.type+"|"+a.packageHash+"|PARSER_V1|RULE_V1"+(b.path("reprocess").asBoolean(false)?"|"+UUID.randomUUID():""));ImportBatch existing=repo.byKey(key);if(existing!=null)return Json.ok(r,existing);ImportBatch batch=new ImportBatch();batch.id="batch-"+UUID.randomUUID();batch.importKey=key;batch.artifactId=a.id;batch.type=a.type;batch.status="VALIDATING";batch.parserVersion="PARSER_V1";batch.ruleVersion="RULE_V1";batch.dataVersion=a.type.toLowerCase(Locale.ROOT)+"-"+UUID.randomUUID();batch.createdAt=System.currentTimeMillis();repo.save(batch);repo.flush();return Json.ok(r,batch);}
  if(r.path.matches("/admin/imports/[^/]+/start")){Requests.method(r,"POST");ImportBatch batch=repo.batch(r.path.split("/")[3]);if(batch==null)throw new DomainException("NOT_FOUND","批次不存在");if(!batch.status.equals("VALIDATING"))return Json.ok(r,batch);batch.status="IMPORTING";repo.flush();return Json.ok(r,batch);}
  if(r.path.startsWith("/admin/imports/")){Requests.method(r,"GET");ImportBatch batch=repo.batch(r.path.substring(15));if(batch==null)throw new DomainException("NOT_FOUND","批次不存在");return Json.ok(r,batch);}
  if(r.path.equals("/admin/conflicts")){Requests.method(r,"GET");return Json.ok(r,repo.issues(r.parameter("batchId")));}
  if(r.path.matches("/admin/conflicts/[^/]+/resolve")){Requests.method(r,"POST");ValidationIssue i=repo.issue(r.path.split("/")[3]);if(i==null)throw new DomainException("NOT_FOUND","审查项不存在");TransferRules.version(i.version,Requests.version(b));i.decision=Requests.text(b,"reason");i.reviewer=actor.id;i.status="RESOLVED";ImportBatch batch=repo.batch(i.batchId);boolean all=true;for(ValidationIssue item:repo.issues(batch.id))if(!item.status.equals("RESOLVED"))all=false;if(all)batch.status="READY";audit.audit(actor.id,"REVIEW_IMPORT",i.id,r.requestId);repo.flush();return Json.ok(r,i);}
  if(r.path.equals("/admin/publications")){Requests.method(r,"POST");ImportBatch batch=repo.batch(Requests.text(b,"batchId"));if(batch==null)throw new DomainException("NOT_FOUND","批次不存在");if(!Arrays.asList("READY","PUBLISHED").contains(batch.status))throw new DomainException("DATASET_INVALID","仅完成审查的批次可发布");batch.status="PUBLISHED";audit.audit(actor.id,"PUBLISH_DATA_VERSION",batch.dataVersion,r.requestId);return Json.ok(r,Json.map("publicationId",batch.dataVersion,"type",batch.type));}
  if(r.path.equals("/admin/releases")){if(r.method.equals("GET"))return Json.ok(r,repo.releases());Requests.method(r,"POST");ReleaseManifest m=new ReleaseManifest();m.id="release-"+UUID.randomUUID();m.realPublicationId=optional(b,"realPublicationId");m.catalogPublicationId=optional(b,"catalogPublicationId");m.gameSnapshotId=optional(b,"gameSnapshotId");m.identityMappingVersion=b.path("identityMappingVersion").asText("UNMATCHED_V1");if(m.realPublicationId==null&&m.gameSnapshotId==null)throw new DomainException("INVALID_INPUT","发布清单至少包含一种数据版本");checkPublished(m.realPublicationId,"REAL");checkPublished(m.catalogPublicationId,"REAL","CATALOG");checkPublished(m.gameSnapshotId,"GAME");m.createdBy=actor.id;m.createdAt=System.currentTimeMillis();repo.save(m);return Json.ok(r,view(m,0));}
  if(r.path.matches("/admin/releases/[^/]+/activate")){Requests.method(r,"POST");ReleaseManifest m=repo.release(r.path.split("/")[3]);if(m==null)throw new DomainException("NOT_FOUND","发布清单不存在");ActiveRelease active=repo.active(true);String key=Passwords.digest(actor.id+"|activate|"+Requests.text(b,"idempotencyKey")),hash=Passwords.digest(r.path+Json.canonical(b));ReleaseReceipt previous=repo.receipt(key);if(previous!=null){if(!previous.requestHash.equals(hash))throw new DomainException("IDEMPOTENCY_CONFLICT","发布幂等键冲突");return new ApiResponse(200,previous.resultJson);}TransferRules.version(active.version,Requests.version(b));active.releaseId=m.id;repo.flush();ApiResponse response=Json.ok(r,view(m,active.version));ReleaseReceipt receipt=new ReleaseReceipt();receipt.id=key;receipt.requestHash=hash;receipt.resultJson=response.json;repo.save(receipt);audit.audit(actor.id,"ACTIVATE_RELEASE",m.id,r.requestId);return response;}
  throw new DomainException("NOT_FOUND","管理接口不存在");
 }
 @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED) public void dispatchImport(String id){worker.execute(id);}
 private String optional(JsonNode b,String key){return b.hasNonNull(key)?Requests.text(b,key):null;}
 private void checkPublished(String id,String... types){if(id==null)return;for(ImportBatch b:repo.batches())if(id.equals(b.dataVersion)&&"PUBLISHED".equals(b.status)&&Arrays.asList(types).contains(b.type))return;throw new DomainException("DATASET_INVALID","所选数据版本尚未发布");}
 private Map<String,Object> view(ReleaseManifest m,long version){return Json.map("releaseId",m.id,"realPublicationId",m.realPublicationId,"catalogPublicationId",m.catalogPublicationId,"gameSnapshotId",m.gameSnapshotId,"identityMappingVersion",m.identityMappingVersion,"version",version);}
}
''')
print('Publication components written')
