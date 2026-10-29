package cloud.football.service.training;
import cloud.football.domain.DomainException;
import org.junit.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.Assert.*;

public class TrainingCommandsTest {
 @Test public void completeRequiresDueTimeActiveStatusAndExpectedVersion(){
  TrainingCommands.validateCompletion("ACTIVE",7,7,1000,1000);
  try{TrainingCommands.validateCompletion("ACTIVE",7,7,1000,999);fail();}catch(DomainException e){assertEquals("TRAINING_NOT_READY",e.code);}
  try{TrainingCommands.validateCompletion("ACTIVE",7,8,1000,1000);fail();}catch(DomainException e){assertEquals("VERSION_CONFLICT",e.code);}
  try{TrainingCommands.validateCompletion("COMPLETED",7,7,1000,1000);fail();}catch(DomainException e){assertEquals("TRAINING_STATE_CONFLICT",e.code);}
 }
 @Test public void previewHashChangesWithVersionAndIsIndependentOfAttributeOrder(){
  Map<String,TrainingCommands.AttributeState> a=new LinkedHashMap<String,TrainingCommands.AttributeState>();
  a.put("z",new TrainingCommands.AttributeState(null,BigDecimal.ONE,true,1));
  a.put("a",new TrainingCommands.AttributeState(new BigDecimal("50"),BigDecimal.ZERO,false,0));
  Map<String,TrainingCommands.AttributeState> b=new LinkedHashMap<String,TrainingCommands.AttributeState>();b.put("a",a.get("a"));b.put("z",a.get("z"));
  String first=TrainingCommands.previewHash("save","player","SHOOTING","SHORT","r1","release",a);
  assertEquals(first,TrainingCommands.previewHash("save","player","SHOOTING","SHORT","r1","release",b));
  b.put("z",new TrainingCommands.AttributeState(null,BigDecimal.ONE,true,2));
  assertNotEquals(first,TrainingCommands.previewHash("save","player","SHOOTING","SHORT","r1","release",b));
 }
 @Test public void deadlineUsesRealElapsedMilliseconds(){assertEquals(1000L+24L*60*60*1000,TrainingCommands.deadline(1000,24));}
}
