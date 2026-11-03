package cloud.football.service.personal;

import cloud.football.domain.DomainException;
import cloud.football.persistence.simulation.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.Test;
import javax.persistence.Entity;
import java.io.File;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;

public class LineupSaveClonerTest {
 @Test public void copiedBuyoutRemapsSyntheticUniqueOfferAndHistoricalReferences() throws Exception {
  LoanAgreement loan=new LoanAgreement();loan.id="loan-1";loan.scenarioId="scene";loan.status="BOUGHT_OUT";
  Transfer buyout=new Transfer();buyout.id="transfer-2";buyout.scenarioId="scene";buyout.offerId="buyout-loan-1";
  FinanceEntry entry=new FinanceEntry();entry.id="entry";entry.scenarioId="scene";entry.offerId=buyout.offerId;entry.transferId=buyout.id;
  CommandReceipt receipt=new CommandReceipt();receipt.id="receipt";receipt.scenarioId="scene";receipt.requestHash="hash";receipt.responseJson="{\"data\":{\"offerId\":\"buyout-loan-1\"}}";
  List<Object> entities=Arrays.<Object>asList(loan,buyout,entry,receipt);Set<String> offerIds=new HashSet<String>();offerIds.add(buyout.offerId);
  for(String scene:Arrays.asList("copy1","copy2")){
   Map<String,String> ids=LineupSaveCloner.allocate(entities,"scene",scene,"plan","new-"+scene);
   Transfer copied=(Transfer)LineupSaveCloner.copy(buyout,ids,scene);assertTrue(offerIds.add(copied.offerId));assertEquals("buyout-"+ids.get(loan.id),copied.offerId);
   assertEquals(copied.offerId,((FinanceEntry)LineupSaveCloner.copy(entry,ids,scene)).offerId);
   assertEquals(copied.offerId,Json.MAPPER.readTree(((CommandReceipt)LineupSaveCloner.copy(receipt,ids,scene)).responseJson).path("data").path("offerId").asText());
  }
  assertEquals("buyout-loan-1",buyout.offerId);
 }
 @Test public void copiedNegotiationRetainsTermsButCannotReplaySourceApprovalOrLease(){
  cloud.football.persistence.agent.BuyNegotiation n=new cloud.football.persistence.agent.BuyNegotiation();n.id="neg";n.scenarioId="scene";n.lineupId="plan";n.playerId="player";n.offerId="offer";n.ownerId="owner";n.sourceRunId="run";n.leaseId="inflight";n.approvalId="approved";n.approvalHash="fingerprint";n.approvalUntil=100;n.status="WAITING_CONFIRMATION";n.stage="READY";n.control="AGENT";n.limitsJson="{\"allowedPlayerIds\":[\"player\"],\"maxCashCommitment\":\"2000\"}";
  Map<String,String> ids=new HashMap<String,String>();ids.put("neg","neg-copy");ids.put("scene","scene-copy");ids.put("plan","plan-copy");ids.put("player","player-copy");ids.put("offer","offer-copy");
  cloud.football.persistence.agent.BuyNegotiation c=(cloud.football.persistence.agent.BuyNegotiation)LineupSaveCloner.copy(n,ids,"scene-copy");assertEquals("offer-copy",c.offerId);assertEquals("plan-copy",c.lineupId);assertTrue(c.limitsJson.contains("player-copy"));assertTrue(c.limitsJson.contains("2000"));assertEquals("owner",c.ownerId);assertEquals("PAUSED",c.control);assertNull(c.sourceRunId);assertNull(c.leaseId);assertNull(c.approvalId);assertNull(c.approvalHash);assertEquals(0,c.approvalUntil);assertEquals("approved",n.approvalId);
 }
 @Test public void clonedTrainingHasIndependentKeysAndPreservesEndTime() {
  SimulationPlayer player=new SimulationPlayer();player.id="player";player.scenarioId="scene";
  SimulationClub club=new SimulationClub();club.id="club";club.scenarioId="scene";
  TrainingSession session=new TrainingSession();session.id="training";session.scenarioId="scene";session.lineupId="plan";session.playerId="player";session.clubId="club";session.status="ACTIVE";session.activeKey="scene|player";session.finishesAt=1234567L;
  TrainingBonus bonus=new TrainingBonus();bonus.id=TrainingBonus.key("scene","player","finishing");bonus.scenarioId="scene";bonus.playerId="player";bonus.attributeCode="finishing";bonus.bonus=new BigDecimal("2");
  List<Object> source=Arrays.<Object>asList(player,club,session,bonus);
  Map<String,String> ids=LineupSaveCloner.allocate(source,"scene","new-scene","plan","new-plan");
  TrainingSession copied=(TrainingSession)LineupSaveCloner.copy(session,ids,"new-scene");
  TrainingBonus copiedBonus=(TrainingBonus)LineupSaveCloner.copy(bonus,ids,"new-scene");
  assertNotEquals(session.id,copied.id);assertEquals("new-scene",copied.scenarioId);assertEquals("new-plan",copied.lineupId);assertEquals(ids.get("player"),copied.playerId);assertEquals(ids.get("club"),copied.clubId);assertEquals("new-scene|"+copied.playerId,copied.activeKey);assertEquals(session.finishesAt,copied.finishesAt);
  assertNotSame(bonus,copiedBonus);assertEquals(TrainingBonus.key("new-scene",copied.playerId,"finishing"),copiedBonus.id);assertEquals(bonus.bonus,copiedBonus.bonus);
 }
 @Test public void everySimulationEntityIsExplicitlyCovered() throws Exception {
  Set<Class<?>> covered=new HashSet<Class<?>>(LineupSaveCloner.SNAPSHOT_TYPES);covered.addAll(LineupSaveCloner.SPECIAL_TYPES);
  File directory=new File("../football-persistence/src/main/java/cloud/football/persistence/simulation");assertTrue(directory.isDirectory());
  Set<Class<?>> actual=new HashSet<Class<?>>();
  for(File source:directory.listFiles())if(source.getName().endsWith(".java")){Class<?> type=Class.forName("cloud.football.persistence.simulation."+source.getName().replace(".java",""));if(type.isAnnotationPresent(Entity.class))actual.add(type);}
  actual.add(cloud.football.persistence.agent.BuyNegotiation.class); // Private negotiation is a save-scoped graph outside the simulation package.
  assertEquals("A new simulation entity needs an explicit copy/security decision",actual,covered);
 }
 @Test public void clonesWholeGraphAndKeepsExternalFacts() throws Exception {
  List<Object> source=new ArrayList<Object>();
  for(Class<?> type:LineupSaveCloner.SNAPSHOT_TYPES) {
   Object entity=type.newInstance();Field id=LineupSaveCloner.idField(type);id.set(entity,type==Registration.class||type==PlayerContract.class||type==SimulationPlayerProfile.class?"player":type==FinanceAccount.class?"club":type==OfferTerms.class?"offer":type==SimulationClub.class?"club":type==SimulationPlayer.class?"player":type==TransferOffer.class?"offer":type==Transfer.class?"transfer":"old-"+type.getSimpleName());
   for(Field field:type.getFields())if(field.getName().equals("scenarioId"))field.set(entity,"scene");source.add(entity);
  }
  SimulationPlayer player=(SimulationPlayer)find(source,SimulationPlayer.class);player.subjectRef="FC26:42";player.identityKey="REAL:7";player.evidenceRef="pkg.zip#42";player.displayName="External Name";
  Transfer transfer=(Transfer)find(source,Transfer.class);transfer.offerId="offer";transfer.playerId="player";transfer.fromClub="club";transfer.toClub="SIMULATION:FREE_AGENT";transfer.fee=new BigDecimal("123.45");
  OfferTerms terms=(OfferTerms)find(source,OfferTerms.class);terms.exchangePlayerIdsJson="[\"player\"]";terms.exchangeAssetsJson="[{\"playerId\":\"player\",\"subjectRef\":\"FC26:42\",\"annualSalary\":100}]";
  LoanAgreement loan=(LoanAgreement)find(source,LoanAgreement.class);loan.parentContractJson="{\"scenarioId\":\"scene\",\"playerId\":\"player\",\"clubId\":\"club\",\"annualSalary\":200}";
  FinanceEntry finance=(FinanceEntry)find(source,FinanceEntry.class);finance.actorId="user";finance.transferId="transfer";finance.offerId="offer";finance.balanceAfter=new BigDecimal("909.12");
  CommandReceipt receipt=(CommandReceipt)find(source,CommandReceipt.class);receipt.actorId="user";receipt.requestHash="original-hash";receipt.commandType="offer:complete:offer";receipt.responseJson="{\"data\":{\"id\":\"transfer\",\"playerId\":\"player\",\"actorId\":\"user\"}}";
  ShortlistEntry shortlist=(ShortlistEntry)find(source,ShortlistEntry.class);shortlist.actingClub="club";shortlist.playerId="player";
  Map<String,String> ids=LineupSaveCloner.allocate(source,"scene","newscene","lineup","newplan");
  for(Object entity:source) {
   Object copy=LineupSaveCloner.copy(entity,ids,"newscene");assertNotSame(entity,copy);assertEquals(ids.get(LineupSaveCloner.entityId(entity)),LineupSaveCloner.entityId(copy));assertEquals("newscene",copy.getClass().getField("scenarioId").get(copy));
  }
  Transfer cloned=(Transfer)LineupSaveCloner.copy(transfer,ids,"newscene");assertEquals(ids.get("offer"),cloned.offerId);assertEquals(ids.get("player"),cloned.playerId);assertEquals(ids.get("club"),cloned.fromClub);assertEquals("SIMULATION:FREE_AGENT",cloned.toClub);assertEquals(transfer.fee,cloned.fee);
  SimulationPlayer clonedPlayer=(SimulationPlayer)LineupSaveCloner.copy(player,ids,"newscene");assertEquals("FC26:42",clonedPlayer.subjectRef);assertEquals("REAL:7",clonedPlayer.identityKey);assertEquals("pkg.zip#42",clonedPlayer.evidenceRef);
  OfferTerms clonedTerms=(OfferTerms)LineupSaveCloner.copy(terms,ids,"newscene");assertEquals(ids.get("player"),Json.MAPPER.readTree(clonedTerms.exchangeAssetsJson).get(0).get("playerId").asText());assertEquals("FC26:42",Json.MAPPER.readTree(clonedTerms.exchangeAssetsJson).get(0).get("subjectRef").asText());
  CommandReceipt clonedReceipt=(CommandReceipt)LineupSaveCloner.copy(receipt,ids,"newscene");assertEquals(64,clonedReceipt.id.length());assertNotEquals(receipt.requestHash,clonedReceipt.requestHash);assertEquals("user",clonedReceipt.actorId);assertEquals("offer:complete:"+ids.get("offer"),clonedReceipt.commandType);assertEquals(ids.get("transfer"),Json.MAPPER.readTree(clonedReceipt.responseJson).path("data").path("id").asText());
  assertEquals(ids.get("club")+"|"+ids.get("player"),ids.get(shortlist.id));
  assertEquals("scene",transfer.scenarioId);assertEquals("offer",transfer.offerId);assertEquals("original-hash",receipt.requestHash);
 }
 @Test public void jsonMapsNestedKeysAndReferencesWithoutSubstringReplacement() throws Exception {
  Map<String,String> ids=new HashMap<String,String>();ids.put("player-1","new-player");ids.put("club-1","new-club");
  JsonNode result=Json.MAPPER.readTree(LineupSaveCloner.json("{\"club-1\":{\"players\":[\"player-1\",\"player-10\"],\"actorId\":\"player-1\",\"sourceTeamId\":\"club-1\",\"memo\":\"prefix player-1\"}}",ids));
  assertEquals("new-player",result.path("new-club").path("players").get(0).asText());assertEquals("player-10",result.path("new-club").path("players").get(1).asText());assertEquals("player-1",result.path("new-club").path("actorId").asText());assertEquals("club-1",result.path("new-club").path("sourceTeamId").asText());assertEquals("prefix player-1",result.path("new-club").path("memo").asText());
 }
 @Test public void invalidHistoricalJsonFailsCopyRatherThanDroppingHistory() {
  OfferTerms terms=new OfferTerms();terms.offerId="offer";terms.engineConfigJson="{invalid";
  try{LineupSaveCloner.copy(terms,Collections.<String,String>emptyMap(),"new");fail();}catch(DomainException exception){assertEquals("DATASET_INVALID",exception.code);}
 }
 private static Object find(List<Object> list,Class<?> type){for(Object item:list)if(item.getClass()==type)return item;throw new AssertionError(type);}
}
