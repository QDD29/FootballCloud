package cloud.football.service.simulation;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.persistence.simulation.*;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.*;
import javax.persistence.EntityManager;
import org.junit.Test;
import static org.junit.Assert.*;

/** Service-level regression tests. Database locking and JTA rollback require integration tests. */
public class TradeSettlementServiceTest {
 @Test public void settlementUsesCapturedSystemTimeAndKeepsTheLegacySaveClockUntouched()throws Exception{Fixture f=new Fixture();f.readyOffer("PERMANENT","20");long now=java.time.Instant.parse("2026-10-27T03:00:00Z").toEpochMilli();cloud.football.service.support.SystemTime.capture(f.repo.scene,java.time.Clock.fixed(java.time.Instant.ofEpochMilli(now),java.time.ZoneId.of("Asia/Shanghai")));long old=f.repo.scene.simulationClock;f.repo.offer("offer").expiresAt=now+86400000L;f.transfers.handle(f.command("/offers/offer/settle","buyer","system-time-settle"),f.actor);assertEquals(now,f.repo.transfers.values().iterator().next().completedAt);assertEquals(old,f.repo.scene.simulationClock);assertEquals(money("80"),f.repo.accounts.get("buyer").cashBalance);assertEquals(Collections.singletonList("player|seller|buyer"),f.interrupted);}
 @Test public void expiredOfferIsRejectedUsingSystemTimeRatherThanTheOldSaveDate()throws Exception{Fixture f=new Fixture();f.readyOffer("PERMANENT","20");long now=java.time.Instant.parse("2026-10-27T03:00:00Z").toEpochMilli();cloud.football.service.support.SystemTime.capture(f.repo.scene,java.time.Clock.fixed(java.time.Instant.ofEpochMilli(now),java.time.ZoneOffset.UTC));f.repo.offer("offer").expiresAt=now-1;try{f.transfers.handle(f.command("/offers/offer/settle","buyer","system-time-expired"),f.actor);fail();}catch(DomainException expected){assertEquals("TRANSFER_STATE_CONFLICT",expected.code);assertTrue(expected.getMessage().contains("到期"));}assertEquals(0,f.repo.transfers.size());assertEquals(money("100"),f.repo.accounts.get("buyer").cashBalance);}
 @Test public void personalCounterAmountMatchesRoleAdjustedAcceptance()throws Exception{Fixture f=new Fixture();f.readyOffer("LOAN","10");f.repo.offer("offer").status="ACCEPTED";f.repo.terms("offer").valuationAmount=money("642500");f.repo.terms("offer").contractRound=0;f.transfers.handle(revisedContract(f,"counter-target","50000"),f.actor);assertEquals("COUNTERED",f.repo.terms("offer").aiResponse);assertEquals(money("59110"),f.repo.revisions.get(0).targetValue);f.transfers.handle(revisedContract(f,"accept-target","59110"),f.actor);assertEquals("READY_TO_SETTLE",f.repo.offer("offer").status);assertEquals(1,f.repo.offers.size());}
 @Test public void agreedLoanCanReviseCoreTermsWithoutCreatingAnotherOffer()throws Exception{Fixture f=new Fixture();f.readyOffer("LOAN","10");f.repo.terms("offer").clubRound=1;f.repo.terms("offer").contractRound=1;ApiRequest r=f.command("/offers/offer","buyer","revise-loan");r.method="PUT";r.body="{\"actingClub\":\"buyer\",\"expectedVersion\":0,\"idempotencyKey\":\"revise-loan\",\"type\":\"LOAN\",\"fee\":\"9\",\"expiresAt\":\"1970-01-01T00:01:40Z\",\"loanEndAt\":\"1970-01-01T00:05:00Z\",\"borrowerSalarySharePercent\":\"40\"}";f.transfers.handle(r,f.actor);assertEquals("DRAFT",f.repo.offer("offer").status);assertEquals(1,f.repo.offers.size());assertEquals(1,f.repo.terms("offer").clubRound);assertEquals(1,f.repo.terms("offer").contractRound);assertNull(f.repo.terms("offer").contractYears);expect("TRANSFER_STATE_CONFLICT",()->f.transfers.handle(f.command("/offers/offer/settle","buyer","blocked-revision"),f.actor));assertTrue(f.repo.transfers.isEmpty());}
 private static BigDecimal money(String value){return new BigDecimal(value).setScale(2);}
 private static ApiRequest revisedContract(Fixture f,String key,String salary){ApiRequest r=f.command("/offers/offer/contract","buyer",key);r.body="{\"actingClub\":\"buyer\",\"expectedVersion\":0,\"idempotencyKey\":\""+key+"\",\"annualSalary\":\""+salary+"\",\"contractYears\":1,\"squadRole\":\"ROTATION\",\"signingFee\":\"0\",\"agentFee\":\"0\"}";return r;}
 @Test public void agreedContractCanBeRevisedOnSameOfferBeforeSettlement()throws Exception{Fixture f=new Fixture();f.readyOffer("PERMANENT","10");f.repo.terms("offer").valuationAmount=money("100");f.repo.terms("offer").contractRound=1;ApiRequest r=revisedContract(f,"revision","100");ApiResponse first=f.transfers.handle(r,f.actor);assertEquals("READY_TO_SETTLE",f.repo.offer("offer").status);assertEquals(1,f.repo.offers.size());assertEquals(1,f.repo.terms("offer").contractYears.intValue());assertEquals(2,f.repo.terms("offer").contractRound);assertEquals("offer",f.repo.registration("player").reservedOfferId);assertEquals("seller",f.repo.registration("player").owningClub);assertEquals(money("100"),f.repo.finance("buyer",true).cashBalance);assertTrue(f.repo.transfers.isEmpty());assertEquals(first.json,f.transfers.handle(r,f.actor).json);assertEquals(2,f.repo.terms("offer").contractRound);}
 @Test public void counterToReopenedContractClearsReadyState()throws Exception{Fixture f=new Fixture();f.readyOffer("PERMANENT","10");f.repo.terms("offer").valuationAmount=money("100");f.repo.terms("offer").contractRound=0;f.transfers.handle(revisedContract(f,"counter-revision","8"),f.actor);assertEquals("ACCEPTED",f.repo.offer("offer").status);assertEquals("COUNTERED",f.repo.terms("offer").aiResponse);expect("TRANSFER_STATE_CONFLICT",()->f.transfers.handle(f.command("/offers/offer/settle","buyer","blocked-settle"),f.actor));assertTrue(f.repo.transfers.isEmpty());}
 @Test public void contractRevisionCannotExceedRoundsOrOperateAfterSettlement()throws Exception{Fixture f=new Fixture();f.readyOffer("PERMANENT","10");f.repo.terms("offer").contractRound=2;expect("NEGOTIATION_LIMIT",()->f.transfers.handle(revisedContract(f,"too-many","100"),f.actor));f.repo.offer("offer").status="COMPLETED";expect("TRANSFER_STATE_CONFLICT",()->f.transfers.handle(revisedContract(f,"done","100"),f.actor));}

