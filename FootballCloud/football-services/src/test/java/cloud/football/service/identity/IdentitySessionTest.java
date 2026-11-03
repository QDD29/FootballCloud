package cloud.football.service.identity;
import cloud.football.contracts.Actor;
import cloud.football.domain.DomainException;
import cloud.football.persistence.identity.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class IdentitySessionTest {
 static class Repo extends IdentityRepository {
  UserSession session=new UserSession();UserAccount user=new UserAccount();String order="";boolean expireOnLock;
  Repo(){session.userId="a";session.expiresAt=System.currentTimeMillis()+60000;user.id="a";user.username="A";user.role="USER";user.mustChangePassword=false;}
  public UserSession session(String hash){return session;}
  public UserAccount find(String id){return user;}
  public void lock(UserAccount u){order+="account;";}
  public void lock(UserSession s){order+="session;";if(expireOnLock)s.expiresAt=0;}
 }
 static IdentityServiceBean service(Repo repo)throws Exception {IdentityServiceBean s=new IdentityServiceBean();java.lang.reflect.Field f=IdentityServiceBean.class.getDeclaredField("repo");f.setAccessible(true);f.set(s,repo);return s;}
 static void denied(Repo r,String expected,String code)throws Exception {try{service(r).requireSession("test-only",expected);fail();}catch(DomainException e){assertEquals(code,e.code);}}
 @Test public void checksLiveSessionAfterLocksInRevocationOrder()throws Exception {Repo r=new Repo();Actor a=service(r).requireSession("test-only","a");assertEquals("a",a.id);assertEquals("account;session;",r.order);}
 @Test public void expirationDuringLockWaitIsRejected()throws Exception {Repo r=new Repo();r.expireOnLock=true;denied(r,"a","UNAUTHENTICATED");}
 @Test public void revokedSessionAndInactiveUserAreRejected()throws Exception {Repo r=new Repo();r.session.revoked=true;denied(r,"a","UNAUTHENTICATED");r.session.revoked=false;r.user.active=false;denied(r,"a","UNAUTHENTICATED");}
 @Test public void actorMismatchAndPasswordChangeGateAreRejected()throws Exception {Repo r=new Repo();denied(r,"b","UNAUTHENTICATED");r.user.mustChangePassword=true;denied(r,"a","FORBIDDEN");}
}
