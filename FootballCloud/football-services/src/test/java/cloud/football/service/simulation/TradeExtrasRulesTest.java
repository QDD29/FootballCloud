package cloud.football.service.simulation;

import cloud.football.domain.DomainException;
import org.junit.Test;
import static org.junit.Assert.*;

public class TradeExtrasRulesTest {
 @Test public void validatesSupportedClausesAndExchangeLimit() {
  assertEquals(3,TradeExtrasRules.clauses("[{\"type\":\"SELL_ON\",\"percentage\":\"20\"},"
    +"{\"type\":\"BONUS\",\"amount\":\"1000000\",\"conditionType\":\"GOALS\",\"threshold\":\"10\"},"
    +"{\"type\":\"FIRST_REFUSAL\"}]","PERMANENT").size());
  assertEquals(2,TradeExtrasRules.exchangeIds("[\"p1\",\"p2\"]","target").size());
 }
 @Test public void rejectsUnsupportedOrDangerousTerms() {
  rejects("[{\"type\":\"SELL_ON\",\"percentage\":\"41\"}]","PERMANENT");
  rejects("[{\"type\":\"BONUS\",\"amount\":\"2\",\"conditionType\":\"GOALS\",\"threshold\":\"0\"}]","PERMANENT");
  rejects("[{\"type\":\"BUYOUT\",\"amount\":\"100\",\"buyoutType\":\"OPTIONAL\"}]","PERMANENT");
  rejects("[{\"type\":\"BONUS\",\"amount\":\"1\",\"conditionType\":\"GOALS\",\"threshold\":\"2\",\"extra\":true}]","PERMANENT");
  rejects("[{\"type\":\"UNKNOWN\"}]","LOAN");
  try {TradeExtrasRules.exchangeIds("[\"p1\",\"p1\"]","target");fail();}
  catch(DomainException expected) {assertEquals("INVALID_INPUT",expected.code);}
 }
 private static void rejects(String value,String tradeType) {
  try {TradeExtrasRules.clauses(value,tradeType);fail("accepted invalid clause");}
  catch(DomainException expected) {assertEquals("INVALID_INPUT",expected.code);}
 }
}