 @Test public void obligationsAllStatusAndPlayerFilterPreserveActualSequence() throws Exception {
  Fixture f=new Fixture();f.pendingInstallment("buyer","10");f.repo.obligations.get("obligation").sequenceNumber=3;
  for(String status:new String[]{"all","ALL","","pending","PENDING"}){
   ApiRequest r=new ApiRequest();r.method="GET";r.path="/scenarios/scene/obligations";r.query.put("actingClub","buyer");r.query.put("status",status);r.query.put("playerId","player");
   com.fasterxml.jackson.databind.JsonNode rows=cloud.football.service.support.Json.MAPPER.readTree(f.transfers.handle(r,f.actor).json).path("data").path("items");
   assertEquals(status,1,rows.size());assertEquals(3,rows.get(0).path("sequenceNumber").asInt());
   r.query.put("playerId","another");assertEquals(0,cloud.football.service.support.Json.MAPPER.readTree(f.transfers.handle(r,f.actor).json).path("data").path("items").size());
  }
 }
 @Test public void obligationsUnknownStatusIsAnErrorInsteadOfAnEmptyLedger() throws Exception {
  final Fixture f=new Fixture();f.pendingInstallment("buyer","10");final ApiRequest r=new ApiRequest();r.method="GET";r.path="/scenarios/scene/obligations";r.query.put("actingClub","buyer");r.query.put("status","UNPAID");
  expect("INVALID_INPUT",new Action(){public void run(){f.transfers.handle(r,f.actor);}});
 }

 @Test public void historyTotalsUseSettledTradeCashAndExcludeBudgetAdjustments() throws Exception {
  Fixture f=new Fixture();
  for(String[] row:new String[][]{{"INIT","100.00",null},{"ADJUST","500.00",null},
      {"TRANSFER_INCOME","25.10","sale"},{"TRANSFER_FEE","-10.20","purchase"},
      {"SIGNING_FEE","-1.05","purchase"},{"CLAUSE_PAYMENT","-0.15","purchase"}}){
   FinanceEntry entry=new FinanceEntry();entry.clubId="buyer";entry.type=row[0];entry.amount=new BigDecimal(row[1]);entry.transferId=row[2];f.repo.entries.add(entry);
  }
  ApiRequest request=new ApiRequest();request.method="GET";request.path="/scenarios/scene/finance";request.query.put("actingClub","buyer");
  com.fasterxml.jackson.databind.JsonNode data=cloud.football.service.support.Json.MAPPER.readTree(f.transfers.handle(request,f.actor).json).path("data");
  assertEquals("25.10",data.path("settledIncome").asText());assertEquals("11.40",data.path("settledExpenses").asText());
  assertEquals("13.70",data.path("netCashFlow").asText());assertEquals(money("100"),f.repo.finance("buyer",true).cashBalance);
 }

 @Test public void installmentSettlementConservesCashAndReplaysWithoutAnotherPayment() throws Exception {
  Fixture f=new Fixture();f.pendingInstallment("buyer","10");
  ApiRequest request=f.command("/scenarios/scene/obligations/obligation/settle","buyer","pay-1");
  ApiResponse first=f.transfers.handle(request,f.actor);
  assertEquals(money("90"),f.repo.accounts.get("buyer").cashBalance);
  assertEquals(money("110"),f.repo.accounts.get("seller").cashBalance);
  assertEquals(money("0"),f.repo.accounts.get("buyer").reservedObligations);
  assertEquals("SETTLED",f.repo.obligations.get("obligation").status);
  for(FinanceEntry entry:f.repo.entries)assertEquals("obligation",entry.obligationId);
  int ledgerSize=f.repo.entries.size();
  assertEquals(first.json,f.transfers.handle(request,f.actor).json);
  assertEquals(ledgerSize,f.repo.entries.size());
  assertEquals(money("200"),f.repo.accounts.get("buyer").cashBalance.add(f.repo.accounts.get("seller").cashBalance));
 }

 @Test public void reverseCashInstallmentCreditsTheOtherClub() throws Exception {
  Fixture f=new Fixture();f.pendingInstallment("seller","17");
  f.transfers.handle(f.command("/scenarios/scene/obligations/obligation/settle","seller","reverse"),f.actor);
  assertEquals(money("83"),f.repo.accounts.get("seller").cashBalance);
  assertEquals(money("117"),f.repo.accounts.get("buyer").cashBalance);
 }

 @Test public void payingOneInstallmentPreservesOtherReservedCommitments() throws Exception {
  Fixture f=new Fixture();f.pendingInstallment("buyer","10");
  f.repo.accounts.get("buyer").reservedObligations=money("30");
  f.transfers.handle(f.command("/scenarios/scene/obligations/obligation/settle","buyer","one-of-many"),f.actor);
  FinanceAccount account=f.repo.accounts.get("buyer");
  assertEquals(money("20"),account.reservedObligations);
  assertEquals(money("70"),TradeMath.available(account.cashBalance,account.reservedObligations));
 }

 @Test public void changedPayloadCannotReuseSuccessfulIdempotencyKey() throws Exception {
  Fixture f=new Fixture();f.pendingInstallment("buyer","10");
  ApiRequest request=f.command("/scenarios/scene/obligations/obligation/settle","buyer","same");
  f.transfers.handle(request,f.actor);
  request.body=request.body.replace("\"expectedVersion\":0","\"expectedVersion\":1");
  expect("IDEMPOTENCY_CONFLICT",new Action(){public void run(){f.transfers.handle(request,f.actor);}});
  assertEquals(money("90"),f.repo.accounts.get("buyer").cashBalance);
 }

