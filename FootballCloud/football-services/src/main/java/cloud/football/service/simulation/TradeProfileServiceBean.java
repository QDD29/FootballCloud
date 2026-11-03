package cloud.football.service.simulation;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.domain.simulation.TransferRules;
import cloud.football.persistence.simulation.*;
import cloud.football.service.support.DomainEndpoint;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import com.fasterxml.jackson.databind.JsonNode;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import java.math.BigDecimal;
import java.util.*;

/** Explicit simulation assumptions, separate from the immutable real and FC source records. */
@Stateless @LocalBean public class TradeProfileServiceBean implements DomainEndpoint {
 @EJB private SimulationRepository repo;
 @EJB private SimulationAccess access;
 @EJB private TradeRosterServiceBean roster;
 @EJB private TrainingRepository training;
 private static final Set<String> FIELDS=new HashSet<String>(Arrays.asList("contractStatus","age",
   "annualSalary","simulatedValue","releaseClauseAmount","source","reason","expectedVersion",
   "confirmSimulationOnly","releaseToFreeAgency","idempotencyKey"));

 @Override public ApiResponse handle(ApiRequest request,Actor actor){
  Requests.authenticated(actor);
  String[] parts=request.path.split("/");
  if(parts.length!=5||!"scenarios".equals(parts[1])||!"profiles".equals(parts[3]))
   throw new DomainException("NOT_FOUND","模拟球员资料接口不存在");
  boolean write="PUT".equals(request.method);
  if(!write)Requests.method(request,"GET");
  Scenario scenario=access.scenario(parts[2],actor,write);
  SimulationPlayer player=access.player(scenario,parts[4]);
  SimulationPlayerProfile profile=repo.profile(player.id);
  if(profile!=null&&!scenario.id.equals(profile.scenarioId))
   throw new DomainException("DATASET_INVALID","模拟球员资料场景不一致");
  if(!write)return view(request,scenario,player.id,profile,actor);
  access.owner(scenario,actor);
  JsonNode body=Json.body(request);
  String receiptId=null,requestHash=null;
  if(body.hasNonNull("idempotencyKey")){
   String key=Requests.text(body,"idempotencyKey");if(key.length()>80)throw invalid("幂等键过长");
   receiptId=Passwords.digest(actor.id+"|"+scenario.id+"|profile:"+player.id+"|"+key);
   requestHash=Passwords.digest(request.method+"|"+request.path+"|"+Json.canonical(body));
   CommandReceipt previous=repo.receipt(receiptId);
   if(previous!=null){if(!requestHash.equals(previous.requestHash))throw new DomainException("IDEMPOTENCY_CONFLICT","相同幂等键对应不同请求");return new ApiResponse(previous.responseStatus,previous.responseJson);}
  }
  if(!body.isObject())throw invalid("模拟资料须为对象");
  Iterator<String> names=body.fieldNames();while(names.hasNext())
   if(!FIELDS.contains(names.next()))throw invalid("模拟资料存在未支持字段");
  if(!body.path("confirmSimulationOnly").isBoolean()||!body.path("confirmSimulationOnly").asBoolean())
   throw invalid("须明确确认资料仅作为模拟设定");
  String reason=Requests.text(body,"reason");
  if(body.has("source")&&(!body.get("source").isTextual()||!"SIMULATED".equals(body.get("source").asText())))
   throw invalid("此接口只能保存 SIMULATED 来源，不能伪造真实资料");
  if(profile!=null){
   JsonNode expected=body.get("expectedVersion");
   if(expected==null||!expected.isIntegralNumber()||!expected.canConvertToLong())
    throw invalid("expectedVersion 必须为整数");
   TransferRules.version(profile.version,expected.asLong());
  }
  String status=profile==null?"UNKNOWN":profile.contractStatus;
  if(body.has("contractStatus")){
   JsonNode value=body.get("contractStatus");
   status=value.isNull()?"UNKNOWN":value.isTextual()?value.asText():"";
   if(!Arrays.asList("UNKNOWN","CONTRACTED","EXPIRING","FREE_AGENT").contains(status))
    throw invalid("模拟合同状态无效");
  }
  Integer age=profile==null?null:profile.age;
  if(body.has("age")){
   JsonNode value=body.get("age");
   if(value.isNull())age=null;
   else if(!value.isIntegralNumber()||!value.canConvertToInt()||value.asInt()<16||value.asInt()>55)
    throw invalid("模拟年龄须为 16 至 55 的整数，或空值");
   else age=value.asInt();
  }
  BigDecimal salary=amount(body,"annualSalary",profile==null?null:profile.annualSalary);
  BigDecimal value=amount(body,"simulatedValue",profile==null?null:profile.simulatedValue);
  BigDecimal clause=amount(body,"releaseClauseAmount",profile==null?null:profile.releaseClauseAmount);
  if(value!=null&&value.signum()==0||clause!=null&&clause.signum()==0)throw invalid("模拟估值和解约金须大于零，未知请留空");
  Registration registration=repo.registration(player.id);
  if(registration==null||!scenario.id.equals(registration.scenarioId))
   throw new DomainException("DATASET_INVALID","模拟球员注册资料缺失或场景不一致");
  if(registration.reservedOfferId!=null)throw new DomainException("PLAYER_RESERVED","谈判已占用球员，先处理或取消报价再修改模拟资料");
  if(("CONTRACTED".equals(status)||"EXPIRING".equals(status))&&registration.owningClub==null)
   throw invalid("请先初始化模拟归属，再设定有效合同状态");
  boolean release="FREE_AGENT".equals(status)&&(registration.owningClub!=null||registration.playingClub!=null);
  if("FREE_AGENT".equals(status)){clause=null;if(!body.has("annualSalary"))salary=null;}
  if(body.has("releaseToFreeAgency")&&!body.get("releaseToFreeAgency").isBoolean())
   throw invalid("releaseToFreeAgency 须为布尔值");
  if(body.path("releaseToFreeAgency").asBoolean(false)&&!"FREE_AGENT".equals(status))
   throw invalid("释放确认只能用于 FREE_AGENT 状态");
  if("FREE_AGENT".equals(status)){
   if(registration.activeLoanId!=null)throw new DomainException("ACTIVE_LOAN","租借中的球员不能设为自由球员");
   if(registration.reservedOfferId!=null)throw new DomainException("PLAYER_RESERVED","已被报价占用的球员不能设为自由球员");
   if(release&&!body.path("releaseToFreeAgency").asBoolean(false))
    throw invalid("球员已有模拟球队，须再次明确确认解除归属");
  }
  PlayerContract contract=release?repo.contract(player.id):null;
  if(contract!=null&&!scenario.id.equals(contract.scenarioId))
   throw new DomainException("DATASET_INVALID","模拟合同场景不一致");
  String before=profile==null?"UNKNOWN":profile.contractStatus;
  String oldOwner=registration.owningClub,oldPlaying=registration.playingClub;
  if(profile==null){profile=new SimulationPlayerProfile();profile.playerId=player.id;profile.scenarioId=scenario.id;repo.save(profile);}
  profile.contractStatus=status;profile.age=age;profile.annualSalary=salary;
  profile.simulatedValue=value;profile.releaseClauseAmount=clause;
  profile.source="SIMULATED";profile.reason=reason;profile.updatedAt=System.currentTimeMillis();
  if(release){
   training.interruptForDeparture(scenario.id,player.id,registration.playingClub,null,cloud.football.service.support.SystemTime.now());
   repo.closeHistory(scenario.id,player.id,cloud.football.service.support.SystemTime.now(scenario));
   registration.owningClub=null;registration.playingClub=null;
   MembershipHistory history=new MembershipHistory();history.id="membership-"+UUID.randomUUID();
   history.scenarioId=scenario.id;history.playerId=player.id;history.validFrom=cloud.football.service.support.SystemTime.now(scenario);
   history.reason="FREE_AGENT";history.initializationEvidence="SIMULATED: "+reason;repo.save(history);
   if(contract!=null){contract.status="RELEASED";contract.salaryCommitment=TradeMath.ZERO;}
   Set<String> formerClubs=new LinkedHashSet<String>(Arrays.asList(oldOwner,oldPlaying));formerClubs.remove(null);
   for(String club:formerClubs){
    TransferOffer removal=new TransferOffer();removal.playerId=player.id;removal.fromClub=club;
    removal.toClub=SimulationAccess.FREE_AGENT;roster.synchronizeOnSettlement(scenario,removal,actor);
   }
  }
  TransferEvent event=new TransferEvent();event.id="event-"+UUID.randomUUID();event.scenarioId=scenario.id;
  event.playerId=player.id;event.actorId=actor.id;event.requestId=request.requestId;
  event.operation=release?"PROFILE_RELEASE":"PROFILE_UPDATED";event.beforeState=before;event.afterState=status;
  event.reason=reason;event.dataOrigin="SIMULATED";event.simulationTime=cloud.football.service.support.SystemTime.now(scenario);
  event.recordedAt=profile.updatedAt;
  event.eventPayload=Json.stringify(Json.map("source","SIMULATED","oldOwningClub",oldOwner,
    "oldPlayingClub",oldPlaying,"releaseToFreeAgency",release,"profile",snapshot(profile)));
  repo.save(event);repo.flush();
  ApiResponse response=view(request,scenario,player.id,profile,actor);
  if(receiptId!=null){CommandReceipt receipt=new CommandReceipt();receipt.id=receiptId;receipt.actorId=actor.id;
   receipt.scenarioId=scenario.id;receipt.commandType="profile:update";receipt.idempotencyKey=Requests.text(body,"idempotencyKey");
   receipt.requestHash=requestHash;receipt.responseStatus=response.status;receipt.responseJson=response.json;
   receipt.recordedAt=System.currentTimeMillis();repo.save(receipt);}
  return response;
 }

 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
 private static BigDecimal amount(JsonNode body,String field,BigDecimal existing){
  if(!body.has(field))return existing;
  if(body.get(field).isNull())return null;
  return TradeMath.optional(body,field,null);
 }
 private static Map<String,Object> snapshot(SimulationPlayerProfile p){
  return Json.map("contractStatus",p.contractStatus,"age",p.age,"annualSalary",p.annualSalary,
    "simulatedValue",p.simulatedValue,"releaseClauseAmount",p.releaseClauseAmount,
    "source",p.source,"reason",p.reason,"updatedAt",p.updatedAt);
 }
 private ApiResponse view(ApiRequest request,Scenario scenario,String playerId,SimulationPlayerProfile profile,Actor actor){
  Map<String,Object> data=profile==null?Json.map("contractStatus","UNKNOWN","age",null,"annualSalary",null,
    "simulatedValue",null,"releaseClauseAmount",null,"source","UNKNOWN","reason",null,"updatedAt",null):snapshot(profile);
  data.put("playerId",playerId);data.put("scenarioId",scenario.id);
  data.put("version",profile==null?null:profile.version);data.put("canEdit",scenario.ownerId.equals(actor.id));
  PlayerContract signed=repo.contract(playerId);Registration registration=repo.registration(playerId);
  if(signed!=null&&scenario.id.equals(signed.scenarioId)&&"ACTIVE".equals(signed.status)
      &&registration!=null&&signed.clubId.equals(registration.playingClub)){
   data.put("contractStatus","CONTRACTED");data.put("annualSalary",signed.annualSalary);
   data.put("contractSource","SIMULATED_SIGNED_CONTRACT");
  }else data.put("contractSource",profile==null?"UNKNOWN":profile.source);
  data.put("currency","GBP");return Json.ok(request,data);
 }
}
