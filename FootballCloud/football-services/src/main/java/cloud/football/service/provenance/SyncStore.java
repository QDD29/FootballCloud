package cloud.football.service.provenance;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.domain.identity.Passwords;import cloud.football.ingestion.real.FplSnapshot;
import cloud.football.persistence.provenance.*;import cloud.football.persistence.identity.IdentityRepository;import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;
import javax.ejb.*;import java.util.*;

@Stateless public class SyncStore {
 @EJB private SyncRepository repo;@EJB private PublicationRepository publications;@EJB private FplPublication publisher;@EJB private IdentityRepository audit;
 private SyncSettings settings(boolean lock){SyncSettings s=repo.settings(lock);if(s==null)throw new DomainException("SERVICE_UNAVAILABLE","请先执行 V019 数据迁移");return s;}
 private SyncRun run(String id,boolean lock){SyncRun r=repo.run(id,lock);if(r==null)throw new DomainException("NOT_FOUND","同步批次不存在");return r;}
 private static void version(long actual,JsonNode b){if(actual!=Requests.version(b))throw new DomainException("VERSION_CONFLICT","记录已变化，请刷新后重试");}
 public Map<String,Object> status(boolean admin){SyncSettings s=settings(false);List<SyncRun> recent=repo.summaries(0,10);ActiveRelease a=publications.active(false);Long fetchedAt=repo.activeFetchedAt(a==null?null:a.releaseId);
  Map<String,Object> out=Json.map("source","英超官方 FPL","sourceUrl","https://fantasy.premierleague.com/","enabled",s.enabled,"autoPublish",s.autoPublish,"times",s.times,"timeZone",s.timeZone,"nextRunAt",s.nextRunAt,"lastCheckedAt",s.lastCheckedAt,"lastSuccessAt",s.lastSuccessAt,"activeReleaseId",a==null?null:a.releaseId,"activeVersion",a==null?0:a.version,"activeFetchedAt",fetchedAt,"coverage","英超赛程、比分、球员资料及 FPL 逐场统计；PL 独有指标未提供","running",s.runningId!=null);
  if(!recent.isEmpty()){SyncRun latest=recent.get(0);out.put("lastStatus",latest.status);out.put("lastMessage",latest.message);out.put("publicationHeld",latest.held&&"READY".equals(latest.status));out.put("publishAt",latest.publishAt);}
  if(admin){out.put("version",s.version);out.put("reviewMinutes",s.reviewMinutes);out.put("overrideCount",SyncPolicy.object(s.overridesJson).size());List<Object> runs=new ArrayList<Object>();for(SyncRun r:recent)runs.add(view(r));out.put("runs",runs);}
  return out;
 }
 public Object configure(JsonNode b,Actor actor,String requestId){SyncSettings s=settings(true);version(s.version,b);
  String times=Requests.text(b,"times"),zone=Requests.text(b,"timeZone");long next=SyncPolicy.next(times,zone,System.currentTimeMillis());int grace=b.path("reviewMinutes").asInt(-1);if(grace<0||grace>1440||!b.path("enabled").isBoolean()||!b.path("autoPublish").isBoolean())throw new DomainException("INVALID_INPUT","同步设置无效");
  s.times=times;s.timeZone=zone;s.reviewMinutes=grace;s.enabled=b.path("enabled").asBoolean();s.autoPublish=b.path("autoPublish").asBoolean();s.nextRunAt=next;audit.audit(actor.id,"CONFIGURE_SYNC","football",requestId);repo.flush();return status(true);
 }
 public String claim(boolean scheduled,String actor){SyncSettings s=settings(true);long now=System.currentTimeMillis();
  if(s.runningId!=null)return null;if(scheduled){if(!s.enabled)return null;if(s.nextRunAt==0){s.nextRunAt=SyncPolicy.next(s.times,s.timeZone,now);return null;}if(s.nextRunAt>now)return null;}
  s.nextRunAt=SyncPolicy.next(s.times,s.timeZone,now);SyncRun r=new SyncRun();r.id="sync-"+UUID.randomUUID();r.createdBy=actor;r.startedAt=now;ActiveRelease active=publications.active(false);r.baseReleaseId=active==null?null:active.releaseId;repo.save(r);s.runningId=r.id;return r.id;
 }
 /** Visitor-triggered checks share the database lease and cannot override administrator publication decisions. */
 public String claimVisit(boolean retry){SyncSettings s=settings(true);if(!s.enabled||s.runningId!=null)return null;
  List<SyncRun> recent=repo.summaries(0,1);SyncRun latest=recent.isEmpty()?null:recent.get(0);
  if(latest!=null&&"READY".equals(latest.status))return null;
  long last=Math.max(s.lastCheckedAt,latest==null?0:latest.startedAt),cooldown=retry&&latest!=null&&"FAILED".equals(latest.status)?60000L:900000L,now=System.currentTimeMillis();
  if(last>0&&now-last<cooldown)return null;String id=claim(false,"SYSTEM_VISIT");s.lastCheckedAt=now;return id;
 }
 @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW) public void progress(String id,int done,int total){SyncRun r=run(id,true);if(!"FETCHING".equals(r.status))throw new DomainException("VERSION_CONFLICT","同步已停止");r.completedPlayers=done;r.totalPlayers=total;}
 public void fetched(String id,ObjectNode data){SyncSettings s=settings(true);SyncRun r=run(id,true);if(!id.equals(s.runningId)||!"FETCHING".equals(r.status))return;
  r.sourceJson=data.toString();r.sourceHash=Passwords.digest(Json.canonical(data));r.finishedAt=System.currentTimeMillis();s.lastCheckedAt=r.finishedAt;s.lastSuccessAt=r.finishedAt;s.runningId=null;
  SyncRun previous=repo.latestSource(id);
  ObjectNode effective=data.deepCopy();SyncPolicy.overrides(effective,SyncPolicy.object(s.overridesJson));FplSnapshot.validate(effective);r.payloadJson=effective.toString();
  r.changesJson=Json.stringify(Json.map("matches",data.path("matches").size(),"players",data.path("players").size(),"previousHash",previous==null?null:previous.sourceHash,"sourceHash",r.sourceHash));
  if(previous!=null&&r.sourceHash.equals(previous.sourceHash)&&r.payloadJson.equals(previous.payloadJson)){r.status="NO_CHANGE";r.message="来源内容未变化，保留当前发布";}else{r.status="READY";r.publishAt=r.finishedAt+s.reviewMinutes*60000L;r.message="校验通过，等待定时发布或管理员处理";}
 }
 public void failed(String id){failed(id,false);}
 public void failed(String id,boolean network){SyncSettings s=settings(true);SyncRun r=run(id,true);if("FETCHING".equals(r.status)){r.status="FAILED";r.message=network?"无法连接官方数据源，请检查服务器网络后重试；现有数据仍可使用":"来源校验失败或同步中断，现有发布保持可用；可重试或请管理员核对";r.finishedAt=System.currentTimeMillis();}if(id.equals(s.runningId))s.runningId=null;s.lastCheckedAt=System.currentTimeMillis();}
 public void recover(){SyncSettings s=settings(true);if(s.runningId!=null)failed(s.runningId);}
 public void defer(String id){settings(true);SyncRun r=run(id,true);if("READY".equals(r.status)){r.held=true;r.message="自动发布失败，当前发布保持可用，请管理员核对后重试";}}
 public Object clearOverrides(JsonNode body,Actor actor,String requestId){SyncSettings s=settings(true);version(s.version,body);Requests.text(body,"reason");s.overridesJson="{}";audit.audit(actor.id,"CLEAR_SYNC_OVERRIDES","football",requestId);repo.flush();return status(true);}
 public List<String> due(){SyncSettings s=settings(false);return s.enabled&&s.autoPublish?repo.dueIds(System.currentTimeMillis()):Collections.<String>emptyList();}
 public Object publish(String id,JsonNode b,Actor actor,String requestId){SyncSettings s=settings(true);SyncRun r=run(id,true);ActiveRelease active=publications.active(true);if(active==null){active=new ActiveRelease();publications.save(active);}
  if(actor!=null){version(r.version,b);if(active.version!=b.path("activeVersion").asLong(-1))throw new DomainException("VERSION_CONFLICT","活动发布已变化，请刷新");}
  else if(!s.enabled||!s.autoPublish||r.held||r.publishAt>System.currentTimeMillis())return view(r);
  if(!"READY".equals(r.status)){if(actor==null)return view(r);throw new DomainException("VERSION_CONFLICT","仅待发布批次可发布");}
  if(actor==null&&!Objects.equals(r.baseReleaseId,active.releaseId)){r.held=true;r.message="活动发布已被修改，请管理员核对后发布";return view(r);}
  if(actor==null&&active.releaseId!=null){
   ReleaseManifest current=publications.release(active.releaseId);
   if(current==null||!FplPublication.isFplPublication(current.realPublicationId)){
    r.held=true;
    r.message="同步数据只覆盖 FPL 指标。请管理员核对当前离线数据的覆盖范围后手动发布。";
    return view(r);
   }
  }
  r.releaseId=publisher.publish(r,actor==null?"SYSTEM_SYNC":actor.id,active);r.status="PUBLISHED";r.held=false;r.message="已发布并激活";audit.audit(actor==null?"SYSTEM_SYNC":actor.id,"PUBLISH_SYNC",r.id,requestId);repo.flush();return view(r);
 }
 public Object action(String id,String action,JsonNode b,Actor actor,String requestId){settings(true);SyncRun r=run(id,true);version(r.version,b);
  if("hold".equals(action)){if(!"READY".equals(r.status))throw new DomainException("VERSION_CONFLICT","当前批次不可暂停发布");r.held=true;}
  else if("resume".equals(action)){if(!"READY".equals(r.status))throw new DomainException("VERSION_CONFLICT","当前批次不可恢复发布");r.held=false;r.publishAt=System.currentTimeMillis()+settings(false).reviewMinutes*60000L;}
  else if("reject".equals(action)){if(!Arrays.asList("READY","FETCHING").contains(r.status))throw new DomainException("VERSION_CONFLICT","当前批次不可撤回");r.status="REJECTED";SyncSettings s=settings(true);if(id.equals(s.runningId))s.runningId=null;}
  else if("correct".equals(action)){if(r.payloadJson==null||!Arrays.asList("READY","PUBLISHED","NO_CHANGE").contains(r.status))throw new DomainException("VERSION_CONFLICT","当前批次不可更正");String reason=Requests.text(b,"reason"),kind=Requests.text(b,"kind"),key=Requests.text(b,"recordId");
   if(reason.length()>400)throw new DomainException("INVALID_INPUT","更正原因最多400字");ObjectNode data=SyncPolicy.object(r.payloadJson);ObjectNode changeLog=SyncPolicy.object(r.changesJson);ArrayNode corrections=changeLog.has("corrections")?(ArrayNode)changeLog.get("corrections"):changeLog.putArray("corrections");corrections.addObject().put("actorId",actor.id).put("at",System.currentTimeMillis()).put("kind",kind).put("recordId",key).put("reason",reason).set("before",SyncPolicy.record(data,kind,key).deepCopy());SyncPolicy.patch(data,kind,key,b.path("fields"));FplSnapshot.validate(data);
   SyncSettings s=settings(true);ObjectNode overrides=SyncPolicy.object(s.overridesJson);String overrideKey=data.path("season").asText()+"|"+kind+"/"+key;ObjectNode fields=overrides.has(overrideKey)?(ObjectNode)overrides.get(overrideKey):overrides.putObject(overrideKey);fields.setAll((ObjectNode)b.path("fields"));s.overridesJson=overrides.toString();
   if(!"READY".equals(r.status)){SyncRun copy=new SyncRun();copy.id="sync-"+UUID.randomUUID();copy.parentId=r.id;copy.createdBy=actor.id;copy.startedAt=System.currentTimeMillis();copy.finishedAt=r.finishedAt;copy.sourceHash=r.sourceHash;copy.sourceJson=r.sourceJson;copy.payloadJson=data.toString();copy.status="READY";copy.held=true;ActiveRelease active=publications.active(false);copy.baseReleaseId=active==null?null:active.releaseId;copy.message="人工更正："+reason;repo.save(copy);r=copy;}else{r.payloadJson=data.toString();r.held=true;r.message="人工更正："+reason;}
  r.changesJson=changeLog.toString();
  }else throw new DomainException("NOT_FOUND","同步操作不存在");audit.audit(actor.id,"SYNC_"+action.toUpperCase(Locale.ROOT),r.id,requestId);repo.flush();return view(r);
 }
 public Object records(String id,ApiRequest request){SyncRun run=run(id,false);ObjectNode data=SyncPolicy.object(run.payloadJson);String kind=request.parameter("kind");if(!Arrays.asList("matches","players","performances").contains(kind))throw new DomainException("INVALID_INPUT","请选择比赛、球员或逐场数据");int page=Requests.page(request),size=Requests.size(request),from=(page-1)*size;List<Object> result=new ArrayList<Object>();int count=0;String keyword=request.parameter("query");
  if("true".equals(request.parameter("original")))data=SyncPolicy.object(run.sourceJson);
  Iterable<JsonNode> rows="performances".equals(kind)?data.path("histories").path(request.parameter("playerId")==null?"":request.parameter("playerId")):data.path(kind);
  for(JsonNode row:rows){if(keyword!=null&&!row.toString().toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT)))continue;if(count>=from&&result.size()<size)result.add(row);count++;}return Json.map("kind",kind,"items",result,"page",page,"total",count,"version",run.version);
 }
 public Object history(ApiRequest r){List<Object> result=new ArrayList<Object>();for(SyncRun run:repo.summaries((Requests.page(r)-1)*Requests.size(r),Requests.size(r)))result.add(view(run));return result;}
 private static Map<String,Object> view(SyncRun r){return Json.map("id",r.id,"status",r.status,"version",r.version,"held",r.held,"startedAt",r.startedAt,"finishedAt",r.finishedAt,"publishAt",r.publishAt,"message",r.message,"releaseId",r.releaseId,"parentId",r.parentId,"completedPlayers",r.completedPlayers,"totalPlayers",r.totalPlayers,"sourceHash",r.sourceHash,"changes",SyncPolicy.object(r.changesJson));}
}
