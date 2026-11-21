// 用途：管理原始包、导入、发布清单和激活切换。
package cloud.football.service.provenance;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.domain.identity.Passwords;import cloud.football.domain.simulation.TransferRules;import cloud.football.persistence.provenance.*;import cloud.football.persistence.identity.IdentityRepository;import cloud.football.service.support.*;
import javax.ejb.*;import java.nio.file.*;import java.util.*;import com.fasterxml.jackson.databind.JsonNode;
@Stateless @LocalBean public class PublicationServiceBean implements DomainEndpoint {
 @EJB private PublicationRepository repo;@EJB private ImportWorker worker;@EJB private IdentityRepository audit;
 public void lockMappingRegistry(){repo.active(true);}
 public Map<String,Object> active(){ActiveRelease active=repo.active(false);ReleaseManifest m=active==null?null:repo.release(active.releaseId);return m==null?Json.map("releaseId",null,"version",active==null?0:active.version):view(m,active.version);}
 public void inject(ApiRequest r,Actor actor){
 if(r.path.equals("/player-profiles")||r.path.startsWith("/player-profiles/")){resolveProfileSources(r);return;}
 String explicitMapping=r.parameter("mappingVersion"),identityMapping=r.parameter("identityMappingVersion");
 if(explicitMapping!=null&&identityMapping!=null&&!explicitMapping.equals(identityMapping))throw new DomainException("INVALID_INPUT","身份映射版本参数冲突");
 if(explicitMapping==null)explicitMapping=identityMapping;
 if(explicitMapping!=null){r.query.put("mappingVersion",explicitMapping);r.query.put("identityMappingVersion",explicitMapping);}
 if(r.parameter("snapshotId")!=null){if(r.parameter("gameSnapshotId")!=null&&!r.parameter("snapshotId").equals(r.parameter("gameSnapshotId")))throw new DomainException("INVALID_INPUT","快照参数冲突");r.query.put("gameSnapshotId",r.parameter("snapshotId"));}
 Map<String,Object> m=active();if(r.parameter("releaseId")!=null){ReleaseManifest selected=repo.release(r.parameter("releaseId"));if(selected==null)throw new DomainException("NOT_FOUND","发布清单不存在");m=view(selected,0);}for(String key:Arrays.asList("releaseId","realPublicationId","catalogPublicationId","gameSnapshotId","identityMappingVersion"))if(r.parameter(key)==null&&m.get(key)!=null)r.query.put(key,String.valueOf(m.get(key)));if(r.parameter("snapshotId")==null&&r.parameter("gameSnapshotId")!=null)r.query.put("snapshotId",r.parameter("gameSnapshotId"));if(r.parameter("mappingVersion")==null&&r.parameter("identityMappingVersion")!=null&&!("/admin/game/identity-matches".equals(r.path)&&"GET".equals(r.method)))r.query.put("mappingVersion",r.parameter("identityMappingVersion"));if(!r.path.startsWith("/admin/")){
 checkPublished(r.parameter("realPublicationId"),"REAL");checkPublished(r.parameter("catalogPublicationId"),"REAL","CATALOG");
 checkPublished(r.parameter("gameSnapshotId"),"GAME");checkPublished(r.parameter("snapshotId"),"GAME");
 // Maintainers may preview a draft; private scenarios must freeze a released mapping even for an administrator.
 if(actor==null||!actor.maintainer()||("/scenarios".equals(r.path)&&"POST".equals(r.method)))checkPublishedMapping(r.parameter("mappingVersion"));
 }}
 public Map<String,Object> resolveProfileSources(ApiRequest r){
  String mapping=r.parameter("mappingVersion"),identity=r.parameter("identityMappingVersion"),snapshot=r.parameter("gameSnapshotId"),legacy=r.parameter("snapshotId");
  if(mapping!=null&&identity!=null&&!mapping.equals(identity)||snapshot!=null&&legacy!=null&&!snapshot.equals(legacy))throw new DomainException("INVALID_INPUT","发布版本参数冲突");
  if(mapping==null)mapping=identity;if(snapshot==null)snapshot=legacy;
  Map<String,String> supplied=new LinkedHashMap<>();supplied.put("catalogPublicationId",r.parameter("catalogPublicationId"));supplied.put("realPublicationId",r.parameter("realPublicationId"));supplied.put("gameSnapshotId",snapshot);supplied.put("identityMappingVersion",mapping);
  ReleaseManifest chosen=null;String release=r.parameter("releaseId");
  if(release!=null){chosen=repo.release(release);if(chosen==null)throw new DomainException("DATASET_INVALID","发布清单不存在");}
  else if(supplied.values().stream().anyMatch(Objects::nonNull)){
   for(ReleaseManifest item:repo.releases())if(profileMatches(item,supplied)){if(chosen!=null&&!sameProfileSources(chosen,item))throw new DomainException("INVALID_INPUT","版本组合不唯一，请指定releaseId");if(chosen==null||item.id.compareTo(chosen.id)<0)chosen=item;}
  }else{ActiveRelease a=repo.active(false);chosen=a==null?null:repo.release(a.releaseId);}
  if(chosen==null||!profileMatches(chosen,supplied))throw new DomainException("DATASET_INVALID","请选择同一发布清单中的球员资料版本");
  checkPublished(chosen.realPublicationId,"REAL");checkPublished(chosen.catalogPublicationId,"REAL","CATALOG");checkPublished(chosen.gameSnapshotId,"GAME");
  Map<String,Object> out=view(chosen,0);out.put("mappingVersion",chosen.identityMappingVersion);
  for(Map.Entry<String,Object> e:out.entrySet())if(e.getValue()!=null&&!"version".equals(e.getKey()))r.query.put(e.getKey(),String.valueOf(e.getValue()));
  if(chosen.gameSnapshotId!=null)r.query.put("snapshotId",chosen.gameSnapshotId);return out;
 }
 private static boolean profileMatches(ReleaseManifest m,Map<String,String> supplied){Map<String,String> actual=new LinkedHashMap<>();actual.put("catalogPublicationId",m.catalogPublicationId);actual.put("realPublicationId",m.realPublicationId);actual.put("gameSnapshotId",m.gameSnapshotId);actual.put("identityMappingVersion",m.identityMappingVersion);for(Map.Entry<String,String> e:supplied.entrySet())if(e.getValue()!=null&&!e.getValue().equals(actual.get(e.getKey())))return false;return true;}
 private static boolean sameProfileSources(ReleaseManifest a,ReleaseManifest b){return Objects.equals(a.catalogPublicationId,b.catalogPublicationId)&&Objects.equals(a.realPublicationId,b.realPublicationId)&&Objects.equals(a.gameSnapshotId,b.gameSnapshotId)&&Objects.equals(a.identityMappingVersion,b.identityMappingVersion);}
 public void checkPublishedMapping(String version){if(version==null)return;for(ReleaseManifest release:repo.releases())if(version.equals(release.identityMappingVersion))return;throw new DomainException("DATASET_INVALID","身份映射版本尚未被发布清单固定");}
 public ApiResponse handle(ApiRequest r,Actor actor){if(r.path.equals("/releases/active")){Requests.method(r,"GET");return Json.ok(r,active());}Requests.maintainer(actor);JsonNode b=Json.body(r);
  if(r.path.equals("/admin/artifacts")){Requests.method(r,"POST");String type=Requests.text(b,"type");if(!Arrays.asList("REAL","GAME","CATALOG").contains(type))throw new DomainException("INVALID_INPUT","来源类型无效");Path path;String source=b.path("source").asText("");if(source.equals("BUNDLED_REAL")&&type.equals("REAL"))path=Paths.get(System.getProperty("football.real.zip"));else if(source.equals("BUNDLED_GAME")&&type.equals("GAME"))path=Paths.get(System.getProperty("football.game.zip"));else{String upload=Requests.text(b,"uploadId");if(!upload.matches("[a-f0-9-]{36}"))throw new DomainException("INVALID_INPUT","uploadId无效");path=Paths.get(System.getProperty("football.uploads")).resolve(upload+".zip");}try{long size=Files.size(path);if(size<=0||size>80L*1024*1024)throw new DomainException("DATASET_INVALID","包大小须在80MB以内");SourceArtifact a=new SourceArtifact();a.id="artifact-"+UUID.randomUUID();a.type=type;a.localPath=path.toString();a.packageHash=SafeArchives.hash(path);a.size=size;a.createdAt=System.currentTimeMillis();a.name=type+" ZIP";repo.save(a);return Json.ok(r,Json.map("id",a.id,"artifactId",a.id,"type",a.type,"packageHash",a.packageHash,"size",a.size));}catch(java.io.IOException e){throw new DomainException("DATASET_INVALID","上传文件不存在");}}
  if(r.path.equals("/admin/imports"))return imports(r,b);
  if(r.path.matches("/admin/imports/[^/]+/start"))return startImport(r);
  if(r.path.startsWith("/admin/imports/"))return importStatus(r);
  if(r.path.equals("/admin/conflicts")){Requests.method(r,"GET");return Json.ok(r,repo.issues(r.parameter("batchId")));}
  if(r.path.matches("/admin/conflicts/[^/]+/resolve"))return resolveConflict(r,actor,b);
  if(r.path.equals("/admin/publications"))return publishVersion(r,actor,b);
  if(r.path.equals("/admin/releases")){if(r.method.equals("GET")){List<Object> releases=new ArrayList<Object>();for(ReleaseManifest item:repo.releases())releases.add(view(item,0));return Json.ok(r,releases);}Requests.method(r,"POST");lockMappingRegistry();ReleaseManifest m=new ReleaseManifest();m.id="release-"+UUID.randomUUID();m.realPublicationId=optional(b,"realPublicationId");m.catalogPublicationId=optional(b,"catalogPublicationId");m.gameSnapshotId=optional(b,"gameSnapshotId");m.identityMappingVersion=b.path("identityMappingVersion").asText("UNMATCHED_V1");if(m.realPublicationId==null&&m.gameSnapshotId==null)throw new DomainException("INVALID_INPUT","发布清单至少包含一种数据版本");checkPublished(m.realPublicationId,"REAL");checkPublished(m.catalogPublicationId,"REAL","CATALOG");checkPublished(m.gameSnapshotId,"GAME");m.createdBy=actor.id;m.createdAt=System.currentTimeMillis();repo.save(m);return Json.ok(r,view(m,0));}
  if(r.path.matches("/admin/releases/[^/]+/activate"))return activateRelease(r,actor,b);
  throw new DomainException("NOT_FOUND","管理接口不存在");
 }

