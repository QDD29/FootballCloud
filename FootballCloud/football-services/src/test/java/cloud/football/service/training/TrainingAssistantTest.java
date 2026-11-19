package cloud.football.service.training;
import cloud.football.contracts.*;import cloud.football.domain.DomainException;import cloud.football.persistence.agent.AgentSettings;import cloud.football.service.agent.*;import cloud.football.service.identity.IdentityServiceBean;import cloud.football.service.support.Json;
import org.junit.Test;import static org.junit.Assert.*;import com.fasterxml.jackson.databind.JsonNode;import com.fasterxml.jackson.databind.node.*;import java.lang.reflect.*;import java.util.*;
public class TrainingAssistantTest {
 static void set(Object target,String field,Object value)throws Exception{Field f=target.getClass().getDeclaredField(field);f.setAccessible(true);f.set(target,value);}
 static class Training extends TrainingServiceBean {List<String> paths=new ArrayList<>();boolean active,deny;public ApiResponse handle(ApiRequest q,Actor a){assertEquals("GET",q.method);paths.add(q.path);if(deny)throw new DomainException("FORBIDDEN","不是你的存档");if(q.path.endsWith("preview"))return Json.ok(q,Json.map("direction",q.parameter("direction"),"tier",q.parameter("tier"),"previewHash","server-hash"));if(q.path.endsWith("/training"))return Json.ok(q,active?Arrays.asList(Json.map("status","ACTIVE")):Collections.emptyList());return Json.ok(q,Json.map("source","SIMULATED"));}}
 static class Model extends AgentModelGateway {int calls;String prompt;public Reply complete(AgentSettings s,String system,ArrayNode messages,ArrayNode tools){calls++;prompt=system;ObjectNode m=Json.MAPPER.createObjectNode();m.putArray("tool_calls").addObject().putObject("function").put("name","propose_training").put("arguments","{\"direction\":\"PASSING\",\"tier\":\"MEDIUM\",\"explanation\":\"改善传球\"}");return new Reply(m,0,0);}}
 static class Settings extends AgentStore {public AgentSettings authorizedSettings(Actor a,String t,JsonNode b){return new AgentSettings();}}
 static class Identity extends IdentityServiceBean {boolean expired;public Actor requireSession(String t,String id){if(expired)throw new DomainException("UNAUTHENTICATED","已过期");return new Actor(id,id,"USER",false);}}
 private TrainingAssistant fixture(Training t,Model m,Identity i)throws Exception{TrainingAssistant a=new TrainingAssistant();set(a,"training",t);set(a,"settings",new Settings());set(a,"model",m);set(a,"identity",i);return a;}
 private ApiRequest request(){ApiRequest r=new ApiRequest();r.method="POST";r.path="/me/lineup-saves/save/training/assistant";r.body="{\"message\":\"帮我提升传球\",\"playerId\":\"p1\"}";r.sessionToken="session";return r;}
 private Actor actor(){return new Actor("alice","alice","USER",false);}
 @Test public void proposalUsesServerPreviewWithoutAnyWrites()throws Exception{Training t=new Training();Model m=new Model();ApiResponse response=fixture(t,m,new Identity()).handle(request(),actor());JsonNode data=Json.MAPPER.readTree(response.json).path("data");assertEquals("server-hash",data.path("preview").path("previewHash").asText());assertEquals(1,m.calls);assertEquals(5,t.paths.size());}
 @Test public void promptIgnoresPotentialAndPrioritizesRelevantKnownNumbers()throws Exception{
  Training t=new Training();Model m=new Model();fixture(t,m,new Identity()).handle(request(),actor());
  assertTrue(m.prompt.contains("忽略球员的潜力（potential）值"));assertTrue(m.prompt.contains("不以潜力高低决定训练方向、优先级、成长空间或能力上限"));
  assertTrue(m.prompt.contains("与用户本次问题相关且标记为已知或可用"));assertTrue(m.prompt.contains("不主动罗列其他缺失项"));assertTrue(m.prompt.contains("只有关键数据不足"));assertTrue(m.prompt.contains("真实的0也是可用数值"));
  assertTrue(m.prompt.contains("你无权开始、完成训练或修改数据库"));assertTrue(m.prompt.contains("ready=true表示已经到期"));
 }
 @Test public void activeTrainingSuppressesNewProposal()throws Exception{Training t=new Training();t.active=true;JsonNode data=Json.MAPPER.readTree(fixture(t,new Model(),new Identity()).handle(request(),actor()).json).path("data");assertTrue(data.path("preview").isNull());assertFalse(data.path("requiresConfirmation").asBoolean());}
 @Test public void checksOwnershipBeforeCallingModel()throws Exception{Training t=new Training();t.deny=true;Model m=new Model();try{fixture(t,m,new Identity()).handle(request(),actor());fail();}catch(DomainException e){assertEquals("FORBIDDEN",e.code);}assertEquals(0,m.calls);}
 @Test public void sessionExpiryDuringModelCallDoesNotReturnPlan()throws Exception{Identity i=new Identity();i.expired=true;try{fixture(new Training(),new Model(),i).handle(request(),actor());fail();}catch(DomainException e){assertEquals("UNAUTHENTICATED",e.code);}}
}
