// 用途：计算训练预览、执行确认并登记训练记录。
package cloud.football.service.training;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.domain.training.*;
import cloud.football.persistence.catalog.*;
import cloud.football.persistence.personal.*;
import cloud.football.persistence.provenance.*;
import cloud.football.persistence.real.*;
import cloud.football.persistence.simulation.*;
import cloud.football.service.game.GameServiceBean;
import cloud.football.service.simulation.*;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import javax.ejb.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Stateless @LocalBean public class TrainingServiceBean implements DomainEndpoint {
 private static final String RULE="TRAINING_V1";
 @EJB private PersonalRepository personal;
 @EJB private LineupSaveRepository saves;
 @EJB private SimulationRepository simulation;
 @EJB private TrainingRepository training;
 @EJB private SimulationAccess access;
 @EJB private GameServiceBean game;
 @EJB private CatalogRepository catalog;
 @EJB private PublicationRepository publications;
 @EJB private RealRepository real;
 private static DomainException invalid(String reason){return new DomainException("INVALID_INPUT",reason);}
 private static String id(String prefix){return prefix+UUID.randomUUID();}
 private static String required(String value,String name){if(value==null||value.trim().isEmpty())throw invalid(name+"必填");return value.trim();}
 private static TrainingRules.Direction direction(String value){try{return TrainingRules.Direction.valueOf(required(value,"direction"));}catch(IllegalArgumentException e){throw invalid("训练方向无效");}}
 private static TrainingRules.Tier tier(String value){try{return TrainingRules.Tier.valueOf(required(value,"tier"));}catch(IllegalArgumentException e){throw invalid("训练时长无效");}}
 private static final class Scope {final LineupSave save;final Scenario scenario;Scope(LineupSave save,Scenario scenario){this.save=save;this.scenario=scenario;}}
 private Scope scope(String saveId,Actor actor,boolean write){
  Requests.authenticated(actor);
  LineupSave save=saves.find(saveId);
  if(save==null)throw new DomainException("NOT_FOUND","独立存档不存在");
  if(!actor.id.equals(save.ownerId))throw new DomainException("FORBIDDEN","只能使用自己的存档");
  if(save.archived)throw new DomainException("FORBIDDEN","存档已归档");
  Scenario scenario=access.scenario(save.scenarioId,actor,write);
  LineupPlan plan=personal.lineup(saveId);
  if(plan==null||!"SIMULATION".equals(plan.contextType)||!scenario.id.equals(plan.contextId)||!save.clubId.equals(plan.actingClub))throw new DomainException("DATASET_INVALID","存档与模拟场景不一致");
  return new Scope(save,scenario);
 }
 private SimulationPlayer player(Scope scope,String playerId,boolean write){
  SimulationPlayer p=access.player(scope.scenario,required(playerId,"playerId"));
  Registration registration=write?simulation.lockedRegistration(p.id):simulation.registration(p.id);
  if(registration==null||!scope.scenario.id.equals(registration.scenarioId)||!scope.save.clubId.equals(registration.playingClub))throw new DomainException("FORBIDDEN","球员已离开当前球队");
  return p;
 }
 private Map<String,BigDecimal> bases(Scope scope,SimulationPlayer player){
  if(scope.scenario.gameSnapshotId==null)return Collections.emptyMap();
  Map<String,Map<String,BigDecimal>> values=game.marketAttributes(scope.scenario.gameSnapshotId,scope.scenario.identityMappingVersion);
  Map<String,BigDecimal> base=values.get(player.subjectRef);
  return base==null?Collections.<String,BigDecimal>emptyMap():base;
 }
 private Map<String,Object> preview(Scope scope,SimulationPlayer player,TrainingRules.Direction direction,TrainingRules.Tier tier){
  Map<String,BigDecimal> bases=bases(scope,player);
  Map<String,TrainingCommands.AttributeState> states=new TreeMap<String,TrainingCommands.AttributeState>();
  Map<String,Object> values=new LinkedHashMap<String,Object>();
  for(String code:TrainingRules.codes(direction)){
   TrainingBonus bonus=training.bonus(scope.scenario.id,player.id,code,false);
   BigDecimal currentBonus=bonus==null?BigDecimal.ZERO:bonus.bonus;
   BigDecimal base=bases.get(code);
   states.put(code,new TrainingCommands.AttributeState(base,currentBonus,bonus!=null,bonus==null?0:bonus.version));
   TrainingRules.Change change=TrainingRules.preview(base,currentBonus,tier);
   values.put(code,Json.map("attributeCode",code,"baselineKnown",change.baselineKnown,"baseline",change.baselineKnown?base:null,"currentValue",change.currentValue,"plannedGain",change.plannedGain,"expectedValue",change.expectedValue,"bonusAfter",change.bonusAfter,"source","SIMULATED"));
  }
  String source=scope.scenario.catalogPublicationId+"|"+scope.scenario.gameSnapshotId+"|"+scope.scenario.identityMappingVersion;
  String fingerprint=TrainingCommands.previewHash(scope.save.lineupId,player.id,direction.name(),tier.name(),RULE,source,states);
  long now=SystemTime.now();
  return Json.map("saveId",scope.save.lineupId,"playerId",player.id,"direction",direction.name(),"tier",tier.name(),"ruleVersion",RULE,"hours",TrainingRules.hours(tier),"finishesAt",TrainingCommands.deadline(now,TrainingRules.hours(tier)),"attributes",values,"previewHash",fingerprint,"source","SIMULATED");
 }
 public ApiResponse handle(ApiRequest r,Actor actor){
  String[] parts=r.path.split("/");if(parts.length<5||!"training".equals(parts[4]))throw new DomainException("NOT_FOUND","训练接口不存在");
  boolean write="POST".equals(r.method);Scope scope=scope(parts[3],actor,write);JsonNode body=Json.body(r);
  if(parts.length==5){
   if("GET".equals(r.method)){
    SimulationPlayer p=player(scope,r.parameter("playerId"),false);List<Object> rows=new ArrayList<Object>();for(TrainingSession s:training.history(scope.scenario.id,p.id))rows.add(TrainingSessionView.session(s));return Json.ok(r,rows);
   }
   return start(r,actor,scope,body);
  }
  if(parts.length==6&&"players".equals(parts[5])){Requests.method(r,"GET");List<Object> rows=new ArrayList<Object>();for(SimulationPlayer p:simulation.players(scope.scenario.id)){Registration reg=simulation.registration(p.id);if(reg!=null&&scope.save.clubId.equals(reg.playingClub)){TrainingSession active=training.active(scope.scenario.id,p.id,false);rows.add(Json.map("id",p.id,"name",p.displayName,"originType",p.originType,"subjectRef",p.subjectRef,"active",active==null?null:TrainingSessionView.session(active)));}}return Json.ok(r,rows);}
  if(parts.length==6&&"preview".equals(parts[5])){Requests.method(r,"GET");SimulationPlayer p=player(scope,r.parameter("playerId"),false);return Json.ok(r,preview(scope,p,direction(r.parameter("direction")),tier(r.parameter("tier"))));}
  if(parts.length==8&&"players".equals(parts[5])){
   Requests.method(r,"GET");SimulationPlayer p=player(scope,parts[6],false);
   if("abilities".equals(parts[7]))return Json.ok(r,Json.map("playerId",p.id,"attributes",TrainingAbilityView.attributes(bases(scope,p),training.bonuses(scope.scenario.id,p.id)),"source","SIMULATED"));
   if("recommendations".equals(parts[7]))return recommendations(r,scope,p);
  }
  if(parts.length==7 && "archive-report".equals(parts[6])) {
   Requests.method(r,"POST");
   TrainingSession session=training.find(parts[5],true);
   if(session==null || !scope.save.lineupId.equals(session.lineupId) || !scope.scenario.id.equals(session.scenarioId))
    throw new DomainException("NOT_FOUND","训练记录不存在");
   player(scope,session.playerId,true);
   com.fasterxml.jackson.databind.node.ObjectNode evidence=(com.fasterxml.jackson.databind.node.ObjectNode)TrainingSessionView.read(session.evidenceJson);
   if(!evidence.has("archivedReport")) {
    JsonNode template=TrainingSessionView.report(session,evidence);
    if(!CoachTrainingReport.valid(body.path("report"),template)) throw invalid("报告内容与本次专项训练不一致");
    evidence.set("archivedReport",body.get("report"));
    session.evidenceJson=evidence.toString();
    training.flush();
   }
   return Json.ok(r,TrainingSessionView.session(session));
  }
  if(parts.length==7&&"complete".equals(parts[6])){
   return complete(r,actor,scope,body,parts[5]);
  }
  throw new DomainException("NOT_FOUND","训练接口不存在");
 }

 private ApiResponse start(ApiRequest request, Actor actor, Scope scope, JsonNode body) {
  Requests.method(request, "POST");
  String playerId = Requests.text(body, "playerId");
  SimulationPlayer player = player(scope, playerId, true);
  CommandReceipt cached = SimulationReceipts.lookup(simulation, request, scope.scenario, actor, body, "training:start");
  if (cached != null) {
   return new ApiResponse(cached.responseStatus, cached.responseJson);
  }
  if (training.active(scope.scenario.id, player.id, true) != null) {
   throw new DomainException("TRAINING_STATE_CONFLICT", "球员已有进行中的训练");
  }
  TrainingRules.Direction direction = direction(Requests.text(body, "direction"));
  TrainingRules.Tier tier = tier(Requests.text(body, "tier"));
  Map<String, Object> calculated = preview(scope, player, direction, tier);
  if (!calculated.get("previewHash").equals(Requests.text(body, "previewHash"))) {
   throw new DomainException("VERSION_CONFLICT", "预览已变化，请重新预览");
  }
  TrainingSession session = new TrainingSession();
  session.id = id("training-");
  session.scenarioId = scope.scenario.id;
  session.lineupId = scope.save.lineupId;
  session.playerId = player.id;
  session.clubId = scope.save.clubId;
  session.status = "ACTIVE";
  session.activeKey = scope.scenario.id + "|" + player.id;
  session.direction = direction.name();
  session.tier = tier.name();
  session.ruleVersion = RULE;
  session.previewHash = (String) calculated.get("previewHash");
  session.startedAt = SystemTime.now();
  session.finishesAt = TrainingCommands.deadline(session.startedAt, TrainingRules.hours(tier));
  session.plannedJson = Json.stringify(calculated.get("attributes"));
  String position="";
  if ("GAME".equals(player.originType) && scope.scenario.gameSnapshotId!=null) {
   cloud.football.ingestion.game.GamePositionDictionary.Profile profile=game.marketPositions(scope.scenario.gameSnapshotId).get(player.subjectRef);
   if(profile!=null && profile.display()!=null) position=profile.display();
  } else {
   CatalogEntry entry=catalog.entry(scope.scenario.catalogPublicationId,player.subjectRef,"PLAYER");
   if(entry!=null && entry.position!=null) position=entry.position;
  }
  session.evidenceJson = Json.stringify(Json.map("catalogPublicationId", scope.scenario.catalogPublicationId,
      "gameSnapshotId", scope.scenario.gameSnapshotId, "identityMappingVersion", scope.scenario.identityMappingVersion, "playerName",player.displayName,"position",position));
  Map<String, Object> baseline = new LinkedHashMap<>();
  Map<String, BigDecimal> base = bases(scope, player);
  for (String code : TrainingRules.codes(direction)) {
   baseline.put(code, base.get(code));
  }
  session.baselineJson = Json.stringify(baseline);
  training.save(session);
  training.flush();
  ApiResponse response = Json.ok(request, TrainingSessionView.session(session));
  SimulationReceipts.save(simulation, request, scope.scenario, actor, body, "training:start", response);
  return response;
 }

 private ApiResponse complete(ApiRequest request, Actor actor, Scope scope, JsonNode body, String sessionId) {
  Requests.method(request, "POST");
  TrainingSession prior = training.find(sessionId, false);
  if (prior == null || !scope.scenario.id.equals(prior.scenarioId)) {
   throw new DomainException("NOT_FOUND", "训练不存在");
  }
  player(scope, prior.playerId, true);
  CommandReceipt cached = SimulationReceipts.lookup(simulation, request, scope.scenario, actor, body,
      "training:complete:" + prior.id);
  if (cached != null) {
   return new ApiResponse(cached.responseStatus, cached.responseJson);
  }
  TrainingSession session = training.find(prior.id, true);
  TrainingCommands.validateCompletion(session.status, session.version, Requests.version(body), session.finishesAt,
      SystemTime.now());
  TrainingRules.Tier tier = tier(session.tier);
  TrainingRules.Direction direction = direction(session.direction);
  JsonNode baseline = TrainingSessionView.read(session.baselineJson);
  Map<String, Object> actual = new TreeMap<>();
  List<String> codes = new ArrayList<>(TrainingRules.codes(direction));
  Collections.sort(codes);
  for (String code : codes) {
   TrainingBonus bonus = training.bonus(scope.scenario.id, session.playerId, code, true);
   BigDecimal old = bonus == null ? BigDecimal.ZERO : bonus.bonus;
   JsonNode raw = baseline.get(code);
   BigDecimal base = raw == null || raw.isNull() ? null : raw.decimalValue();
   TrainingRules.Change change = TrainingRules.preview(base, old, tier);
   if (bonus == null) {
    bonus = new TrainingBonus();
    bonus.id = TrainingBonus.key(scope.scenario.id, session.playerId, code);
    bonus.scenarioId = scope.scenario.id;
    bonus.playerId = session.playerId;
    bonus.attributeCode = code;
    bonus.bonus = BigDecimal.ZERO;
    training.save(bonus);
   }
   bonus.bonus = change.bonusAfter;
   actual.put(code, Json.map("gain", change.plannedGain, "value", change.expectedValue,
       "bonus", change.bonusAfter, "baselineKnown", change.baselineKnown));
  }
  session.status = "COMPLETED";
  session.activeKey = null;
  session.completedAt = SystemTime.now();
  session.actualJson = Json.stringify(actual);
  training.flush();
  ApiResponse response = Json.ok(request, TrainingSessionView.session(session));
  SimulationReceipts.save(simulation, request, scope.scenario, actor, body, "training:complete:" + session.id, response);
  return response;
 }

 private ApiResponse recommendations(ApiRequest r,Scope scope,SimulationPlayer p){
  String realId=TrainingContext.realPlayer(p.originType,p.subjectRef,game.confirmedRealPlayerLinks(scope.scenario.identityMappingVersion));
  String publication=TrainingContext.uniquePublication(publications.realPublicationIds(scope.scenario.catalogPublicationId,scope.scenario.gameSnapshotId,scope.scenario.identityMappingVersion));
  if(realId==null||publication==null)return Json.ok(r,Json.map("source","UNAVAILABLE","reason","NO_RELIABLE_MATCH","recommendations",Collections.emptyList(),"matches",Collections.emptyList()));
  CatalogEntry entry=catalog.entry(scope.scenario.catalogPublicationId,realId,"PLAYER");Set<String> positions=new HashSet<String>();if(entry!=null&&entry.position!=null)positions.addAll(Arrays.asList(entry.position.split("[,/;|]")));
  if("GAME".equals(p.originType)&&scope.scenario.gameSnapshotId!=null){cloud.football.ingestion.game.GamePositionDictionary.Profile profile=game.marketPositions(scope.scenario.gameSnapshotId).get(p.subjectRef);if(profile!=null)positions.addAll(profile.positions);}
  List<TrainingRecommendation.MatchSample> samples=new ArrayList<TrainingRecommendation.MatchSample>();List<Object> evidence=new ArrayList<Object>();
  for(RealPlayerMatch stat:real.playerMatches(publication,realId)){
   RealMatch match=real.match(publication,stat.matchId);if(match==null)continue;
   boolean reliable=stat.matchTeamId!=null&&!"PENDING_REVIEW".equals(stat.attributionQuality)&&(stat.matchTeamId.equals(match.homeTeamId)||stat.matchTeamId.equals(match.awayTeamId));
   samples.add(new TrainingRecommendation.MatchSample(match.publicId,match.kickoffUtc,match.finished,reliable,stat.minutes==null?0:stat.minutes,stat.goals,stat.fplAssists,stat.fplCleanSheets,stat.saves));
  }
  for(TrainingRecommendation.MatchSample sample:TrainingRecommendation.recentMatches(samples))evidence.add(Json.map("matchId",sample.id,"kickoffUtc",sample.kickoff,"minutes",sample.minutes,"goals",sample.goals,"fplAssists",sample.assists,"fplCleanSheets",sample.cleanSheets,"saves",sample.saves));
  return Json.ok(r,Json.map("source","REAL_FIXED_PUBLICATION","publicationId",publication,"realPlayerId",realId,"matches",evidence,"recommendations",TrainingRecommendation.recommend(positions,samples)));
 }
}
