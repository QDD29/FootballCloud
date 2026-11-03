package cloud.football.service.training;
import cloud.football.persistence.simulation.SimulationPlayer;
import cloud.football.persistence.simulation.TrainingBonus;
import java.math.BigDecimal;
import java.util.*;

/** Produces an independent simulated view without changing the published source. */
public final class TrainingAttributeOverlay {
 private TrainingAttributeOverlay() { }
 public static Map<String,Map<String,BigDecimal>> apply(Map<String,Map<String,BigDecimal>> baseBySubject,
   List<TrainingBonus> bonuses,List<SimulationPlayer> players) {
  Map<String,Map<String,BigDecimal>> result=new LinkedHashMap<String,Map<String,BigDecimal>>();
  for(SimulationPlayer player:players){
   Map<String,BigDecimal> original=baseBySubject.get(player.subjectRef);
   result.put(player.id,original==null?new HashMap<String,BigDecimal>():new HashMap<String,BigDecimal>(original));
  }
  for(TrainingBonus bonus:bonuses){
   Map<String,BigDecimal> attributes=result.get(bonus.playerId);
   if(attributes==null||bonus.bonus==null||bonus.bonus.signum()<0)continue;
   BigDecimal base=attributes.get(bonus.attributeCode);
   if(base==null||base.signum()<0||base.compareTo(BigDecimal.valueOf(100))>0)continue;
   attributes.put(bonus.attributeCode,base.add(bonus.bonus).min(BigDecimal.valueOf(100)));
  }
  return result;
 }
}
