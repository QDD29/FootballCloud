package cloud.football.service.simulation;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.simulation.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.Test;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;

/** State-changing profile rules; transaction rollback and database locks are integration concerns. */
public class TradeProfileServiceTest {
 @Test public void signedSimulationContractOverridesAnOldFreeAgentAssumptionInTheView() throws Exception {
  Fixture f=new Fixture();f.repo.profile=new SimulationPlayerProfile();f.repo.profile.playerId="player";
  f.repo.profile.scenarioId="scene";f.repo.profile.contractStatus="FREE_AGENT";f.repo.profile.source="SIMULATED";
  PlayerContract signed=new PlayerContract();signed.playerId="player";signed.scenarioId="scene";signed.clubId="club";
  signed.status="ACTIVE";signed.annualSalary=new BigDecimal("200000.00");f.repo.contract=signed;
  JsonNode data=f.result(f.get());assertEquals("CONTRACTED",data.path("contractStatus").asText());
  assertEquals("SIMULATED_SIGNED_CONTRACT",data.path("contractSource").asText());
  assertEquals(0,new BigDecimal("200000.00").compareTo(data.path("annualSalary").decimalValue()));
  assertEquals("FREE_AGENT",f.repo.profile.contractStatus);assertTrue(f.repo.events.isEmpty());
  signed.status="ENDED_LOAN";assertEquals("FREE_AGENT",f.result(f.get()).path("contractStatus").asText());
 }
 @Test public void absentProfileIsUnknownAndDoesNotBecomeFreeAgent() throws Exception {
  Fixture f=new Fixture();JsonNode data=f.result(f.get());
  assertEquals("UNKNOWN",data.path("contractStatus").asText());assertEquals("UNKNOWN",data.path("source").asText());
  assertTrue(data.path("version").isNull());assertTrue(data.path("canEdit").asBoolean());
  assertEquals("club",f.repo.registration.owningClub);assertNull(f.repo.profile);
 }
 @Test public void onlyOwnerCanEditAndEveryWriteRequiresSimulationConfirmationAndReason() throws Exception {
  Fixture f=new Fixture();Actor other=new Actor("other","other","USER",false);
  assertFalse(Json.MAPPER.readTree(f.service.handle(f.get(),other).json).path("data").path("canEdit").asBoolean());
  expect("FORBIDDEN",()->f.service.handle(f.put("{}"),other));
  expect("INVALID_INPUT",()->f.service.handle(f.put("{\"reason\":\"setting\"}"),f.actor));
  expect("INVALID_INPUT",()->f.service.handle(f.put("{\"confirmSimulationOnly\":true}"),f.actor));
  assertNull(f.repo.profile);assertTrue(f.repo.events.isEmpty());
 }
 @Test public void profileCannotForgeSourcesAndRejectsMalformedOrNegativeAmounts() throws Exception {
  Fixture f=new Fixture();
  for(String extra:Arrays.asList("\"source\":\"REAL_SOURCE\"","\"annualSalary\":100","\"simulatedValue\":\"-1\"",
      "\"releaseClauseAmount\":\"1.001\"","\"releaseClauseAmount\":\"0\"","\"simulatedValue\":\"0\"","\"age\":15","\"age\":56","\"age\":20.5"))
   expect("INVALID_INPUT",()->f.service.handle(f.put(f.body(extra)),f.actor));
  assertNull(f.repo.profile);assertTrue(f.repo.events.isEmpty());assertEquals("club",f.repo.registration.owningClub);
 }
 @Test public void regularEditsKeepMembershipAndPreserveUnspecifiedFieldsWhileNullClears() throws Exception {
  Fixture f=new Fixture();
  f.service.handle(f.put(f.body("\"contractStatus\":\"CONTRACTED\",\"age\":22,\"annualSalary\":\"1000\",\"releaseClauseAmount\":\"2500\"")),f.actor);
  assertEquals("SIMULATED",f.repo.profile.source);assertEquals(new BigDecimal("2500.00"),f.repo.profile.releaseClauseAmount);
  assertEquals("club",f.repo.registration.owningClub);assertEquals(0,f.repo.history.size());assertEquals(0,f.roster.departures.size());
  f.service.handle(f.put(f.body("\"expectedVersion\":0,\"annualSalary\":null")),f.actor);
  assertNull(f.repo.profile.annualSalary);assertEquals(Integer.valueOf(22),f.repo.profile.age);
  assertEquals(new BigDecimal("2500.00"),f.repo.profile.releaseClauseAmount);assertEquals(2,f.repo.events.size());
 }
 @Test public void updatesRequireAnExactIntegralProfileVersionBeforeAnyMutation() throws Exception {
  Fixture f=new Fixture();f.repo.profile=new SimulationPlayerProfile();f.repo.profile.playerId="player";f.repo.profile.scenarioId="scene";f.repo.profile.version=3;
  for(String extra:Arrays.asList("\"age\":24","\"age\":24,\"expectedVersion\":2","\"age\":24,\"expectedVersion\":3.5")){
   String code=extra.contains("\"expectedVersion\":2")?"VERSION_CONFLICT":"INVALID_INPUT";
   expect(code,()->f.service.handle(f.put(f.body(extra)),f.actor));
  }
  assertNull(f.repo.profile.age);assertTrue(f.repo.events.isEmpty());
 }
 @Test public void explicitReleaseClosesHistoryContractAndOnlyTheSelectedActorsRoster() throws Exception {
  Fixture f=new Fixture();f.repo.contract=new PlayerContract();f.repo.contract.scenarioId="scene";
  f.repo.contract.playerId="player";f.repo.contract.status="ACTIVE";f.repo.contract.salaryCommitment=new BigDecimal("100.00");
  expect("INVALID_INPUT",()->f.service.handle(f.put(f.body("\"contractStatus\":\"FREE_AGENT\"")),f.actor));
  assertEquals("club",f.repo.registration.owningClub);
  f.service.handle(f.put(f.body("\"contractStatus\":\"FREE_AGENT\",\"releaseToFreeAgency\":true")),f.actor);
  assertNull(f.repo.registration.owningClub);assertNull(f.repo.registration.playingClub);
  assertEquals(1,f.repo.closedHistories);assertEquals(1,f.repo.history.size());
  assertNull(f.repo.history.get(0).owningClub);assertEquals("FREE_AGENT",f.repo.history.get(0).reason);
  assertEquals("RELEASED",f.repo.contract.status);assertEquals(TradeMath.ZERO,f.repo.contract.salaryCommitment);
  assertEquals(Collections.singletonList("club|owner"),f.roster.departures);
  assertEquals("PROFILE_RELEASE",f.repo.events.get(0).operation);assertEquals("SIMULATED",f.repo.events.get(0).dataOrigin);
  assertEquals(Collections.singletonList("player|club|null"),f.interrupted);
  assertEquals("setting",f.repo.events.get(0).reason);
  f.service.handle(f.put(f.body("\"expectedVersion\":0,\"contractStatus\":\"FREE_AGENT\"")),f.actor);
  assertEquals("Editing an existing free profile must not duplicate membership history",1,f.repo.history.size());
 }
 @Test public void activeLoanAndReservedOfferBlockReleaseWithoutChangingMembership() throws Exception {
  Fixture f=new Fixture();String body=f.body("\"contractStatus\":\"FREE_AGENT\",\"releaseToFreeAgency\":true");
  f.repo.registration.activeLoanId="loan";
  expect("ACTIVE_LOAN",()->f.service.handle(f.put(body),f.actor));
  f.repo.registration.activeLoanId=null;f.repo.registration.reservedOfferId="offer";
  expect("PLAYER_RESERVED",()->f.service.handle(f.put(body),f.actor));
  assertEquals("club",f.repo.registration.owningClub);assertNull(f.repo.profile);assertTrue(f.repo.events.isEmpty());
 }
 @Test public void unknownMembershipCannotBeAssignedAContractOrExpiryWithoutAnOwner() throws Exception {
  Fixture f=new Fixture();f.repo.registration.owningClub=null;f.repo.registration.playingClub=null;
  for(String status:Arrays.asList("CONTRACTED","EXPIRING"))
   expect("INVALID_INPUT",()->f.service.handle(f.put(f.body("\"contractStatus\":\""+status+"\"")),f.actor));
  f.service.handle(f.put(f.body("\"contractStatus\":\"FREE_AGENT\"")),f.actor);
  assertEquals("FREE_AGENT",f.repo.profile.contractStatus);assertTrue(f.repo.history.isEmpty());
 }
 @Test public void workspaceAndPlayerScenarioMustBeCheckedEvenForReads() throws Exception {
  Fixture f=new Fixture();f.access.workspaceAllowed=false;
  expect("FORBIDDEN",()->f.service.handle(f.get(),f.actor));
  f.access.workspaceAllowed=true;f.repo.player.scenarioId="other";
  expect("INVALID_INPUT",()->f.service.handle(f.get(),f.actor));
 }