 @Test public void staleObligationVersionAndUnauthorizedClubCannotSpendCash() throws Exception {
  Fixture f=new Fixture();f.pendingInstallment("buyer","10");f.repo.obligations.get("obligation").version=2;
  expect("VERSION_CONFLICT",new Action(){public void run(){f.transfers.handle(f.command("/scenarios/scene/obligations/obligation/settle","buyer","stale"),f.actor);}});
  f.access.allowed.remove("buyer");
  expect("FORBIDDEN",new Action(){public void run(){f.transfers.handle(f.command("/scenarios/scene/obligations/obligation/settle","buyer","forbidden"),f.actor);}});
  assertEquals(money("100"),f.repo.accounts.get("buyer").cashBalance);
  assertTrue(f.repo.entries.isEmpty());
 }

 @Test public void optionalBuyoutPaysOnceAndTransfersPermanentOwnership() throws Exception {
  Fixture f=new Fixture();f.loan("OPTIONAL","25");
  ApiRequest request=f.command("/scenarios/scene/extras/loans/loan/buyout","buyer","buyout");
  ApiResponse result=f.extras.handle(request,f.actor);
  Registration registration=f.repo.registration("player");
  assertEquals("buyer",registration.owningClub);assertEquals("buyer",registration.playingClub);
  assertNull(registration.activeLoanId);assertEquals("BOUGHT_OUT",f.repo.loan.status);
  assertTrue("Buyout keeps the playing club",f.interrupted.isEmpty());
  assertEquals(money("75"),f.repo.accounts.get("buyer").cashBalance);
  assertEquals(money("125"),f.repo.accounts.get("seller").cashBalance);
  assertEquals(money("0"),f.repo.accounts.get("buyer").reservedObligations);
  int entries=f.repo.entries.size();assertEquals(result.json,f.extras.handle(request,f.actor).json);
  assertEquals(entries,f.repo.entries.size());
 }

 @Test public void mandatoryBuyoutCannotBePaidThroughOrdinaryInstallmentRouteOrReturned() throws Exception {
  Fixture f=new Fixture();f.loan("MANDATORY","25");
  TradeObligation obligation=new TradeObligation();obligation.id="obligation";obligation.scenarioId="scene";
  obligation.clubId="buyer";obligation.type="MANDATORY_BUYOUT";obligation.status="PENDING";
  obligation.amount=money("25");obligation.transferId="transfer";obligation.clauseId="clause";
  f.repo.obligations.put(obligation.id,obligation);f.repo.accounts.get("buyer").reservedObligations=money("25");
  expect("INVALID_INPUT",new Action(){public void run(){f.transfers.handle(f.command("/scenarios/scene/obligations/obligation/settle","buyer","wrong-route"),f.actor);}});
  expect("TRANSFER_STATE_CONFLICT",new Action(){public void run(){f.transfers.handle(f.command("/scenarios/scene/loans/loan/return","buyer","return"),f.actor);}});
  assertEquals("buyer",f.repo.registration("player").playingClub);
  assertEquals(money("100"),f.repo.accounts.get("buyer").cashBalance);
 }

 @Test public void voluntaryLoanReturnRestoresAvailabilityAndEndsBorrowerSalaryCommitment() throws Exception {
  Fixture f=new Fixture();f.loan("OPTIONAL","25");
  f.transfers.handle(f.command("/scenarios/scene/loans/loan/return","buyer","return-optional"),f.actor);
  Registration registration=f.repo.registration("player");
  assertEquals("seller",registration.owningClub);assertEquals("seller",registration.playingClub);
  assertNull(registration.activeLoanId);assertEquals("RETURNED",f.repo.loan.status);
  assertEquals(Collections.singletonList("player|buyer|seller"),f.interrupted);
  assertEquals("LAPSED",f.repo.clauses.get("clause").status);
  PlayerContract contract=f.repo.contract("player");
  assertFalse("Returned player must not retain an active borrower wage commitment",
    contract!=null&&"buyer".equals(contract.clubId)&&"ACTIVE".equals(contract.status));
  assertTrue(f.repo.entries.isEmpty());
 }

 @Test public void systemClockCannotBeManuallyAdvancedAndDoesNotAutomaticallyPayOrReturnLoans() throws Exception {
  Fixture f=new Fixture();f.loan("OPTIONAL","25");f.pendingInstallment("buyer","10");
  ApiRequest request=f.command("/scenarios/scene/clock","buyer","clock");
  request.body=request.body.substring(0,request.body.length()-1)+",\"newTime\":\"2030-01-01T00:00:00Z\"}";
  expect("INVALID_INPUT",new Action(){public void run(){f.transfers.handle(request,f.actor);}});
  assertEquals("ACTIVE",f.repo.loan.status);assertEquals("loan",f.repo.registration("player").activeLoanId);
  assertEquals("PENDING",f.repo.obligations.get("obligation").status);
  assertEquals(money("100"),f.repo.accounts.get("buyer").cashBalance);
 }

 @Test public void mandatoryBuyoutAndInitialLoanCostsMustFitTogether() throws Exception {
  Fixture f=new Fixture();f.readyOffer("LOAN","80");
  OfferTerms terms=f.repo.terms.get("offer");
  terms.clausesJson="[{\"type\":\"BUYOUT\",\"amount\":\"80\",\"buyoutType\":\"MANDATORY\"}]";
  expect("INSUFFICIENT_BUDGET",new Action(){public void run(){f.transfers.handle(f.command("/offers/offer/settle","buyer","too-expensive"),f.actor);}});
 }

