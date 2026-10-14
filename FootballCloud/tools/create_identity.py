from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
def write(p,s):
 p=ROOT/p;p.parent.mkdir(parents=True,exist_ok=True)
 if p.exists():raise RuntimeError(str(p))
 p.write_text(s,encoding='utf-8')

entities={
'UserAccount':('usr_account','''@Id @Column(length=80) public String id;
 @Column(nullable=false,unique=true,length=80) public String username;
 @Column(nullable=false,length=300) public String passwordHash;
 @Column(nullable=false,length=24) public String role;
 public boolean active=true; public boolean mustChangePassword=true;
 public int failedAttempts; public long lockedUntil;
 @Version public long version;'''),
'UserSession':('usr_session','''@Id @Column(length=64) public String tokenHash;
 @Column(nullable=false,length=80) public String userId;
 public long expiresAt; public boolean revoked;'''),
'WorkspaceMember':('usr_workspace_member','''@Id @Column(length=180) public String id;
 @Column(nullable=false,length=80) public String workspaceId;
 @Column(nullable=false,length=80) public String userId;
 @Column(nullable=false,length=20) public String role;
 public boolean active=true; @Version public long version;'''),
'AuditEvent':('usr_audit_event','''@Id @Column(length=80) public String id;
 @Column(length=80) public String actorId;
 @Column(length=120) public String operation;
 @Column(length=200) public String objectId;
 @Column(length=80) public String requestId;
 public long recordedAt;
 @Column(length=24) public String result;''')}
