// 用途：建立、复制和归档独立模拟阵容存档。
package cloud.football.service.personal;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.domain.simulation.TransferRules;
import cloud.football.persistence.identity.*;
import cloud.football.persistence.personal.*;
import cloud.football.persistence.simulation.*;
import cloud.football.service.catalog.CatalogServiceBean;
import cloud.football.service.game.GameServiceBean;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.simulation.SimulationAccess;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import javax.ejb.*;
import java.math.BigDecimal;
import java.util.*;

/** Lineup-owned simulation lifecycle. Every write runs in the caller's single REQUIRED JTA transaction. */
@Stateless @LocalBean public class LineupSaveServiceBean implements DomainEndpoint {
 @EJB private PersonalRepository personal;
 @EJB private LineupSaveRepository saves;
 @EJB private SimulationRepository simulation;
 @EJB private IdentityRepository identities;
 @EJB private SimulationAccess access;
 @EJB private PublicationServiceBean publication;
 @EJB private CatalogServiceBean catalog;
 @EJB private GameServiceBean game;

 public ApiResponse handle(ApiRequest request,Actor actor) {
  Requests.authenticated(actor);
  JsonNode body=Json.body(request);
  if("/me/lineup-saves".equals(request.path)) {
   if("GET".equals(request.method))return list(request,actor);
   Requests.method(request,"POST");lockOwner(actor);
   LineupSave replay=replay(request,actor,body);if(replay!=null)return Json.ok(request,view(ownedPlan(replay.lineupId,actor),replay));
   return create(request,actor,body);
  }
  String[] parts=request.path.split("/");
  if(parts.length<4||parts.length>5)throw notFound();
  if(!"GET".equals(request.method))lockOwner(actor);
  if(parts.length==5&&("copy".equals(parts[4])||"activate".equals(parts[4]))) {
   Requests.method(request,"POST");LineupSave replay=replay(request,actor,body);
   if(replay!=null)return Json.ok(request,view(ownedPlan(replay.lineupId,actor),replay));
  }
  LineupPlan plan=ownedPlan(parts[3],actor);LineupSave save=saves.find(plan.id);
  if(!"SIMULATION".equals(plan.contextType))throw new DomainException("SAVE_ACTIVATION_REQUIRED","请从现实或能力阵容创建独立存档并设置初始预算");
  if(save!=null&&save.archived)throw notFound();
  if(parts.length==4&&"GET".equals(request.method))return Json.ok(request,view(plan,save));
  if(parts.length==5&&"activate".equals(parts[4])) {
   Requests.method(request,"POST");
   if(save!=null)return Json.ok(request,view(plan,save));
   LineupSave previous=saves.activatedFrom(actor.id,plan.id);
   if(previous!=null){if(previous.archived)throw new DomainException("SAVE_ARCHIVED","此阵容的存档已归档，请从我的空间创建新存档");return Json.ok(request,view(ownedPlan(previous.lineupId,actor),previous));}
   if(!"SIMULATION".equals(plan.contextType))throw new DomainException("INVALID_INPUT","现实或能力阵容请使用新建存档，并提供初始预算");
   return cloneSave(request,actor,body,plan,null,true);
  }
  if(save==null)throw new DomainException("SAVE_ACTIVATION_REQUIRED","请先启用此阵容为独立存档");
  if(parts.length==5&&"copy".equals(parts[4]))return cloneSave(request,actor,body,plan,save,false);
  if(parts.length!=4)throw notFound();
  Scenario scenario=ownedScenario(plan,actor,true);saves.lockAndRefreshPlan(plan);TransferRules.version(plan.version,Requests.version(body));
  if("DELETE".equals(request.method)) {
   save.archived=true;save.updatedAt=System.currentTimeMillis();saves.advancePlanVersion(plan);
   identities.audit(actor.id,"ARCHIVE_LINEUP_SAVE",plan.id,request.requestId);saves.flush();
   return Json.ok(request,Json.map("id",plan.id,"archived",true,"version",plan.version));
  }
  Requests.method(request,"PUT");
  for(String forbidden:Arrays.asList("initialBudget","contextId","contextType","sourceType","sourceContextId","actingClub","workspaceId"))
   if(body.has(forbidden))throw new DomainException("INVALID_INPUT","存档创建后不可修改预算、来源或场景");
  if(body.has("name"))plan.name=name(body,"name",150);
  if(body.has("teamName")){save.teamName=name(body,"teamName",150);simulation.club(save.clubId).name=save.teamName;}
  if(body.has("formation"))plan.formation=formation(body);
  if(body.has("slots")){JsonNode slots=body.get("slots");validateSlots(slots);for(JsonNode slot:slots){SimulationPlayer player=access.player(scenario,Requests.text(slot,"playerId"));Registration reg=simulation.registration(player.id);if(reg==null||!save.clubId.equals(reg.playingClub))throw new DomainException("INVALID_INPUT","球员不属于此存档的可用名单");}plan.slotsJson=slots.toString();}
  if(body.has("note"))plan.note=note(body);
  save.updatedAt=System.currentTimeMillis();saves.advancePlanVersion(plan);saves.flush();
  identities.audit(actor.id,"UPDATE_LINEUP_SAVE",plan.id,request.requestId);return Json.ok(request,view(plan,save));
 }

