package cloud.football.service.agent;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.node.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AgentProviderFailureTest {
 @Test public void failedWebQuotaStopsInsteadOfAutomaticallyCallingTheModelAgain()throws Exception {
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();f.repo.run.requirementsJson="{\"summary\":\"keep original terms\"}";AgentStore.Work w=f.store.claim("agent-test",f.actor);
  f.store.failed("agent-test",w.lease,f.actor,AgentLifecycleTest.reply("{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{\"id\":\"w\",\"function\":{\"name\":\"web_search\",\"arguments\":\"{\\\"query\\\":\\\"Diego Leon profile\\\"}\"}}]}"),"AGENT_PROVIDER_ERROR","供应商账户余额不足（HTTP 402）");
  assertEquals("ERROR",f.repo.run.status);assertNull(f.repo.run.leaseId);assertEquals(0,f.trade.committed);assertEquals("{\"summary\":\"keep original terms\"}",f.repo.run.requirementsJson);
 }
 @Test public void aTruncatedButSyntacticallyCompleteToolCallMustNotExecute(){
  ObjectNode response=Json.MAPPER.createObjectNode();ObjectNode choice=response.putArray("choices").addObject().put("finish_reason","length");choice.putObject("message").putArray("tool_calls").addObject().put("id","partial").putObject("function").put("name","prepare_trade").put("arguments","{\"operation\":\"create\",\"terms\":{}}");
  try{AgentModelGateway.decode("DEEPSEEK",response);fail("truncated response must fail closed even when its JSON parses");}catch(DomainException expected){}
 }
 @Test public void allInterruptedFinishReasonsAndErrorEnvelopesFailClosed(){
  for(String reason:new String[]{"length","content_filter","insufficient_system_resource","aborted","unknown_status"}){
   ObjectNode b=Json.MAPPER.createObjectNode();b.putArray("choices").addObject().put("finish_reason",reason).putObject("message").put("content","do not trust this text");try{AgentModelGateway.decode("DEEPSEEK",b);fail(reason);}catch(DomainException e){assertEquals("AGENT_PROVIDER_RESPONSE_INVALID",e.code);}
  }
  try{AgentModelGateway.decode("DEEPSEEK",Json.MAPPER.createObjectNode().putObject("error").put("message","remote secret"));fail();}catch(DomainException expected){}
 }
 @Test public void providerFailureMetadataSurvivesReadAndBlocksEarlyResume()throws Exception{
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();f.repo.run.requirementsJson="{\"summary\":\"original\"}";AgentStore.Work w=f.store.claim("agent-test",f.actor);long retry=System.currentTimeMillis()+30000;f.store.failed("agent-test",w.lease,f.actor,null,"AGENT_PROVIDER_RATE_LIMITED","wait",retry,429);
  assertEquals("ERROR",f.repo.run.status);assertNull(f.repo.run.leaseId);com.fasterxml.jackson.databind.JsonNode view=Json.MAPPER.valueToTree(f.store.view("agent-test",f.actor));assertEquals(retry,view.path("providerFailure").path("retryAt").asLong());assertFalse(view.path("providerFailure").path("canRetry").asBoolean());
  try{f.store.control("agent-test",f.actor,"resume");fail();}catch(DomainException e){assertEquals("AGENT_PROVIDER_RATE_LIMITED",e.code);}assertEquals("ERROR",f.repo.run.status);assertEquals("{\"summary\":\"original\"}",f.repo.run.requirementsJson);
 }
 @Test public void replayedStepAfterAProviderFailureDoesNotClaimWork()throws Exception{
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();AgentStore.Work work=f.store.claim("agent-test",f.actor);f.store.failed("agent-test",work.lease,f.actor,null,"AGENT_PROVIDER_BALANCE","quota");assertNull(f.store.claim("agent-test",f.actor));int messages=f.repo.messages.size();f.store.failed("agent-test",work.lease,f.actor,null,"AGENT_PROVIDER_BALANCE","quota");assertEquals(messages,f.repo.messages.size());f.store.control("agent-test",f.actor,"resume");assertEquals("READY",f.repo.run.status);assertNotNull(f.store.claim("agent-test",f.actor));assertEquals(0,f.trade.committed);
 }
 @Test public void pausingOrEditingCannotBypassProviderCooldown()throws Exception{
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();f.repo.run.requirementsJson="{\"summary\":\"original\"}";AgentStore.Work w=f.store.claim("agent-test",f.actor);f.store.failed("agent-test",w.lease,f.actor,null,"AGENT_PROVIDER_RATE_LIMITED","wait",System.currentTimeMillis()+30000,429);
  f.store.control("agent-test",f.actor,"pause");try{f.store.control("agent-test",f.actor,"resume");fail();}catch(DomainException e){assertEquals("AGENT_PROVIDER_RATE_LIMITED",e.code);}
  f.store.userMessage("agent-test",f.actor,AgentLifecycleTest.json("{\"text\":\"keep the budget but wait\",\"clientId\":\"new-conditions\"}"));assertEquals("ERROR",f.repo.run.status);assertEquals("{\"summary\":\"original\"}",f.repo.run.requirementsJson);assertTrue(f.repo.messages.stream().anyMatch(m->"new-conditions".equals(m.clientMessageId)));
  f.repo.run.status="READY";try{f.store.claim("agent-test",f.actor);fail();}catch(DomainException e){assertEquals("AGENT_PROVIDER_RATE_LIMITED",e.code);}assertNull(f.repo.run.leaseId);assertEquals(0,f.trade.committed);
 }
 @Test public void changingProviderConfigurationAllowsAnExplicitRecovery()throws Exception{
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();AgentStore.Work w=f.store.claim("agent-test",f.actor);f.store.failed("agent-test",w.lease,f.actor,null,"AGENT_PROVIDER_RATE_LIMITED","wait",System.currentTimeMillis()+30000,429);f.repo.settings.modelName="another-model";f.store.control("agent-test",f.actor,"resume");assertEquals("READY",f.repo.run.status);
 }
}