for name,(table,fields) in entities.items():write('football-persistence/src/main/java/cloud/football/persistence/identity/'+name+'.java','package cloud.football.persistence.identity;\nimport javax.persistence.*;\n@Entity @Table(name="'+table+'") public class '+name+' {\n '+fields+'\n}\n')
write('football-persistence/src/main/java/cloud/football/persistence/identity/IdentityRepository.java','''package cloud.football.persistence.identity;
import javax.ejb.Stateless;import javax.persistence.*;import java.util.*;
@Stateless public class IdentityRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public UserAccount find(String id){return em.find(UserAccount.class,id);}
 public UserAccount byName(String name){List<UserAccount> v=em.createQuery("select u from UserAccount u where u.username=:n",UserAccount.class).setParameter("n",name).getResultList();return v.isEmpty()?null:v.get(0);}
 public long count(){return em.createQuery("select count(u) from UserAccount u",Long.class).getSingleResult();}
 public List<UserAccount> users(){return em.createQuery("select u from UserAccount u order by u.username",UserAccount.class).getResultList();}
 public void save(UserAccount u){em.persist(u);} public void save(UserSession s){em.persist(s);} public void save(WorkspaceMember m){em.persist(m);}
 public UserSession session(String hash){return em.find(UserSession.class,hash);}
 public void revokeAll(String uid){em.createQuery("update UserSession s set s.revoked=true where s.userId=:u").setParameter("u",uid).executeUpdate();}
 public void lock(UserAccount u){em.lock(u,LockModeType.PESSIMISTIC_WRITE);}
 public WorkspaceMember member(String workspace,String user){return em.find(WorkspaceMember.class,workspace+"|"+user);}
 public List<WorkspaceMember> memberships(String user){return em.createQuery("select m from WorkspaceMember m where m.userId=:u and m.active=true",WorkspaceMember.class).setParameter("u",user).getResultList();}
 public void audit(String actor,String op,String object,String request){AuditEvent e=new AuditEvent();e.id=UUID.randomUUID().toString();e.actorId=actor;e.operation=op;e.objectId=object;e.requestId=request;e.recordedAt=System.currentTimeMillis();e.result="SUCCESS";em.persist(e);}
}
''')
write('football-domain/src/main/java/cloud/football/domain/identity/Passwords.java','''package cloud.football.domain.identity;
import cloud.football.domain.DomainException;import java.security.*;import java.util.*;import javax.crypto.*;import javax.crypto.spec.PBEKeySpec;
public final class Passwords {
 private static final SecureRandom RANDOM=new SecureRandom();private static final int ITERATIONS=210000;
 private Passwords(){}
 public static String token(){byte[] b=new byte[32];RANDOM.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
 public static String digest(String value){try{byte[] d=MessageDigest.getInstance("SHA-256").digest(value.getBytes("UTF-8"));StringBuilder s=new StringBuilder();for(byte b:d)s.append(String.format("%02x",b&255));return s.toString();}catch(Exception e){throw new IllegalStateException(e);}}
 public static String hash(String password){if(password==null||password.length()<12||password.length()>128)throw new DomainException("INVALID_INPUT","密码长度须为12至128个字符");byte[] salt=new byte[16];RANDOM.nextBytes(salt);return "pbkdf2-sha256$"+ITERATIONS+"$"+Base64.getEncoder().encodeToString(salt)+"$"+Base64.getEncoder().encodeToString(derive(password,salt,ITERATIONS));}
 public static boolean verify(String password,String encoded){if(password==null||password.length()>128)return false;try{String[] p=encoded.split("\\\\$");if(p.length!=4||!p[0].equals("pbkdf2-sha256"))return false;int rounds=Integer.parseInt(p[1]);if(rounds<100000||rounds>1000000)return false;return MessageDigest.isEqual(Base64.getDecoder().decode(p[3]),derive(password,Base64.getDecoder().decode(p[2]),rounds));}catch(IllegalArgumentException e){return false;}}
 private static byte[] derive(String password,byte[] salt,int rounds){PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,rounds,256);try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}catch(GeneralSecurityException e){throw new IllegalStateException(e);}finally{spec.clearPassword();}}
}
''')
write('football-services/src/main/java/cloud/football/service/identity/IdentityServiceBean.java','''package cloud.football.service.identity;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.domain.identity.Passwords;import cloud.football.persistence.identity.*;import cloud.football.service.support.*;
import javax.ejb.*;import java.util.*;import com.fasterxml.jackson.databind.JsonNode;
@Stateless public class IdentityServiceBean implements DomainEndpoint {
 @EJB private IdentityRepository repo;
 public Actor resolve(String token){if(token==null)return null;UserSession s=repo.session(Passwords.digest(token));if(s==null||s.revoked||s.expiresAt<=System.currentTimeMillis())return null;UserAccount u=repo.find(s.userId);if(u==null||!u.active)return null;return new Actor(u.id,u.username,u.role,u.mustChangePassword);}
 public void requireWorkspace(Actor a,String workspace){Requests.authenticated(a);WorkspaceMember m=repo.member(workspace,a.id);if(m==null||!m.active)throw new DomainException("FORBIDDEN","无此空间权限");}
 public void requireWorkspaceOwner(Actor a,String workspace){requireWorkspace(a,workspace);if(!"OWNER".equals(repo.member(workspace,a.id).role))throw new DomainException("FORBIDDEN","需要空间所有者权限");}
 public void bootstrap(String password){if(repo.count()!=0)return;create("admin",password,"ADMIN",false);}
 private UserAccount create(String name,String password,String role,boolean mustChange){if(!name.matches("[A-Za-z0-9_.-]{3,64}"))throw new DomainException("INVALID_INPUT","账号须为3至64位字母、数字或_.-");if(repo.byName(name)!=null)throw new DomainException("VERSION_CONFLICT","账号已存在");if(!Arrays.asList("ADMIN","MAINTAINER","USER").contains(role))throw new DomainException("INVALID_INPUT","无效角色");UserAccount u=new UserAccount();u.id="usr-"+UUID.randomUUID();u.username=name;u.passwordHash=Passwords.hash(password);u.role=role;u.mustChangePassword=mustChange;repo.save(u);WorkspaceMember m=new WorkspaceMember();m.workspaceId="ws-"+u.id;m.userId=u.id;m.id=m.workspaceId+"|"+u.id;m.role="OWNER";repo.save(m);return u;}
 private Map<String,Object> view(UserAccount u){return Json.map("id",u.id,"username",u.username,"role",u.role,"active",u.active,"mustChangePassword",u.mustChangePassword,"version",u.version,"workspaceId","ws-"+u.id);}
 private UserAccount user(Actor a){Requests.authenticated(a);UserAccount u=repo.find(a.id);if(u==null)throw new DomainException("UNAUTHENTICATED","账号失效");return u;}
 public ApiResponse handle(ApiRequest r,Actor actor){JsonNode b=Json.body(r);
  if("/session".equals(r.path)&&"POST".equals(r.method))return login(r,b);
  if("/session".equals(r.path)&&"DELETE".equals(r.method)){Requests.authenticated(actor);UserSession s=repo.session(Passwords.digest(r.sessionToken));s.revoked=true;return Json.ok(r,Json.map("loggedOut",true));}
  if("/me".equals(r.path)){Requests.method(r,"GET");Map<String,Object> me=view(user(actor));me.put("workspaces",repo.memberships(actor.id));return Json.ok(r,me);}
  if("/me/password".equals(r.path)){Requests.method(r,"POST");UserAccount u=user(actor);repo.lock(u);if(!Passwords.verify(Requests.text(b,"currentPassword"),u.passwordHash))throw new DomainException("FORBIDDEN","当前密码不正确");u.passwordHash=Passwords.hash(Requests.text(b,"newPassword"));u.mustChangePassword=false;repo.revokeAll(u.id);repo.audit(actor.id,"CHANGE_PASSWORD",u.id,r.requestId);return Json.ok(r,Json.map("changed",true,"loginRequired",true));}
  if("/admin/users".equals(r.path)){Requests.admin(actor);if("GET".equals(r.method)){List<Object> list=new ArrayList<Object>();for(UserAccount u:repo.users())list.add(view(u));return Json.ok(r,list);}Requests.method(r,"POST");UserAccount u=create(Requests.text(b,"username"),Requests.text(b,"password"),Requests.text(b,"role"),true);repo.audit(actor.id,"CREATE_USER",u.id,r.requestId);return Json.ok(r,view(u));}
  if(r.path.startsWith("/admin/users/")){Requests.admin(actor);Requests.method(r,"PUT");UserAccount u=repo.find(r.path.substring(13));if(u==null)throw new DomainException("NOT_FOUND","账号不存在");repo.lock(u);if(Requests.version(b)!=u.version)throw new DomainException("VERSION_CONFLICT","账号版本已变化");if(u.id.equals(actor.id))throw new DomainException("FORBIDDEN","不能通过此接口修改自己的管理员权限");if(b.has("active")){u.active=b.get("active").asBoolean();if(!u.active)repo.revokeAll(u.id);}if(b.has("role")){String role=Requests.text(b,"role");if(!Arrays.asList("ADMIN","MAINTAINER","USER").contains(role))throw new DomainException("INVALID_INPUT","角色无效");u.role=role;repo.revokeAll(u.id);}repo.audit(actor.id,"UPDATE_USER",u.id,r.requestId);return Json.ok(r,view(u));}
  if(r.path.startsWith("/workspaces/")&&r.path.endsWith("/members")){Requests.method(r,"POST");String ws=r.path.split("/")[2];requireWorkspaceOwner(actor,ws);String uid=Requests.text(b,"userId");if(repo.find(uid)==null)throw new DomainException("NOT_FOUND","用户不存在");WorkspaceMember m=repo.member(ws,uid);if(m==null){m=new WorkspaceMember();m.id=ws+"|"+uid;m.workspaceId=ws;m.userId=uid;m.role="MEMBER";repo.save(m);}else if(!m.role.equals("OWNER")){if(Requests.version(b)!=m.version)throw new DomainException("VERSION_CONFLICT","成员版本变化");m.active=b.path("active").asBoolean(true);}repo.audit(actor.id,"WORKSPACE_MEMBER",m.id,r.requestId);return Json.ok(r,m);}
  throw new DomainException("NOT_FOUND","身份接口不存在");
 }
 private ApiResponse login(ApiRequest r,JsonNode b){String name=Requests.text(b,"username"),password=Requests.text(b,"password");UserAccount u=repo.byName(name);if(u==null)return Json.error(r,401,"UNAUTHENTICATED","账号或密码错误");repo.lock(u);long now=System.currentTimeMillis();if(!u.active||u.lockedUntil>now)return Json.error(r,401,"UNAUTHENTICATED","账号或密码错误，或暂时锁定");if(!Passwords.verify(password,u.passwordHash)){u.failedAttempts++;if(u.failedAttempts>=5){u.lockedUntil=now+300000;u.failedAttempts=0;}return Json.error(r,401,"UNAUTHENTICATED","账号或密码错误");}u.failedAttempts=0;u.lockedUntil=0;String token=Passwords.token();UserSession s=new UserSession();s.tokenHash=Passwords.digest(token);s.userId=u.id;s.expiresAt=now+8*3600000L;repo.save(s);repo.audit(u.id,"LOGIN",u.id,r.requestId);return Json.ok(r,Json.map("user",view(u),"sessionToken",token));}
}
''')
write('football-services/src/main/java/cloud/football/service/identity/IdentityBootstrap.java','''package cloud.football.service.identity;
import javax.ejb.*;import javax.annotation.PostConstruct;import java.nio.file.*;import java.nio.charset.StandardCharsets;
@Singleton @Startup public class IdentityBootstrap {
 @EJB private IdentityServiceBean identity;
 @PostConstruct public void initialize(){String path=System.getProperty("football.bootstrap.passwordFile");if(path==null)throw new IllegalStateException("football.bootstrap.passwordFile is required");try{identity.bootstrap(new String(Files.readAllBytes(Paths.get(path)),StandardCharsets.UTF_8).trim());}catch(java.io.IOException e){throw new IllegalStateException("Cannot read bootstrap configuration",e);}}
}
''')
write('football-domain/src/test/java/cloud/football/domain/identity/PasswordsTest.java','''package cloud.football.domain.identity;
import org.junit.Test;import static org.junit.Assert.*;
public class PasswordsTest {
 @Test public void saltsAndVerification(){String a=Passwords.hash("correct horse battery"),b=Passwords.hash("correct horse battery");assertNotEquals(a,b);assertTrue(Passwords.verify("correct horse battery",a));assertFalse(Passwords.verify("incorrect horse battery",a));assertFalse(Passwords.verify("abc","broken"));}
 @Test(expected=cloud.football.domain.DomainException.class)public void rejectsWeakLength(){Passwords.hash("short");}
}
''')
print('Identity implementation written')