 @Test public void clubNegotiationPersistsImmutableRevisionAndReplaysOnce() throws Exception {
  Fixture f=new Fixture();f.readyOffer("PERMANENT","3300000");
  f.repo.club("seller").personality="PRAGMATIC";f.repo.offer("offer").status="DRAFT";
  f.repo.registration("player").reservedOfferId=null;
  ApiRequest request=f.command("/offers/offer/negotiate","buyer","negotiation");
  ApiResponse first=f.transfers.handle(request,f.actor);
  assertEquals("ACCEPTED",f.repo.offer("offer").status);
  assertEquals(1,f.repo.revisions.size());OfferRevision revision=f.repo.revisions.get(0);
  assertEquals("CLUB",revision.stage);assertEquals(1,revision.roundNumber);
  assertEquals(money("3300000"),revision.effectiveValue);
  assertEquals(money("3300000"),revision.targetValue);
  String original=revision.payloadJson;f.repo.terms("offer").upfrontAmount=money("1");
  assertEquals(original,revision.payloadJson);
  assertEquals(first.json,f.transfers.handle(request,f.actor).json);
  assertEquals(1,f.repo.revisions.size());
 }

 @Test public void requestedBuybackHonorsFixedPriceButStillRequiresPersonalContractAndSettlement() throws Exception {
  final Fixture f=new Fixture();f.readyOffer("PERMANENT","1");
  f.repo.offer("offer").status="DRAFT";f.repo.registration("player").reservedOfferId=null;
  Transfer earlier=new Transfer();earlier.id="prior-sale";earlier.scenarioId="scene";earlier.playerId="player";
  earlier.type="PERMANENT";earlier.fromClub="buyer";earlier.toClub="seller";earlier.fee=money("5");f.repo.transfers.put(earlier.id,earlier);
  TradeClause right=new TradeClause();right.id="buyback";right.scenarioId="scene";right.transferId=earlier.id;
  right.type="BUYBACK";right.status="EXERCISE_REQUESTED";right.amount=money("1");right.beneficiaryClub="buyer";right.debtorClub="seller";f.repo.clauses.put(right.id,right);
  f.transfers.handle(f.command("/offers/offer/negotiate","buyer","honor-right"),f.actor);
  assertEquals("ACCEPTED",f.repo.offer("offer").status);assertEquals(money("1"),f.repo.terms("offer").aiTargetAmount);
  assertEquals("seller",f.repo.registration("player").owningClub);assertEquals(money("100"),f.repo.finance("buyer",true).cashBalance);
  expect("TRANSFER_STATE_CONFLICT",new Action(){public void run(){f.transfers.handle(f.command("/offers/offer/settle","buyer","too-early"),f.actor);}});
  ApiRequest contract=f.command("/offers/offer/contract","buyer","right-contract");
  contract.body="{\"actingClub\":\"buyer\",\"expectedVersion\":0,\"idempotencyKey\":\"right-contract\",\"annualSalary\":\"1000000.00\",\"contractYears\":3,\"squadRole\":\"CORE\",\"signingFee\":\"0\",\"agentFee\":\"0\"}";
  f.transfers.handle(contract,f.actor);assertEquals("READY_TO_SETTLE",f.repo.offer("offer").status);
  f.transfers.handle(f.command("/offers/offer/settle","buyer","settle-right"),f.actor);
  assertEquals("EXERCISED",right.status);assertEquals("buyer",f.repo.registration("player").owningClub);
  assertEquals(money("99"),f.repo.finance("buyer",true).cashBalance);
 }

 @Test public void inactiveOrLoanBuybackCannotSkipOrdinaryNegotiation() throws Exception {
  Fixture f=new Fixture();f.readyOffer("PERMANENT","1");
  Transfer earlier=new Transfer();earlier.id="prior-sale";earlier.playerId="player";f.repo.transfers.put(earlier.id,earlier);
  TradeClause right=new TradeClause();right.id="right";right.transferId=earlier.id;right.type="BUYBACK";
  right.status="ACTIVE";right.amount=money("1");right.beneficiaryClub="buyer";right.debtorClub="seller";f.repo.clauses.put(right.id,right);
  assertNull(f.extras.requestedBuybackAmount(f.repo.scene,f.repo.offer("offer")));
  right.status="EXERCISE_REQUESTED";f.repo.offer("offer").type="LOAN";
  assertNull(f.extras.requestedBuybackAmount(f.repo.scene,f.repo.offer("offer")));
 }

 @Test public void successfulPerformanceCommandReplaysEvenAfterThePlayerLeaves() throws Exception {
  Fixture f=new Fixture();f.repo.registration("player").playingClub="buyer";
  ApiRequest request=f.command("/scenarios/scene/extras/events/simulate","buyer","performance");
  request.body=request.body.substring(0,request.body.length()-1)+",\"playerId\":\"player\"}";
  ApiResponse first=f.extras.handle(request,f.actor);int events=f.repo.events.size();
  f.repo.registration("player").playingClub="seller";
  assertEquals(first.json,f.extras.handle(request,f.actor).json);
  assertEquals(events,f.repo.events.size());assertTrue(f.repo.entries.isEmpty());
 }

 @Test public void zeroCashExchangeUsesTheExchangePlayerValueDuringNegotiation() throws Exception {
  Fixture f=new Fixture();f.readyOffer("PERMANENT","0");
  f.repo.offer("offer").status="DRAFT";f.repo.registration("player").reservedOfferId=null;
  SimulationPlayer exchanged=new SimulationPlayer();exchanged.id="asset";exchanged.scenarioId="scene";
  exchanged.displayName="Exchange player";f.repo.players.put(exchanged.id,exchanged);
  Registration registration=new Registration();registration.playerId=exchanged.id;registration.scenarioId="scene";
  registration.owningClub="buyer";registration.playingClub="buyer";f.repo.registrations.put(exchanged.id,registration);
  OfferTerms terms=f.repo.terms("offer");terms.exchangePlayerIdsJson="[\"asset\"]";
  terms.exchangeAssetsJson="[{\"playerId\":\"asset\",\"annualSalary\":\"1000000\",\"contractYears\":3,\"squadRole\":\"CORE\"}]";
  f.transfers.handle(f.command("/offers/offer/negotiate","buyer","pure-swap"),f.actor);
  assertEquals(1,f.repo.revisions.size());assertTrue(f.repo.revisions.get(0).effectiveValue.signum()>0);
 }

