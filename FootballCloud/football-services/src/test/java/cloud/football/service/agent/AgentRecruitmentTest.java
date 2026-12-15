package cloud.football.service.agent;
import cloud.football.contracts.Actor;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentRecruitmentTest {
 @Test public void marketEntryUsesSaveIdentityAndDoesNotAuthorizeMoney()throws Exception{
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();
  f.repo.messages.clear();f.repo.steps.clear();
  AgentLifecycleTest.inject(f.store,"trade",new AgentLifecycleTest.Trades(){
   @Override public JsonNode read(AgentRun run,Actor actor,JsonNode args){
    assertEquals("scene",run.scenarioId);
    String id=args.path("id").asText();
    return Json.MAPPER.valueToTree(Json.map("player",Json.map("id",id,"displayName","Market Player",
      "scenarioId","foreign".equals(id)?"other":"scene"),"registration",Json.map("owningClub",
      "own".equals(id)?"club":"other","playingClub","own".equals(id)?"club":"other",
      "reservedOfferId","reserved".equals(id)?"offer":null)));
   }
  });
  for(String id:Arrays.asList("own","foreign","reserved"))
   reject(()->f.store.create(f.actor,Json.MAPPER.valueToTree(Json.map("lineupId","save","clientId","bad","marketPlayerId",id))));
  ObjectNode request=Json.MAPPER.createObjectNode().put("lineupId","save").put("marketPlayerId","target").put("clientId","market");
  JsonNode result=Json.MAPPER.valueToTree(f.store.create(f.actor,request));
  assertEquals("READY",result.path("status").asText());
  assertEquals("target",result.at("/recruitment/playerId").asText());
  assertEquals("Market Player",result.at("/recruitment/playerName").asText());
  assertFalse(result.at("/recruitment/financialAuthorization").asBoolean(true));
  assertEquals("NEEDS_TERMS",result.at("/recruitment/phase").asText());
  f.store.create(f.actor,request);
  assertEquals(1,f.repo.messages.size());
  assertEquals(1,f.repo.steps.size());
  reject(()->f.store.create(f.actor,request.put("marketPlayerId","different")));
  f.repo.settings=null;f.repo.messages.clear();f.repo.steps.clear();
  JsonNode setup=Json.MAPPER.valueToTree(f.store.create(f.actor,request.put("clientId","setup")));
  assertEquals("WAITING_INPUT",setup.path("status").asText());
  assertEquals("different",setup.at("/recruitment/playerId").asText());
 }

 @Test public void ownedSquadCanBeSelectedForSale()throws Exception{Fixture f=new Fixture();f.report.put("reportType","squad_analysis");f.repo.steps.get(0).resultJson=f.report.toString();f.user("选Alice卖出，开始谈判");ObjectNode args=f.args();args.put("sourceQuote","选Alice卖出");JsonNode selected=AgentRecruitment.select(f.repo.run,args,f.repo.messages,f.repo.steps,false);ObjectNode player=json("{\"registration\":{\"owningClub\":\"club\",\"playingClub\":\"club\"}}");AgentRecruitment.eligible(f.repo.run,player);assertEquals("a",selected.path("playerId").asText());}
 @Test public void explicitReplacementIgnoresNegatedOldPlayer(){JsonNode r=json("{\"players\":[{\"id\":\"a\",\"name\":\"Alice\"},{\"id\":\"b\",\"name\":\"Ben\"}]}");assertEquals("b",AgentRecruitment.choice(r,"不租Alice了。交易目标改为Ben，开始谈判。"));}
 static ObjectNode json(String s){return (ObjectNode)AgentModelGateway.parse(s);}
 interface Action {void run();}static void reject(Action action){try{action.run();fail("must reject");}catch(DomainException expected){}}
 static class Trades extends AgentLifecycleTest.Trades {boolean own,reserved,loaned;public JsonNode read(AgentRun run,Actor actor,JsonNode args){ObjectNode r=json("{\"registration\":{\"owningClub\":\"other\",\"playingClub\":\"other\"}}");ObjectNode reg=(ObjectNode)r.path("registration");if(own)reg.put("owningClub",run.clubId);if(reserved)reg.put("reservedOfferId","occupied");if(loaned)reg.put("activeLoanId","active");return r;}}
 static class Fixture extends AgentLifecycleTest.Fixture {
  Trades reads=new Trades();ObjectNode report;Fixture()throws Exception{AgentLifecycleTest.inject(store,"trade",reads);report=json("{\"reportId\":\"report-1\",\"reportType\":\"candidates\",\"players\":[{\"id\":\"a\",\"name\":\"Alice\"},{\"id\":\"b\",\"name\":\"Ben\"}]}");report.put("saveId",repo.run.lineupId).put("scenarioId",repo.run.scenarioId).put("clubId",repo.run.clubId).put("latestUserSequence",repo.run.lastUserSequence);addReport(report);}
  void addReport(JsonNode r){AgentStep s=new AgentStep();s.toolName="trade_read";s.status="SUCCEEDED";s.argumentsJson="{\"resource\":\"candidates\"}";s.resultJson=r.toString();s.sequenceNumber=repo.run.nextSequence++;repo.steps.add(s);}
  ObjectNode args(){return json("{\"reportId\":\"report-1\",\"playerId\":\"a\",\"sourceQuote\":\"选第1名，开始谈判\"}");}
  void user(String text){store.userMessage("agent-test",actor,Json.MAPPER.valueToTree(Json.map("text",text,"clientId","msg-"+repo.run.nextSequence)));}
  void call(String name,JsonNode args){AgentStore.Work w=store.claim("agent-test",actor);assertNotNull(w);ObjectNode message=json("{\"role\":\"assistant\",\"content\":\"\"}");message.putArray("tool_calls").addObject().put("id","tool-"+repo.run.nextSequence).putObject("function").put("name",name).put("arguments",args.toString());store.finish("agent-test",w.lease,actor,new AgentModelGateway.Reply(message,1,1),null);}
  void select(){user("选第1名，开始谈判");call("recruitment_select",args());}
  ObjectNode mandate(){ObjectNode m=json("{\"summary\":\"买入Alice\",\"sourceQuotes\":[\"选第1名\"],\"operation\":\"BUY\",\"maxCashCommitment\":\"100000\",\"maxAnnualSalary\":\"10000\",\"minIncome\":\"0\",\"maxContractYears\":2,\"allowSelection\":false,\"allowInstallments\":false,\"allowClauses\":false,\"selectionCriteria\":\"\",\"allowedPlayerIds\":[\"a\"],\"allowedOutgoingPlayerIds\":[],\"protectedPlayerIds\":[],\"unresolved\":[]}");m.put("contractYears",2).put("signingFee","200").put("agentFee","100").put("squadRole","ROTATION");m.put("latestUserSequence",repo.run.lastUserSequence);return m;}
  JsonNode view(){return Json.MAPPER.valueToTree(store.view("agent-test",actor));}
 }
 @Test public void nameAndSingleOrdinalResolveOnlyOnePlayer(){JsonNode r=json("{\"players\":[{\"id\":\"a\",\"name\":\"Alice\"},{\"id\":\"b\",\"name\":\"Ben\"}]}");assertEquals("b",AgentRecruitment.choice(r,"选第二名，开始谈判，不要分期"));assertEquals("a",AgentRecruitment.choice(r,"买入 Alice，预算10万"));}
 @Test public void ambiguousNegativeOrComparisonPhrasesDoNotSelect(){JsonNode r=json("{\"players\":[{\"id\":\"a\",\"name\":\"Alice\"},{\"id\":\"b\",\"name\":\"Ben\"}]}");for(String t:new String[]{"选第1和第2名","不是第1","只比较第1名","选那个","买第6名","不买Alice","选Alice还是Ben"})reject(()->AgentRecruitment.choice(r,t));}
 @Test public void selectedIdentityIsScopedAndDoesNotAuthorizeCash()throws Exception{Fixture f=new Fixture();f.select();JsonNode v=f.view().path("recruitment");assertEquals("a",v.path("playerId").asText());assertEquals("NEEDS_TERMS",v.path("phase").asText());assertFalse(v.path("financialAuthorization").asBoolean());assertEquals(0,f.reads.prepared);assertFalse(v.has("maxCashCommitment"));}
 @Test public void oldForeignAndUnlistedReportSelectionsFail()throws Exception{Fixture f=new Fixture();f.user("选第1名，开始谈判");for(String report:new String[]{"old-report","foreign-report"}){ObjectNode a=f.args();a.put("reportId",report);reject(()->AgentRecruitment.select(f.repo.run,a,f.repo.messages,f.repo.steps,false));}ObjectNode a=f.args();a.put("playerId","foreign");reject(()->AgentRecruitment.select(f.repo.run,a,f.repo.messages,f.repo.steps,false));assertNull(f.view().path("recruitment").isNull()?null:f.view().path("recruitment"));}
 @Test public void modelCannotChooseAnotherIdOrQuoteAnOldMessage()throws Exception{Fixture f=new Fixture();f.user("选第1名，开始谈判");ObjectNode other=f.args();other.put("playerId","b");reject(()->AgentRecruitment.select(f.repo.run,other,f.repo.messages,f.repo.steps,false));ObjectNode wrong=f.args();wrong.put("sourceQuote","请帮我买球员");reject(()->AgentRecruitment.select(f.repo.run,wrong,f.repo.messages,f.repo.steps,false));}
 @Test public void explicitUiSelectionIsPersistedAndDeduplicated()throws Exception{Fixture f=new Fixture();ObjectNode body=json("{\"text\":\"选定 Alice，开始谈判\",\"clientId\":\"click\",\"candidateSelection\":{\"reportId\":\"report-1\",\"playerId\":\"a\"}}");f.store.userMessage("agent-test",f.actor,body);int count=f.repo.steps.size();f.store.userMessage("agent-test",f.actor,body);assertEquals(count,f.repo.steps.size());assertEquals("candidate_selected",f.repo.steps.get(count-1).toolName);assertEquals("a",f.view().path("recruitment").path("playerId").asText());assertNull(f.repo.run.requirementsJson);}
 @Test public void sameClientIdCannotSilentlyChangeSelection()throws Exception{Fixture f=new Fixture();ObjectNode body=json("{\"text\":\"选定球员\",\"clientId\":\"click\",\"candidateSelection\":{\"reportId\":\"report-1\",\"playerId\":\"a\"}}");f.store.userMessage("agent-test",f.actor,body);((ObjectNode)body.path("candidateSelection")).put("playerId","b");reject(()->f.store.userMessage("agent-test",f.actor,body));}
 @Test public void unavailablePlayerIsRejectedBeforeAppendingUiMessage()throws Exception{for(int mode=0;mode<3;mode++){Fixture f=new Fixture();f.reads.own=mode==0;f.reads.reserved=mode==1;f.reads.loaned=mode==2;int count=f.repo.messages.size();reject(()->f.store.userMessage("agent-test",f.actor,json("{\"text\":\"选定Alice\",\"clientId\":\"click\",\"candidateSelection\":{\"reportId\":\"report-1\",\"playerId\":\"a\"}}")));assertEquals(count,f.repo.messages.size());assertEquals(0,f.reads.prepared);}}
 @Test public void handoffClarificationCanWaitWithoutScoutingLoop()throws Exception{Fixture f=new Fixture();f.select();ObjectNode m=f.mandate();m.put("maxCashCommitment","").put("maxAnnualSalary","");m.remove("contractYears");m.putArray("unresolved").add("maxCashCommitment").add("maxAnnualSalary").add("contractYears");f.call("set_requirements",m);f.call("clarify_trade",json("{\"missingFields\":[\"maxCashCommitment\",\"maxAnnualSalary\",\"contractYears\"],\"conflicts\":[]}"));assertEquals("WAITING_INPUT",f.repo.run.status);assertTrue(f.repo.messages.get(f.repo.messages.size()-1).text.contains("完整年薪"));assertEquals(0,f.reads.prepared);}
 @Test public void bareBudgetAnswerRetainsQuestionAndSelectedIdentity()throws Exception{Fixture f=new Fixture();f.select();ObjectNode m=f.mandate();m.put("maxCashCommitment","");m.putArray("unresolved").add("maxCashCommitment");f.call("set_requirements",m);f.call("clarify_trade",json("{\"missingFields\":[\"maxCashCommitment\"],\"conflicts\":[]}"));f.user("10万英镑");AgentStore.Work w=f.store.claim("agent-test",f.actor);assertTrue(w.messages.toString().contains("总现金支出上限"));assertEquals("a",w.state.path("recruitment").path("playerId").asText());assertFalse(w.state.path("scoutingRequiresFreshRead").asBoolean());assertEquals(0,f.reads.prepared);}
 @Test public void completeMandateBindsOnlySelectedPlayer()throws Exception{Fixture f=new Fixture();f.select();f.call("set_requirements",f.mandate());assertEquals("NEGOTIATING",f.view().path("recruitment").path("phase").asText());f.call("prepare_trade",json("{\"operation\":\"create\",\"terms\":{}}"));assertEquals(1,f.reads.prepared);assertEquals(0,f.reads.committed);}
 @Test public void missingOrExpandedSelectionCannotCreateMandate()throws Exception{Fixture f=new Fixture();f.user("选第1名，开始谈判");ObjectNode m=f.mandate();reject(()->AgentRecruitment.mandate(f.repo.run,m,f.repo.steps));f.call("recruitment_select",f.args());m.put("allowSelection",true);reject(()->AgentRecruitment.mandate(f.repo.run,m,f.repo.steps));m.put("allowSelection",false);m.putArray("allowedPlayerIds").add("a").add("b");reject(()->AgentRecruitment.mandate(f.repo.run,m,f.repo.steps));}
 @Test public void selectedPlayerCannotBeReplacedAtPrepareTime()throws Exception{Fixture f=new Fixture();f.select();ObjectNode m=f.mandate();m.putArray("allowedPlayerIds").add("b");f.repo.run.requirementsJson=m.toString();f.repo.run.requirementsSequence=f.repo.run.lastUserSequence;reject(()->AgentRecruitment.guard(f.repo.run,f.repo.steps));assertEquals(0,f.reads.prepared);}
 @Test public void newScoutingReportRequiresAnewExplicitSelection()throws Exception{Fixture f=new Fixture();f.select();ObjectNode newer=f.report.deepCopy();newer.put("reportId","report-2");f.addReport(newer);assertNull(AgentRecruitment.current(f.repo.run,f.repo.steps));reject(()->AgentRecruitment.mandate(f.repo.run,f.mandate(),f.repo.steps));}
 @Test public void changedConditionsInvalidateCardAndKeepPlayer()throws Exception{Fixture f=new Fixture();f.select();f.call("set_requirements",f.mandate());f.pending();f.user("预算改成8万，其他不变");assertEquals("INVALIDATED",f.repo.approval.status);assertEquals("a",f.view().path("recruitment").path("playerId").asText());assertEquals("NEEDS_TERMS",f.view().path("recruitment").path("phase").asText());reject(()->f.store.confirm("agent-test","approval",f.actor,true));assertEquals(0,f.reads.committed);}
 @Test public void finalCardDoesNotExecuteUntilUserConfirmsAndOnlyOnce()throws Exception{Fixture f=new Fixture();f.select();f.call("set_requirements",f.mandate());f.call("request_confirmation",json("{\"action\":\"settle\",\"targetId\":\"offer\"}"));assertEquals("FINAL_CONFIRMATION",f.view().path("recruitment").path("phase").asText());assertEquals(0,f.reads.committed);String approval=f.repo.run.pendingApprovalId;f.store.confirm("agent-test",approval,f.actor,true);f.store.confirm("agent-test",approval,f.actor,true);assertEquals(1,f.reads.committed);assertEquals("COMPLETED",f.view().path("recruitment").path("phase").asText());}
 @Test public void pauseAndResumeKeepSelectionAndNoNewAuthorization()throws Exception{Fixture f=new Fixture();f.select();f.store.control("agent-test",f.actor,"pause");f.store.control("agent-test",f.actor,"resume");assertEquals("a",f.view().path("recruitment").path("playerId").asText());assertNull(f.repo.run.requirementsJson);assertEquals(0,f.reads.prepared);}
 @Test public void selectionToolCannotInjectBudgetOrActorFields(){AgentSafety.tool("recruitment_select",json("{\"reportId\":\"r\",\"playerId\":\"a\",\"sourceQuote\":\"选第1\"}"));reject(()->AgentSafety.tool("recruitment_select",json("{\"reportId\":\"r\",\"playerId\":\"a\",\"sourceQuote\":\"选第1\",\"maxCashCommitment\":\"999999\"}")));}
 @Test public void failedRequeryCannotLeaveAnOldSelectableReport()throws Exception{Fixture f=new Fixture();AgentStep s=new AgentStep();s.sequenceNumber=f.repo.run.nextSequence++;s.toolName="trade_read";s.status="FAILED";s.argumentsJson="{\"resource\":\"candidates\"}";s.resultJson="{}";f.repo.steps.add(s);f.user("选第1名，开始谈判");reject(()->AgentRecruitment.source(f.repo.run,f.args(),f.repo.steps));}
 @Test public void modelRequeryCannotRebindUsersPreviousOrdinal()throws Exception{Fixture f=new Fixture();f.user("选第1名，开始谈判");ObjectNode newer=f.report.deepCopy();newer.put("reportId","new-report").put("latestUserSequence",f.repo.run.lastUserSequence);newer.putArray("players").addObject().put("id","b").put("name","Ben");f.addReport(newer);ObjectNode a=f.args();a.put("reportId","new-report").put("playerId","b");reject(()->AgentRecruitment.select(f.repo.run,a,f.repo.messages,f.repo.steps,false));assertEquals("a",AgentRecruitment.select(f.repo.run,f.args(),f.repo.messages,f.repo.steps,false).path("playerId").asText());}
 @Test public void explicitNegotiationReleasesReadOnlyButNegativeAndGenericContinueDoNot()throws Exception{Fixture f=new Fixture();f.user("只读选人，不要报价");reject(()->AgentSafety.writable(f.repo.run,f.repo.messages));f.user("选第1名，开始谈判");AgentSafety.writable(f.repo.run,f.repo.messages);f.user("先别开始谈判");reject(()->AgentSafety.writable(f.repo.run,f.repo.messages));f.user("继续");reject(()->AgentSafety.writable(f.repo.run,f.repo.messages));f.user("现在开始谈判");AgentSafety.writable(f.repo.run,f.repo.messages);}
 @Test public void unresolvedTermsCannotPassWriteGuard()throws Exception{Fixture f=new Fixture();f.select();ObjectNode m=f.mandate();m.putArray("unresolved").add("还没明确年薪");f.repo.run.requirementsJson=m.toString();f.repo.run.requirementsSequence=f.repo.run.lastUserSequence;reject(()->AgentRecruitment.guard(f.repo.run,f.repo.steps));assertEquals(0,f.reads.prepared);}
 @Test public void modelSelectionUsesPublishedReferenceWithoutGuessingItsIdentifier()throws Exception{Fixture f=new Fixture();f.user("选第1名，开始谈判");ObjectNode newer=f.report.deepCopy();newer.put("reportId","new-query").put("latestUserSequence",f.repo.run.lastUserSequence);newer.putArray("players").addObject().put("id","b").put("name","Ben");f.addReport(newer);ObjectNode args=f.args();args.remove("reportId");JsonNode selected=AgentRecruitment.select(f.repo.run,args,f.repo.messages,f.repo.steps,false);assertEquals("a",selected.path("playerId").asText());assertEquals("report-1",selected.path("sourceReportId").asText());}
 @Test public void handoffRequiresExplicitFeesRoleAndDuration()throws Exception{Fixture f=new Fixture();f.select();for(String field:new String[]{"contractYears","signingFee","agentFee","squadRole"}){ObjectNode m=f.mandate();m.remove(field);reject(()->AgentRecruitment.mandate(f.repo.run,m,f.repo.steps));}}
 @Test public void recordedContractTermsCannotSilentlyChangeDuringNegotiation()throws Exception{Fixture f=new Fixture();f.select();ObjectNode m=f.mandate();ObjectNode offer=json("{\"type\":\"PERMANENT\",\"fromClub\":\"other\",\"toClub\":\"club\",\"playerId\":\"a\",\"fee\":\"100\",\"terms\":{\"annualSalary\":\"1000\",\"contractYears\":2,\"signingFee\":\"200\",\"agentFee\":\"100\",\"squadRole\":\"ROTATION\"}}");AgentMandate.offer(m,"club",offer);for(String field:new String[]{"contractYears","signingFee","agentFee","squadRole"}){ObjectNode changed=offer.deepCopy();((ObjectNode)changed.path("terms")).put(field,"squadRole".equals(field)?"CORE":"1");reject(()->AgentMandate.offer(m,"club",changed));}}
 @Test public void fullNameBuyCanBindOneVerifiedCurrentTurnMatchWithoutSecondSelection()throws Exception{Fixture f=new Fixture();f.user("买入Alice，预算十万，开始谈判");ObjectNode current=f.report.deepCopy();current.put("latestUserSequence",f.repo.run.lastUserSequence);current.putArray("players").addObject().put("id","a").put("name","Alice");current.putObject("meta").put("total",1);f.addReport(current);assertNotNull(AgentRecruitment.namedCurrent(f.repo.run,f.repo.messages,f.repo.steps));ObjectNode args=json("{\"playerId\":\"a\",\"sourceQuote\":\"买入Alice\"}");JsonNode result=AgentRecruitment.select(f.repo.run,args,f.repo.messages,f.repo.steps,false);assertEquals("a",result.path("playerId").asText());assertFalse(result.path("financialAuthorization").asBoolean());}
 @Test public void namedLoanInBindsOnlyTheCurrentVerifiedCandidate()throws Exception{
  Fixture f=new Fixture();f.user("我要租入 Alice，成交先让我确认。");
  ObjectNode current=f.report.deepCopy().put("latestUserSequence",f.repo.run.lastUserSequence);
  current.putArray("players").addObject().put("id","a").put("name","Alice");
  current.putObject("meta").put("total",1);f.addReport(current);
  JsonNode selected=AgentRecruitment.select(f.repo.run,json("{\"playerId\":\"a\",\"sourceQuote\":\"租入 Alice\"}"),f.repo.messages,f.repo.steps,false);
  assertEquals("a",selected.path("playerId").asText());assertFalse(selected.path("financialAuthorization").asBoolean());
 }
 @Test public void buyerDelegationStopsWithOneSpecificQuestionAndNoOffer()throws Exception{
  Fixture f=new Fixture();f.user("卖出 Alice，最低收入100万英镑，你可在本存档替我选合适买方。");
  assertNull(f.store.claim("agent-test",f.actor));
  assertEquals("WAITING_INPUT",f.repo.run.status);
  assertTrue(f.repo.messages.get(f.repo.messages.size()-1).text.contains("接收球队"));
  assertEquals(0,f.reads.prepared);
  f.user("买方是 Sunderland，其他条件保留。");
  assertNotNull(f.store.claim("agent-test",f.actor));
 }
 @Test public void currentTurnOrdinalOrPartialPageCannotSilentlyBindANewRanking()throws Exception{for(String text:new String[]{"买入第1名Alice","先别买入Alice","只查Alice，不买"}){Fixture f=new Fixture();f.user(text);ObjectNode current=f.report.deepCopy();current.put("latestUserSequence",f.repo.run.lastUserSequence);current.putArray("players").addObject().put("id","a").put("name","Alice");current.putObject("meta").put("total",1);f.addReport(current);assertNull(AgentRecruitment.namedCurrent(f.repo.run,f.repo.messages,f.repo.steps));}Fixture f=new Fixture();f.user("买入Alice");ObjectNode current=f.report.deepCopy();current.put("latestUserSequence",f.repo.run.lastUserSequence);current.putArray("players").addObject().put("id","a").put("name","Alice");current.putObject("meta").put("total",2);f.addReport(current);assertNull(AgentRecruitment.namedCurrent(f.repo.run,f.repo.messages,f.repo.steps));}
}
