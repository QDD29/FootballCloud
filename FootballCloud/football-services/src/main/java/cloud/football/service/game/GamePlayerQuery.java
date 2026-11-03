package cloud.football.service.game;

import cloud.football.contracts.ApiRequest;
import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.GamePositionDictionary;
import cloud.football.service.support.ApprovedAttributeRange;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Validates directory filters once, then applies them before sorting and pagination. */
final class GamePlayerQuery {
 static final class Entry {
  final String id,name,teamId,teamName;
  final Map<String,BigDecimal> attributes;
  final GamePositionDictionary.Profile positions;
  Entry(String id,String name,String teamId,String teamName,Map<String,BigDecimal> attributes){this(id,name,teamId,teamName,attributes,GamePositionDictionary.decode(null,null,java.util.Collections.<String,String>emptyMap()));}
  Entry(String id,String name,String teamId,String teamName,Map<String,BigDecimal> attributes,GamePositionDictionary.Profile positions){this.id=id;this.name=name;this.teamId=teamId;this.teamName=teamName;this.attributes=attributes;this.positions=positions;}
 }
 final String sortBy,sortDirection;
 private final String keyword,team,position;
 // Preserve the legacy game-directory ceiling; simulation market explicitly uses 99.
 private static final int ATTRIBUTE_CEILING=100;
 private final List<ApprovedAttributeRange> ranges=new ArrayList<ApprovedAttributeRange>();
 GamePlayerQuery(ApiRequest request){
  keyword=normalized(alias(request,"q","keyword"));team=alias(request,"teamId","gameTeamId");
  position=alias(request,"confirmedPosition","position");
  if(position!=null&&!"UNKNOWN".equals(position)&&!GamePositionDictionary.positions().contains(position))throw invalid("不支持的位置；请使用已核实的FC26位置缩写或UNKNOWN");
  String attribute=request.parameter("attributeCode");
  if(attribute!=null)ApprovedAttributeRange.requireApproved(attribute);
  BigDecimal min=ApprovedAttributeRange.decimal(attribute==null?alias(request,"minRating","minOverall"):request.parameter("minValue"));
  BigDecimal max=ApprovedAttributeRange.decimal(attribute==null?alias(request,"maxRating","maxOverall"):request.parameter("maxValue"));
  addRange(attribute==null?"overallrating":attribute,min,max,false);
  addRange("potential",ApprovedAttributeRange.decimal(request.parameter("minPotential")),ApprovedAttributeRange.decimal(request.parameter("maxPotential")),false);
  String encoded=request.parameter("ranges");
  if(encoded!=null)ranges.addAll(ApprovedAttributeRange.parse(encoded,ATTRIBUTE_CEILING,true));
  String sort=request.parameter("sortBy");sortBy=sort==null||sort.isEmpty()?"name":sort;
  if(!"name".equals(sortBy)&&!"team".equals(sortBy))ApprovedAttributeRange.requireApproved(sortBy);
  String direction=request.parameter("sortDirection");sortDirection=direction==null||direction.isEmpty()?"asc":direction;
  if(!"asc".equals(sortDirection)&&!"desc".equals(sortDirection))throw invalid("排序方向须为asc或desc");
 }
 private void addRange(String code,BigDecimal min,BigDecimal max,boolean requireBounds){
  ApprovedAttributeRange range=ApprovedAttributeRange.of(code,min,max,ATTRIBUTE_CEILING,requireBounds);
  if(range.hasBounds())ranges.add(range);
 }
 boolean matches(Entry entry){
  if(position!=null&&!("UNKNOWN".equals(position)?entry.positions.positions.isEmpty():entry.positions.positions.contains(position)))return false;
  if(team!=null&&!team.equals(entry.teamId))return false;
  if(!keyword.isEmpty()){
   String name=normalized(entry.name);
   for(String token:keyword.split(" "))if(!name.contains(token))return false;
  }
  for(ApprovedAttributeRange range:ranges)if(!range.includes(entry.attributes.get(range.code)))return false;
  return true;
 }
 Comparator<Entry> comparator(){
  return new Comparator<Entry>(){
   @Override public int compare(Entry left,Entry right){
    int value;
    if("name".equals(sortBy)||"team".equals(sortBy)){
     String a="name".equals(sortBy)?left.name:left.teamName,b="name".equals(sortBy)?right.name:right.teamName;
     if(a==null||b==null)return missing(a,b,left.id,right.id);
     value=normalized(a).compareTo(normalized(b));
    }else{
     BigDecimal a=left.attributes.get(sortBy),b=right.attributes.get(sortBy);
     if(a==null||b==null)return missing(a,b,left.id,right.id);
     value=a.compareTo(b);
    }
    if(value!=0)return "desc".equals(sortDirection)?-value:value;
    return left.id.compareTo(right.id);
   }
  };
 }
 private static int missing(Object a,Object b,String leftId,String rightId){return a==null?(b==null?leftId.compareTo(rightId):1):-1;}
 private static String alias(ApiRequest request,String primary,String legacy){String value=request.parameter(primary);if(value==null)value=request.parameter(legacy);return value==null||value.trim().isEmpty()?null:value.trim();}
 static String normalized(String text){
  if(text==null)return "";
  return Normalizer.normalize(text,Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT)
   .replace("ø","o").replace("ł","l").replace("ß","ss").replace("æ","ae").replace("œ","oe")
   .replaceAll("[^\\p{L}\\p{N}]+"," ").trim().replaceAll("\\s+"," ");
 }
 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
}
