package cloud.football.service.agent;
import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.service.simulation.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentContractSearchTest {
 @Test public void earliestThreeLimitsAllVisibleGroupsAndDoesNotInventAnEndDate(){
  String text="只列合同最早到期的三名外队球员。如果只有FC年份，注明仅年份。";
  assertTrue(AgentContractSearch.requested("只列合同最早到期的3名球员"));
  ObjectNode query=AgentContractSearch.query(json("{\"query\":{\"contractDaysMax\":36500}}"),text);
  assertEquals(3,query.path("resultLimit").asInt());
  assertEquals("TRADABLE",query.path("scope").asText());
  assertFalse(query.has("contractDaysMax"));
  ArrayNode rows=Json.MAPPER.createArrayNode();
  for(int i=0;i<6;i++)rows.addObject().put("id","year-"+i).put("name","Year "+i).put("gameContractEndYear",2028+i);
  rows.addObject().put("id","current-year").put("name","Current Year").put("gameContractEndYear",2026);
  ObjectNode result=AgentContractExpiry.classify(query,rows,java.time.Instant.parse("2026-11-21T00:00:00Z").toEpochMilli(),java.time.ZoneOffset.UTC);
  JsonNode card=AgentContractExpiry.card(result);
  assertEquals(6,card.path("yearTotal").asInt());
  assertEquals(2,card.path("yearPlayers").size());
  assertEquals(1,card.path("possiblePlayers").size());
  assertFalse(AgentContractExpiry.summary(result,query).contains("Year 2"));
  assertFalse(AgentContractExpiry.summary(result,query).contains("2126"));
 }
 @Test public void chineseTensAreNotMisreadAsTheLastDigit(){ObjectNode q=AgentContractSearch.query(json("{}"),"搜索合同十五年内到期的中锋",java.time.Instant.parse("2026-10-24T00:00:00Z").toEpochMilli(),Collections.emptyList(),1);assertEquals("2041-10-24",q.path("calendarWindow").path("endDate").asText());assertEquals(15,q.path("calendarWindow").path("amount").asInt());}
 @Test public void twoCalendarYearsAcrossLeapDayPreserveEarlierPositionAndScope(){cloud.football.persistence.agent.AgentStep step=new cloud.football.persistence.agent.AgentStep();step.toolName="search_contracts";step.status="SUCCEEDED";step.sequenceNumber=3;step.argumentsJson="{}";step.resultJson="{\"query\":{\"position\":\"ST\",\"scope\":\"ALL_PLAYERS\",\"contractDaysMin\":0,\"contractDaysMax\":150}}";ObjectNode q=AgentContractSearch.query(json("{\"query\":{\"contractDaysMax\":730}}"),"两年呢",java.time.Instant.parse("2026-10-24T14:09:50Z").toEpochMilli(),Arrays.asList(step),5);assertEquals(731,q.path("contractDaysMax").asInt());assertEquals(0,q.path("contractDaysMin").asInt());assertEquals("ST",q.path("position").asText());assertEquals("ALL_PLAYERS",q.path("scope").asText());assertEquals("2028-10-24",q.path("calendarWindow").path("endDate").asText());}
 @Test public void monthEndUsesCalendarAndDoesNotTreatAnExactYearAsWithin(){long clock=java.time.Instant.parse("2028-01-31T00:00:00Z").toEpochMilli();assertEquals(29,AgentContractSearch.query(json("{}"),"搜索所有合同1个月内到期的中锋",clock,Collections.emptyList(),1).path("contractDaysMax").asInt());ObjectNode q=AgentContractSearch.query(json("{}"),"搜索合同两年到期的中锋",clock,Collections.emptyList(),1);assertEquals(731,q.path("contractDaysMin").asInt());assertEquals(731,q.path("contractDaysMax").asInt());}
 @Test public void allPlayersCannotBeNarrowedToTradableOrAManualExpiryLabel(){String text="搜索所有合同150天到期的中锋";AgentRecruitmentTest.reject(()->AgentContractSearch.query(json("{\"query\":{\"scope\":\"TRADABLE\"}}"),text));AgentRecruitmentTest.reject(()->AgentContractSearch.query(json("{\"query\":{\"contractStatus\":\"EXPIRING\"}}"),text));}
 @Test public void contractSearchAfterBuyingIsReadOnlyAndCannotReuseAnOldWriteMandate()throws Exception{AgentRecruitmentTest.Fixture f=new AgentRecruitmentTest.Fixture();f.select();f.call("set_requirements",f.mandate());f.user("给我搜索所有合同还有150天到期的中锋球员");AgentSafetyTest.blocked(()->AgentSafety.writable(f.repo.run,f.repo.messages));assertEquals(0,f.reads.prepared);}
 static ObjectNode json(String s){return AgentRecruitmentTest.json(s);}
 @Test public void exactAndWithinDaysAreDifferentAndCannotBeSilentlyRelaxed(){ObjectNode exact=AgentContractSearch.query(json("{}"),"给我搜索所有合同还有150天到期的中锋球员");assertEquals(150,exact.path("contractDaysMin").asInt());assertEquals(150,exact.path("contractDaysMax").asInt());assertEquals("ST",exact.path("position").asText());assertEquals("ALL_PLAYERS",exact.path("scope").asText());assertEquals(0,AgentContractSearch.query(json("{}"),"搜索合同150天内到期的中锋").path("contractDaysMin").asInt());AgentRecruitmentTest.reject(()->AgentContractSearch.query(json("{\"query\":{\"contractDaysMax\":180}}"),"搜索合同150天到期的中锋"));AgentRecruitmentTest.reject(()->AgentContractSearch.query(json("{\"query\":{\"position\":\"CM\"}}"),"搜索合同150天到期的中锋"));}
 @Test public void noExactDayMatchDoesNotHideYearOnlyBoundaryCandidates(){ObjectNode q=json("{\"contractDaysMin\":150,\"contractDaysMax\":150}");com.fasterxml.jackson.databind.node.ArrayNode rows=Json.MAPPER.createArrayNode();for(int i=0;i<81;i++)rows.addObject().put("id","year-"+i).put("name","Year "+i).put("gameContractEndYear",2027);JsonNode result=AgentContractExpiry.classify(q,rows,java.time.Instant.parse("2026-10-27T00:00:00Z").toEpochMilli(),java.time.ZoneOffset.UTC);String text=AgentContractExpiry.summary(result,q);assertEquals(0,result.path("exactTotal").asInt());assertEquals(81,result.path("possibleTotal").asInt());assertTrue(text.contains("81 人的到期年份与范围边界重叠"));assertFalse(text.contains("可以换个方向"));}

 @Test public void allPagesAreReadAndYearPrecisionIsClassifiedBeforeEndingWithoutTrading()throws Exception{
  AgentDialogueTest.Fixture f=new AgentDialogueTest.Fixture();f.user("给我搜索所有合同还有150天到期的中锋球员");
  AgentLifecycleTest.inject(f.answers,"scenarios",new ScenarioServiceBean(){public ApiResponse scoutingMarket(ApiRequest r,Actor a,String club,Collection<String> codes,boolean recruitment){assertFalse(recruitment);assertNull(r.parameter("contractDaysMin"));assertNull(r.parameter("contractDaysMax"));assertEquals("ST",r.parameter("position"));f.queries++;List<Object> rows=new ArrayList<>();String id=r.parameter("page");rows.add(Json.map("id",id,"name","Player "+id,"contractEndAt","2027-10-24T14:00:00Z"));rows.add(Json.map("id","unknown-"+id,"name","Unknown "+id));if("1".equals(id))rows.add(Json.map("id","unknown-3","name","Unknown 3"));return Json.ok(r,rows,Json.map("total",5,"contractDateCoverage",Json.map("totalBeforeDaysFilter",5,"knownDates",2,"unknownDates",3,"gameYearOnly",0,"simulationClock","2027-05-27T00:00:0"+id+"Z")),Collections.emptyList());}});
  f.call("search_contracts",json("{}"),"编造文字应隐藏");assertEquals(2,f.queries);assertEquals("WAITING_INPUT",f.repo.run.status);assertTrue(f.last().text.contains("Player 1"));assertTrue(f.last().text.contains("Player 2"));assertTrue(f.last().text.contains("另有 3 人资料不足"));assertEquals(0,f.trade.prepared);assertEquals(0,f.trade.committed);assertNull(f.repo.run.requirementsJson);
 }

 @Test public void accessAndToolFieldBoundariesApplyBeforeSearching()throws Exception{AgentDialogueTest.Fixture f=new AgentDialogueTest.Fixture();f.user("搜索合同150天到期的中锋");f.forbidden=true;try{f.answers.searchContracts(f.repo.run,f.actor,json("{}"),f.repo.messages);fail();}catch(DomainException e){assertEquals("FORBIDDEN",e.code);}assertEquals(0,f.queries);AgentSafetyTest.blocked(()->AgentSafety.tool("search_contracts",json("{\"actorId\":\"admin\"}")));}
 @Test public void unsupportedFreeTextCannotClaimTheDatabaseHasNoDates()throws Exception{AgentDialogueTest.Fixture f=new AgentDialogueTest.Fixture();f.user("给我搜索所有合同还有150天到期的中锋球员");f.prose("数据库没有日期，换个需求吧");assertEquals("READY",f.repo.run.status);assertTrue(f.store.claim("agent-test",f.actor).messages.toString().contains("search_contracts"));assertFalse(Json.stringify(f.store.view("agent-test",f.actor)).contains("换个需求吧"));assertEquals(0,f.trade.committed);}
 @Test public void additionalStoredContractFieldsAreFreshQueryableFacts()throws Exception{AgentDialogueTest.Fixture f=new AgentDialogueTest.Fixture();f.players.get("a").put("contractEndAt","2027-10-24T14:00:00Z").put("contractDaysRemaining",150).put("gameContractEndYear",2028).put("releaseClauseAmount","1000");String text=f.answer("{\"topic\":\"PLAYERS\",\"playerIds\":[\"a\"],\"fields\":[\"contractEndAt\",\"contractDaysRemaining\",\"gameContractEndYear\",\"releaseClauseAmount\"]}").path("text").asText();assertTrue(text.contains("150"));assertTrue(text.contains("2028"));assertTrue(text.contains("仅年份"));assertTrue(text.contains("1,000.00 GBP")||text.contains("1000.00 GBP"));assertEquals(0,f.trade.committed);}
}
