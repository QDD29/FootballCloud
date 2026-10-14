package cloud.football.service.support;
import cloud.football.contracts.*; import cloud.football.domain.DomainException;
import com.fasterxml.jackson.databind.*; import java.util.*;
public final class Json {
 public static final ObjectMapper MAPPER=new ObjectMapper().enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
 private Json(){}
 public static String canonical(JsonNode n){if(n.isObject()){Map<String,Object> sorted=new TreeMap<String,Object>();Iterator<String> keys=n.fieldNames();while(keys.hasNext()){String k=keys.next();sorted.put(k,MAPPER.convertValue(n.get(k),Object.class));}try{return new ObjectMapper().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS,true).writeValueAsString(sorted);}catch(Exception e){throw new IllegalStateException(e);}}return n.toString();}
 public static Map<String,Object> map(Object... pairs){Map<String,Object> m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
 public static JsonNode body(ApiRequest r){try{JsonNode node=MAPPER.readTree(r.body==null||r.body.trim().isEmpty()?"{}":r.body);if(node==null||!node.isObject())throw new IllegalArgumentException("object required");return node;}catch(Exception e){throw new DomainException("INVALID_INPUT","JSON格式无效");}}
 public static String stringify(Object o){try{return MAPPER.writeValueAsString(o);}catch(Exception e){throw new IllegalStateException("JSON serialization failed",e);}}
 public static ApiResponse ok(ApiRequest r,Object data){return ok(r,data,Collections.<String,Object>emptyMap(),Collections.emptyList());}
 public static ApiResponse ok(ApiRequest r,Object data,Map<String,Object> meta,List<?> warnings){Map<String,Object> md=new LinkedHashMap<String,Object>(meta);md.put("requestId",r.requestId);return new ApiResponse(200,stringify(map("data",data,"meta",md,"warnings",warnings)));}
 public static ApiResponse error(ApiRequest r,int status,String code,String msg){return new ApiResponse(status,stringify(map("error",map("code",code,"message",msg),"meta",map("requestId",r.requestId))));}
}