 private ApiResponse list(ApiRequest request,Actor actor) {
  List<Object> rows=new ArrayList<Object>();
  for(LineupPlan plan:personal.lineups(actor.id)) {
   if(!"SIMULATION".equals(plan.contextType))continue;
   WorkspaceMember member=identities.member(plan.workspaceId,actor.id);if(member==null||!member.active)continue;
   LineupSave save=saves.find(plan.id);if(save!=null&&save.archived)continue;
   if(save==null&&saves.activatedFrom(actor.id,plan.id)!=null)continue;
   rows.add(view(plan,save));
  }
  return Json.ok(request,rows);
 }
 private void lockOwner(Actor actor) {
  UserAccount user=identities.find(actor.id);if(user==null||!user.active)throw new DomainException("UNAUTHENTICATED","账号已失效");
  identities.lock(user);
  String workspace="ws-"+actor.id;WorkspaceMember member=identities.member(workspace,actor.id);
  if(member==null){member=new WorkspaceMember();member.id=workspace+"|"+actor.id;member.workspaceId=workspace;member.userId=actor.id;member.role="OWNER";identities.save(member);}
  else if(!member.active||!"OWNER".equals(member.role))throw new DomainException("FORBIDDEN","个人存档权限不可用");
 }
 private String commandId(ApiRequest request,Actor actor,JsonNode body) {String key=Requests.text(body,"idempotencyKey");if(key.length()>80)throw new DomainException("INVALID_INPUT","幂等键过长");return Passwords.digest(actor.id+"|"+request.path+"|"+key);}
 private String requestHash(ApiRequest request) {return Passwords.digest(request.method+"|"+request.path+"|"+Json.canonical(Json.body(request)));}
 private LineupSave replay(ApiRequest request,Actor actor,JsonNode body) {
  LineupSave save=saves.command(commandId(request,actor,body));
  if(save==null)return null;
  if(!actor.id.equals(save.ownerId))throw notFound();
  if(!requestHash(request).equals(save.requestHash))throw new DomainException("IDEMPOTENCY_CONFLICT","同一幂等键对应不同请求");
  if(save.archived)throw new DomainException("SAVE_ARCHIVED","此请求创建的存档已归档");
  return save;
 }
 private ApiResponse create(ApiRequest request,Actor actor,JsonNode body) {
  String sourceType=Requests.text(body,"sourceType"),sourceContext=Requests.text(body,"contextId");
  if(!Arrays.asList("REAL","GAME").contains(sourceType))throw new DomainException("INVALID_INPUT","来源须为REAL或GAME");
  publication.lockMappingRegistry();
  if("GAME".equals(sourceType))publication.checkPublished(sourceContext,"GAME");else publication.checkPublished(sourceContext,"REAL","CATALOG");
  String catalogId="REAL".equals(sourceType)?sourceContext:request.parameter("catalogPublicationId");
  if(catalogId==null)throw new DomainException("DATASET_INVALID","请先发布基础球员目录");
  publication.checkPublished(catalogId,"REAL","CATALOG");
  String snapshot="GAME".equals(sourceType)?sourceContext:request.parameter("gameSnapshotId");
  if(snapshot!=null)publication.checkPublished(snapshot,"GAME");
  String planName=name(body,"name",150),teamName=name(body,"teamName",150),formation=formation(body);
  JsonNode sourceSlots=body.get("slots");validateSlots(sourceSlots);int starters=0;for(JsonNode slot:sourceSlots)if(slot.path("starter").asBoolean(true))starters++;
  if(starters!=11)throw new DomainException("INVALID_INPUT","创建存档须恰好选择11名首发球员");BigDecimal budget=budget(body);
  List<Map<String,Object>> sourcePlayers="GAME".equals(sourceType)?game.simulationPlayers(snapshot):catalog.simulationPlayers(catalogId);
  List<Map<String,Object>> sourceTeams="GAME".equals(sourceType)?game.simulationTeams(snapshot):catalog.simulationTeams(catalogId);
  Map<String,Map<String,Object>> sourceIndex=new HashMap<String,Map<String,Object>>();for(Map<String,Object> player:sourcePlayers)sourceIndex.put((String)player.get("id"),player);
  Set<String> selected=new HashSet<String>();for(JsonNode slot:sourceSlots){String id=Requests.text(slot,"playerId");if(!sourceIndex.containsKey(id))throw new DomainException("INVALID_INPUT","球员不属于固定来源目录");selected.add(id);}
  if(sourcePlayers.isEmpty()||sourceTeams.isEmpty())throw new DomainException("DATASET_INVALID","来源目录缺少球员或球队");
  Scenario scenario=new Scenario();scenario.id=id("scenario-");scenario.workspaceId="ws-"+actor.id;scenario.ownerId=actor.id;scenario.name=planName;
  scenario.catalogPublicationId=catalogId;scenario.gameSnapshotId=snapshot;scenario.identityMappingVersion=request.parameter("identityMappingVersion")==null?"UNMATCHED_V1":request.parameter("identityMappingVersion");scenario.simulationClock=System.currentTimeMillis();cloud.football.service.support.SystemTime.capture(scenario);simulation.save(scenario);
  Map<String,String> clubIds=new HashMap<String,String>();
  String[] personalities={"PRAGMATIC","HARDLINE","FINANCE_DRIVEN","TALENT_DEVELOPER","RELATIONSHIP_DRIVEN"};
  for(Map<String,Object> source:sourceTeams) {SimulationClub club=new SimulationClub();club.id=id("club-");club.scenarioId=scenario.id;club.sourceTeamId=(String)source.get("id");club.name=(String)source.get("name");club.leagueId=(String)source.get("leagueId");club.seasonId=(String)source.get("seasonId");club.personality=personalities[Math.floorMod(club.sourceTeamId.hashCode(),personalities.length)];simulation.save(club);clubIds.put(club.sourceTeamId,club.id);}
  SimulationClub own=new SimulationClub();own.id=id("club-");own.scenarioId=scenario.id;own.sourceTeamId="SIMULATION:SAVE:"+scenario.id;own.name=teamName;own.personality="PRAGMATIC";simulation.save(own);
  Map<String,String> playerIds=new HashMap<String,String>();
  for(Map<String,Object> source:sourcePlayers) {
   SimulationPlayer player=new SimulationPlayer();player.id=id("sim-player-");player.scenarioId=scenario.id;player.subjectRef=(String)source.get("id");player.identityKey=player.subjectRef;player.displayName=(String)source.get("displayName");player.originType=sourceType;player.evidenceRef="GAME".equals(sourceType)?snapshot:(String)source.get("evidenceRef");simulation.save(player);playerIds.put(player.subjectRef,player.id);
   Registration reg=new Registration();reg.playerId=player.id;reg.scenarioId=scenario.id;reg.owningClub=selected.contains(player.subjectRef)?own.id:clubIds.get(source.get("teamId"));reg.playingClub=reg.owningClub;simulation.save(reg);
   MembershipHistory history=new MembershipHistory();history.id=id("membership-");history.scenarioId=scenario.id;history.playerId=player.id;history.owningClub=reg.owningClub;history.playingClub=reg.playingClub;history.validFrom=cloud.football.service.support.SystemTime.now(scenario);history.reason=selected.contains(player.subjectRef)?"LINEUP_SAVE_INITIAL_SETTING":"INITIAL_SETTING";history.initializationEvidence="SIMULATION: fixed source "+sourceContext;simulation.save(history);
  }
  LineupPlan plan=new LineupPlan();plan.id=id("lineup-");plan.ownerId=actor.id;plan.workspaceId=scenario.workspaceId;plan.name=planName;plan.contextType="SIMULATION";plan.contextId=scenario.id;plan.actingClub=own.id;plan.formation=formation;plan.slotsJson=LineupSaveCloner.json(sourceSlots.toString(),playerIds);plan.note=note(body);personal.save(plan);
  initializeFinance(scenario,own.id,actor,budget);bind(scenario,own.id,actor,plan.id);
  LineupSave save=marker(request,actor,body,plan,teamName,sourceType,sourceContext,budget);saves.save(save);saves.flush();
  identities.audit(actor.id,"CREATE_LINEUP_SAVE",plan.id,request.requestId);return Json.ok(request,view(plan,save));
 }

