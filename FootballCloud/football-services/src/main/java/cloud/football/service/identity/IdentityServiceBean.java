// 用途：处理注册、登录、账号资料、会话及空间授权。
package cloud.football.service.identity;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.domain.identity.Passwords;import cloud.football.persistence.identity.*;import cloud.football.service.support.*;
import javax.ejb.*;import java.util.*;import com.fasterxml.jackson.databind.JsonNode;
@Stateless @LocalBean public class IdentityServiceBean implements DomainEndpoint {
 @EJB private IdentityRepository repo;
 @EJB private AccountRegistration registration;
 public Actor resolve(String token){if(token==null)return null;UserSession s=repo.session(Passwords.digest(token));if(s==null||s.revoked||s.expiresAt<=System.currentTimeMillis())return null;UserAccount u=repo.find(s.userId);if(u==null||!u.active)return null;return new Actor(u.id,u.username,u.role,u.mustChangePassword);}
 /** Held only inside short write transactions; account then session is also the revocation lock order. */
 public Actor requireSession(String token,String expectedId){
  if(token==null)throw new DomainException("UNAUTHENTICATED","登录已失效，请重新登录");
  UserSession s=repo.session(Passwords.digest(token));if(s==null)throw new DomainException("UNAUTHENTICATED","登录已失效，请重新登录");
  UserAccount u=repo.find(s.userId);if(u==null)throw new DomainException("UNAUTHENTICATED","账号已失效");repo.lock(u);repo.lock(s);
  if(!u.active||s.revoked||s.expiresAt<=System.currentTimeMillis()||!u.id.equals(expectedId))throw new DomainException("UNAUTHENTICATED","登录已失效或账号已切换，请重新登录");
  if(u.mustChangePassword)throw new DomainException("FORBIDDEN","初始密码须先修改");return new Actor(u.id,u.username,u.role,u.mustChangePassword);
 }
 public void requireWorkspace(Actor a,String workspace){Requests.authenticated(a);WorkspaceMember m=repo.member(workspace,a.id);if(m==null||!m.active||m.workspaceId.startsWith("org-"))throw new DomainException("FORBIDDEN","无此空间权限");}
 public void requireWorkspaceOwner(Actor a,String workspace){requireWorkspace(a,workspace);if(!"OWNER".equals(repo.member(workspace,a.id).role))throw new DomainException("FORBIDDEN","需要空间所有者权限");}
 public void bootstrap(String password){if(repo.count()!=0)return;create("admin",password,"ADMIN",false);}
 private UserAccount create(String name,String password,String role,boolean mustChange){if(!name.matches("[A-Za-z0-9_.-]{3,64}"))throw new DomainException("INVALID_INPUT","账号须为3至64位字母、数字或_.-");if(repo.byName(name)!=null)throw new DomainException("VERSION_CONFLICT","账号已存在");if(!Arrays.asList("ADMIN","MAINTAINER","USER").contains(role))throw new DomainException("INVALID_INPUT","无效角色");UserAccount u=new UserAccount();u.id="usr-"+UUID.randomUUID();u.username=name;u.passwordHash=Passwords.hash(password);u.role=role;u.mustChangePassword=mustChange;repo.save(u);WorkspaceMember m=new WorkspaceMember();m.workspaceId="ws-"+u.id;m.userId=u.id;m.id=m.workspaceId+"|"+u.id;m.role="OWNER";repo.save(m);return u;}
 private Map<String,Object> view(UserAccount u){return Json.map("id",u.id,"username",u.username,"role",u.role,"active",u.active,"mustChangePassword",u.mustChangePassword,"version",u.version,"workspaceId","ws-"+u.id);}
 private UserAccount user(Actor a){Requests.authenticated(a);UserAccount u=repo.find(a.id);if(u==null)throw new DomainException("UNAUTHENTICATED","账号失效");return u;}
 public ApiResponse handle(ApiRequest r,Actor actor){JsonNode b=Json.body(r);
  if("/registration".equals(r.path)){
   if("GET".equals(r.method))return Json.ok(r,Json.map("usernameMinLength",3,"usernameMaxLength",64,"passwordMinLength",12,"passwordMaxLength",128));
   Requests.method(r,"POST");if(actor!=null)throw new DomainException("FORBIDDEN","请先退出当前账号，再注册新账号");
   Iterator<String> fields=b.fieldNames();while(fields.hasNext())if(!Arrays.asList("username","password","confirmPassword").contains(fields.next()))throw new DomainException("INVALID_INPUT","注册仅接受用户名、密码和确认密码");
   String name=Requests.text(b,"username");String password=b.path("password").isTextual()?b.get("password").asText():null;
   String confirmation=b.path("confirmPassword").isTextual()?b.get("confirmPassword").asText():null;
   AccountRegistration.validate(name,password,confirmation);
   if(repo.byName(name)!=null)return Json.error(r,409,"VERSION_CONFLICT","该用户名已被使用，请更换用户名");
   try{UserAccount u=registration.register(name,password,confirmation,r.requestId);return Json.ok(r,Json.map("username",u.username,"registered",true,"loginRequired",true));}
   catch(RuntimeException failure){if(AccountRegistration.duplicate(failure))return Json.error(r,409,"VERSION_CONFLICT","该用户名已被使用，请更换用户名");throw failure;}
  }
  if("/session".equals(r.path)&&"POST".equals(r.method))return login(r,b);
  if("/session".equals(r.path)&&"DELETE".equals(r.method)){Requests.authenticated(actor);UserAccount u=user(actor);repo.lock(u);UserSession s=repo.session(Passwords.digest(r.sessionToken));repo.lock(s);s.revoked=true;return Json.ok(r,Json.map("loggedOut",true));}
  if("/me".equals(r.path)){Requests.method(r,"GET");Map<String,Object> me=view(user(actor));me.put("workspaces",repo.memberships(actor.id));return Json.ok(r,me);}
  if("/me/password".equals(r.path)){Requests.method(r,"POST");UserAccount u=user(actor);repo.lock(u);if(!Passwords.verify(Requests.text(b,"currentPassword"),u.passwordHash))throw new DomainException("FORBIDDEN","当前密码不正确");u.passwordHash=Passwords.hash(Requests.text(b,"newPassword"));u.mustChangePassword=false;repo.revokeAll(u.id);repo.audit(actor.id,"CHANGE_PASSWORD",u.id,r.requestId);return Json.ok(r,Json.map("changed",true,"loginRequired",true));}
  if("/admin/users".equals(r.path)){Requests.admin(actor);if("GET".equals(r.method)){List<Object> list=new ArrayList<Object>();for(UserAccount u:repo.users())list.add(view(u));return Json.ok(r,list);}Requests.method(r,"POST");UserAccount u=create(Requests.text(b,"username"),Requests.text(b,"password"),Requests.text(b,"role"),true);repo.audit(actor.id,"CREATE_USER",u.id,r.requestId);return Json.ok(r,view(u));}
  if(r.path.startsWith("/admin/users/")){Requests.admin(actor);Requests.method(r,"PUT");UserAccount u=repo.find(r.path.substring(13));if(u==null)throw new DomainException("NOT_FOUND","账号不存在");repo.lock(u);if(Requests.version(b)!=u.version)throw new DomainException("VERSION_CONFLICT","账号版本已变化");if(u.id.equals(actor.id))throw new DomainException("FORBIDDEN","不能通过此接口修改自己的管理员权限");if(b.has("active")){u.active=b.get("active").asBoolean();if(!u.active)repo.revokeAll(u.id);}if(b.has("role")){String role=Requests.text(b,"role");if(!Arrays.asList("ADMIN","MAINTAINER","USER").contains(role))throw new DomainException("INVALID_INPUT","角色无效");u.role=role;repo.revokeAll(u.id);}repo.audit(actor.id,"UPDATE_USER",u.id,r.requestId);return Json.ok(r,view(u));}
  if(r.path.startsWith("/workspaces/")&&r.path.endsWith("/members")){Requests.method(r,"POST");String ws=r.path.split("/")[2];requireWorkspaceOwner(actor,ws);String uid=Requests.text(b,"userId");if(repo.find(uid)==null)throw new DomainException("NOT_FOUND","用户不存在");WorkspaceMember m=repo.member(ws,uid);if(m==null){m=new WorkspaceMember();m.id=ws+"|"+uid;m.workspaceId=ws;m.userId=uid;m.role="MEMBER";repo.save(m);}else if(!m.role.equals("OWNER")){if(Requests.version(b)!=m.version)throw new DomainException("VERSION_CONFLICT","成员版本变化");m.active=b.path("active").asBoolean(true);}repo.audit(actor.id,"WORKSPACE_MEMBER",m.id,r.requestId);return Json.ok(r,m);}
  throw new DomainException("NOT_FOUND","身份接口不存在");
 }
 private ApiResponse login(ApiRequest r,JsonNode b){String name=Requests.text(b,"username"),password=Requests.text(b,"password");UserAccount u=repo.byName(name);if(u==null)return Json.error(r,401,"UNAUTHENTICATED","账号或密码错误");repo.lock(u);long now=System.currentTimeMillis();if(!u.active||u.lockedUntil>now)return Json.error(r,401,"UNAUTHENTICATED","账号或密码错误，或暂时锁定");if(!Passwords.verify(password,u.passwordHash)){u.failedAttempts++;if(u.failedAttempts>=5){u.lockedUntil=now+300000;u.failedAttempts=0;}return Json.error(r,401,"UNAUTHENTICATED","账号或密码错误");}u.failedAttempts=0;u.lockedUntil=0;String token=Passwords.token();UserSession s=new UserSession();s.tokenHash=Passwords.digest(token);s.userId=u.id;s.expiresAt=now+8*3600000L;repo.save(s);repo.audit(u.id,"LOGIN",u.id,r.requestId);return Json.ok(r,Json.map("user",view(u),"sessionToken",token));}
}
