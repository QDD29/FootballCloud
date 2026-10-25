package cloud.football.service.agent;
import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.*;
import cloud.football.service.identity.IdentityServiceBean;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentAuthorizationTest {
 static class Session extends IdentityServiceBean {
  boolean valid=true;int checks;
  public Actor resolve(String token){return valid?new Actor("owner","user","USER",false):null;}
  public Actor requireSession(String token,String owner){checks++;if(!valid||!"owner".equals(owner))throw new DomainException("UNAUTHENTICATED","expired");return resolve(token);}
 }
 static class Permission extends AgentLifecycleTest.Trades {
  boolean allowed=true;int checked;
  public void authorize(AgentRun run,Actor actor){checked++;if(!allowed)throw new DomainException("FORBIDDEN","revoked");}
 }
 @Test public void expiredOrRevokedSessionCannotConsumeConfirmation()throws Exception {
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();f.pending();Session auth=new Session();Permission trade=new Permission();AgentLifecycleTest.inject(f.store,"identity",auth);AgentLifecycleTest.inject(f.store,"trade",trade);auth.valid=false;
  try{f.store.write("agent-test","approval",f.actor,"expired","confirm",Json.MAPPER.createObjectNode());fail();}catch(DomainException e){assertEquals("UNAUTHENTICATED",e.code);}
  assertEquals(0,trade.committed);assertEquals("PENDING",f.repo.approval.status);assertEquals("WAITING_CONFIRMATION",f.repo.run.status);
  auth.valid=true;f.store.write("agent-test","approval",f.actor,"new","confirm",Json.MAPPER.createObjectNode());assertEquals(1,trade.committed);
 }
 @Test public void missingPermissionDeniesBeforeModelClaimAndPreservesConditions()throws Exception {
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();Session auth=new Session();Permission trade=new Permission();trade.allowed=false;AgentLifecycleTest.inject(f.store,"identity",auth);AgentLifecycleTest.inject(f.store,"trade",trade);f.repo.run.requirementsJson="{\"summary\":\"original\"}";
  try{f.store.authorizedClaim("agent-test",f.actor,"token");fail();}catch(DomainException e){assertEquals("FORBIDDEN",e.code);}
  assertEquals("READY",f.repo.run.status);assertNull(f.repo.run.leaseId);assertEquals("{\"summary\":\"original\"}",f.repo.run.requirementsJson);
 }
 @Test public void otherOwnerCannotReadOrWriteEvenAsAdmin()throws Exception {
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();Actor other=new Actor("other","admin","ADMIN",false);
  for(String action:new String[]{"view","messages","control","confirm"})try{
   if(action.equals("view"))f.store.view("agent-test",other);else if(action.equals("messages"))f.store.userMessage("agent-test",other,AgentLifecycleTest.json("{\"text\":\"test\",\"clientId\":\"x\"}"));else if(action.equals("control"))f.store.control("agent-test",other,"pause");else f.store.confirm("agent-test","approval",other,true);fail(action);
  }catch(DomainException e){assertEquals("NOT_FOUND",e.code);}
  assertEquals(0,f.trade.committed);
 }
 @Test public void expiryWhileModelRunsPausesWithoutPersistingReplyOrRequirements()throws Exception {
  final AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();final Session auth=new Session();Permission trade=new Permission();AgentLifecycleTest.inject(f.store,"identity",auth);AgentLifecycleTest.inject(f.store,"trade",trade);f.repo.run.requirementsJson="{\"summary\":\"keep\"}";
  AgentServiceBean service=new AgentServiceBean();AgentLifecycleTest.inject(service,"store",f.store);AgentLifecycleTest.inject(service,"identity",auth);AgentLifecycleTest.inject(service,"model",new AgentModelGateway(){public Reply complete(AgentSettings settings,String system,ArrayNode messages,ArrayNode tools){auth.valid=false;return AgentLifecycleTest.reply("{\"role\":\"assistant\",\"content\":\"late private response\"}");}});
  ApiRequest request=new ApiRequest();request.method="POST";request.path="/agent/runs/agent-test/step";request.sessionToken="token";
  try{service.handle(request,f.actor);fail();}catch(DomainException e){assertEquals("UNAUTHENTICATED",e.code);}
  assertEquals("PAUSED",f.repo.run.status);assertNull(f.repo.run.leaseId);assertEquals("{\"summary\":\"keep\"}",f.repo.run.requirementsJson);assertEquals(0,trade.prepared);for(AgentMessage m:f.repo.messages)assertNotEquals("late private response",m.text);
 }
 @Test public void leaseCleanupCannotAffectAnotherOwnerOrNewerWork()throws Exception {
  AgentLifecycleTest.Fixture f=new AgentLifecycleTest.Fixture();AgentStore.Work work=f.store.claim("agent-test",f.actor);f.store.abandon("agent-test",work.lease,new Actor("other","other","ADMIN",false));assertEquals("RUNNING",f.repo.run.status);f.store.abandon("agent-test","old-lease",f.actor);assertEquals("RUNNING",f.repo.run.status);f.store.abandon("agent-test",work.lease,f.actor);assertEquals("PAUSED",f.repo.run.status);
 }
}
