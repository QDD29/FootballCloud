package cloud.football.service.training;
import cloud.football.persistence.simulation.SimulationPlayer;
import cloud.football.persistence.simulation.TrainingBonus;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrainingAttributeOverlayTest {
 @Test public void appliesBonusesPerPlayerWithoutChangingSourceOrInventingMissingValues(){
  SimulationPlayer a=new SimulationPlayer();a.id="p1";a.subjectRef="subject";
  SimulationPlayer b=new SimulationPlayer();b.id="p2";b.subjectRef="subject";
  Map<String,BigDecimal> source=new HashMap<String,BigDecimal>();source.put("finishing",new BigDecimal("99.5"));
  Map<String,Map<String,BigDecimal>> bases=new HashMap<String,Map<String,BigDecimal>>();bases.put("subject",source);
  TrainingBonus bonus=new TrainingBonus();bonus.playerId="p1";bonus.attributeCode="finishing";bonus.bonus=new BigDecimal("3");
  TrainingBonus unknown=new TrainingBonus();unknown.playerId="p1";unknown.attributeCode="vision";unknown.bonus=BigDecimal.ONE;
  Map<String,Map<String,BigDecimal>> result=TrainingAttributeOverlay.apply(bases,Arrays.asList(bonus,unknown),Arrays.asList(a,b));
  assertEquals(0,new BigDecimal("100").compareTo(result.get("p1").get("finishing")));
  assertEquals(0,new BigDecimal("99.5").compareTo(result.get("p2").get("finishing")));
  assertFalse(result.get("p1").containsKey("vision"));
  assertEquals(0,new BigDecimal("99.5").compareTo(source.get("finishing")));
 }
}
