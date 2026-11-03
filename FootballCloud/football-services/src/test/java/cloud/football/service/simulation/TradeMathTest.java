package cloud.football.service.simulation;

import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.*;

public class TradeMathTest {
 private static BigDecimal gbp(String amount){return new BigDecimal(amount);}
 private static JsonNode json(String input)throws Exception{return Json.MAPPER.readTree(input);}

 @Test public void installmentPlanMustConserveTotalAndReserveAllFutureCash()throws Exception{
  TradeMath.Plan plan=TradeMath.plan(gbp("10000000.00"),json("{\"upfrontAmount\":\"4000000.00\",\"installments\":[{\"amount\":\"3000000.00\"},{\"amount\":\"3000000.00\"}]}"));
  assertEquals(gbp("4000000.00"),plan.upfront);assertEquals(gbp("6000000.00"),plan.future);
  TradeMath.affordable(gbp("11000000.00"),gbp("0.00"),plan.upfront,plan.future);
  try{TradeMath.affordable(gbp("9000000.00"),gbp("0.00"),plan.upfront,plan.future);fail("future commitments were ignored");}
  catch(DomainException expected){assertEquals("INSUFFICIENT_BUDGET",expected.code);}
  try{TradeMath.plan(gbp("10000000.00"),json("{\"upfrontAmount\":\"4000000.00\",\"installments\":[\"5000000.00\"]}"));fail("lost a million");}
  catch(DomainException expected){assertEquals("INVALID_INPUT",expected.code);}
 }

 @Test public void valuationAndThreeRoundDecisionAreDeterministic(){
  assertEquals(gbp("20000000.00"),TradeMath.valuation(gbp("80"),null));
  assertEquals(gbp("35000000.00"),TradeMath.valuation(gbp("82.5"),null));
  assertEquals("REJECTED",TradeMath.clubDecision(gbp("6400000.00"),gbp("10000000.00"),1));
  assertEquals("COUNTERED",TradeMath.clubDecision(gbp("8000000.00"),gbp("10000000.00"),1));
  assertEquals("ACCEPTED",TradeMath.clubDecision(gbp("9000000.00"),gbp("10000000.00"),2));
 }

 @Test public void playerContractNeedsAcceptableSalaryWithinTwoRounds(){
  assertEquals("COUNTERED",TradeMath.playerDecision(gbp("1500000.00"),gbp("20000000.00"),"BENCH",1));
  assertEquals("REJECTED",TradeMath.playerDecision(gbp("1500000.00"),gbp("20000000.00"),"BENCH",2));
  assertEquals("ACCEPTED",TradeMath.playerDecision(gbp("2100000.00"),gbp("20000000.00"),"BENCH",2));
 }
}
