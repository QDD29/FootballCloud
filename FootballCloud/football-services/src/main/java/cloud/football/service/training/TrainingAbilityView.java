package cloud.football.service.training;
import cloud.football.persistence.simulation.TrainingBonus;
import cloud.football.service.support.Json;
import java.math.BigDecimal;
import java.util.*;
/** Keeps the original baseline separate from capped simulated values. */
public final class TrainingAbilityView {
 private TrainingAbilityView(){}
 public static Map<String,Object> attributes(Map<String,BigDecimal> bases,List<TrainingBonus> bonuses){
  Map<String,BigDecimal> gains=new HashMap<>();for(TrainingBonus b:bonuses)if(b.bonus!=null&&b.bonus.signum()>=0)gains.put(b.attributeCode,b.bonus);
  Set<String> codes=new TreeSet<>(bases.keySet());codes.addAll(gains.keySet());Map<String,Object> out=new TreeMap<>();
  for(String code:codes){BigDecimal baseline=bases.get(code),gain=gains.getOrDefault(code,BigDecimal.ZERO);boolean known=baseline!=null&&baseline.signum()>=0&&baseline.compareTo(BigDecimal.valueOf(100))<=0;
   out.put(code,Json.map("label",cloud.football.ingestion.game.GameFieldDictionary.approved().containsKey(code)?cloud.football.ingestion.game.GameFieldDictionary.approved().get(code).label:code,"baselineKnown",known,"baselineValue",known?baseline:null,"value",known?baseline.add(gain).min(BigDecimal.valueOf(100)):null,"simulationBonus",gain));
  }return out;
 }
}
