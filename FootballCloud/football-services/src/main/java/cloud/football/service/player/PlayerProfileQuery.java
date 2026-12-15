package cloud.football.service.player;

import cloud.football.domain.DomainException;
import cloud.football.service.support.ApprovedAttributeRange;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;

/** Source-preserving union and global query projection. Never writes source records. */
public final class PlayerProfileQuery {
 private PlayerProfileQuery() {}
 public static final class Query {
  final String keyword,source,teamId,teamSource,position,sortBy,direction;
  final int page,size;
  final Map<String,ApprovedAttributeRange> ranges=new LinkedHashMap<>();
  Query(Map<String,String> p,Set<String> real,Set<String> fc){
   keyword=normalize(p.get("keyword"));source=value(p,"source","ALL");
   if(!Arrays.asList("ALL","REAL","GAME","LINKED").contains(source))throw invalid("球员来源无效");
   teamId=blank(p.get("teamId"));teamSource=blank(p.get("teamSource"));position=blank(p.get("position"));
   if((teamId==null)!=(teamSource==null)||teamSource!=null&&!Arrays.asList("REAL","GAME").contains(teamSource))throw invalid("球队筛选须指定REAL或GAME来源");
   sortBy=value(p,"sortBy","name");direction=value(p,"sortDirection","asc");
   if(!Arrays.asList("asc","desc").contains(direction))throw invalid("排序方向须为asc或desc");
   if(!"name".equals(sortBy)&&!(sortBy.startsWith("real.")&&real.contains(sortBy.substring(5)))&&!(sortBy.startsWith("fc.")&&fc.contains(sortBy.substring(3))))throw invalid("不支持的球员排序指标");
   page=integer(p,"page",1,1000000);size=integer(p,"pageSize",20,100);
   String encoded=blank(p.get("ranges"));
   if(encoded!=null)try{
    JsonNode array=Json.MAPPER.readTree(encoded);if(!array.isArray()||array.size()>12)throw invalid("能力范围最多12项");
    for(JsonNode item:array){String code=item.path("code").asText();if(!fc.contains(code))throw invalid("能力字段尚未审定");
     JsonNode min=item.get("min"),max=item.get("max");if(min!=null&&!min.isNull()&&!min.isNumber()||max!=null&&!max.isNull()&&!max.isNumber())throw invalid("能力范围须为数值");
     BigDecimal lower=min==null||min.isNull()?null:min.decimalValue(),upper=max==null||max.isNull()?null:max.decimalValue();
     if(lower==null&&upper==null)throw invalid("能力范围至少包含一个边界");
     ApprovedAttributeRange range=ApprovedAttributeRange.of(code,lower,upper,100,false);if(ranges.containsKey(code))range=ranges.get(code).intersect(range);ranges.put(code,range);
    }
   }catch(DomainException e){throw e;}catch(Exception e){throw invalid("能力范围JSON无效");}
  }
 }
 public static final class Page {
  public final List<Map<String,Object>> items;public final int total,page,pageSize;
  Page(List<Map<String,Object>> rows,int total,Query query){items=rows;this.total=total;page=query.page;pageSize=query.size;}
 }
 public static Query parse(Map<String,String> parameters,Set<String> allowedRealMetrics,Set<String> allowedFcCodes){return new Query(parameters,allowedRealMetrics,allowedFcCodes);}
 public static List<Map<String,Object>> merge(List<Map<String,Object>> realRows,List<Map<String,Object>> gameRows,Map<String,String> confirmedGameToReal){
  Map<String,Map<String,Object>> real=index(realRows),game=index(gameRows);Map<String,Integer> reverse=new HashMap<>();
  for(String rid:confirmedGameToReal.values())reverse.put(rid,reverse.getOrDefault(rid,0)+1);
  Map<String,String> unique=new HashMap<>();for(Map.Entry<String,String> link:confirmedGameToReal.entrySet())if(real.containsKey(link.getValue())&&game.containsKey(link.getKey())&&reverse.get(link.getValue())==1)unique.put(link.getValue(),link.getKey());
  List<Map<String,Object>> result=new ArrayList<>();Set<String> used=new HashSet<>();
  for(Map.Entry<String,Map<String,Object>> entry:real.entrySet()){
   Map<String,Object> row=new LinkedHashMap<>(entry.getValue());row.put("realPlayerId",entry.getKey());row.put("source","REAL");
   String gid=unique.get(entry.getKey());if(gid!=null){Map<String,Object> fc=game.get(gid);row.put("gamePlayerId",gid);row.put("gameName",fc.get("name"));row.put("source","LINKED");row.put("fcAttributes",fc.get("fcAttributes"));row.put("gameTeamId",fc.get("gameTeamId"));row.put("gameTeamName",fc.get("gameTeamName"));row.put("gamePositions",fc.get("positions"));used.add(gid);}
   result.add(row);
  }
  for(Map.Entry<String,Map<String,Object>> entry:game.entrySet())if(!used.contains(entry.getKey())){Map<String,Object> row=new LinkedHashMap<>(entry.getValue());row.put("gamePlayerId",entry.getKey());row.put("source","GAME");result.add(row);}
  return result;
 }
 public static Page select(List<Map<String,Object>> rows,final Query query){
  List<Map<String,Object>> selected=new ArrayList<>();for(Map<String,Object> row:rows)if(matches(row,query))selected.add(row);
  Collections.sort(selected,new Comparator<Map<String,Object>>(){public int compare(Map<String,Object> a,Map<String,Object> b){
   Object av=sortValue(a,query.sortBy),bv=sortValue(b,query.sortBy);if(av==null||bv==null)return av==null?(bv==null?id(a).compareTo(id(b)):1):-1;
   int c=av instanceof BigDecimal?((BigDecimal)av).compareTo((BigDecimal)bv):av.toString().compareTo(bv.toString());if(c!=0)return "desc".equals(query.direction)?-c:c;return id(a).compareTo(id(b));
  }});
  int from=(int)Math.min((long)selected.size(),(long)(query.page-1)*query.size),to=Math.min(selected.size(),from+query.size);
  return new Page(new ArrayList<>(selected.subList(from,to)),selected.size(),query);
 }
 private static boolean matches(Map<String,Object> row,Query q){
  String s=String.valueOf(row.get("source"));if(!"ALL".equals(q.source)&&!(q.source.equals(s)||"LINKED".equals(s)&&Arrays.asList("REAL","GAME").contains(q.source)))return false;
  String name=normalize((String)row.get("name"));
  String gameName=normalize((String)row.get("gameName"));
  for(String token:q.keyword.split(" "))if(!name.contains(token)&&!gameName.contains(token))return false;
  if(q.teamId!=null&&!("GAME".equals(q.teamSource)?q.teamId.equals(row.get("gameTeamId")):contains(row.get("realTeamIds"),q.teamId)))return false;
  if(q.position!=null&&!contains(row.get("positions"),q.position)&&!contains(row.get("gamePositions"),q.position)&&!contains(row.get("position"),q.position))return false;
  for(ApprovedAttributeRange r:q.ranges.values())if(!r.includes(number(map(row.get("fcAttributes")).get(r.code))))return false;
  return true;
 }
 private static Object sortValue(Map<String,Object> row,String key){if("name".equals(key))return row.get("name")==null?null:normalize(row.get("name").toString());String group=key.startsWith("fc.")?"fcAttributes":"realMetrics";return number(map(row.get(group)).get(key.substring(key.indexOf('.')+1)));}
 private static Map<String,Map<String,Object>> index(List<Map<String,Object>> rows){Map<String,Map<String,Object>> out=new LinkedHashMap<>();for(Map<String,Object> row:rows){String key=id(row);if(key.isEmpty()||out.put(key,row)!=null)throw invalid("来源球员ID缺失或重复");}return out;}
 @SuppressWarnings("unchecked") private static Map<String,Object> map(Object value){return value instanceof Map?(Map<String,Object>)value:Collections.<String,Object>emptyMap();}
 private static BigDecimal number(Object value){if(!(value instanceof Number))return null;try{return new BigDecimal(value.toString());}catch(NumberFormatException e){return null;}}
 private static boolean contains(Object value,String key){if(value instanceof Collection)return ((Collection<?>)value).contains(key);return value!=null&&Arrays.asList(value.toString().split("[,/;|]\\s*")).contains(key);}
 private static String id(Map<String,Object> row){return row.get("id")==null?"":row.get("id").toString();}
 private static String normalize(String text){return text==null?"":Normalizer.normalize(text,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replace("ø","o").replace("ł","l").replace("ß","ss").replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
 private static String blank(String value){return value==null||value.trim().isEmpty()?null:value.trim();}
 private static String value(Map<String,String> p,String key,String fallback){String s=blank(p.get(key));return s==null?fallback:s;}
 private static int integer(Map<String,String> p,String key,int fallback,int max){try{int n=Integer.parseInt(value(p,key,String.valueOf(fallback)));if(n<1||n>max)throw invalid("分页范围无效");return n;}catch(NumberFormatException e){throw invalid("分页须为整数");}}
 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
}
