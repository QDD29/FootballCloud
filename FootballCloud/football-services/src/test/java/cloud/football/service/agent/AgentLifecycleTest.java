package cloud.football.service.agent;
import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.persistence.agent.*;
import cloud.football.persistence.personal.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentLifecycleTest {
 static void inject(Object o,String name,Object value)throws Exception{java.lang.reflect.Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);}
 static class Memory extends AgentRepository {
  AgentRun run;AgentSettings settings;AgentApproval approval;List<AgentMessage> messages=new ArrayList<>();List<AgentStep> steps=new ArrayList<>();
  public AgentSettings settings(String owner){return settings!=null&&owner.equals(settings.ownerId)?settings:null;}
  public AgentRun run(String id,boolean lock){return run!=null&&id.equals(run.id)?run:null;}
  public AgentApproval approval(String id){return approval!=null&&id.equals(approval.id)?approval:null;}
  public List<AgentMessage> messages(String id){return new ArrayList<>(messages);}
  public List<AgentStep> steps(String id){return steps;}
  public List<AgentEvidence> evidence(String id){return Collections.emptyList();}
  public List<AgentRun> runs(String owner,String lineup){return run==null?Collections.emptyList():Arrays.asList(run);}
  public void save(Object o){if(o instanceof AgentRun)run=(AgentRun)o;if(o instanceof AgentSettings)settings=(AgentSettings)o;if(o instanceof AgentMessage)messages.add((AgentMessage)o);if(o instanceof AgentStep)steps.add((AgentStep)o);if(o instanceof AgentApproval)approval=(AgentApproval)o;}
  public void flush(){}
 }
 static class Trades extends AgentTradeTools {
  int committed,prepared;String recovery="PENDING";ObjectNode snapshot=(ObjectNode)Json.MAPPER.valueToTree(Json.map("fee","10","command",Json.map("expectedVersion",0)));
  public String recoveryStatus(AgentRun r,Actor a,String action,String target){return recovery;}
  public JsonNode prepare(AgentRun r,Actor a,JsonNode args,String key){prepared++;return Json.MAPPER.createObjectNode().put("draft",true);}
  public ObjectNode snapshot(AgentRun r,Actor a,String action,String target){return snapshot.deepCopy();}
  public JsonNode commit(AgentRun r,Actor a,String action,String target,JsonNode saved,String key){committed++;return Json.MAPPER.createObjectNode().put("completed",true);}
 }
 static class Fixture {
  final Actor actor=new Actor("owner","user","USER",false);final AgentStore store=new AgentStore();final Memory repo=new Memory();final Trades trade=new Trades();final LineupSave save=new LineupSave();
  Fixture()throws Exception{
   save.lineupId="save";save.ownerId="owner";save.scenarioId="scene";save.clubId="club";save.teamName="测试队";
   inject(store,"repo",repo);inject(store,"trade",trade);inject(store,"saves",new LineupSaveRepository(){public LineupSave find(String id){return "save".equals(id)?save:null;}});
   repo.settings=new AgentSettings();repo.settings.ownerId="owner";repo.settings.provider="DEEPSEEK";repo.settings.modelName="model";repo.settings.baseUrl="https://api.deepseek.com";repo.settings.encryptedKey="opaque";repo.settings.maxSteps=24;
   store.create(actor,json("{\"lineupId\":\"save\",\"clientId\":\"test\"}"));store.userMessage("agent-test",actor,json("{\"text\":\"请帮我买球员\",\"clientId\":\"message-1\"}"));
  }
  void pending(){AgentApproval a=new AgentApproval();a.id="approval";a.ownerId="owner";a.runId=repo.run.id;a.status="PENDING";a.action="settle";a.targetId="offer";a.snapshotJson=trade.snapshot.toString();a.snapshotHash=Passwords.digest(Json.canonical(trade.snapshot));a.expiresAt=System.currentTimeMillis()+60000;repo.approval=a;repo.run.pendingApprovalId=a.id;repo.run.status="WAITING_CONFIRMATION";}
 }
 static JsonNode json(String text){return AgentModelGateway.parse(text);}
 static AgentModelGateway.Reply reply(String content){return new AgentModelGateway.Reply((ObjectNode)json(content),1,2);}
 @Test public void duplicateMessageIdDoesNotRestartOrAppend()throws Exception{Fixture f=new Fixture();int count=f.repo.messages.size();f.store.userMessage("agent-test",f.actor,json("{\"text\":\"请帮我买球员\",\"clientId\":\"message-1\"}"));assertEquals(count,f.repo.messages.size());}
 @Test public void repeatedPendingTextWithNewClientIdDoesNotRestartLease()throws Exception{Fixture f=new Fixture();AgentStore.Work w=f.store.claim("agent-test",f.actor);int count=f.repo.messages.size();f.store.userMessage("agent-test",f.actor,json("{\"text\":\"请帮我买球员\",\"clientId\":\"duplicate-new-id\"}"));assertEquals(count,f.repo.messages.size());assertEquals(w.lease,f.repo.run.leaseId);assertEquals("RUNNING",f.repo.run.status);}
 @Test public void changedTextCanInterruptPendingWorkAndSameTextCanBeAskedAfterReply()throws Exception{Fixture f=new Fixture();AgentStore.Work w=f.store.claim("agent-test",f.actor);f.store.userMessage("agent-test",f.actor,json("{\"text\":\"预算改成一千万\",\"clientId\":\"changed-new-id\"}"));assertEquals("READY",f.repo.run.status);assertNull(f.repo.run.leaseId);int count=f.repo.messages.size();f.repo.run.status="WAITING_INPUT";f.store.userMessage("agent-test",f.actor,json("{\"text\":\"预算改成一千万\",\"clientId\":\"intentional-repeat\"}"));assertEquals(count+1,f.repo.messages.size());}
 @Test public void reconnectStopsBeforeAnotherProviderCall()throws Exception{Fixture f=new Fixture();inject(f.store,"negotiations",new BuyNegotiationStore(){@Override public boolean reconnect(AgentRun r,Actor a,JsonNode args){return true;}@Override public String continuationMessage(AgentRun r,Actor a){return "原谈判已接续，未成交";}@Override public Object currentForRun(AgentRun r,Actor a){return null;}});assertNull(f.store.claim("agent-test",f.actor));assertEquals("WAITING_INPUT",f.repo.run.status);assertNull(f.repo.run.leaseId);assertEquals(0,f.trade.prepared);assertEquals(0,f.trade.committed);}
 @Test public void permissionFailurePausesInsteadOfRepeatingProviderCalls()throws Exception{Fixture f=new Fixture();AgentStore.Work w=f.store.claim("agent-test",f.actor);f.store.failed("agent-test",w.lease,f.actor,reply("{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{\"id\":\"call\",\"type\":\"function\",\"function\":{\"name\":\"prepare_trade\",\"arguments\":\"{}\"}}]}"),"FORBIDDEN","拒绝操作");assertEquals("PAUSED",f.repo.run.status);assertNull(f.store.claim("agent-test",f.actor));assertEquals(0,f.trade.committed);}
 @Test public void managedReviewCannotBecomeALegacyApprovalOnResume()throws Exception{Fixture f=new Fixture();recoveryPlan(f,"settle");AgentStep s=f.repo.steps.get(f.repo.steps.size()-1);s.resultJson="{\"kind\":\"BUY_NEGOTIATION\"}";f.repo.run.status="PAUSED";f.repo.run.pendingApprovalId=null;f.repo.approval=null;f.store.control("agent-test",f.actor,"resume");assertNull(f.repo.run.pendingApprovalId);assertNull(f.repo.approval);assertEquals(0,f.trade.committed);assertEquals(1,f.repo.steps.size());}
 static class Managed extends BuyNegotiationStore{int starts;@Override public boolean reconnect(AgentRun r,Actor a,JsonNode args){return false;}@Override public boolean hasForRun(AgentRun r){return false;}@Override public Object currentForRun(AgentRun r,Actor a){return null;}@Override public Object startFromAgent(AgentRun r,Actor a){starts++;return json("{\"kind\":\"BUY_NEGOTIATION\",\"id\":\"neg-current\"}");}}
 static void readyBuy(Fixture f){ObjectNode m=AgentMandateTest.mandate();m.put("latestUserSequence",f.repo.run.lastUserSequence).put("allowClauses",true);m.putArray("allowedPlayerIds").add("player");f.repo.run.requirementsJson=m.toString();f.repo.run.requirementsSequence=f.repo.run.lastUserSequence;}
 @Test public void completeBuyPlanStartsManagedNegotiationWithoutModelRetry()throws Exception{Fixture f=new Fixture();Managed n=new Managed();inject(f.store,"negotiations",n);readyBuy(f);assertNull(f.store.claim("agent-test",f.actor));assertEquals(1,n.starts);assertEquals("WAITING_INPUT",f.repo.run.status);assertFalse(json(f.repo.run.requirementsJson).path("allowClauses").asBoolean());assertTrue(f.repo.steps.stream().anyMatch(s->"optional_permissions_reconciled".equals(s.toolName)));assertEquals(0,f.trade.prepared);assertEquals(0,f.trade.committed);}
 @Test public void explicitClausePermissionUsesExistingClauseTradingInsteadOfUnsupportedManagedEntry()throws Exception{Fixture f=new Fixture();f.store.userMessage("agent-test",f.actor,json("{\"text\":\"买入球员并加入附加条款\",\"clientId\":\"clauses-user\"}"));Managed n=new Managed();inject(f.store,"negotiations",n);readyBuy(f);assertNotNull(f.store.claim("agent-test",f.actor));assertEquals(0,n.starts);assertTrue(json(f.repo.run.requirementsJson).path("allowClauses").asBoolean());assertEquals(0,f.trade.committed);}
 @Test public void incompleteBuyPlanDoesNotStartNegotiationAutomatically()throws Exception{Fixture f=new Fixture();Managed n=new Managed();inject(f.store,"negotiations",n);readyBuy(f);ObjectNode m=(ObjectNode)json(f.repo.run.requirementsJson);m.withArray("unresolved").add("maxCashCommitment");f.repo.run.requirementsJson=m.toString();assertNotNull(f.store.claim("agent-test",f.actor));assertEquals(0,n.starts);assertEquals(0,f.trade.prepared);}
 @Test public void toolProgressIsIdentifiedWithoutExposingProviderWireData()throws Exception{
  AgentMessage m=new AgentMessage();m.role="assistant";m.text="未核实的交易旁白";m.wireJson="{\"role\":\"assistant\",\"reasoning_content\":\"private\",\"tool_calls\":[{\"function\":{\"name\":\"prepare_trade\",\"arguments\":\"{}\"}}]}";
  JsonNode v=Json.MAPPER.valueToTree(AgentStore.messageView(m));assertEquals("prepare_trade",v.path("toolName").asText());assertFalse(v.has("wireJson"));assertFalse(v.has("reasoning_content"));assertEquals(m.text,v.path("text").asText());
  m.wireJson="{\"role\":\"assistant\",\"content\":\"请澄清\"}";assertTrue(Json.MAPPER.valueToTree(AgentStore.messageView(m)).path("toolName").isNull());
 }
 @Test public void aRunOnlyHasOneLiveLeaseAndCanRecoverExpiredLease()throws Exception{Fixture f=new Fixture();AgentStore.Work first=f.store.claim("agent-test",f.actor);assertNotNull(first);assertNull(f.store.claim("agent-test",f.actor));f.repo.run.leaseUntil=System.currentTimeMillis()-1;AgentStore.Work second=f.store.claim("agent-test",f.actor);assertNotEquals(first.lease,second.lease);}
 @Test public void pauseFencesOffLateMutation()throws Exception{Fixture f=new Fixture();AgentStore.Work w=f.store.claim("agent-test",f.actor);f.store.control("agent-test",f.actor,"pause");f.store.finish("agent-test",w.lease,f.actor,reply("{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{\"id\":\"c\",\"function\":{\"name\":\"prepare_trade\",\"arguments\":\"{}\"}}]}"),null);assertEquals(0,f.trade.prepared);assertEquals("PAUSED",f.repo.run.status);}
 @Test public void multipleToolCallsHaveNoSideEffects()throws Exception{Fixture f=new Fixture();AgentStore.Work w=f.store.claim("agent-test",f.actor);f.store.finish("agent-test",w.lease,f.actor,reply("{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{\"id\":\"a\",\"function\":{\"name\":\"prepare_trade\",\"arguments\":\"{}\"}},{\"id\":\"b\",\"function\":{\"name\":\"prepare_trade\",\"arguments\":\"{}\"}}]}"),null);assertEquals(0,f.trade.prepared);assertEquals("READY",f.repo.run.status);assertNull(f.repo.run.leaseId);}
 @Test public void confirmationCommitsExactlyOnceAndLateFailureCannotReplay()throws Exception{Fixture f=new Fixture();f.pending();f.store.confirm("agent-test","approval",f.actor,true);f.store.confirm("agent-test","approval",f.actor,true);assertEquals(1,f.trade.committed);assertEquals("COMPLETED",f.repo.run.status);assertNull(f.repo.run.pendingApprovalId);}
 @Test public void changedSnapshotDoesNotCommit()throws Exception{Fixture f=new Fixture();f.pending();f.trade.snapshot.put("fee","11");f.store.confirm("agent-test","approval",f.actor,true);assertEquals(0,f.trade.committed);assertEquals("STALE",f.repo.approval.status);assertNull(f.repo.run.pendingApprovalId);}
 @Test public void expiredConfirmationAndRejectionDoNotCommit()throws Exception{Fixture f=new Fixture();f.pending();f.repo.approval.expiresAt=0;f.store.confirm("agent-test","approval",f.actor,true);assertEquals("EXPIRED",f.repo.approval.status);assertEquals(0,f.trade.committed);f.pending();f.store.confirm("agent-test","approval",f.actor,false);assertEquals("REJECTED",f.repo.approval.status);assertEquals(0,f.trade.committed);}
 @Test public void newRequirementInvalidatesPendingConfirmation()throws Exception{Fixture f=new Fixture();f.pending();f.store.userMessage("agent-test",f.actor,json("{\"text\":\"降低预算\",\"clientId\":\"message-2\"}"));assertEquals("INVALIDATED",f.repo.approval.status);assertNull(f.repo.run.pendingApprovalId);assertEquals("READY",f.repo.run.status);}
 @Test public void conditionalConfirmationCannotExecuteTheOldDeal()throws Exception{
  for(String text:Arrays.asList("确认，但首付改成一半","先别成交，预算减半","不买了，取消这笔交易")){
   Fixture f=new Fixture();f.pending();f.store.userMessage("agent-test",f.actor,Json.MAPPER.valueToTree(Json.map("text",text,"clientId","revision")));
   assertEquals(0,f.trade.committed);assertEquals("INVALIDATED",f.repo.approval.status);assertEquals("READY",f.repo.run.status);
   try{f.store.confirm("agent-test","approval",f.actor,true);fail("old approval must be rejected");}catch(DomainException e){assertEquals("VERSION_CONFLICT",e.code);}
  }
 }
 @Test public void revisedMessageFencesLatePreparationAndInvalidatesOldRequirements()throws Exception{
  Fixture f=new Fixture();f.repo.run.requirementsJson=AgentMandateTest.mandate().toString();f.repo.run.requirementsSequence=f.repo.run.lastUserSequence;
  AgentStore.Work work=f.store.claim("agent-test",f.actor);f.store.userMessage("agent-test",f.actor,json("{\"text\":\"别买了，先只分析\",\"clientId\":\"changed-during-call\"}"));
  f.store.finish("agent-test",work.lease,f.actor,reply("{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{\"id\":\"c\",\"function\":{\"name\":\"prepare_trade\",\"arguments\":\"{}\"}}]}"),null);
  assertEquals(0,f.trade.prepared);assertEquals("READY",f.repo.run.status);
  try{AgentMandate.ready(f.repo.run);fail("old requirements must not authorize writes");}catch(DomainException e){assertEquals("AGENT_CLARIFICATION_REQUIRED",e.code);}
 }
 @Test public void plainConfirmationCannotBeInterpretedAsModelAuthority()throws Exception{Fixture f=new Fixture();f.pending();f.store.userMessage("agent-test",f.actor,json("{\"text\":\"确认成交\",\"clientId\":\"confirmation\",\"approvalId\":\"approval\"}"));assertEquals(1,f.trade.committed);assertEquals("COMPLETED",f.repo.run.status);}
 @Test public void aDifferentUserCannotReadOrConfirm()throws Exception{Fixture f=new Fixture();f.pending();Actor stranger=new Actor("stranger","other","ADMIN",false);try{f.store.view("agent-test",stranger);fail();}catch(DomainException expected){assertEquals("NOT_FOUND",expected.code);}try{f.store.confirm("agent-test","approval",stranger,true);fail();}catch(DomainException expected){}assertEquals(0,f.trade.committed);}
 @Test public void settingsAndRunResponseDoNotRevealCiphertextOrWireMessages()throws Exception{Fixture f=new Fixture();AgentStore.Work w=f.store.claim("agent-test",f.actor);ObjectNode m=(ObjectNode)json("{\"role\":\"assistant\",\"content\":\"请明确预算\",\"reasoning_content\":\"private-model-reasoning\"}");f.store.finish("agent-test",w.lease,f.actor,new AgentModelGateway.Reply(m,1,2),null);String json=Json.stringify(f.store.view("agent-test",f.actor))+Json.stringify(f.store.settingsView(f.actor));assertFalse(json.contains("opaque"));assertFalse(json.contains("private-model-reasoning"));assertFalse(json.contains("wireJson"));}
 @Test public void stepLimitPausesAndNoNetworkWorkIsClaimed()throws Exception{Fixture f=new Fixture();f.repo.run.stepsThisTurn=24;assertNull(f.store.claim("agent-test",f.actor));assertEquals("PAUSED",f.repo.run.status);}
 @Test public void archivedSaveCannotExecuteOrRead()throws Exception{Fixture f=new Fixture();f.save.archived=true;try{f.store.claim("agent-test",f.actor);fail();}catch(DomainException e){assertEquals("FORBIDDEN",e.code);}}
 @Test public void resumedWorkPublishesCurrentApprovalStateInsteadOfHistoricalCard()throws Exception{Fixture f=new Fixture();f.pending();f.store.control("agent-test",f.actor,"takeover");f.store.control("agent-test",f.actor,"resume");AgentStore.Work w=f.store.claim("agent-test",f.actor);assertTrue(w.state.path("pendingApprovalId").isNull());assertEquals("RUNNING",w.state.path("status").asText());assertEquals(f.repo.run.lastUserSequence,w.state.path("latestUserSequence").asLong());assertEquals("INVALIDATED",f.repo.approval.status);assertEquals(0,f.trade.committed);}
 @Test public void connectionTestUsesDraftKeyWithoutChangingSavedSettings()throws Exception{
  java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("agent-key-test-");String old=System.getProperty("football.agent.keyFile");System.setProperty("football.agent.keyFile",dir.resolve("master.key").toString());
  try{Fixture f=new Fixture();AgentSettings tested=f.store.testSettings(f.actor,json("{\"provider\":\"DEEPSEEK\",\"modelName\":\"deepseek-flash\",\"apiKey\":\"new-draft-test-key\"}"));assertEquals("new-draft-test-key",AgentSecrets.decrypt(tested.encryptedKey,AgentProviders.scope(tested)));assertEquals("opaque",f.repo.settings.encryptedKey);assertEquals("model",f.repo.settings.modelName);assertEquals("opaque",f.store.testSettings(f.actor,json("{\"provider\":\"DEEPSEEK\",\"modelName\":\"another-model\"}")).encryptedKey);}
  finally{if(old==null)System.clearProperty("football.agent.keyFile");else System.setProperty("football.agent.keyFile",old);java.nio.file.Files.deleteIfExists(dir.resolve("master.key"));java.nio.file.Files.deleteIfExists(dir);}
 }
 @Test public void pauseAndTakeoverRetainTheExactMandateAcrossResume()throws Exception{
  for(String action:Arrays.asList("pause","takeover")){
   Fixture f=new Fixture();String mandate=AgentMandateTest.mandate().toString();f.repo.run.requirementsJson=mandate;f.repo.run.requirementsSequence=f.repo.run.lastUserSequence;f.pending();
   f.store.control("agent-test",f.actor,action);assertNull(f.repo.run.pendingApprovalId);assertEquals("INVALIDATED",f.repo.approval.status);
   f.store.control("agent-test",f.actor,"resume");assertEquals(mandate,f.repo.run.requirementsJson);assertEquals(f.repo.run.lastUserSequence,f.repo.run.requirementsSequence);assertEquals(0,f.trade.committed);assertEquals(0,f.trade.prepared);
  }
 }
 @Test public void providerNetworkFailureRetainsRequirementsAndCanResume()throws Exception{
  Fixture f=new Fixture();String mandate=AgentMandateTest.mandate().toString();f.repo.run.requirementsJson=mandate;f.repo.run.requirementsSequence=f.repo.run.lastUserSequence;
  AgentStore.Work work=f.store.claim("agent-test",f.actor);f.store.failed("agent-test",work.lease,f.actor,null,"AGENT_PROVIDER_ERROR","连接暂不可用");assertEquals("ERROR",f.repo.run.status);assertNull(f.repo.run.leaseId);
  f.store.control("agent-test",f.actor,"resume");assertEquals(mandate,f.repo.run.requirementsJson);assertNotNull(f.store.claim("agent-test",f.actor));assertEquals(0,f.trade.committed);
 }
 @Test public void oldFailureCannotOverwriteResumedWork()throws Exception{
  Fixture f=new Fixture();AgentStore.Work old=f.store.claim("agent-test",f.actor);f.store.control("agent-test",f.actor,"pause");f.store.control("agent-test",f.actor,"resume");AgentStore.Work current=f.store.claim("agent-test",f.actor);int messages=f.repo.messages.size();
  f.store.failed("agent-test",old.lease,f.actor,null,"AGENT_PROVIDER_ERROR","late timeout");assertEquals("RUNNING",f.repo.run.status);assertEquals(current.lease,f.repo.run.leaseId);assertEquals(messages,f.repo.messages.size());
 }
 @Test public void committedToolResponseLossDoesNotPrepareTwice()throws Exception{
  Fixture f=new Fixture();AgentStore.Work work=f.store.claim("agent-test",f.actor);f.store.finish("agent-test",work.lease,f.actor,reply("{\"role\":\"assistant\",\"tool_calls\":[{\"id\":\"call\",\"function\":{\"name\":\"prepare_trade\",\"arguments\":\"{}\"}}]}"),null);
  f.store.failed("agent-test",work.lease,f.actor,null,"AGENT_EXECUTION_FAILED","response lost");assertEquals(1,f.trade.prepared);assertEquals("READY",f.repo.run.status);assertEquals(1,f.repo.steps.size());
 }
 @Test public void completedSettlementSurvivesPauseTakeoverAndLostResponse()throws Exception{
  Fixture f=new Fixture();f.pending();f.store.confirm("agent-test","approval",f.actor,true);int messages=f.repo.messages.size();f.store.control("agent-test",f.actor,"pause");f.store.control("agent-test",f.actor,"takeover");f.store.confirm("agent-test","approval",f.actor,true);
  assertEquals(1,f.trade.committed);assertEquals("COMPLETED",f.repo.run.status);assertEquals(messages,f.repo.messages.size());
 }
 @Test public void messageCorrelationAllowsReadOnlyRecoveryOfLostAcknowledgment()throws Exception{
  Fixture f=new Fixture();JsonNode view=Json.MAPPER.valueToTree(f.store.view("agent-test",f.actor));assertEquals("message-1",view.path("messages").get(0).path("clientMessageId").asText());assertFalse(view.toString().contains("opaque"));
 }
 @Test public void resumeIsAnExecutionEventRatherThanAnAssistantClaimOrNewAuthority()throws Exception{
  Fixture f=new Fixture();long sequence=f.repo.run.lastUserSequence;f.pending();f.store.control("agent-test",f.actor,"pause");f.store.control("agent-test",f.actor,"resume");AgentStore.Work work=f.store.claim("agent-test",f.actor);
  assertTrue(work.state.path("resumeRequested").asBoolean());JsonNode last=work.messages.get(work.messages.size()-1);assertEquals("user",last.path("role").asText());assertTrue(last.path("content").asText().contains("trade_read(resource=context)"));assertEquals(sequence,f.repo.run.lastUserSequence);assertEquals("system",f.repo.messages.get(f.repo.messages.size()-1).role);
 }
 static void recoveryPlan(Fixture f,String action){
  f.repo.run.requirementsJson=AgentMandateTest.mandate().toString();f.repo.run.requirementsSequence=f.repo.run.lastUserSequence;f.pending();AgentStep s=new AgentStep();s.toolName="request_confirmation";s.status="SUCCEEDED";s.sequenceNumber=f.repo.run.nextSequence;s.argumentsJson=Json.stringify(Json.map("action",action,"targetId","offer"));f.repo.steps.add(s);
 }
 @Test public void resumeRestoresANewRevalidatedCardWithoutRepeatingPreparation()throws Exception{
  Fixture f=new Fixture();recoveryPlan(f,"settle");String original=f.repo.run.requirementsJson;AgentApproval old=f.repo.approval;f.trade.recovery="PENDING";f.store.control("agent-test",f.actor,"pause");f.store.control("agent-test",f.actor,"resume");
  assertEquals("WAITING_CONFIRMATION",f.repo.run.status);assertNotEquals(old.id,f.repo.run.pendingApprovalId);assertEquals("INVALIDATED",old.status);assertEquals(original,f.repo.run.requirementsJson);assertEquals(0,f.trade.prepared);assertEquals(0,f.trade.committed);assertEquals("restored_confirmation",f.repo.steps.get(1).toolName);
 }
 @Test public void resumeReconcilesManualCompletionWithoutRunningAnyPayment()throws Exception{
  for(String action:Arrays.asList("settle","return","buyout","pay_obligation","settle_clause","exercise_clause")){
   Fixture f=new Fixture();recoveryPlan(f,action);f.trade.recovery="COMPLETED";f.store.control("agent-test",f.actor,"takeover");f.store.control("agent-test",f.actor,"resume");assertEquals("COMPLETED",f.repo.run.status);assertNull(f.repo.run.pendingApprovalId);assertEquals(0,f.trade.committed);assertEquals(0,f.trade.prepared);assertEquals("recovered_manual_completion",f.repo.steps.get(1).toolName);
  }
 }
 @Test public void insufficientBudgetOnResumeWaitsForInputWithoutAnImpossibleCard()throws Exception{
  Fixture f=new Fixture();recoveryPlan(f,"settle");String mandate=f.repo.run.requirementsJson;
  f.trade.snapshot.set("executionBlocker",Json.MAPPER.valueToTree(Json.map("code","INSUFFICIENT_BUDGET","message","可用预算不足，缺口 20.00 GBP")));
  f.store.control("agent-test",f.actor,"pause");f.store.control("agent-test",f.actor,"resume");
  assertEquals("WAITING_INPUT",f.repo.run.status);assertNull(f.repo.run.pendingApprovalId);assertEquals(mandate,f.repo.run.requirementsJson);assertEquals(0,f.trade.committed);
  assertTrue(f.repo.messages.get(f.repo.messages.size()-1).text.contains("20.00 GBP"));
 }
 @Test public void modelCannotKeepRunningAfterBlockedConfirmation()throws Exception{
  Fixture f=new Fixture();AgentStore.Work w=f.store.claim("agent-test",f.actor);
  f.trade.snapshot.set("executionBlocker",Json.MAPPER.valueToTree(Json.map("code","PLAYER_RESERVED","message","交换球员被占用")));
  f.store.finish("agent-test",w.lease,f.actor,reply("{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{\"id\":\"c\",\"function\":{\"name\":\"request_confirmation\",\"arguments\":\"{\\\"action\\\":\\\"settle\\\",\\\"targetId\\\":\\\"offer\\\"}\"}}]}"),null);
  assertEquals("WAITING_INPUT",f.repo.run.status);assertNull(f.repo.run.pendingApprovalId);assertNull(f.store.claim("agent-test",f.actor));assertEquals(0,f.trade.committed);
 }
 @Test public void budgetConflictInvalidatesCardAndRecoveryPreservesMandate()throws Exception{
  Fixture f=new Fixture();recoveryPlan(f,"settle");String mandate=f.repo.run.requirementsJson;
  f.trade.snapshot.set("executionBlocker",Json.MAPPER.valueToTree(Json.map("code","INSUFFICIENT_BUDGET","message","预算不足")));
  f.store.confirm("agent-test","approval",f.actor,true);assertEquals("STALE",f.repo.approval.status);assertEquals("WAITING_INPUT",f.repo.run.status);assertEquals(0,f.trade.committed);
  f.store.control("agent-test",f.actor,"resume");assertNull(f.repo.run.pendingApprovalId);assertEquals(mandate,f.repo.run.requirementsJson);
  f.trade.snapshot.remove("executionBlocker");f.store.control("agent-test",f.actor,"resume");assertEquals("WAITING_CONFIRMATION",f.repo.run.status);assertEquals(mandate,f.repo.run.requirementsJson);assertEquals(0,f.trade.committed);
 }
 @Test public void resumeCannotRestoreACardFromBeforeNewUserInstructions()throws Exception{
  Fixture f=new Fixture();recoveryPlan(f,"settle");f.trade.recovery="PENDING";f.store.userMessage("agent-test",f.actor,json("{\"text\":\"不买了，先分析\",\"clientId\":\"changed\"}"));f.store.control("agent-test",f.actor,"pause");f.store.control("agent-test",f.actor,"resume");assertEquals("READY",f.repo.run.status);assertNull(f.repo.run.pendingApprovalId);assertEquals(1,f.repo.steps.size());
 }
 @Test public void textConfirmationCannotApproveAnUnseenReplacementCard()throws Exception{
  Fixture f=new Fixture();f.pending();
  for(String text:Arrays.asList("确认成交","确认执行","确认这笔交易"))try{f.store.userMessage("agent-test",f.actor,Json.MAPPER.valueToTree(Json.map("text",text,"clientId","missing")));fail();}catch(DomainException e){assertEquals("VERSION_CONFLICT",e.code);}
  f.repo.run.pendingApprovalId="replacement";try{f.store.userMessage("agent-test",f.actor,json("{\"text\":\"确认成交\",\"clientId\":\"stale\",\"approvalId\":\"approval\"}"));fail();}catch(DomainException e){assertEquals("VERSION_CONFLICT",e.code);}assertEquals(0,f.trade.committed);
 }
 @Test public void concurrentConfirmationOfCompletedTargetReconcilesWithoutASecondCommit()throws Exception{
  Fixture f=new Fixture();f.pending();f.trade.recovery="COMPLETED";f.store.confirm("agent-test","approval",f.actor,true);f.store.confirm("agent-test","approval",f.actor,true);assertEquals(0,f.trade.committed);assertEquals("ALREADY_COMPLETED",f.repo.approval.status);assertEquals("COMPLETED",f.repo.run.status);assertNull(f.repo.run.pendingApprovalId);assertEquals("recovered_concurrent_completion",f.repo.steps.get(0).toolName);
 }
 @Test public void changedTargetInvalidatesCardAndAllowsExplicitRecheck()throws Exception{
  Fixture f=new Fixture();recoveryPlan(f,"settle");f.trade.recovery="CHANGED";f.store.confirm("agent-test","approval",f.actor,true);assertEquals("STALE",f.repo.approval.status);assertTrue(Json.MAPPER.valueToTree(f.store.view("agent-test",f.actor)).path("canRecheck").asBoolean());assertEquals(0,f.trade.committed);
  f.trade.recovery="PENDING";f.store.control("agent-test",f.actor,"resume");assertEquals("WAITING_CONFIRMATION",f.repo.run.status);assertEquals(0,f.trade.committed);
 }
 @Test public void repeatedTextAcknowledgmentDoesNotRestartACompletedTask()throws Exception{
  Fixture f=new Fixture();f.pending();f.store.userMessage("agent-test",f.actor,json("{\"text\":\"确认成交\",\"clientId\":\"first\",\"approvalId\":\"approval\"}"));int count=f.repo.messages.size();f.store.userMessage("agent-test",f.actor,json("{\"text\":\"确认成交\",\"clientId\":\"second\",\"approvalId\":\"approval\"}"));assertEquals(count,f.repo.messages.size());assertEquals(1,f.trade.committed);assertEquals("COMPLETED",f.repo.run.status);
 }
}
