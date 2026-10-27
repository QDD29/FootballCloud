package cloud.football.service.agent;

import cloud.football.contracts.*;
import cloud.football.persistence.agent.AgentSettings;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class BuyNegotiationConversationTest {
 static class Model extends AgentModelGateway {
  List<JsonNode> inputs=new ArrayList<JsonNode>();List<Boolean> opponent=new ArrayList<Boolean>();
  @Override public Reply complete(AgentSettings settings,String system,ArrayNode messages,ArrayNode tools){
   JsonNode in=AgentModelGateway.parse(messages.get(0).path("content").asText());inputs.add(in);boolean other=system.contains("独立的模拟交易对手");opponent.add(other);
   String action=other?"ANSWER":"QUESTION";ObjectNode terms=BuyNegotiationPolicyTest.json(other?"{}":"{\"fee\":\"1300.00\"}");
   if(other&&in.has("submittedProposal")){action="ACCEPT";terms=BuyNegotiationPolicyTest.json("{}");}
   ObjectNode output=BuyNegotiationPolicyTest.json("{}");output.put("action",action).put("reason","PRICE").set("terms",terms);
   ObjectNode message=BuyNegotiationPolicyTest.json("{}");message.putArray("tool_calls").addObject().putObject("function").put("name",other?"opponent_decision":"buyer_turn").put("arguments",output.toString());return new Reply(message,0,0);
  }
 }
 static void step(BuyNegotiationLifecycleTest.Fixture f,Model model)throws Exception{BuyNegotiationService service=new BuyNegotiationService();BuyNegotiationLifecycleTest.inject(service,"store",f.store);BuyNegotiationLifecycleTest.inject(service,"model",model);ApiRequest r=new ApiRequest();r.path="/agent/negotiations/neg-test/step";r.method="POST";r.sessionToken="token";r.body="{}";service.handle(r,f.actor);}
 @Test public void bareQuoteIsSubmittedOnceWithoutBeingMisreadAsSmallTalk()throws Exception{BuyNegotiationLifecycleTest.Fixture f=new BuyNegotiationLifecycleTest.Fixture();f.repo.n.control="HUMAN";f.repo.n.requestsJson="[{\"text\":\"1100\",\"status\":\"PENDING\"}]";Model model=new Model();step(f,model);assertEquals(1,model.inputs.size());assertTrue(model.opponent.get(0));assertEquals("1100.00",model.inputs.get(0).path("submittedProposal").path("fee").asText());assertEquals(1,f.transfers.applied);assertEquals(0,f.transfers.settled);}
 @Test public void unaffordableBareQuoteGetsPrivateFeedbackWithoutAnyModelOrOfferWrite()throws Exception{BuyNegotiationLifecycleTest.Fixture f=new BuyNegotiationLifecycleTest.Fixture();f.repo.n.control="HUMAN";f.repo.n.requestsJson="[{\"text\":\"2200\",\"status\":\"PENDING\"}]";Model model=new Model();step(f,model);assertTrue(model.inputs.isEmpty());assertEquals(0,f.transfers.applied);assertTrue(f.repo.n.dialogueJson.contains("未发送给对方"));assertEquals("DONE",BuyNegotiationStore.parse(f.repo.n.requestsJson).get(0).path("status").asText());}
 @Test public void followupCarriesEarlierAmountButCannotBecomeAQuoteOrEraseCounter()throws Exception{BuyNegotiationLifecycleTest.Fixture f=new BuyNegotiationLifecycleTest.Fixture();f.repo.n.control="HUMAN";f.repo.n.counterJson="{\"fee\":\"1500.00\"}";f.repo.n.requestsJson="[{\"text\":\"1300\",\"status\":\"DONE\"},{\"text\":\"这个金额能接受吗\",\"status\":\"PENDING\"}]";Model model=new Model();step(f,model);assertEquals(2,model.inputs.size());assertTrue(model.inputs.get(0).path("recentUserMessages").toString().contains("1300"));assertEquals("1300.00",model.inputs.get(1).path("questionedTerms").path("fee").asText());assertTrue(model.inputs.get(1).path("questionOnly").asBoolean());assertFalse(model.inputs.get(1).has("submittedProposal"));assertFalse(model.inputs.get(1).has("recentUserMessages"));assertEquals("1500.00",BuyNegotiationStore.parse(f.repo.n.counterJson).path("fee").asText());assertEquals(0,f.transfers.applied);assertEquals(0,f.transfers.settled);assertTrue(f.repo.n.dialogueJson.contains("1,300.00"));}
 @Test public void sufficientAuthorizationCannotOverrideInsufficientAccountCash()throws Exception{BuyNegotiationLifecycleTest.Fixture f=new BuyNegotiationLifecycleTest.Fixture();f.repo.n.control="HUMAN";f.sim.f.cashBalance=new java.math.BigDecimal("1000");f.repo.n.requestsJson="[{\"text\":\"1600\",\"status\":\"PENDING\"}]";Model model=new Model();step(f,model);assertTrue(model.inputs.isEmpty());assertEquals(0,f.transfers.applied);assertTrue(f.repo.n.dialogueJson.contains("970.00"));assertTrue(f.repo.n.dialogueJson.contains("账户可用预算"));}
 @Test public void rapidAmountAndQuestionCannotBeSubmittedAsAnOfferByTheModel()throws Exception{BuyNegotiationLifecycleTest.Fixture f=new BuyNegotiationLifecycleTest.Fixture();f.repo.n.control="HUMAN";f.repo.n.counterJson="{\"fee\":\"1500.00\"}";f.repo.n.requestsJson="[{\"text\":\"1300\",\"stage\":\"CLUB\",\"status\":\"PENDING\"},{\"text\":\"这个金额能接受吗老弟\",\"stage\":\"CLUB\",\"status\":\"PENDING\"}]";Model model=new Model();step(f,model);assertEquals(1,model.inputs.size());assertTrue(model.opponent.get(0));assertTrue(model.inputs.get(0).path("questionOnly").asBoolean());assertEquals("1300.00",model.inputs.get(0).path("questionedTerms").path("fee").asText());assertEquals(0,f.transfers.applied);assertEquals(0,f.repo.n.clubRounds);for(JsonNode r:BuyNegotiationStore.parse(f.repo.n.requestsJson))assertEquals("DONE",r.path("status").asText());assertTrue(f.repo.n.dialogueJson.contains("1,300.00"));}
}
