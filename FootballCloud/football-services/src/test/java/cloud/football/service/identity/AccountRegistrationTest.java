package cloud.football.service.identity;
import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.persistence.identity.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import javax.ejb.EJBException;
import java.sql.SQLException;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AccountRegistrationTest {
 static class Repo extends IdentityRepository {
  List<UserAccount> users=new ArrayList<UserAccount>();List<WorkspaceMember> members=new ArrayList<WorkspaceMember>();List<UserSession> sessions=new ArrayList<UserSession>();String operation;boolean flushed;
  public UserAccount byName(String name){for(UserAccount u:users)if(u.username.equalsIgnoreCase(name))return u;return null;}
  public void save(UserAccount u){users.add(u);}public void save(WorkspaceMember m){members.add(m);}public void save(UserSession s){sessions.add(s);}
  public void lock(UserAccount u){}public void flush(){flushed=true;}
  public void audit(String actor,String action,String object,String request){operation=action;}
 }
 static void inject(Object target,String field,Object value)throws Exception{java.lang.reflect.Field f=target.getClass().getDeclaredField(field);f.setAccessible(true);f.set(target,value);}
 static IdentityServiceBean service(Repo repo,AccountRegistration registration)throws Exception{IdentityServiceBean s=new IdentityServiceBean();inject(s,"repo",repo);inject(s,"registration",registration);return s;}
 static AccountRegistration registration(Repo repo)throws Exception{AccountRegistration s=new AccountRegistration();inject(s,"repo",repo);return s;}
 static ApiRequest request(String method,String path,Object body){ApiRequest r=new ApiRequest();r.method=method;r.path=path;r.body=Json.stringify(body);r.requestId="registration-fixture";return r;}
 static Map<String,Object> body(String name,String password){return Json.map("username",name,"password",password,"confirmPassword",password);}
 static void invalid(IdentityServiceBean s,Map<String,Object> b)throws Exception{try{s.handle(request("POST","/registration",b),null);fail("Expected validation failure");}catch(DomainException e){assertEquals("INVALID_INPUT",e.code);}}

 @Test public void signupCreatesOnlyOrdinaryAccountAndPrivateWorkspaceThenCanLogin()throws Exception{
  Repo repo=new Repo();IdentityServiceBean s=service(repo,registration(repo));String password="fixture-password-123";
  ApiResponse result=s.handle(request("POST","/registration",body("New_Player",password)),null);assertEquals(200,result.status);
  JsonNode data=Json.MAPPER.readTree(result.json).path("data");assertTrue(data.path("registered").asBoolean());assertTrue(data.path("loginRequired").asBoolean());assertFalse(result.json.contains("password"));assertFalse(result.json.contains("sessionToken"));
  UserAccount u=repo.users.get(0);assertEquals("USER",u.role);assertTrue(u.active);assertFalse(u.mustChangePassword);assertNotEquals(password,u.passwordHash);assertTrue(Passwords.verify(password,u.passwordHash));assertTrue(repo.flushed);assertEquals("REGISTER_USER",repo.operation);assertEquals(0,repo.sessions.size());
  WorkspaceMember m=repo.members.get(0);assertEquals(u.id,m.userId);assertEquals("ws-"+u.id,m.workspaceId);assertEquals("OWNER",m.role);
  assertEquals(200,s.handle(request("POST","/session",Json.map("username","new_player","password",password)),null).status);assertEquals(1,repo.sessions.size());
 }
 @Test public void invalidNamesPasswordsAndRoleInjectionNeverCreateAnAccount()throws Exception{
  Repo repo=new Repo();IdentityServiceBean s=service(repo,registration(repo));
  invalid(s,body("bad name","fixture-password"));invalid(s,body("ok_name","short"));invalid(s,body("ok_name",String.join("",Collections.nCopies(129,"a"))));invalid(s,body("ok_name"," fixture-password"));
  Map<String,Object> b=body("ok_name","fixture-password");b.put("confirmPassword","different-password");invalid(s,b);
  b=body("ok_name","fixture-password");b.put("role","ADMIN");invalid(s,b);b=body("ok_name","fixture-password");b.put("active",true);invalid(s,b);
  assertTrue(repo.users.isEmpty());assertTrue(repo.members.isEmpty());
 }
 @Test public void duplicateNamesIncludingCaseAndConcurrentCollisionReturnConflict()throws Exception{
  Repo repo=new Repo();IdentityServiceBean s=service(repo,registration(repo));s.handle(request("POST","/registration",body("Existing","fixture-password")),null);
  assertEquals(409,s.handle(request("POST","/registration",body("eXISTING","another-password")),null).status);assertEquals(1,repo.users.size());
  AccountRegistration race=new AccountRegistration(){public UserAccount register(String n,String p,String c,String id){throw new EJBException(new SQLException("duplicate fixture","23000",1062));}};
  assertEquals(409,service(new Repo(),race).handle(request("POST","/registration",body("RaceUser","fixture-password")),null).status);
  assertFalse(AccountRegistration.duplicate(new SQLException("connection failure","08001",0)));
 }
 @Test public void signedInUsersCannotSignupAndGetDoesNotCreateAccounts()throws Exception{
  Repo repo=new Repo();IdentityServiceBean s=service(repo,registration(repo));assertEquals(200,s.handle(request("GET","/registration",Json.map()),null).status);assertTrue(repo.users.isEmpty());
  try{s.handle(request("POST","/registration",body("OtherUser","fixture-password")),new Actor("id","name","USER",false));fail();}catch(DomainException e){assertEquals("FORBIDDEN",e.code);}assertTrue(repo.users.isEmpty());
 }
}
