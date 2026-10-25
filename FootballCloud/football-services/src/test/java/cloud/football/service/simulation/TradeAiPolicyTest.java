package cloud.football.service.simulation;

import cloud.football.domain.DomainException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class TradeAiPolicyTest {
 @Test public void advertisedRoleSalaryFactorsMatchActualContractAcceptance(){java.util.Map<?,?> factors=(java.util.Map<?,?>)TradeAiPolicy.defaults().get("contractRoleSalaryFactors");for(String role:new String[]{"CORE","STARTER","ROTATION","BENCH"}){BigDecimal valuation=new BigDecimal("650000"),salary=valuation.multiply(TradeAiPolicy.SALARY_RATE).multiply((BigDecimal)factors.get(role));assertEquals("ACCEPTED",TradeMath.playerDecision(salary,valuation,role,1));assertNotEquals("ACCEPTED",TradeMath.playerDecision(salary.subtract(new BigDecimal("0.01")),valuation,role,1));}}
 private static BigDecimal n(String value){return new BigDecimal(value);}

 @Test public void missingInputsProduceExplicitNeutralSimulationScores(){
  TradeAiPolicy.Score selling=TradeAiPolicy.sellingWillingness(null,null,null,null);
  TradeAiPolicy.Score interest=TradeAiPolicy.playerInterest(null,null,null,null);
  for(TradeAiPolicy.Score score:Arrays.asList(selling,interest)){
   assertEquals(50,score.score);assertEquals("NEUTRAL",score.label);assertEquals("中等",score.labelZh);
   assertTrue(score.missingDefault);assertEquals("SIMULATED",score.source);
   assertEquals(TradeAiPolicy.RULE_VERSION,score.ruleVersion);assertFalse(score.explanation.isEmpty());
  }
  assertEquals(50,TradeAiPolicy.playerInterest(n("100000"),BigDecimal.ZERO,"CORE",5).score);
  assertEquals(50,TradeAiPolicy.sellingWillingness(null,n("100"),null,"HARDLINE").score);
 }

 @Test public void increasingValidOfferOrSalaryCannotLowerScore(){
  int previous=-1;
  for(int offer=0;offer<=250;offer++){
   TradeAiPolicy.Score score=TradeAiPolicy.sellingWillingness(n("100"),n("110"),BigDecimal.valueOf(offer),"PRAGMATIC");
   assertTrue(score.score>=previous);assertFalse(score.missingDefault);previous=score.score;
  }
  previous=-1;
  for(int salary=0;salary<=30;salary++){
   TradeAiPolicy.Score score=TradeAiPolicy.playerInterest(BigDecimal.valueOf(salary),n("100"),"STARTER",3);
   assertTrue(score.score>=previous);assertFalse(score.missingDefault);previous=score.score;
  }
 }

 @Test public void profileAdjustmentsAreDeterministicAndUnknownProfileIsNeutral(){
  TradeAiPolicy.Score ordinary=TradeAiPolicy.sellingWillingness(n("100"),n("100"),n("100"),"PRAGMATIC");
  TradeAiPolicy.Score unknown=TradeAiPolicy.sellingWillingness(n("100"),n("100"),n("100"),"UNRECOGNIZED");
  TradeAiPolicy.Score hardline=TradeAiPolicy.sellingWillingness(n("100"),n("100"),n("100"),"HARDLINE");
  TradeAiPolicy.Score financial=TradeAiPolicy.sellingWillingness(n("100"),n("100"),n("100"),"FINANCE_DRIVEN");
  assertEquals(ordinary.score,unknown.score);assertTrue(hardline.score<ordinary.score);assertTrue(financial.score>ordinary.score);
  assertEquals(ordinary.score,TradeAiPolicy.sellingWillingness(n("100"),n("100"),n("100"),"PRAGMATIC").score);
 }

 @Test public void scoresAreClampedAndNegativeNetExchangeValueIsAllowed(){
  assertEquals(0,TradeAiPolicy.sellingWillingness(n("1"),n("1"),n("-100"),null).score);
  assertEquals(100,TradeAiPolicy.sellingWillingness(n("1"),n("1"),n("1000000000000"),null).score);
  assertEquals(100,TradeAiPolicy.playerInterest(n("1000000000000"),n("1"),"BENCH",5).score);
  for(String role:Arrays.asList("CORE","STARTER","ROTATION","BENCH","UNKNOWN"))
   for(int years=1;years<=5;years++){
    TradeAiPolicy.Score score=TradeAiPolicy.playerInterest(n("0"),n("1"),role,years);
    assertTrue(score.score>=0&&score.score<=100);
   }
 }

 @Test public void roleFactorsMatchContractPolicyWithoutInventingUnknownPreference(){
  TradeAiPolicy.Score core=TradeAiPolicy.playerInterest(n("8"),n("100"),"CORE",3);
  TradeAiPolicy.Score starter=TradeAiPolicy.playerInterest(n("8"),n("100"),"STARTER",3);
  TradeAiPolicy.Score bench=TradeAiPolicy.playerInterest(n("8"),n("100"),"BENCH",3);
  assertTrue(core.score>starter.score);assertTrue(starter.score>bench.score);
  assertEquals(starter.score,TradeAiPolicy.playerInterest(n("8"),n("100"),null,null).score);
  assertEquals(n("8.00"),starter.factors.get("expectedAnnualSalary"));
 }

 @Test public void invalidFinancialInputsAndContractYearsFailExplicitly(){
  invalid(new Runnable(){public void run(){TradeAiPolicy.sellingWillingness(n("-1"),null,null,null);}});
  invalid(new Runnable(){public void run(){TradeAiPolicy.sellingWillingness(null,n("-1"),null,null);}});
  invalid(new Runnable(){public void run(){TradeAiPolicy.playerInterest(n("-1"),n("100"),null,3);}});
  invalid(new Runnable(){public void run(){TradeAiPolicy.playerInterest(n("1"),n("-100"),null,3);}});
  invalid(new Runnable(){public void run(){TradeAiPolicy.playerInterest(null,null,null,0);}});
  invalid(new Runnable(){public void run(){TradeAiPolicy.playerInterest(null,null,null,6);}});
 }

 @Test public void marketEventsAreReproducibleWhitelistedBoundedAndNeverApplied(){
  Set<String> types=new HashSet<String>();
  long[] seeds={Long.MIN_VALUE,-1L,0L,1L,Long.MAX_VALUE};
  for(long seed:seeds)assertSameEvent(TradeAiPolicy.marketEvent(seed),TradeAiPolicy.marketEvent(seed));
  for(long seed=0;seed<3000;seed++){
   TradeAiPolicy.MarketEvent event=TradeAiPolicy.marketEvent(seed);types.add(event.type);
   assertTrue(Arrays.asList("COMPETING_OFFER","AGENT_SURCHARGE","WILLINGNESS_CHANGE").contains(event.type));
   assertTrue(event.priceMultiplier.compareTo(n("1.00"))>=0&&event.priceMultiplier.compareTo(n("1.12"))<=0);
   assertTrue(event.agentFeeRate.compareTo(n("0.00"))>=0&&event.agentFeeRate.compareTo(n("0.03"))<=0);
   assertTrue(event.willingnessDelta>=-12&&event.willingnessDelta<=10);
   assertEquals(seed,event.randomSeed);assertEquals("SIMULATED",event.source);
   assertEquals(TradeAiPolicy.RULE_VERSION,event.ruleVersion);assertFalse(event.applied);
   if("COMPETING_OFFER".equals(event.type)){
    assertTrue(event.priceMultiplier.compareTo(n("1.03"))>=0);assertEquals(n("0.00"),event.agentFeeRate);
    assertTrue(event.willingnessDelta<=-4);
   }else if("AGENT_SURCHARGE".equals(event.type)){
    assertEquals(n("1.00"),event.priceMultiplier);assertTrue(event.agentFeeRate.compareTo(n("0.01"))>=0);
    assertEquals(0,event.willingnessDelta);
   }else{
    assertEquals(n("1.00"),event.priceMultiplier);assertEquals(n("0.00"),event.agentFeeRate);
    assertTrue(event.willingnessDelta>=-10);
   }
  }
  assertEquals(3,types.size());
 }

 @Test public void defaultsAreVersionedReadOnlyAndDescribeExistingLimits(){
  Map<String,Object> defaults=TradeAiPolicy.defaults();
  assertEquals(TradeAiPolicy.RULE_VERSION,defaults.get("ruleVersion"));assertEquals("SIMULATED",defaults.get("source"));
  assertEquals(3,defaults.get("maxClubRounds"));assertEquals(2,defaults.get("maxContractRounds"));
  assertEquals(2,defaults.get("maxExchangePlayers"));assertEquals(4,defaults.get("maxInstallments"));
  assertEquals(n("0.05"),defaults.get("installmentDiscountRate"));assertEquals(TradeMath.DEFAULT_BUDGET,defaults.get("defaultBudget"));
  assertEquals(n("0.08"),defaults.get("expectedSalaryRate"));assertEquals("GBP",defaults.get("currency"));
  assertEquals(Boolean.FALSE,defaults.get("automaticPayments"));assertEquals(Boolean.FALSE,defaults.get("automaticOwnershipChanges"));
  try{defaults.put("maxClubRounds",100);fail("defaults are mutable");}catch(UnsupportedOperationException expected){}
  TradeAiPolicy.Score score=TradeAiPolicy.playerInterest(n("8"),n("100"),"CORE",3);
  try{score.factors.clear();fail("score explanation factors are mutable");}catch(UnsupportedOperationException expected){}
 }

 private static void assertSameEvent(TradeAiPolicy.MarketEvent first,TradeAiPolicy.MarketEvent second){
  assertEquals(first.type,second.type);assertEquals(first.priceMultiplier,second.priceMultiplier);
  assertEquals(first.agentFeeRate,second.agentFeeRate);assertEquals(first.willingnessDelta,second.willingnessDelta);
  assertEquals(first.randomSeed,second.randomSeed);
 }
 private static void invalid(Runnable operation){
  try{operation.run();fail("Expected invalid input");}catch(DomainException exception){assertEquals("INVALID_INPUT",exception.code);}
 }
}