 @Test public void legacySubmitCannotTurnUnknownContractIntoFreeAgent() throws Exception {
  Fixture f=new Fixture();f.readyOffer("PERMANENT","0");
  f.repo.offer("offer").status="DRAFT";f.repo.registration("player").reservedOfferId=null;
  expect("INVALID_INPUT",new Action(){public void run(){f.transfers.handle(f.command("/offers/offer/submit","buyer","zero-submit"),f.actor);}});
  assertEquals("seller",f.repo.registration("player").owningClub);
 }

 @Test public void legacyReadyOfferCannotSettleUnknownContractForZeroFee() throws Exception {
  Fixture f=new Fixture();f.readyOffer("PERMANENT","0");
  expect("INVALID_INPUT",new Action(){public void run(){f.transfers.handle(f.command("/offers/offer/settle","buyer","zero-settle"),f.actor);}});
  assertEquals("seller",f.repo.registration("player").owningClub);
 }

 @Test public void deletingDraftRemovesItsExtendedTermsUsingTheActualRepository() throws Exception {
  SimulationRepository repository=new SimulationRepository();final TransferOffer offer=new TransferOffer();offer.id="draft";
  final OfferTerms terms=new OfferTerms();terms.offerId=offer.id;final List<Object> removed=new ArrayList<Object>();
  EntityManager em=(EntityManager)Proxy.newProxyInstance(EntityManager.class.getClassLoader(),new Class<?>[]{EntityManager.class},
    (proxy,method,args)->{
     if("find".equals(method.getName())&&args[0]==OfferTerms.class&&offer.id.equals(args[1]))return terms;
     if("remove".equals(method.getName())){removed.add(args[0]);return null;}
     throw new UnsupportedOperationException("Unexpected EntityManager call: "+method.getName());
    });
  inject(repository,"em",em);repository.delete(offer);
  assertTrue("Draft terms must not be orphaned",removed.contains(terms));assertTrue(removed.contains(offer));
 }

 @Test public void loanBuyoutTriggersEarlierSellOnButDoesNotPayItAutomatically() throws Exception {
  Fixture f=new Fixture();f.loan("OPTIONAL","25");
  SimulationClub original=new SimulationClub();original.id="original";original.scenarioId="scene";
  original.name="Original club";f.repo.clubs.put(original.id,original);
  FinanceAccount originalFinance=new FinanceAccount();originalFinance.clubId=original.id;originalFinance.scenarioId="scene";
  originalFinance.cashBalance=money("100");originalFinance.initialBalance=money("100");
  originalFinance.reservedObligations=money("0");f.repo.accounts.put(original.id,originalFinance);
  Transfer earlier=new Transfer();earlier.id="previous-transfer";earlier.scenarioId="scene";
  earlier.playerId="player";earlier.fromClub="original";earlier.toClub="seller";
  earlier.type="PERMANENT";earlier.fee=money("40");f.repo.transfers.put(earlier.id,earlier);
  TradeClause sellOn=new TradeClause();sellOn.id="sell-on";sellOn.scenarioId="scene";
  sellOn.transferId=earlier.id;sellOn.type="SELL_ON";sellOn.status="ACTIVE";
  sellOn.debtorClub="seller";sellOn.beneficiaryClub="original";sellOn.percentage=money("20");
  f.repo.clauses.put(sellOn.id,sellOn);
  f.extras.handle(f.command("/scenarios/scene/extras/loans/loan/buyout","buyer","buyout-with-sell-on"),f.actor);
  assertEquals("TRIGGERED_PENDING_SETTLEMENT",sellOn.status);assertEquals(money("5"),sellOn.amount);
  assertEquals(money("5"),f.repo.accounts.get("seller").reservedObligations);
  assertEquals(money("100"),f.repo.accounts.get("original").cashBalance);
 }

