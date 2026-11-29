package cloud.football.service.simulation;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.domain.simulation.TransferRules;
import cloud.football.persistence.personal.LineupPlan;
import cloud.football.persistence.personal.PersonalRepository;
import cloud.football.persistence.simulation.*;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import java.util.*;

/** Binds one saved SIMULATION lineup to the current manager's trade centre. */
@Stateless @LocalBean public class TradeRosterServiceBean {
 @EJB private SimulationAccess access;
 @EJB private SimulationRepository simulation;
 @EJB private PersonalRepository personal;
 @EJB private cloud.football.persistence.personal.LineupSaveRepository lineupSaves;
 @EJB private TrainingRepository training;
 @EJB private cloud.football.service.game.GameServiceBean game;

 private String key(Scenario s, Actor actor, String clubId) {
  return Passwords.digest(s.id+"|"+clubId+"|"+actor.id);
 }

 private LineupPlan validLineup(Scenario s, Actor actor, String clubId, String lineupId) {
  LineupPlan plan=personal.lineup(lineupId);
  if(plan==null||!actor.id.equals(plan.ownerId)||!s.workspaceId.equals(plan.workspaceId)
      ||!"SIMULATION".equals(plan.contextType)||!s.id.equals(plan.contextId)
      ||!clubId.equals(plan.actingClub))
   throw new DomainException("INVALID_INPUT","请选择当前场景与球队下自己保存的模拟阵容");
  return plan;
 }

 public TradeContext requireSelected(Scenario s, Actor actor, String clubId) {
  access.manager(s,clubId,actor);
  TradeContext context=simulation.tradeContext(key(s,actor,clubId));
  if(context==null)throw new DomainException("TRADE_CONTEXT_REQUIRED","请先选择当前球队的模拟阵容");
  validLineup(s,actor,clubId,context.lineupId);
  return context;
 }

