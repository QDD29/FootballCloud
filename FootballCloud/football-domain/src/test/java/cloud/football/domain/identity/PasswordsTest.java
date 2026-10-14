package cloud.football.domain.identity;
import org.junit.Test;import static org.junit.Assert.*;
public class PasswordsTest {
 @Test public void saltsAndVerification(){String a=Passwords.hash("correct horse battery"),b=Passwords.hash("correct horse battery");assertNotEquals(a,b);assertTrue(Passwords.verify("correct horse battery",a));assertFalse(Passwords.verify("incorrect horse battery",a));assertFalse(Passwords.verify("abc","broken"));}
 @Test(expected=cloud.football.domain.DomainException.class)public void rejectsWeakLength(){Passwords.hash("short");}
}
