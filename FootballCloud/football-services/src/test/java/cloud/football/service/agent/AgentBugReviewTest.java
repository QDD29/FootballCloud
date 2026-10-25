package cloud.football.service.agent;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentBugReviewTest {
 @Test public void conflictAmountsPreserveGroupingAndUnits(){
  assertEquals("100000",AgentTradeClarification.value("maxCashCommitment","总现金预算上限100,000英镑"));
  assertEquals("80000",AgentTradeClarification.value("maxAnnualSalary","完整年薪上限80，000英镑"));
  assertEquals("100000",AgentTradeClarification.value("maxCashCommitment","10万英镑总现金预算"));
  assertNull(AgentTradeClarification.value("maxCashCommitment","总现金预算100,00英镑"));
 }
 @Test public void chineseRolesAndYearsBeforeContractHaveTheSameMeaning(){
  assertEquals("ROTATION",AgentTradeClarification.value("squadRole","合同定位必须轮换"));
  assertEquals("2",AgentTradeClarification.value("contractYears","2年的合同"));
 }
 @Test public void changingBudgetDoesNotHideAContractConflict()throws Exception{
  AgentRecruitmentTest.Fixture f=new AgentRecruitmentTest.Fixture();f.select();
  f.user("总现金预算改为100000英镑；合同必须2年，同时合同必须3年，不能自行选择");
  ObjectNode m=f.mandate();m.remove("contractYears");m.putArray("unresolved").add("contractYears");f.call("set_requirements",m);
  assertTrue(AgentTradeClarificationTest.question(f,AgentTradeClarificationTest.conflict("contractYears","合同必须2年","合同必须3年")).path("text").asText().contains("2、3"));
 }
 @Test public void explicitBuyerContractOnASaleIsFrozenToo()throws Exception{
  AgentRecruitmentTest.Fixture f=new AgentRecruitmentTest.Fixture();ObjectNode m=f.mandate();m.put("operation","SELL").put("maxContractYears",5);m.putArray("allowedOutgoingPlayerIds").add("a");
  ObjectNode offer=AgentRecruitmentTest.json("{\"type\":\"PERMANENT\",\"fromClub\":\"club\",\"toClub\":\"buyer\",\"playerId\":\"a\",\"fee\":\"1000\",\"terms\":{\"annualSalary\":\"60000\",\"contractYears\":2,\"squadRole\":\"ROTATION\",\"signingFee\":\"200\",\"agentFee\":\"100\"}}");
  AgentMandate.offer(m,"club",offer);
  for(String field:new String[]{"contractYears","squadRole","signingFee","agentFee"}){
   ObjectNode changed=offer.deepCopy();ObjectNode terms=(ObjectNode)changed.path("terms");if("contractYears".equals(field))terms.put(field,3);else terms.put(field,"squadRole".equals(field)?"CORE":"999");
   AgentRecruitmentTest.reject(()->AgentMandate.offer(m,"club",changed));
  }
 }
}
