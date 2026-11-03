package cloud.football.service.training;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrainingContextTest {
 @Test public void realSourceUsesItsOwnIdentityAndGameNeedsConfirmedLink(){
  Map<String,String> confirmed=new HashMap<String,String>();confirmed.put("game1","real1");
  assertEquals("real2",TrainingContext.realPlayer("REAL","real2",confirmed));
  assertEquals("real1",TrainingContext.realPlayer("GAME","game1",confirmed));
  assertNull(TrainingContext.realPlayer("GAME","game2",confirmed));
  assertNull(TrainingContext.realPlayer("UNKNOWN","game1",confirmed));
 }
 @Test public void realPublicationMustBeUniqueAndNonempty(){
  assertEquals("r1",TrainingContext.uniquePublication(Arrays.asList("r1","r1",null,"")));
  assertNull(TrainingContext.uniquePublication(Arrays.asList("r1","r2")));
  assertNull(TrainingContext.uniquePublication(Collections.<String>emptyList()));
 }
}
