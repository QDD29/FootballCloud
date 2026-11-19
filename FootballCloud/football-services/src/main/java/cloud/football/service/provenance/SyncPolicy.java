package cloud.football.service.provenance;
import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;
import java.time.*;import java.util.*;
public final class SyncPolicy {
 private SyncPolicy(){}
 public static long next(String times,String zone,long now){
  try{ZoneId z=ZoneId.of(zone);ZonedDateTime current=Instant.ofEpochMilli(now).atZone(z);long best=Long.MAX_VALUE;
   String[] entries=times.split(",",-1);if(entries.length<1||entries.length>8)throw new IllegalArgumentException();
   for(String entry:entries){if(!entry.trim().matches("\\d{2}:\\d{2}"))throw new IllegalArgumentException();LocalTime t=LocalTime.parse(entry.trim());
    for(int day=0;day<3;day++){long at=current.toLocalDate().plusDays(day).atTime(t).atZone(z).toInstant().toEpochMilli();if(at>now)best=Math.min(best,at);}}
   if(best==Long.MAX_VALUE)throw new IllegalArgumentException();return best;
  }catch(Exception e){throw new DomainException("INVALID_INPUT","定点时间或时区无效，请填写 HH:mm，多个时间用英文逗号分隔");}
 }
 public static ObjectNode object(String json){try{return (ObjectNode)Json.MAPPER.readTree(json==null?"{}":json);}catch(Exception e){throw new DomainException("DATASET_INVALID","同步记录格式无效");}}
 public static JsonNode record(ObjectNode data,String kind,String id){
  if("performances".equals(kind)){String[] keys=id.split(":");if(keys.length!=2)throw invalid();for(JsonNode row:data.path("histories").path(keys[0]))if(row.path("fixture").asText().equals(keys[1]))return row;}
  else if(Arrays.asList("matches","players").contains(kind)){for(JsonNode row:data.path(kind))if(row.path("id").asText().equals(id))return row;}
  throw new DomainException("NOT_FOUND","来源记录不存在");
 }
 public static void patch(ObjectNode data,String kind,String id,JsonNode fields){
  Set<String> allowed=new HashSet<String>(Arrays.asList("matches".equals(kind)?new String[]{"kickoff_time","team_h_score","team_a_score","finished","event"}:"players".equals(kind)?new String[]{"web_name","first_name","second_name","element_type"}:"performances".equals(kind)?new String[]{"minutes","goals_scored","assists","own_goals","yellow_cards","red_cards","saves","clean_sheets","starts"}:new String[0]));
  if(!fields.isObject()||fields.size()==0||fields.size()>12)throw invalid();ObjectNode row=(ObjectNode)record(data,kind,id);
  Iterator<Map.Entry<String,JsonNode>> entries=fields.fields();while(entries.hasNext()){Map.Entry<String,JsonNode> e=entries.next();JsonNode value=e.getValue();String key=e.getKey();if(!allowed.contains(key))throw invalid();
   if(Arrays.asList("web_name","first_name","second_name").contains(key)){if(!value.isTextual()||value.asText().length()>100||("web_name".equals(key)&&value.asText().trim().isEmpty()))throw invalid();}
   else if("kickoff_time".equals(key)){if(!value.isNull())try{Instant.parse(value.asText());}catch(Exception ex){throw invalid();}}
   else if("finished".equals(key)){if(!value.isBoolean())throw invalid();}
   else if(value.isNull()){if(!Arrays.asList("team_h_score","team_a_score","event").contains(key))throw invalid();}
   else if(!value.isIntegralNumber()||!value.canConvertToInt()||value.asInt()<0||value.asInt()>10000||("element_type".equals(key)&&(value.asInt()<1||value.asInt()>4)))throw invalid();
   row.set(key,value.deepCopy());
  }
 }
 public static void overrides(ObjectNode data,JsonNode overrides){String prefix=data.path("season").asText()+"|";Iterator<Map.Entry<String,JsonNode>> it=overrides.fields();while(it.hasNext()){Map.Entry<String,JsonNode> e=it.next();if(!e.getKey().startsWith(prefix))continue;String key=e.getKey().substring(prefix.length());int split=key.indexOf('/');try{patch(data,key.substring(0,split),key.substring(split+1),e.getValue());}catch(DomainException ex){if(!"NOT_FOUND".equals(ex.code))throw ex;}}}
 private static DomainException invalid(){return new DomainException("INVALID_INPUT","更正字段或值无效；来源编号与球队归属不可直接改写");}
}