 private interface Action {void run();}
 private static void expect(String code,Action action){try{action.run();fail("Expected "+code);}catch(DomainException e){assertEquals(code,e.code);}}
 private static void inject(Object target,String name,Object value)throws Exception{Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);field.set(target,value);}
 private static class Fixture {
  final Actor actor=new Actor("owner","owner","USER",false);final MemoryRepository repo=new MemoryRepository();
  final Access access=new Access(repo);final Roster roster=new Roster();final TradeProfileServiceBean service=new TradeProfileServiceBean();
  final List<String> interrupted=new ArrayList<String>();
  final TrainingRepository training=new TrainingRepository(){@Override public void interruptForDeparture(String scenario,String player,String oldClub,String newClub,long now){interrupted.add(player+"|"+oldClub+"|"+newClub);}};
  Fixture()throws Exception{inject(service,"repo",repo);inject(service,"access",access);inject(service,"roster",roster);inject(service,"training",training);}
  ApiRequest get(){ApiRequest r=new ApiRequest();r.method="GET";r.path="/scenarios/scene/profiles/player";r.requestId="request";return r;}
  ApiRequest put(String body){ApiRequest r=get();r.method="PUT";r.body=body;return r;}
  String body(String extra){return "{\"confirmSimulationOnly\":true,\"reason\":\"setting\","+extra+"}";}
  JsonNode result(ApiRequest r)throws Exception{return Json.MAPPER.readTree(service.handle(r,actor).json).path("data");}
 }
 private static class Access extends SimulationAccess {
  final MemoryRepository repo;boolean workspaceAllowed=true;Access(MemoryRepository repo){this.repo=repo;}
  @Override public Scenario scenario(String id,Actor actor,boolean lock){if(!workspaceAllowed)throw new DomainException("FORBIDDEN","workspace");return repo.scene;}
  @Override public SimulationPlayer player(Scenario s,String id){if(!s.id.equals(repo.player.scenarioId)||!id.equals(repo.player.id))throw new DomainException("INVALID_INPUT","player");return repo.player;}
 }
 private static class Roster extends TradeRosterServiceBean {
  final List<String> departures=new ArrayList<String>();
  @Override public void synchronizeOnSettlement(Scenario s,TransferOffer offer,Actor actor){assertEquals(SimulationAccess.FREE_AGENT,offer.toClub);departures.add(offer.fromClub+"|"+actor.id);}
 }
 private static class MemoryRepository extends SimulationRepository {
  final Scenario scene=new Scenario();final SimulationPlayer player=new SimulationPlayer();final Registration registration=new Registration();
  SimulationPlayerProfile profile;PlayerContract contract;int closedHistories;
  final List<MembershipHistory> history=new ArrayList<MembershipHistory>();final List<TransferEvent> events=new ArrayList<TransferEvent>();
  MemoryRepository(){scene.id="scene";scene.ownerId="owner";scene.workspaceId="workspace";scene.simulationClock=1234;cloud.football.service.support.SystemTime.capture(scene,java.time.Clock.fixed(java.time.Instant.ofEpochMilli(scene.simulationClock),java.time.ZoneOffset.UTC));
   player.id="player";player.scenarioId="scene";registration.playerId="player";registration.scenarioId="scene";
   registration.owningClub="club";registration.playingClub="club";}
  @Override public SimulationPlayerProfile profile(String id){return profile;}
  @Override public Registration registration(String id){return registration;}
  @Override public PlayerContract contract(String id){return contract;}
  @Override public void closeHistory(String s,String p,long at){closedHistories++;}
  @Override public void save(SimulationPlayerProfile p){profile=p;}
  @Override public void save(MembershipHistory h){history.add(h);}
  @Override public void save(TransferEvent e){events.add(e);}
  @Override public void flush(){}
 }
}