 private ApiResponse cloneSave(ApiRequest request,Actor actor,JsonNode body,LineupPlan original,LineupSave originalSave,boolean activation) {
  Scenario source=ownedScenario(original,actor,true);saves.lockAndRefreshPlan(original);TransferRules.version(original.version,Requests.version(body));
  if(!activation&&originalSave==null)throw new DomainException("SAVE_ACTIVATION_REQUIRED","请先启用独立存档");
  String name=body.has("name")?name(body,"name",150):original.name;
  String teamName=body.has("teamName")?name(body,"teamName",150):originalSave!=null?originalSave.teamName:simulation.club(original.actingClub).name;
  FinanceAccount originalFinance=simulation.finance(original.actingClub,false);
  BigDecimal initial=originalFinance==null?budget(body):originalFinance.initialBalance;
  if(originalFinance!=null&&body.has("initialBudget")&&budget(body).compareTo(initial)!=0)throw new DomainException("BUDGET_LOCKED","已有交易进度的预算随存档完整复制");
  Scenario target=new Scenario();target.id=id("scenario-");target.workspaceId="ws-"+actor.id;target.ownerId=actor.id;target.name=name;target.catalogPublicationId=source.catalogPublicationId;target.gameSnapshotId=source.gameSnapshotId;target.identityMappingVersion=source.identityMappingVersion;target.simulationClock=source.simulationClock;target.ruleVersion=source.ruleVersion;
  List<Object> entities=new ArrayList<Object>();for(Class<?> type:LineupSaveCloner.SNAPSHOT_TYPES)entities.addAll(saves.snapshot(type,source.id));
  String planId=id("lineup-");Map<String,String> ids=LineupSaveCloner.allocate(entities,source.id,target.id,original.id,planId);ids.put(source.workspaceId,target.workspaceId);
  // Validate and remap every historical JSON document before publishing any new entity.
  List<Object> cloned=new ArrayList<Object>();for(Object entity:entities)cloned.add(LineupSaveCloner.copy(entity,ids,target.id));
  simulation.save(target);for(Object entity:cloned)saves.persist(entity);
  String clubId=LineupSaveCloner.reference(original.actingClub,ids);
  LineupPlan plan=new LineupPlan();plan.id=planId;plan.ownerId=actor.id;plan.workspaceId=target.workspaceId;plan.name=name;plan.contextType="SIMULATION";plan.contextId=target.id;plan.actingClub=clubId;plan.formation=original.formation;plan.slotsJson=LineupSaveCloner.json(original.slotsJson,ids);plan.note=original.note;personal.save(plan);
  // A flush makes the newly cloned club available to normal repository lookup in the same transaction.
  saves.flush();simulation.club(clubId).name=teamName;
  if(originalFinance==null)initializeFinance(target,clubId,actor,initial);
  bind(target,clubId,actor,plan.id);
  String sourceType=originalSave==null?inferSource(source):originalSave.sourceType;
  String sourceContext=originalSave==null?("GAME".equals(sourceType)?source.gameSnapshotId:source.catalogPublicationId):originalSave.sourceContextId;
  LineupSave save=marker(request,actor,body,plan,teamName,sourceType,sourceContext,initial);save.clonedFrom=original.id;if(activation)save.activatedFromLineupId=original.id;saves.save(save);saves.flush();
  identities.audit(actor.id,activation?"ACTIVATE_LINEUP_SAVE":"COPY_LINEUP_SAVE_FULL_PROGRESS",plan.id,request.requestId);return Json.ok(request,view(plan,save));
 }
 private String inferSource(Scenario scenario) {for(SimulationPlayer player:simulation.players(scenario.id))return player.originType;return scenario.gameSnapshotId==null?"REAL":"GAME";}
 private void bind(Scenario scenario,String clubId,Actor actor,String lineupId) {
  ClubManager manager=new ClubManager();manager.id=clubId+"|"+actor.id;manager.scenarioId=scenario.id;manager.clubId=clubId;manager.userId=actor.id;simulation.save(manager);
  TradeContext context=new TradeContext();context.id=Passwords.digest(scenario.id+"|"+clubId+"|"+actor.id);context.scenarioId=scenario.id;context.clubId=clubId;context.ownerId=actor.id;context.lineupId=lineupId;context.selectedAt=System.currentTimeMillis();simulation.save(context);
 }
 private void initializeFinance(Scenario scenario,String club,Actor actor,BigDecimal budget) {
  FinanceAccount finance=new FinanceAccount();finance.clubId=club;finance.scenarioId=scenario.id;finance.cashBalance=budget;finance.initialBalance=budget;finance.initializedAt=System.currentTimeMillis();finance.budgetOrigin="LINEUP_SAVE_INITIAL";simulation.save(finance);
  FinanceEntry entry=new FinanceEntry();entry.id=id("finance-");entry.scenarioId=scenario.id;entry.clubId=club;entry.actorId=actor.id;entry.type="INIT";entry.amount=budget;entry.balanceBefore=BigDecimal.ZERO;entry.balanceAfter=budget;entry.reason="阵容存档创建时确定的模拟初始预算";entry.recordedAt=System.currentTimeMillis();simulation.save(entry);
 }
 private LineupSave marker(ApiRequest request,Actor actor,JsonNode body,LineupPlan plan,String teamName,String sourceType,String sourceContext,BigDecimal budget) {
  LineupSave save=new LineupSave();save.lineupId=plan.id;save.ownerId=actor.id;save.scenarioId=plan.contextId;save.clubId=plan.actingClub;save.teamName=teamName;save.sourceType=sourceType;save.sourceContextId=sourceContext;save.initialBudget=budget;save.commandId=commandId(request,actor,body);save.requestHash=requestHash(request);save.createdAt=save.updatedAt=System.currentTimeMillis();return save;
 }
 private LineupPlan ownedPlan(String id,Actor actor) {
  LineupPlan plan=personal.lineup(id);if(plan==null||!actor.id.equals(plan.ownerId))throw notFound();
  WorkspaceMember member=identities.member(plan.workspaceId,actor.id);if(member==null||!member.active)throw notFound();return plan;
 }
 private Scenario ownedScenario(LineupPlan plan,Actor actor,boolean lock) {
  if(!"SIMULATION".equals(plan.contextType))throw new DomainException("INVALID_INPUT","此阵容尚未创建模拟存档");
  Scenario scenario=access.scenario(plan.contextId,actor,lock);access.manager(scenario,plan.actingClub,actor);return scenario;
 }
 public Map<String,Object> view(LineupPlan plan,LineupSave save) {
  JsonNode slots;try{slots=Json.MAPPER.readTree(plan.slotsJson);}catch(Exception e){throw new DomainException("DATASET_INVALID","阵容槽位JSON无效");}
  FinanceAccount finance=simulation.finance(plan.actingClub,false);SimulationClub club=simulation.club(plan.actingClub);
  BigDecimal cash=finance==null?null:finance.cashBalance,reserved=finance==null?null:finance.reservedObligations;
  return Json.map("id",plan.id,"name",plan.name,"workspaceId",plan.workspaceId,"contextType",plan.contextType,"contextId",plan.contextId,"scenarioId",plan.contextId,"actingClub",plan.actingClub,"formation",plan.formation,"slots",slots,"note",plan.note,"version",plan.version,
   "saveManaged",save!=null,"teamName",save==null?(club==null?null:club.name):save.teamName,"initialBudget",save==null?(finance==null?null:finance.initialBalance):save.initialBudget,"cashBalance",cash,"reservedObligations",reserved,"availableBudget",cash==null?null:cash.subtract(reserved),"budgetCurrency","GBP","sourceType",save==null?null:save.sourceType,"sourceContextId",save==null?null:save.sourceContextId,"archived",save!=null&&save.archived,"clonedFrom",save==null?null:save.clonedFrom,"activatedFromLineupId",save==null?null:save.activatedFromLineupId,"warnings",Collections.emptyList(),"context","SIMULATION");
 }
 private static String id(String prefix){return prefix+UUID.randomUUID();}
 private static DomainException notFound(){return new DomainException("NOT_FOUND","阵容存档不存在");}
 private static String name(JsonNode body,String key,int max){String value=Requests.text(body,key);if(value.length()>max)throw new DomainException("INVALID_INPUT",key+"过长");return value;}
 private static String note(JsonNode body){String value=body.path("note").asText("");if(value.length()>1000)throw new DomainException("INVALID_INPUT","备注过长");return value;}
 private static String formation(JsonNode body){String value=Requests.text(body,"formation");if(!Arrays.asList("4-2-3-1","4-1-4-1","4-1-3-2").contains(value))throw new DomainException("INVALID_INPUT","阵型不支持");return value;}
 private static BigDecimal budget(JsonNode body){try{JsonNode value=body.get("initialBudget");if(value==null||(!value.isNumber()&&!value.isTextual()))throw new NumberFormatException();BigDecimal budget=new BigDecimal(value.asText());if(budget.signum()<0||budget.scale()>2||budget.compareTo(new BigDecimal("9999999999999999.99"))>0)throw new NumberFormatException();return budget.setScale(2);}catch(Exception e){throw new DomainException("INVALID_INPUT","创建存档须填写非负、至多两位小数的初始预算");}}
 static void validateSlots(JsonNode slots) {
  if(slots==null||!slots.isArray()||slots.size()>25)throw new DomainException("INVALID_INPUT","阵容槽位无效");
  Set<String> players=new HashSet<String>(),positions=new HashSet<String>();int starters=0;
  for(JsonNode slot:slots){String player=Requests.text(slot,"playerId"),position=Requests.text(slot,"slot");if(!players.add(player)||!positions.add(position))throw new DomainException("INVALID_INPUT","球员和槽位不能重复");boolean starter=slot.path("starter").asBoolean(true);if(starter){if(!position.matches("S([1-9]|10|11)"))throw new DomainException("INVALID_INPUT","首发槽位为S1至S11");starters++;}else if(!position.matches("B([1-9]|1[0-4])"))throw new DomainException("INVALID_INPUT","替补槽位为B1至B14");}
  // Trading may remove a starter; partial lineups can be saved and completed by the user later.
  if(starters>11)throw new DomainException("INVALID_INPUT","首发不能超过11人");
 }
}
