package cloud.football.service.personal;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.identity.*;
import cloud.football.persistence.personal.*;
import cloud.football.persistence.simulation.*;
import cloud.football.service.catalog.CatalogServiceBean;
import cloud.football.service.game.GameServiceBean;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.simulation.SimulationAccess;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.Test;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;

public class LineupSaveServiceTest {
 @Test public void createsPrivateScenarioCustomTeamFinanceAndContextTogether() throws Exception {
  Fixture fixture=new Fixture();JsonNode result=fixture.create("create-1");
  assertTrue(result.path("saveManaged").asBoolean());assertEquals("My FC",result.path("teamName").asText());assertEquals("GAME",result.path("sourceType").asText());assertEquals("snapshot",result.path("sourceContextId").asText());money("1000.00",result.path("cashBalance"));assertEquals("ws-owner",result.path("workspaceId").asText());
  String scenario=result.path("contextId").asText(),club=result.path("actingClub").asText();
  assertEquals(1,fixture.saves.snapshot(ClubManager.class,scenario).size());assertEquals(1,fixture.saves.snapshot(TradeContext.class,scenario).size());
  assertEquals(12,fixture.saves.snapshot(SimulationPlayer.class,scenario).size());assertEquals(2,fixture.saves.snapshot(SimulationClub.class,scenario).size());
  String selected=result.path("slots").get(0).path("playerId").asText();assertNotEquals("FC26:1",selected);assertEquals(club,fixture.simulation.registration(selected).playingClub);
  for(SimulationPlayer player:fixture.saves.snapshot(SimulationPlayer.class,scenario))if(player.subjectRef.equals("FC26:12"))assertNotEquals(club,fixture.simulation.registration(player.id).playingClub);
  assertEquals(1,fixture.saves.snapshot(FinanceEntry.class,scenario).size());assertEquals(result.path("id").asText(),fixture.saves.snapshot(TradeContext.class,scenario).get(0).lineupId);
 }
 @Test public void createIsIdempotentAndRejectsChangedBody() throws Exception {
  final Fixture fixture=new Fixture();JsonNode first=fixture.create("same"),second=fixture.create("same");assertEquals(first.path("id"),second.path("id"));assertEquals(1,fixture.saves.markers.size());
  expect("IDEMPOTENCY_CONFLICT",new Action(){public void run(){fixture.call("POST","/me/lineup-saves",fixture.createBody("same").replace("1000","1001"));}});
 }
 @Test public void invalidSourceAndBudgetFailBeforeAnyScenarioExists() throws Exception {
  final Fixture fixture=new Fixture();
  expect("INVALID_INPUT",new Action(){public void run(){fixture.call("POST","/me/lineup-saves",fixture.createBody("bad").replace("FC26:1","missing"));}});
  expect("INVALID_INPUT",new Action(){public void run(){fixture.call("POST","/me/lineup-saves",fixture.createBody("bad2").replace("1000","-1"));}});
  assertEquals(0,fixture.entities.size());assertEquals(0,fixture.saves.markers.size());
 }
 @Test public void tenStartersCannotCreatePartialSaveButPartialExistingSaveCanBeEdited() throws Exception {
  final Fixture fixture=new Fixture();JsonNode body=Json.MAPPER.readTree(fixture.createBody("short"));((com.fasterxml.jackson.databind.node.ArrayNode)body.path("slots")).remove(10);final String partial=body.toString();
  expect("INVALID_INPUT",new Action(){public void run(){fixture.call("POST","/me/lineup-saves",partial);}});assertEquals(0,fixture.entities.size());
  JsonNode created=fixture.create("full");JsonNode slots=created.path("slots").deepCopy();((com.fasterxml.jackson.databind.node.ArrayNode)slots).remove(10);
  JsonNode updated=fixture.call("PUT","/me/lineup-saves/"+created.path("id").asText(),Json.stringify(Json.map("expectedVersion",0,"slots",slots)));assertEquals(10,updated.path("slots").size());
 }
 @Test public void copyIncludesFinancialProgressAndAllSceneRecordsWithNewKeys() throws Exception {
  Fixture fixture=new Fixture();JsonNode initial=fixture.create("source");String id=initial.path("id").asText(),scenario=initial.path("contextId").asText(),club=initial.path("actingClub").asText();
  FinanceAccount account=fixture.simulation.finance(club,false);account.cashBalance=new BigDecimal("333.00");account.reservedObligations=new BigDecimal("222.00");account.firstSettlementAt=17L;
  TradeObligation obligation=new TradeObligation();obligation.id="obligation-old";obligation.scenarioId=scenario;obligation.clubId=club;obligation.amount=new BigDecimal("222.00");obligation.status="PENDING";fixture.entities.add(obligation);
  PlayerContract contract=new PlayerContract();contract.playerId=initial.path("slots").get(0).path("playerId").asText();contract.scenarioId=scenario;contract.clubId=club;contract.status="ACTIVE";contract.annualSalary=new BigDecimal("12.00");fixture.entities.add(contract);
  JsonNode copied=fixture.call("POST","/me/lineup-saves/"+id+"/copy","{\"name\":\"Second\",\"teamName\":\"Second FC\",\"expectedVersion\":0,\"idempotencyKey\":\"copy\"}");
  assertNotEquals(id,copied.path("id").asText());assertNotEquals(scenario,copied.path("contextId").asText());money("333.00",copied.path("cashBalance"));money("111.00",copied.path("availableBudget"));money("1000.00",copied.path("initialBudget"));assertEquals("Second FC",copied.path("teamName").asText());
  String newScenario=copied.path("contextId").asText();assertEquals(1,fixture.saves.snapshot(TradeObligation.class,newScenario).size());assertEquals(1,fixture.saves.snapshot(PlayerContract.class,newScenario).size());assertNotEquals(contract.playerId,fixture.saves.snapshot(PlayerContract.class,newScenario).get(0).playerId);assertEquals(1,fixture.saves.snapshot(ClubManager.class,newScenario).size());assertEquals(1,fixture.saves.snapshot(TradeContext.class,newScenario).size());assertEquals("My FC",fixture.simulation.club(club).name);
  assertTrue(fixture.scenarioLocked);assertTrue(fixture.saves.planRefreshedAfterScenarioLock);assertEquals(initial.path("slots"),fixture.call("GET","/me/lineup-saves/"+id,null).path("slots"));
 }
 @Test public void lateVersionAndForeignOwnerCannotCopy() throws Exception {
  final Fixture fixture=new Fixture();JsonNode original=fixture.create("source");final String path="/me/lineup-saves/"+original.path("id").asText()+"/copy";
  fixture.personal.lineup(original.path("id").asText()).version=1;
  expect("VERSION_CONFLICT",new Action(){public void run(){fixture.call("POST",path,"{\"name\":\"copy\",\"expectedVersion\":0,\"idempotencyKey\":\"stale\"}");}});
  fixture.personal.lineup(original.path("id").asText()).ownerId="other";
  expect("NOT_FOUND",new Action(){public void run(){fixture.call("POST",path,"{\"name\":\"copy\",\"expectedVersion\":1,\"idempotencyKey\":\"foreign\"}");}});
  assertEquals(1,fixture.saves.markers.size());
 }
 @Test public void archivePreservesSceneAndRefusesFurtherUse() throws Exception {
  final Fixture fixture=new Fixture();JsonNode original=fixture.create("source");final String path="/me/lineup-saves/"+original.path("id").asText();int count=fixture.entities.size();
  assertTrue(fixture.call("DELETE",path,"{\"expectedVersion\":0}").path("archived").asBoolean());assertEquals(count,fixture.entities.size());assertEquals(0,fixture.call("GET","/me/lineup-saves",null).size());
  expect("NOT_FOUND",new Action(){public void run(){fixture.call("GET",path,null);}});
 }
 @Test public void editRejectsBudgetResetAndRefreshesVersion() throws Exception {
  final Fixture fixture=new Fixture();JsonNode original=fixture.create("source");final String path="/me/lineup-saves/"+original.path("id").asText();
  expect("INVALID_INPUT",new Action(){public void run(){fixture.call("PUT",path,"{\"initialBudget\":1,\"expectedVersion\":0}");}});
  JsonNode updated=fixture.call("PUT",path,"{\"teamName\":\"Renamed\",\"expectedVersion\":0}");assertEquals("Renamed",updated.path("teamName").asText());assertEquals(1,updated.path("version").asLong());money("1000.00",updated.path("initialBudget"));
 }
 @Test public void activateClonesLegacyRatherThanMovingItOrSharingAnotherPlan() throws Exception {
  Fixture fixture=new Fixture();JsonNode original=fixture.create("source");String id=original.path("id").asText(),scene=original.path("contextId").asText();fixture.saves.markers.clear();
  LineupPlan another=new LineupPlan();another.id="unrelated-plan";another.ownerId="someone";another.contextId=scene;fixture.entities.add(another);
  JsonNode activated=fixture.call("POST","/me/lineup-saves/"+id+"/activate","{\"expectedVersion\":0,\"idempotencyKey\":\"activate\"}");assertNotEquals(id,activated.path("id").asText());assertEquals(scene,fixture.personal.lineup(id).contextId);assertEquals(id,activated.path("activatedFromLineupId").asText());assertEquals(1,fixture.call("GET","/me/lineup-saves",null).size());
  assertEquals(2,fixture.personal.lineups("owner").size());assertEquals(scene,another.contextId);
 }
 @Test public void snapshotFailurePropagatesAndDoesNotPublishSaveMarker() throws Exception {
  final Fixture fixture=new Fixture();JsonNode original=fixture.create("source");fixture.saves.failSnapshot=true;final String path="/me/lineup-saves/"+original.path("id").asText()+"/copy";int count=fixture.entities.size();
  expect("DATASET_INVALID",new Action(){public void run(){fixture.call("POST",path,"{\"name\":\"copy\",\"expectedVersion\":0,\"idempotencyKey\":\"fail\"}");}});
  assertEquals(1,fixture.saves.markers.size());assertEquals(count,fixture.entities.size());
 }
 private static void money(String expected,JsonNode actual){assertEquals(0,new BigDecimal(expected).compareTo(actual.decimalValue()));}
 private interface Action{void run();}
 private static void expect(String code,Action action){try{action.run();fail("Expected "+code);}catch(DomainException exception){assertEquals(code,exception.code);}}
 private static void inject(Object target,String key,Object value)throws Exception{Field field=target.getClass().getDeclaredField(key);field.setAccessible(true);field.set(target,value);}
 private static class Fixture {
  final Actor owner=new Actor("owner","owner","USER",false);final List<Object> entities=new ArrayList<Object>();final LineupSaveServiceBean service=new LineupSaveServiceBean();boolean scenarioLocked;
  final MemoryPersonal personal=new MemoryPersonal(entities);final MemorySaves saves=new MemorySaves(entities,this);final MemorySimulation simulation=new MemorySimulation(entities);
  Fixture()throws Exception {
   inject(service,"personal",personal);inject(service,"saves",saves);inject(service,"simulation",simulation);inject(service,"identities",new MemoryIdentity());
   inject(service,"access",new SimulationAccess(){@Override public Scenario scenario(String id,Actor actor,boolean lock){scenarioLocked=lock;return simulation.scenario(id,lock);}@Override public void manager(Scenario scenario,String club,Actor actor){}@Override public SimulationPlayer player(Scenario scenario,String id){return simulation.player(id);}});
   inject(service,"publication",new PublicationServiceBean(){@Override public void lockMappingRegistry(){}@Override public void checkPublished(String id,String... types){}});
   inject(service,"catalog",new CatalogServiceBean());
   inject(service,"game",new GameServiceBean(){@Override public List<Map<String,Object>> simulationTeams(String id){return Arrays.asList(Json.map("id","FC26:TEAM:1","name","Source FC","leagueId","league","seasonId","season"));}@Override public List<Map<String,Object>> simulationPlayers(String id){List<Map<String,Object>> players=new ArrayList<Map<String,Object>>();for(int i=1;i<=12;i++)players.add(Json.map("id","FC26:"+i,"displayName","Player "+i,"teamId","FC26:TEAM:1"));return players;}});
  }
  String createBody(String key){List<Object> slots=new ArrayList<Object>();for(int i=1;i<=11;i++)slots.add(Json.map("slot","S"+i,"playerId","FC26:"+i,"starter",true));return Json.stringify(Json.map("name","First","teamName","My FC","sourceType","GAME","contextId","snapshot","initialBudget",1000,"formation","4-2-3-1","slots",slots,"idempotencyKey",key));}
  JsonNode create(String key){return call("POST","/me/lineup-saves",createBody(key));}
  JsonNode call(String method,String path,String body){ApiRequest request=new ApiRequest();request.method=method;request.path=path;request.body=body;request.query.put("catalogPublicationId","catalog");request.query.put("gameSnapshotId","snapshot");request.requestId="request";try{return Json.MAPPER.readTree(service.handle(request,owner).json).path("data");}catch(DomainException e){throw e;}catch(Exception e){throw new AssertionError(e);}}
 }
 private static class MemoryIdentity extends IdentityRepository {
  @Override public UserAccount find(String id){UserAccount user=new UserAccount();user.id=id;return user;}
  @Override public void lock(UserAccount user){}
  @Override public WorkspaceMember member(String ws,String id){WorkspaceMember member=new WorkspaceMember();member.workspaceId=ws;member.userId=id;member.role="OWNER";return member;}
  @Override public void audit(String actor,String op,String subject,String request){}
 }
 private static class MemoryPersonal extends PersonalRepository {
  final List<Object> entities;MemoryPersonal(List<Object> entities){this.entities=entities;}
  @Override public void save(LineupPlan plan){entities.add(plan);}
  @Override public LineupPlan lineup(String id){for(Object entity:entities)if(entity instanceof LineupPlan&&((LineupPlan)entity).id.equals(id))return (LineupPlan)entity;return null;}
  @Override public List<LineupPlan> lineups(String owner){List<LineupPlan> plans=new ArrayList<LineupPlan>();for(Object entity:entities)if(entity instanceof LineupPlan&&owner.equals(((LineupPlan)entity).ownerId))plans.add((LineupPlan)entity);return plans;}
 }
 private static class MemorySaves extends LineupSaveRepository {
  final List<Object> entities;final List<LineupSave> markers=new ArrayList<LineupSave>();final Fixture fixture;boolean planRefreshedAfterScenarioLock,failSnapshot;
  MemorySaves(List<Object> entities,Fixture fixture){this.entities=entities;this.fixture=fixture;}
  @Override public LineupSave find(String id){for(LineupSave save:markers)if(save.lineupId.equals(id))return save;return null;}
  @Override public LineupSave command(String id){for(LineupSave save:markers)if(save.commandId.equals(id))return save;return null;}
  @Override public LineupSave activatedFrom(String owner,String id){for(LineupSave save:markers)if(owner.equals(save.ownerId)&&id.equals(save.activatedFromLineupId))return save;return null;}
  @Override public void save(LineupSave save){markers.add(save);}
  @Override public void persist(Object entity){entities.add(entity);}
  @Override public void flush(){}
  @Override public void advancePlanVersion(LineupPlan plan){plan.version++;}
  @Override public void lockAndRefreshPlan(LineupPlan plan){planRefreshedAfterScenarioLock=fixture.scenarioLocked;}
  @Override public <T> List<T> snapshot(Class<T> type,String scene){if(failSnapshot)throw new DomainException("DATASET_INVALID","snapshot unavailable");List<T> out=new ArrayList<T>();for(Object entity:entities)if(type.isInstance(entity))try{if(scene.equals(type.getField("scenarioId").get(entity)))out.add(type.cast(entity));}catch(Exception e){throw new AssertionError(e);}return out;}
 }
 private static class MemorySimulation extends SimulationRepository {
  final List<Object> entities;MemorySimulation(List<Object> entities){this.entities=entities;}
  <T> T find(Class<T> type,String id){for(Object entity:entities)if(type.isInstance(entity)&&LineupSaveCloner.entityId(entity).equals(id))return type.cast(entity);return null;}
  @Override public Scenario scenario(String id,boolean lock){return find(Scenario.class,id);}
  @Override public SimulationClub club(String id){return find(SimulationClub.class,id);}
  @Override public SimulationPlayer player(String id){return find(SimulationPlayer.class,id);}
  @Override public List<SimulationPlayer> players(String scene){List<SimulationPlayer> out=new ArrayList<SimulationPlayer>();for(Object entity:entities)if(entity instanceof SimulationPlayer&&scene.equals(((SimulationPlayer)entity).scenarioId))out.add((SimulationPlayer)entity);return out;}
  @Override public Registration registration(String id){return find(Registration.class,id);}
  @Override public FinanceAccount finance(String id,boolean lock){return find(FinanceAccount.class,id);}
  @Override public void save(Scenario value){entities.add(value);}
  @Override public void save(SimulationClub value){entities.add(value);}
  @Override public void save(SimulationPlayer value){entities.add(value);}
  @Override public void save(Registration value){entities.add(value);}
  @Override public void save(MembershipHistory value){entities.add(value);}
  @Override public void save(FinanceAccount value){entities.add(value);}
  @Override public void save(FinanceEntry value){entities.add(value);}
  @Override public void save(ClubManager value){entities.add(value);}
  @Override public void save(TradeContext value){entities.add(value);}
 }
}
