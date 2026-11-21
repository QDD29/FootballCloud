// 用途：处理个人存档伤情登记和到期确认。
package cloud.football.service.injury;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.personal.*;
import cloud.football.persistence.simulation.*;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import javax.ejb.*;
import java.util.*;

/**
 * Injury / recovery state of one personal lineup (either an activated simulation save or a "my team" rehearsal plan).
 * Durations follow the training module exactly (24 / 72 / 168 real hours); recovery completes only after the
 * deadline has passed AND the user confirms it. Nothing here touches published REAL data.
 */
@Stateless @LocalBean public class InjuryRosterServiceBean implements DomainEndpoint {
 private static final int HOURS_REST=24, HOURS_LIGHT=72, HOURS_STRIKE=168;
 private static final String TIER_REST="REST", TIER_LIGHT="LIGHT", TIER_STRIKE="STRIKE";
 private static final String STATUS_RECOVERING="RECOVERING", STATUS_READY="READY";

 @EJB private LineupSaveRepository saves;
 @EJB private PersonalRepository personal;
 @EJB private InjuryRepository injuries;

 /** Owner-verified scope of one lineup. A REAL-context rehearsal plan has no scenario/club. */
 private static final class Scope {
  String lineupId,scenarioId,clubId;
 }

 private static DomainException invalid(String reason){return new DomainException("INVALID_INPUT",reason);}

 private static int hours(String tier){
  int duration=hoursOf(tier);
  if(duration==0)throw invalid("伤情类型无效，只支持 REST / LIGHT / STRIKE");
  return duration;
 }

 private Scope scope(String lineupId,Actor actor){
  Requests.authenticated(actor);
  Scope scope=new Scope();
  scope.lineupId=lineupId;
  LineupSave save=saves.find(lineupId);
  if(save!=null){
   if(!save.ownerId.equals(actor.id))throw new DomainException("NOT_FOUND","找不到本人的阵容存档");
   if(save.archived)throw new DomainException("FORBIDDEN","已归档存档不能登记伤情");
   scope.scenarioId=save.scenarioId;
   scope.clubId=save.clubId;
   return scope;
  }
  LineupPlan plan=personal.lineup(lineupId);
  if(plan==null||!plan.ownerId.equals(actor.id))throw new DomainException("NOT_FOUND","找不到本人的阵容");
  scope.scenarioId="SIMULATION".equals(plan.contextType)?plan.contextId:null;
  scope.clubId=plan.actingClub;
  return scope;
 }

 private static Map<String,Object> view(InjuryRecord record,long now){
  long left=record.finishesAt-now;
  String status=left>0?STATUS_RECOVERING:STATUS_READY;
  return Json.map("id",record.id,"playerId",record.playerId,"tier",record.tier,"status",status,
   "hours",hoursOf(record.tier),"startsAt",record.startsAt,"finishesAt",record.finishesAt,
   "remainingHours",left>0?(left+3599999L)/3600000L:0L,"ready",left<=0);
 }

 private static int hoursOf(String tier){
  if(TIER_REST.equals(tier))return HOURS_REST;
  if(TIER_LIGHT.equals(tier))return HOURS_LIGHT;
  if(TIER_STRIKE.equals(tier))return HOURS_STRIKE;
  return 0;
 }

 private Map<String,Object> list(Scope scope){
  long now=SystemTime.now();
  List<Map<String,Object>> rows=new ArrayList<Map<String,Object>>();
  for(InjuryRecord record:injuries.byLineup(scope.lineupId))rows.add(view(record,now));
  return Json.map("lineupId",scope.lineupId,"serverTime",now,"injuries",rows);
 }

 public ApiResponse handle(ApiRequest r,Actor actor){
  String[] p=r.path.split("/");
  if(p.length<5||!"me".equals(p[1])||!"lineup-saves".equals(p[2])||!"injuries".equals(p[4]))throw invalid("伤情接口路径无效");
  String lineupId=p[3];
  String recordId=p.length>5?p[5]:"";
  String action=p.length>6?p[6]:"";
  Scope scope=scope(lineupId,actor);
  if("GET".equals(r.method)&&recordId.isEmpty())return Json.ok(r,list(scope));
  if("POST".equals(r.method)&&recordId.isEmpty())return Json.ok(r,register(r,scope,actor));
  if("POST".equals(r.method)&&!recordId.isEmpty()&&"complete".equals(action))return Json.ok(r,complete(scope,recordId));
  if("DELETE".equals(r.method)&&!recordId.isEmpty())return Json.ok(r,delete(scope,recordId));
  throw new DomainException("INVALID_INPUT","不支持的伤情操作");
 }

 private Map<String,Object> register(ApiRequest r,Scope scope,Actor actor){
  JsonNode body=Json.body(r);
  String playerId=Requests.text(body,"playerId");
  if(playerId.isEmpty())throw invalid("playerId必填");
  String tier=Requests.text(body,"tier");
  int hours=hours(tier);
  long now=SystemTime.now();
  InjuryRecord record=injuries.byPlayer(scope.lineupId,playerId,true);
  if(record==null){
   record=new InjuryRecord();
   record.id="injury-"+UUID.randomUUID();
   record.scenarioId=scope.scenarioId;
   record.lineupId=scope.lineupId;
   record.playerId=playerId;
   record.clubId=scope.clubId;
   record.createdBy=actor.id;
   setRecoveryPeriod(record,tier,now,hours);
   injuries.save(record);
  }else{
   setRecoveryPeriod(record,tier,now,hours);
   record.completedAt=null;
  }
  injuries.flush();
  return list(scope);
 }

 private static void setRecoveryPeriod(InjuryRecord record, String tier, long now, int hours) {
  record.tier = tier;
  record.status = STATUS_RECOVERING;
  record.startsAt = now;
  record.finishesAt = now + hours * 3600000L;
 }

 private Map<String,Object> complete(Scope scope,String recordId){
  InjuryRecord record=lockedRecord(scope,recordId);
  long now=SystemTime.now();
  if(now<record.finishesAt)throw new DomainException("NOT_READY","康复时间未到，不能确认复出");
  return remove(scope,record);
 }

 private Map<String,Object> delete(Scope scope,String recordId){
  return remove(scope,lockedRecord(scope,recordId));
 }

 private InjuryRecord lockedRecord(Scope scope, String recordId) {
  InjuryRecord record = injuries.find(recordId, true);
  if (record == null || !scope.lineupId.equals(record.lineupId)) {
   throw new DomainException("NOT_FOUND", "伤情记录不存在");
  }
  return record;
 }

 private Map<String,Object> remove(Scope scope, InjuryRecord record) {
  injuries.remove(record);
  injuries.flush();
  return list(scope);
 }
}