 private ApiResponse imports(ApiRequest request, JsonNode body) {
  if (request.method.equals("GET")) {
   return Json.ok(request, repo.batches());
  }
  Requests.method(request, "POST");
  SourceArtifact artifact = repo.artifact(Requests.text(body, "artifactId"));
  if (artifact == null) {
   throw new DomainException("NOT_FOUND", "资料包不存在");
  }
  String key = Passwords.digest(artifact.type + "|" + artifact.packageHash + "|PARSER_V1|RULE_V1"
      + (body.path("reprocess").asBoolean(false) ? "|" + UUID.randomUUID() : ""));
  ImportBatch existing = repo.byKey(key);
  if (existing != null) {
   return Json.ok(request, existing);
  }
  ImportBatch batch = new ImportBatch();
  batch.id = "batch-" + UUID.randomUUID();
  batch.importKey = key;
  batch.artifactId = artifact.id;
  batch.type = artifact.type;
  batch.status = "VALIDATING";
  batch.parserVersion = "PARSER_V1";
  batch.ruleVersion = "RULE_V1";
  batch.dataVersion = artifact.type.toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID();
  batch.createdAt = System.currentTimeMillis();
  repo.save(batch);
  repo.flush();
  return Json.ok(request, batch);
 }

 private ApiResponse startImport(ApiRequest request) {
  Requests.method(request, "POST");
  ImportBatch batch = requireBatch(request.path.split("/")[3]);
  if (!batch.status.equals("VALIDATING")) {
   return Json.ok(request, batch);
  }
  batch.status = "IMPORTING";
  repo.flush();
  return Json.ok(request, batch);
 }