 public ApiResponse handle(ApiRequest request, Actor actor) {
  Requests.authenticated(actor);
  String[] parts=request.path.split("/");
  if(parts.length!=4||!("context".equals(parts[3])||"roster".equals(parts[3])))
   throw new DomainException("NOT_FOUND","阵容交易接口不存在");
  Scenario scenario=access.scenario(parts[2],actor,!"GET".equals(request.method));
  JsonNode body=Json.body(request);
  String clubId="GET".equals(request.method)?request.parameter("actingClub"):Requests.text(body,"actingClub");
  if(clubId==null||clubId.trim().isEmpty())throw new DomainException("INVALID_INPUT","actingClub必填");
  access.manager(scenario,clubId,actor);
  if("roster".equals(parts[3])) {
   Requests.method(request,"GET");
   List<Object> rows=new ArrayList<Object>();
   List<SimulationPlayer> players=simulation.players(scenario.id);
   Map<String,Map<String,java.math.BigDecimal>> bases=scenario.gameSnapshotId==null?Collections.emptyMap():game.marketAttributes(scenario.gameSnapshotId,scenario.identityMappingVersion);
   Map<String,Map<String,java.math.BigDecimal>> simulated=cloud.football.service.training.TrainingAttributeOverlay.apply(bases,training.bonuses(scenario.id),players);
   // Squad structure needs the same read-only facts the market view already exposes: position, age,
   // contract terms and valuation. Nothing here writes or invents a contract.
   Map<String,cloud.football.ingestion.game.GamePositionDictionary.Profile> positions=scenario.gameSnapshotId==null
     ?Collections.<String,cloud.football.ingestion.game.GamePositionDictionary.Profile>emptyMap():game.marketPositions(scenario.gameSnapshotId);
   Map<String,cloud.football.ingestion.game.GameBioDictionary.Profile> biographies=scenario.gameSnapshotId==null
     ?Collections.<String,cloud.football.ingestion.game.GameBioDictionary.Profile>emptyMap():game.marketBiographies(scenario.gameSnapshotId,scenario.identityMappingVersion);
   List<Transfer> transfers=simulation.transfers(scenario.id);
   Map<String,List<OfferAsset>> assets=new HashMap<String,List<OfferAsset>>();
   for(Transfer transfer:transfers)assets.put(transfer.id,simulation.assets(transfer.id));
   List<LoanAgreement> loans=simulation.loanHistory(scenario.id);
   long clock=cloud.football.service.support.SystemTime.now(scenario);
   java.time.ZoneId zone=cloud.football.service.support.SystemTime.zone(scenario);
   for(SimulationPlayer player:players) {
    Registration reg=simulation.registration(player.id);
    if(reg!=null&&clubId.equals(reg.playingClub)) {
     SimulationPlayerProfile profile=simulation.profile(player.id);
     PlayerContract contract=simulation.contract(player.id);
     boolean owned=contract!=null&&"ACTIVE".equals(contract.status)&&clubId.equals(contract.clubId);
     cloud.football.ingestion.game.GamePositionDictionary.Profile position=positions.get(player.subjectRef);
     cloud.football.ingestion.game.GameBioDictionary.Profile biography=biographies.get(player.subjectRef);
     Integer age=profile==null?null:profile.age;String ageSource=age==null?"UNKNOWN":"SIMULATED";
     if(age==null&&biography!=null){age=biography.ageAt(clock,zone);if(age!=null)ageSource="GAME_BIRTH_DATE_AT_SYSTEM_DATE";}
     SimulationContractDates.Dates dates=owned?SimulationContractDates.resolve(contract,clubId,clock,transfers,assets,loans,zone):null;
     Map<String,java.math.BigDecimal> attributes=simulated.get(player.id);
     java.math.BigDecimal value=profile==null?null:profile.simulatedValue;
     if(value==null&&attributes!=null)value=TradeMath.valuation(attributes.get("overallrating"),attributes.get("potential"));
     rows.add(Json.map("id",player.id,"name",player.displayName,"owningClub",reg.owningClub,
       "playingClub",reg.playingClub,"originType",player.originType,"source","SIMULATION",
       "contractStatus",contract==null?"UNKNOWN":contract.status,
       "simulatedAttributes",attributes,
       "position",position==null?null:position.display(),
       "primaryPosition",position==null?null:position.primary,
       "secondaryPositions",position==null?Collections.emptyList():position.secondary,
       "positionOrigin",position==null?"UNKNOWN":"GAME_FC26",
       "positionComplete",position!=null&&position.complete,
       "age",age,"ageSource",ageSource,
       "contractYears",owned?contract.years:null,
       "squadRole",owned?contract.squadRole:null,
       "annualSalary",owned?contract.annualSalary:(profile==null?null:profile.annualSalary),
       "annualSalarySource",owned?"SIMULATED_SIGNED_CONTRACT":profile==null||profile.annualSalary==null?"UNKNOWN":"SIMULATED_PROFILE",
       "signingFee",owned?contract.signingFee:null,"agentFee",owned?contract.agentFee:null,
       "contractStartAt",dates==null||dates.startAt==null?null:java.time.Instant.ofEpochMilli(dates.startAt).toString(),
       "contractEndAt",dates==null||dates.endAt==null?null:java.time.Instant.ofEpochMilli(dates.endAt).toString(),
       "contractDaysRemaining",dates==null?null:dates.daysRemaining,
       "contractDateSource",dates==null?"UNKNOWN":dates.source,
       "simulatedValue",value,
       "version",reg.version));
    }
   }
   int page=Requests.page(request),size=Requests.size(request),start=Math.min((page-1)*size,rows.size());
   return Json.ok(request,rows.subList(start,Math.min(start+size,rows.size())),
     Json.map("page",page,"pageSize",size,"total",rows.size(),"context","SIMULATION"),Collections.emptyList());
  }
  if(lineupSaves!=null){cloud.football.persistence.personal.LineupSave save=lineupSaves.byScenario(scenario.id);if(save!=null&&(!save.clubId.equals(clubId)||"POST".equals(request.method)&&!save.lineupId.equals(body.path("lineupId").asText())))throw new DomainException("FORBIDDEN","此存档只能绑定自身阵容");}
  String id=key(scenario,actor,clubId);
  TradeContext context=simulation.tradeContext(id);
  if("POST".equals(request.method)) {
   LineupPlan plan=validLineup(scenario,actor,clubId,Requests.text(body,"lineupId"));
   if(context==null) {
    context=new TradeContext();context.id=id;context.scenarioId=scenario.id;
    context.clubId=clubId;context.ownerId=actor.id;context.lineupId=plan.id;
    context.selectedAt=System.currentTimeMillis();simulation.save(context);
   } else {
    TransferRules.version(context.version,Requests.version(body));
    context.lineupId=plan.id;context.selectedAt=System.currentTimeMillis();
   }
   simulation.flush();
  } else Requests.method(request,"GET");
  if(context==null)return Json.ok(request,Json.map("selected",false,"actingClub",clubId,"context","SIMULATION"));
  LineupPlan plan=validLineup(scenario,actor,clubId,context.lineupId);
  List<String> departed=new ArrayList<String>();
  try {
   for(JsonNode slot:Json.MAPPER.readTree(plan.slotsJson)) {
    String playerId=slot.path("playerId").asText();Registration reg=simulation.registration(playerId);
    if(reg==null||!clubId.equals(reg.playingClub))departed.add(playerId);
   }
  } catch(Exception exception) { throw new DomainException("DATASET_INVALID","选中阵容槽位数据无效"); }
  return Json.ok(request,Json.map("selected",true,"scenarioId",scenario.id,"actingClub",clubId,
    "lineupId",plan.id,"lineupName",plan.name,"formation",plan.formation,
    "lineupVersion",plan.version,"version",context.version,"departedPlayerIds",departed,"context","SIMULATION"));
 }

 /** Called inside settlement's JTA transaction; only the actor-selected seller plan changes. */
 public void synchronizeOnSettlement(Scenario s, TransferOffer offer, Actor actor) {
  TradeContext context=simulation.tradeContext(key(s,actor,offer.fromClub));
  if(context==null)return;
  LineupPlan plan=validLineup(s,actor,offer.fromClub,context.lineupId);
  personal.lock(plan);
  try {
   JsonNode parsed=Json.MAPPER.readTree(plan.slotsJson);
   if(!parsed.isArray())throw new DomainException("DATASET_INVALID","阵容槽位数据无效");
   ArrayNode slots=Json.MAPPER.createArrayNode();
   for(JsonNode slot:parsed)if(!offer.playerId.equals(slot.path("playerId").asText()))slots.add(slot);
   plan.slotsJson=slots.toString();
   personal.flush();
  } catch(DomainException exception) { throw exception; }
    catch(Exception exception) { throw new DomainException("DATASET_INVALID","阵容槽位数据无效"); }
 }
}
