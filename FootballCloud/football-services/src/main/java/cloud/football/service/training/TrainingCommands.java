package cloud.football.service.training;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.service.support.Json;
import java.math.BigDecimal;
import java.util.*;

/** Deterministic command validation independent of persistence and clock. */
public final class TrainingCommands {
 private TrainingCommands() { }
 public static final class AttributeState {
  public final BigDecimal base,bonus; public final boolean bonusExists; public final long bonusVersion;
  public AttributeState(BigDecimal base,BigDecimal bonus,boolean bonusExists,long bonusVersion){
   this.base=base;this.bonus=bonus;this.bonusExists=bonusExists;this.bonusVersion=bonusVersion;
  }
 }
 public static long deadline(long now,int hours){
  if(hours<=0)throw new IllegalArgumentException("hours must be positive");
  try{return Math.addExact(now,Math.multiplyExact((long)hours,3600000L));}
  catch(ArithmeticException e){throw new DomainException("INVALID_INPUT","训练结束时间超出范围");}
 }
 public static void validateCompletion(String status,long version,long expectedVersion,long finishesAt,long now){
  if(version!=expectedVersion)throw new DomainException("VERSION_CONFLICT","训练记录已变化，请刷新");
  if(!"ACTIVE".equals(status))throw new DomainException("TRAINING_STATE_CONFLICT","训练已结束或中止");
  if(now<finishesAt)throw new DomainException("TRAINING_NOT_READY","训练尚未到期");
 }
 public static String previewHash(String save,String player,String direction,String tier,String rule,String fixedSource,Map<String,AttributeState> attributes){
  Map<String,Object> canonical=new LinkedHashMap<String,Object>();
  canonical.put("saveId",save);canonical.put("playerId",player);canonical.put("direction",direction);canonical.put("tier",tier);
  canonical.put("ruleVersion",rule);canonical.put("fixedSource",fixedSource);
  Map<String,Object> fields=new TreeMap<String,Object>();
  for(Map.Entry<String,AttributeState> entry:attributes.entrySet()){
   AttributeState s=entry.getValue();
   fields.put(entry.getKey(),Arrays.asList(normalize(s.base),normalize(s.bonus),s.bonusExists,s.bonusVersion));
  }
  canonical.put("attributes",fields);
  try{return Passwords.digest(Json.MAPPER.writeValueAsString(canonical));}
  catch(Exception e){throw new IllegalStateException("Cannot serialize training preview",e);}
 }
 private static String normalize(BigDecimal value){return value==null?null:value.stripTrailingZeros().toPlainString();}
}