 private ApiResponse importStatus(ApiRequest request) {
  Requests.method(request, "GET");
  return Json.ok(request, requireBatch(request.path.substring(15)));
 }

 private ImportBatch requireBatch(String id) {
  ImportBatch batch = repo.batch(id);
  if (batch == null) {
   throw new DomainException("NOT_FOUND", "批次不存在");
  }
  return batch;
 }

 private ApiResponse resolveConflict(ApiRequest request, Actor actor, JsonNode body) {
  Requests.method(request, "POST");
  ValidationIssue issue = repo.issue(request.path.split("/")[3]);
  if (issue == null) {
   throw new DomainException("NOT_FOUND", "审查项不存在");
  }
  ImportBatch reviewBatch = repo.batch(issue.batchId);
  if (!"REVIEW_REQUIRED".equals(reviewBatch.status) || !"OPEN".equals(issue.status)) {
   throw new DomainException("VERSION_CONFLICT", "此批次或审查项已不在待审查状态");
  }
  TransferRules.version(issue.version, Requests.version(body));
  issue.decision = Requests.text(body, "reason");
  issue.reviewer = actor.id;
  issue.status = "RESOLVED";
  ImportBatch batch = repo.batch(issue.batchId);
  boolean completed = true;
  for (ValidationIssue item : repo.issues(batch.id)) {
   if (!item.status.equals("RESOLVED")) {
    completed = false;
   }
  }
  if (completed) {
   batch.status = "READY";
  }
  audit.audit(actor.id, "REVIEW_IMPORT", issue.id, request.requestId);
  repo.flush();
  return Json.ok(request, issue);
 }