 @Test public void threeDifferentBonusesAccumulateIndependentlyAndPayExactPence() throws Exception {
  Fixture f=new Fixture();f.readyOffer("PERMANENT","10");
  f.repo.terms("offer").clausesJson="[{\"type\":\"BONUS\",\"conditionType\":\"GOALS\",\"threshold\":\"3\",\"amount\":\"0.01\"},{\"type\":\"BONUS\",\"conditionType\":\"ASSISTS\",\"threshold\":\"3\",\"amount\":\"12.34\"},{\"type\":\"BONUS\",\"conditionType\":\"HONOUR\",\"threshold\":\"1\",\"amount\":\"30\"}]";
  f.transfers.handle(f.command("/offers/offer/settle","buyer","bonus-deal"),f.actor);
  for(int i=0;i<2;i++)performance(f,"count-"+i,1);
  assertTrue(f.repo.obligations.isEmpty());assertEquals(money("90"),f.repo.finance("buyer",true).cashBalance);
  performance(f,"count-2",1);assertEquals(2,f.repo.obligations.size());assertEquals(money("12.35"),f.repo.finance("buyer",true).reservedObligations);
  long seed=0;for(;seed<1000;seed++){Random r=new Random(seed);r.nextInt(4);r.nextInt(3);r.nextInt(3);if(r.nextInt(20)==0)break;}
  performance(f,"honour",seed);assertEquals(3,f.repo.obligations.size());assertEquals(money("42.35"),f.repo.finance("buyer",true).reservedObligations);
  for(TradeClause clause:new ArrayList<TradeClause>(f.repo.clauses.values())){
   ApiRequest pay=f.command("/scenarios/scene/extras/clauses/"+clause.id+"/settle","buyer","pay-"+clause.id);ApiResponse first=f.extras.handle(pay,f.actor);assertEquals(first.json,f.extras.handle(pay,f.actor).json);
  }
  performance(f,"after-payment",seed);assertEquals(3,f.repo.obligations.size());
  assertEquals(money("47.65"),f.repo.finance("buyer",true).cashBalance);assertEquals(money("0"),f.repo.finance("buyer",true).reservedObligations);
  assertEquals(money("200"),f.repo.finance("buyer",true).cashBalance.add(f.repo.finance("seller",true).cashBalance));
 }
 @Test public void bonusIgnoresPerformanceBeforeTheSignedDeal() throws Exception {
  Fixture f=new Fixture();f.repo.registration("player").playingClub="buyer";performance(f,"old",1);
  f.repo.events.get(0).recordedAt=1;f.repo.registration("player").playingClub="seller";f.readyOffer("PERMANENT","10");
  f.repo.terms("offer").clausesJson="[{\"type\":\"BONUS\",\"conditionType\":\"GOALS\",\"threshold\":\"2\",\"amount\":\"1\"}]";
  f.transfers.handle(f.command("/offers/offer/settle","buyer","deal"),f.actor);performance(f,"new",1);assertTrue(f.repo.obligations.isEmpty());
  performance(f,"new2",1);assertEquals(1,f.repo.obligations.size());
 }
 @Test public void fourInstallmentsAndMandatoryBuyoutSettleInEitherOrder() throws Exception {
  for(boolean buyoutFirst:new boolean[]{false,true}){
   Fixture f=new Fixture();f.readyOffer("LOAN","40");OfferTerms terms=f.repo.terms("offer");terms.upfrontAmount=money("0");terms.installmentsJson="[{\"amount\":\"10\"},{\"amount\":\"10\"},{\"amount\":\"10\"},{\"amount\":\"10\"}]";
   terms.borrowerSalarySharePercent=money("100");terms.clausesJson="[{\"type\":\"BUYOUT\",\"buyoutType\":\"MANDATORY\",\"amount\":\"25\"}]";
   f.transfers.handle(f.command("/offers/offer/settle","buyer","deal"),f.actor);assertEquals(money("65"),f.repo.finance("buyer",true).reservedObligations);assertEquals(5,f.repo.obligations.size());
   String buyoutPath="/scenarios/scene/extras/loans/"+f.repo.loan.id+"/buyout";
   if(buyoutFirst)f.extras.handle(f.command(buyoutPath,"buyer","buyout"),f.actor);
   for(TradeObligation obligation:new ArrayList<TradeObligation>(f.repo.obligations.values()))if("INSTALLMENT".equals(obligation.type))f.transfers.handle(f.command("/scenarios/scene/obligations/"+obligation.id+"/settle","buyer","pay-"+obligation.id),f.actor);
   if(!buyoutFirst)f.extras.handle(f.command(buyoutPath,"buyer","buyout"),f.actor);
   assertEquals(money("35"),f.repo.finance("buyer",true).cashBalance);assertEquals(money("0"),f.repo.finance("buyer",true).reservedObligations);assertEquals("buyer",f.repo.registration("player").owningClub);
  }
 }
 @Test public void optionalReturnLapsesBuyoutButKeepsUnpaidLoanFeeInstallments() throws Exception {
  Fixture f=new Fixture();f.readyOffer("LOAN","20");OfferTerms terms=f.repo.terms("offer");terms.upfrontAmount=money("0");terms.installmentsJson="[{\"amount\":\"20\"}]";terms.borrowerSalarySharePercent=money("0");terms.clausesJson="[{\"type\":\"BUYOUT\",\"buyoutType\":\"OPTIONAL\",\"amount\":\"25\"}]";
  f.transfers.handle(f.command("/offers/offer/settle","buyer","loan"),f.actor);f.transfers.handle(f.command("/scenarios/scene/loans/"+f.repo.loan.id+"/return","buyer","return"),f.actor);
  assertEquals(money("20"),f.repo.finance("buyer",true).reservedObligations);assertEquals("LAPSED",f.repo.clauses.values().iterator().next().status);
  TradeObligation installment=f.repo.obligations.values().iterator().next();f.transfers.handle(f.command("/scenarios/scene/obligations/"+installment.id+"/settle","buyer","pay"),f.actor);assertEquals(money("80"),f.repo.finance("buyer",true).cashBalance);assertEquals(money("0"),f.repo.finance("buyer",true).reservedObligations);
 }
 @Test public void futureInstallmentsAndMandatoryBuyoutCannotExceedBudgetByOnePenny() throws Exception {
  Fixture f=new Fixture();f.readyOffer("LOAN","40");OfferTerms t=f.repo.terms("offer");t.upfrontAmount=money("0");t.installmentsJson="[{\"amount\":\"40\"}]";t.clausesJson="[{\"type\":\"BUYOUT\",\"buyoutType\":\"MANDATORY\",\"amount\":\"60.01\"}]";
  expect("INSUFFICIENT_BUDGET",()->f.transfers.handle(f.command("/offers/offer/settle","buyer","over"),f.actor));assertTrue(f.repo.transfers.isEmpty());assertEquals(money("100"),f.repo.finance("buyer",true).cashBalance);
 }
 @Test public void fractionalContractYearsCannotBeSilentlyTruncated() throws Exception {
  Fixture f=new Fixture();f.readyOffer("PERMANENT","10");f.repo.offer("offer").status="ACCEPTED";
  ApiRequest r=f.command("/offers/offer/contract","buyer","fractional");r.body="{\"actingClub\":\"buyer\",\"expectedVersion\":0,\"idempotencyKey\":\"fractional\",\"annualSalary\":\"1000000\",\"contractYears\":2.5,\"squadRole\":\"CORE\",\"signingFee\":\"0\",\"agentFee\":\"0\"}";
  expect("INVALID_INPUT",()->f.transfers.handle(r,f.actor));
 }
 private static ApiResponse performance(Fixture f,String key,long seed){ApiRequest r=f.command("/scenarios/scene/extras/events/simulate","buyer",key);r.body=r.body.substring(0,r.body.length()-1)+",\"playerId\":\"player\",\"seed\":"+seed+"}";return f.extras.handle(r,f.actor);}
 private interface Action {void run();}
 private static void expect(String code,Action action){
  try{action.run();fail("Expected "+code);}catch(DomainException exception){assertEquals(code,exception.code);}
 }
 private static void inject(Object target,String name,Object value) throws Exception {
  Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);field.set(target,value);
 }

 private static final class Fixture {
  final Actor actor=new Actor("user","manager","USER",false);
  final MemoryRepository repo=new MemoryRepository();final Access access=new Access(repo);
  final Roster roster=new Roster();final TransferServiceBean transfers=new TransferServiceBean();
  final TradeExtrasServiceBean extras=new TradeExtrasServiceBean();
  final List<String> interrupted=new ArrayList<String>();
  final TrainingRepository training=new TrainingRepository(){@Override public void interruptForDeparture(String scenario,String player,String oldClub,String newClub,long now){if(oldClub!=null&&!oldClub.equals(newClub))interrupted.add(player+"|"+oldClub+"|"+newClub);}};
  Fixture() throws Exception {
   repo.scene.id="scene";repo.scene.ownerId="user";repo.scene.workspaceId="workspace";repo.scene.simulationClock=1000L;cloud.football.service.support.SystemTime.capture(repo.scene,java.time.Clock.fixed(java.time.Instant.ofEpochMilli(repo.scene.simulationClock),java.time.ZoneOffset.UTC));
   for(String clubId:Arrays.asList("buyer","seller")){
    SimulationClub club=new SimulationClub();club.id=clubId;club.scenarioId="scene";club.name=clubId;club.leagueId="league";
    repo.clubs.put(clubId,club);access.allowed.add(clubId);
    FinanceAccount account=new FinanceAccount();account.clubId=clubId;account.scenarioId="scene";
    account.cashBalance=money("100");account.initialBalance=money("100");account.reservedObligations=money("0");repo.accounts.put(clubId,account);
   }
   SimulationPlayer player=new SimulationPlayer();player.id="player";player.scenarioId="scene";player.displayName="Player";repo.players.put(player.id,player);
   Registration registration=new Registration();registration.playerId="player";registration.scenarioId="scene";
   registration.owningClub="seller";registration.playingClub="seller";repo.registrations.put("player",registration);
   inject(transfers,"repo",repo);inject(transfers,"access",access);inject(transfers,"roster",roster);inject(transfers,"extras",extras);
   inject(transfers,"training",training);
   inject(extras,"repo",repo);inject(extras,"access",access);inject(extras,"roster",roster);
   inject(extras,"training",training);
  }
  ApiRequest command(String path,String club,String key){
   ApiRequest request=new ApiRequest();request.method="POST";request.path=path;request.requestId="request-"+key;
   request.body="{\"actingClub\":\""+club+"\",\"expectedVersion\":0,\"idempotencyKey\":\""+key+"\"}";return request;
  }
  void pendingInstallment(String payer,String amount){
   if(!repo.transfers.containsKey("transfer")){
    Transfer transfer=new Transfer();transfer.id="transfer";transfer.scenarioId="scene";transfer.offerId="offer";
    transfer.playerId="player";transfer.fromClub="seller";transfer.toClub="buyer";transfer.type="PERMANENT";transfer.fee=money(amount);repo.transfers.put(transfer.id,transfer);
   }
   TradeObligation item=new TradeObligation();item.id="obligation";item.scenarioId="scene";item.clubId=payer;
   item.transferId="transfer";item.type="INSTALLMENT";item.status="PENDING";item.amount=money(amount);
   repo.obligations.put(item.id,item);repo.accounts.get(payer).reservedObligations=item.amount;
  }
  void readyOffer(String type,String fee){
   TransferOffer offer=new TransferOffer();offer.id="offer";offer.scenarioId="scene";offer.playerId="player";
   offer.fromClub="seller";offer.toClub="buyer";offer.type=type;offer.fee=money(fee);offer.status="READY_TO_SETTLE";
   offer.expiresAt=100000L;if("LOAN".equals(type))offer.loanEndAt=200000L;repo.offers.put(offer.id,offer);
   repo.registration("player").reservedOfferId=offer.id;
   OfferTerms terms=new OfferTerms();terms.offerId=offer.id;terms.scenarioId="scene";terms.cashPayerClub="buyer";
   terms.upfrontAmount=offer.fee;terms.installmentsJson="[]";terms.exchangePlayerIdsJson="[]";
   terms.exchangeAssetsJson="[]";terms.clausesJson="[]";terms.annualSalary=money("1000000");
   terms.contractYears=3;terms.squadRole="CORE";terms.signingFee=money("0");terms.agentFee=money("0");repo.terms.put(offer.id,terms);
  }
  void loan(String buyoutType,String amount){
   pendingInstallment("buyer","0");repo.obligations.clear();
   repo.transfers.get("transfer").type="LOAN";
   LoanAgreement loan=new LoanAgreement();loan.id="loan";loan.scenarioId="scene";loan.transferId="transfer";
   loan.playerId="player";loan.ownerClub="seller";loan.borrowerClub="buyer";loan.status="ACTIVE";
   loan.startsAt=1000;loan.endsAt=2000;loan.buyoutType=buyoutType;loan.buyoutAmount=money(amount);repo.loan=loan;
   Registration registration=repo.registration("player");registration.playingClub="buyer";registration.activeLoanId=loan.id;
   TradeClause clause=new TradeClause();clause.id="clause";clause.scenarioId="scene";clause.transferId="transfer";
   clause.type="BUYOUT";clause.status="MANDATORY".equals(buyoutType)?"TRIGGERED_PENDING_SETTLEMENT":"ACTIVE";
   clause.debtorClub="buyer";clause.beneficiaryClub="seller";clause.amount=money(amount);repo.clauses.put(clause.id,clause);
   PlayerContract contract=new PlayerContract();contract.playerId="player";contract.scenarioId="scene";contract.clubId="buyer";
   contract.status="ACTIVE";contract.annualSalary=money("1000000");repo.contracts.put(contract.playerId,contract);
  }
 }

 private static final class Access extends SimulationAccess {
  final MemoryRepository repo;final Set<String> allowed=new HashSet<String>();Access(MemoryRepository repo){this.repo=repo;}
  @Override public Scenario scenario(String id,Actor actor,boolean lock){if(!repo.scene.id.equals(id))throw new DomainException("NOT_FOUND","scene");return repo.scene;}
  @Override public void manager(Scenario s,String club,Actor actor){if(!allowed.contains(club))throw new DomainException("FORBIDDEN","manager");}
  @Override public boolean manages(String club,Actor actor){return allowed.contains(club);}
  @Override public SimulationClub club(Scenario s,String id){return repo.club(id);}
  @Override public SimulationPlayer player(Scenario s,String id){return repo.player(id);}
 }
 private static final class Roster extends TradeRosterServiceBean {
  @Override public TradeContext requireSelected(Scenario s,Actor actor,String club){return new TradeContext();}
  @Override public void synchronizeOnSettlement(Scenario s,TransferOffer offer,Actor actor){}
 }
 private static final class MemoryRepository extends SimulationRepository {
  final Scenario scene=new Scenario();final Map<String,SimulationClub> clubs=new LinkedHashMap<String,SimulationClub>();
  final Map<String,SimulationPlayer> players=new LinkedHashMap<String,SimulationPlayer>();
  final Map<String,Registration> registrations=new HashMap<String,Registration>();
  final Map<String,FinanceAccount> accounts=new HashMap<String,FinanceAccount>();
  final Map<String,Transfer> transfers=new LinkedHashMap<String,Transfer>();
  final Map<String,TransferOffer> offers=new LinkedHashMap<String,TransferOffer>();
  final Map<String,OfferTerms> terms=new HashMap<String,OfferTerms>();
  final Map<String,TradeObligation> obligations=new LinkedHashMap<String,TradeObligation>();
  final Map<String,TradeClause> clauses=new LinkedHashMap<String,TradeClause>();
  final Map<String,PlayerContract> contracts=new HashMap<String,PlayerContract>();
  final Map<String,SimulationPlayerProfile> profiles=new HashMap<String,SimulationPlayerProfile>();
  final Map<String,CommandReceipt> receipts=new HashMap<String,CommandReceipt>();
  final List<FinanceEntry> entries=new ArrayList<FinanceEntry>();final List<TransferEvent> events=new ArrayList<TransferEvent>();
  final List<OfferRevision> revisions=new ArrayList<OfferRevision>();
  LoanAgreement loan;
  @Override public SimulationClub club(String id){return clubs.get(id);}
  @Override public SimulationPlayer player(String id){return players.get(id);}
  @Override public Registration registration(String id){return registrations.get(id);}
  @Override public TransferOffer offer(String id){return offers.get(id);}
  @Override public TransferOffer lockedOffer(String id){return offer(id);}
  @Override public FinanceAccount finance(String club,boolean lock){return accounts.get(club);}
  @Override public OfferTerms terms(String id){return terms.get(id);}
  @Override public PlayerContract contract(String id){return contracts.get(id);}
  @Override public List<FinanceEntry> financeEntries(String scene,String club){List<FinanceEntry> out=new ArrayList<FinanceEntry>();for(FinanceEntry entry:entries)if(club.equals(entry.clubId))out.add(entry);return out;}
  @Override public BigDecimal annualSalaryCommitment(String scene,String club){BigDecimal total=money("0");for(PlayerContract contract:contracts.values())if(club.equals(contract.clubId)&&"ACTIVE".equals(contract.status))total=total.add(contract.salaryCommitment==null?contract.annualSalary:contract.salaryCommitment);return total;}
  @Override public SimulationPlayerProfile profile(String id){return profiles.get(id);}
  @Override public CommandReceipt receipt(String id){return receipts.get(id);}
  @Override public TradeObligation obligation(String id,boolean lock){return obligations.get(id);}
  @Override public List<TradeObligation> obligations(String scene,String club){List<TradeObligation> found=new ArrayList<TradeObligation>();for(TradeObligation item:obligations.values())if(club.equals(item.clubId))found.add(item);return found;}
  @Override public List<Transfer> transfers(String scene){return new ArrayList<Transfer>(transfers.values());}
  @Override public List<TransferOffer> offers(String scene){return new ArrayList<TransferOffer>(offers.values());}
  @Override public List<SimulationClub> clubs(String scene){return new ArrayList<SimulationClub>(clubs.values());}
  @Override public List<TradeClause> clauses(String transfer){List<TradeClause> found=new ArrayList<TradeClause>();for(TradeClause item:clauses.values())if(transfer.equals(item.transferId))found.add(item);return found;}
  @Override public List<LoanAgreement> loans(String scene){return loan!=null&&"ACTIVE".equals(loan.status)?Collections.singletonList(loan):Collections.<LoanAgreement>emptyList();}
  @Override public List<OfferRevision> revisions(String offer){return revisions;}
  @Override public List<TransferEvent> events(String scene){return events;}
  @Override public List<TransferEvent> offerEvents(String offer){List<TransferEvent> found=new ArrayList<TransferEvent>();for(TransferEvent event:events)if(offer.equals(event.offerId))found.add(event);return found;}
  @Override public void closeHistory(String scene,String player,long time){}
  @Override public void save(CommandReceipt value){receipts.put(value.id,value);}
  @Override public void save(TradeObligation value){obligations.put(value.id,value);}
  @Override public void save(TradeClause value){clauses.put(value.id,value);}
  @Override public void save(Transfer value){transfers.put(value.id,value);}
  @Override public void save(PlayerContract value){assertNotNull(value.clubId);assertNotNull(value.annualSalary);assertNotNull(value.signingFee);assertNotNull(value.agentFee);assertNotNull(value.status);assertNotNull(value.source);assertNotNull(value.squadRole);contracts.put(value.playerId,value);}
  @Override public void save(SimulationPlayerProfile value){profiles.put(value.playerId,value);}
  @Override public void save(LoanAgreement value){loan=value;}
  @Override public void save(FinanceEntry value){entries.add(value);}
  @Override public void save(TransferEvent value){events.add(value);}
  @Override public void save(OfferRevision value){revisions.add(value);}
  @Override public void save(MembershipHistory value){}
  @Override public void flush(){}
 }
 @Test public void dialogueManagedOfferCannotBypassItsControllerThroughLegacyCommands()throws Exception{
  for(String action:new String[]{"negotiate","contract","settle","accept","cancel"}){Fixture f=new Fixture();f.readyOffer("PERMANENT","10");f.repo.terms("offer").engineConfigJson="{\"ruleVersion\":\"BUY_NEGOTIATION_V1\"}";try{f.transfers.handle(f.command("/offers/offer/"+action,"buyer","direct-"+action),f.actor);fail("legacy endpoint must not bypass negotiation controller");}catch(cloud.football.domain.DomainException e){assertEquals("FORBIDDEN",e.code);}assertEquals(0,f.repo.transfers.size());}
 }
}
