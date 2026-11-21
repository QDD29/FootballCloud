package cloud.football.service.agent;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.AgentSettings;
import cloud.football.persistence.agent.AgentMessage;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentProtocolTest {
 private static JsonNode json(String s){return AgentModelGateway.parse(s);}
 private AgentSettings config(String provider){AgentSettings s=new AgentSettings();s.provider=provider;s.modelName="model-test";return s;}
 @Test public void lunaChatUsesCompletionLimitAndDisablesReasoningOnlyForTools(){
  AgentSettings luna=config("OPENAI_CHAT");luna.modelName="gpt-6-luna";
  ArrayNode empty=Json.MAPPER.createArrayNode();
  JsonNode text=AgentModelGateway.encode(luna,"system",empty,empty);
  assertEquals(4096,text.path("max_completion_tokens").asInt());
  assertFalse(text.has("max_tokens"));
  assertFalse(text.has("reasoning_effort"));
  assertFalse(text.has("parallel_tool_calls"));
  JsonNode withTools=AgentModelGateway.encode(luna,"system",empty,AgentTools.schemas());
  assertEquals("none",withTools.path("reasoning_effort").asText());
  assertFalse(withTools.path("parallel_tool_calls").asBoolean(true));
  assertFalse(AgentModelGateway.encode(config("OPENAI_CHAT"),"system",empty,AgentTools.schemas()).has("reasoning_effort"));
  assertEquals(4096,AgentModelGateway.encode(config("DEEPSEEK"),"system",empty,empty).path("max_tokens").asInt());
 }
 private ObjectNode call(){return (ObjectNode)json("{\"role\":\"assistant\",\"content\":\"\",\"tool_calls\":[{\"id\":\"call-1\",\"type\":\"function\",\"function\":{\"name\":\"trade_read\",\"arguments\":\"{\\\"resource\\\":\\\"context\\\"}\"}}]}");}

 @Test public void deepseekToolCycleUsesMatchingCallsAndVerifiedScouting()throws Exception{
  java.nio.file.Path directory=java.nio.file.Files.createTempDirectory("deepseek-protocol-");
  String previous=System.getProperty("football.agent.keyFile");
  System.setProperty("football.agent.keyFile",directory.resolve("master.key").toString());
  try{
   AgentScoutingLifecycleTest.Fixture fixture=new AgentScoutingLifecycleTest.Fixture();
   fixture.repo.settings.modelName="deepseek-flash";
   fixture.repo.settings.encryptedKey=AgentSecrets.encrypt("local-test-credential",AgentProviders.scope(fixture.repo.settings));
   fixture.store.userMessage("agent-test",fixture.actor,json("{\"text\":\"请先分析本队右后卫短板，再在一千万英镑预算内推荐两名外队右后卫，只分析。\",\"clientId\":\"deepseek-combined\"}"));
   AgentModelGateway gateway=new AgentModelGateway();
   final int[] calls={0};
   AgentLifecycleTest.inject(gateway,"http",new AgentHttp(){
    public JsonNode post(String url,java.util.Map<String,String> headers,JsonNode body){
     assertEquals("https://api.deepseek.com/chat/completions",url);
     assertEquals("Bearer local-test-credential",headers.get("Authorization"));
     assertEquals("deepseek-flash",body.path("model").asText());
     assertEquals("disabled",body.path("thinking").path("type").asText());
     assertTrue(body.path("tools").isArray());
     if(calls[0]++==0)return json("{\"choices\":[{\"finish_reason\":\"tool_calls\",\"message\":{\"role\":\"assistant\",\"content\":null,\"tool_calls\":[{\"id\":\"ds-call-1\",\"type\":\"function\",\"function\":{\"name\":\"trade_read\",\"arguments\":\"{\\\"resource\\\":\\\"candidates\\\",\\\"query\\\":{\\\"position\\\":\\\"RB\\\",\\\"simulatedValueMax\\\":\\\"5000000\\\"}}\"}}]}}],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":2}}");
     fail("combined scouting should complete from the verified candidate report");
     return null;
    }
   });
   AgentStore.Work work=fixture.store.claim("agent-test",fixture.actor);
   AgentModelGateway.Reply reply=gateway.complete(work.settings,"system",work.messages,AgentTools.schemas());
   assertEquals(10,reply.inputTokens);
   assertEquals("ds-call-1",reply.message.path("tool_calls").get(0).path("id").asText());
   fixture.store.finish("agent-test",work.lease,fixture.actor,reply,null);
   assertEquals("WAITING_INPUT",fixture.repo.run.status);
   assertTrue(fixture.last().text.contains("本队阵容与短板"));
   assertTrue(fixture.last().text.contains("外队候选"));
   assertEquals("10000000",AgentModelGateway.parse(fixture.repo.steps.get(0).argumentsJson).path("query").path("simulatedValueMax").asText());
   AgentMessage tool=null,assistant=null;
   for(AgentMessage message:fixture.repo.messages){
    if("tool".equals(message.role))tool=message;
    if("assistant".equals(message.role)&&message.wireJson!=null&&AgentModelGateway.parse(message.wireJson).has("tool_calls"))assistant=message;
   }
   assertNotNull(tool);assertNotNull(assistant);
   ArrayNode history=Json.MAPPER.createArrayNode();
   history.add(AgentModelGateway.parse(assistant.wireJson));history.add(AgentModelGateway.parse(tool.wireJson));
   JsonNode next=AgentModelGateway.encode(fixture.repo.settings,"system",history,AgentTools.schemas()).path("messages");
   assertEquals("ds-call-1",next.get(1).path("tool_calls").get(0).path("id").asText());
   assertEquals("ds-call-1",next.get(2).path("tool_call_id").asText());
   assertEquals("tool",next.get(2).path("role").asText());
   assertEquals(0,fixture.reads.prepared);assertEquals(0,fixture.reads.committed);
  }finally{
   if(previous==null)System.clearProperty("football.agent.keyFile");else System.setProperty("football.agent.keyFile",previous);
   java.nio.file.Files.deleteIfExists(directory.resolve("master.key"));java.nio.file.Files.deleteIfExists(directory);
  }
 }
 @Test public void deepseekUsesNonThinkingToolsAndNoLocalMetadata(){ArrayNode history=Json.MAPPER.createArrayNode();ObjectNode m=call();m.putArray("native");m.put("nativeProvider","GEMINI");history.add(m);JsonNode body=AgentModelGateway.encode(config("DEEPSEEK"),"system",history,AgentTools.schemas());assertEquals("disabled",body.path("thinking").path("type").asText());assertFalse(body.toString().contains("nativeProvider"));assertTrue(body.path("messages").get(1).path("content").isNull());assertTrue(body.path("tools").size()>3);}
 @Test public void responsesAndAnthropicDecodeFunctionCalls(){AgentModelGateway.Reply a=AgentModelGateway.decode("OPENAI",json("{\"output\":[{\"type\":\"function_call\",\"call_id\":\"c\",\"name\":\"trade_read\",\"arguments\":\"{}\"}],\"usage\":{\"input_tokens\":11,\"output_tokens\":3}}"));assertEquals(11,a.inputTokens);assertEquals("c",a.message.path("tool_calls").get(0).path("id").asText());AgentModelGateway.Reply b=AgentModelGateway.decode("ANTHROPIC",json("{\"content\":[{\"type\":\"tool_use\",\"id\":\"a\",\"name\":\"trade_read\",\"input\":{}}]}"));assertEquals("ANTHROPIC",b.message.path("nativeProvider").asText());}
 @Test public void geminiPreservesThoughtSignatureWithoutExposingItAsText(){AgentModelGateway.Reply reply=AgentModelGateway.decode("GEMINI",json("{\"candidates\":[{\"content\":{\"parts\":[{\"thought\":true,\"text\":\"private reasoning\"},{\"functionCall\":{\"id\":\"c\",\"name\":\"trade_read\",\"args\":{}},\"thoughtSignature\":\"signed-token\"}]}}]}"));assertEquals("",reply.message.path("content").asText());ArrayNode history=Json.MAPPER.createArrayNode().add(reply.message);JsonNode encoded=AgentModelGateway.encode(config("GEMINI"),"system",history,AgentTools.schemas());assertEquals("signed-token",encoded.path("contents").get(0).path("parts").get(1).path("thoughtSignature").asText());}
 @Test public void providerSwitchRebuildsToolCallsFromCanonicalMessages(){ObjectNode m=call();m.put("nativeProvider","OPENAI");m.putArray("native").addObject().put("type","function_call");ArrayNode history=Json.MAPPER.createArrayNode().add(m);assertEquals("tool_use",AgentModelGateway.encode(config("ANTHROPIC"),"",history,AgentTools.schemas()).path("messages").get(0).path("content").get(0).path("type").asText());assertEquals("trade_read",AgentModelGateway.encode(config("GEMINI"),"",history,AgentTools.schemas()).path("contents").get(0).path("parts").get(0).path("functionCall").path("name").asText());m.put("nativeProvider","ANTHROPIC");assertEquals("call-1",AgentModelGateway.encode(config("OPENAI"),"",history,AgentTools.schemas()).path("input").get(0).path("call_id").asText());}
 @Test public void malformedAndEmptyResponsesFailClosed(){for(String s:new String[]{"", "{", "{\"x\":1,\"x\":2}"}){try{json(s);fail();}catch(DomainException expected){}}try{AgentModelGateway.decode("DEEPSEEK",json("{\"choices\":[{\"message\":{\"tool_calls\":[{\"id\":\"x\",\"function\":{\"name\":\"trade_read\",\"arguments\":\"[]\"}}]}}]}"));fail();}catch(DomainException expected){}try{AgentModelGateway.decode("DEEPSEEK",json("{}"));fail();}catch(DomainException expected){}}
 @Test public void privateEndpointsAndCredentialUrlsAreRejected(){for(String u:new String[]{"http://api.example.com/v1","https://127.0.0.1","https://localhost","https://foo.local/v1","https://name:password@example.com","https://api.example.com?key=secret","https://api.example.com:8080","https://[::1]"}){try{AgentProviders.validateUrl(u,false);fail(u);}catch(DomainException expected){}}AgentProviders.validateUrl("https://api.example.com/v1",false);}
 @Test public void aesGcmBindsKeyToOwnerAndProvider()throws Exception{byte[] key=new byte[16];String cipher=AgentSecrets.seal("secret-test","owner-A|deepseek",key);assertFalse(cipher.contains("secret-test"));assertEquals("secret-test",AgentSecrets.open(cipher,"owner-A|deepseek",key));try{AgentSecrets.open(cipher,"owner-B|deepseek",key);fail();}catch(Exception expected){}String other=AgentSecrets.seal("secret-test","owner-A|deepseek",key);assertNotEquals(cipher,other);}
 @Test public void providerErrorsNeverEchoRemoteContent(){assertTrue(AgentHttp.remote(401).getMessage().contains("API Key"));assertTrue(AgentHttp.remote(429).getMessage().contains("限流"));}
 @Test public void advertisedClauseTemplatesMatchBusinessValidation(){JsonNode examples=AgentTools.tradeContract().path("clauseTemplates");assertEquals(5,examples.size());java.util.Iterator<String> keys=examples.fieldNames();while(keys.hasNext()){String key=keys.next();ArrayNode rows=Json.MAPPER.createArrayNode().add(examples.path(key));assertEquals(1,cloud.football.service.simulation.TradeExtrasRules.clauses(rows.toString(),"BUYOUT".equals(key)?"LOAN":"PERMANENT").size());}}
 @Test public void unavailableWebPageIsNotAnInvalidModel(){assertEquals("AGENT_FETCH_UNAVAILABLE",AgentHttp.remote(404,"https://api.deepseek.com/v1/tools/fetch").code);assertEquals("AGENT_FETCH_UNAVAILABLE",AgentHttp.remote(403,"https://api.deepseek.com/v1/tools/fetch").code);assertEquals("AGENT_WEB_TIMEOUT",AgentHttp.remote(504,"https://api.deepseek.com/v1/tools/fetch").code);assertEquals("AGENT_PROVIDER_ERROR",AgentHttp.remote(404,"https://api.deepseek.com/chat/completions").code);}
 @Test public void searchUsesSummaryWhenBodyIsEmptyAndKeepsUnknownDateEmpty(){JsonNode result=AgentModelGateway.webResult("web_search",json("{}"),json("{\"results\":[{\"title\":\"page\",\"url\":\"https://example.com\",\"content\":\"\",\"summary\":\"source summary\",\"date\":null}]}"));assertEquals("source summary",result.path("evidence").get(0).path("content").asText());assertEquals("",result.path("evidence").get(0).path("publishedAt").asText());assertEquals("UNVERIFIED",result.path("verification").asText());}
 @Test public void emptyFetchAndMalformedSearchAreNotReportedAsSuccess(){try{AgentModelGateway.webResult("web_fetch",json("{\"url\":\"https://example.com\"}"),json("{\"content\":\"\"}"));fail();}catch(DomainException e){assertEquals("AGENT_FETCH_UNAVAILABLE",e.code);}try{AgentModelGateway.webResult("web_search",json("{}"),json("{}"));fail();}catch(DomainException e){assertEquals("AGENT_PROVIDER_RESPONSE_INVALID",e.code);}assertEquals(0,AgentModelGateway.webResult("web_search",json("{}"),json("{\"results\":[]}")).path("evidence").size());}
 @Test public void fetchedPageCannotSmugglePrivateStateInQueryOrFragment(){
  for(String url:new String[]{"https://www.example.com/report?apiKey=synthetic-probe-secret","https://www.example.com/report#cash=5000000"}){
   try{AgentModelGateway.validatePublicPage(url);fail("private URL parameters must be rejected");}catch(DomainException expected){assertEquals("INVALID_INPUT",expected.code);}
  }
 }
}
