package cloud.football.portal;
import org.junit.Test;
import static org.junit.Assert.*;
public class RegistrationThrottleTest {
 @Test public void limitsAttemptsPerClientAndReopensAfterOneMinute(){RegistrationThrottle t=new RegistrationThrottle();for(int i=0;i<5;i++)assertTrue(t.allow("client-a",1000));assertFalse(t.allow("client-a",59999));assertTrue(t.allow("client-b",59999));assertTrue(t.allow("client-a",61000));}
 @Test public void boundsClientStorageAndExpiresOldEntries(){RegistrationThrottle t=new RegistrationThrottle();for(int i=0;i<4096;i++)assertTrue(t.allow("client-"+i,0));assertFalse(t.allow("extra",1));assertTrue(t.allow("extra",60000));}
}