 private ApiResponse publishVersion(ApiRequest request, Actor actor, JsonNode body) {
  Requests.method(request, "POST");
  ImportBatch batch = requireBatch(Requests.text(body, "batchId"));
  if (!Arrays.asList("READY", "PUBLISHED").contains(batch.status)) {
   throw new DomainException("DATASET_INVALID", "仅完成审查的批次可发布");
  }
  batch.status = "PUBLISHED";
  audit.audit(actor.id, "PUBLISH_DATA_VERSION", batch.dataVersion, request.requestId);
  return Json.ok(request, Json.map("publicationId", batch.dataVersion, "type", batch.type));
 }


 private ApiResponse activateRelease(ApiRequest request, Actor actor, JsonNode body) {
  Requests.method(request, "POST");
  ReleaseManifest manifest = repo.release(request.path.split("/")[3]);
  if (manifest == null) {
   throw new DomainException("NOT_FOUND", "发布清单不存在");
  }
  ActiveRelease active = repo.active(true);
  String key = Passwords.digest(actor.id + "|activate|" + Requests.text(body, "idempotencyKey"));
  String requestHash = Passwords.digest(request.path + Json.canonical(body));
  ReleaseReceipt previous = repo.receipt(key);
  if (previous != null) {
   if (!previous.requestHash.equals(requestHash)) {
    throw new DomainException("IDEMPOTENCY_CONFLICT", "发布幂等键冲突");
   }
   return new ApiResponse(200, previous.resultJson);
  }
  TransferRules.version(active.version, Requests.version(body));
  active.releaseId = manifest.id;
  repo.flush();
  ApiResponse response = Json.ok(request, view(manifest, active.version));
  ReleaseReceipt receipt = new ReleaseReceipt();
  receipt.id = key;
  receipt.requestHash = requestHash;
  receipt.resultJson = response.json;
  repo.save(receipt);
  audit.audit(actor.id, "ACTIVATE_RELEASE", manifest.id, request.requestId);
  return response;
 }

 @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED) public void dispatchImport(String id){worker.execute(id);}
 private String optional(JsonNode b,String key){return b.hasNonNull(key)?Requests.text(b,key):null;}
 public void checkPublished(String id,String... types){if(id==null)return;for(ImportBatch b:repo.batches())if(id.equals(b.dataVersion)&&"PUBLISHED".equals(b.status)&&Arrays.asList(types).contains(b.type))return;throw new DomainException("DATASET_INVALID","所选数据版本尚未发布");}
 private Map<String,Object> view(ReleaseManifest m,long version){return Json.map("releaseId",m.id,"realPublicationId",m.realPublicationId,"catalogPublicationId",m.catalogPublicationId,"gameSnapshotId",m.gameSnapshotId,"identityMappingVersion",m.identityMappingVersion,"version",version);}
}
