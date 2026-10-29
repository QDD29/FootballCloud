package cloud.football.service.simulation;

import cloud.football.contracts.ApiRequest;
import cloud.football.domain.DomainException;
import cloud.football.domain.training.TrainingRules;
import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.persistence.catalog.PlayerSearchAliases;
import cloud.football.service.support.ApprovedAttributeRange;
import java.math.BigDecimal;
import java.util.*;

/** Source-backed market query. Numeric unknowns never satisfy a range. */
final class MarketFilters {
 static final class Candidate {
  final String id,subjectRef,name,clubId,clubName,leagueId,originType,position,availability;
  final Map<String,BigDecimal> attributes;
  Integer age;String ageSource="UNKNOWN",preferredFoot;java.time.LocalDate birthDate,gameJoinDate;
  BigDecimal simulatedValue,annualSalary;
  String contractStatus="UNKNOWN";
  Long contractStartAt,contractEndAt,contractDaysRemaining;Integer gameContractEndYear;String contractDateSource="UNKNOWN",contractDateEvidence;Integer contractYears;String squadRole;BigDecimal signingFee,agentFee,releaseClauseAmount;
  Candidate(String id,String subjectRef,String name,String clubId,String clubName,String leagueId,
    String originType,String position,String availability,Map<String,BigDecimal> attributes){
   this.id=id;this.subjectRef=subjectRef;this.name=name;this.clubId=clubId;this.clubName=clubName;
   this.leagueId=leagueId;this.originType=originType;this.position=position;this.availability=availability;
   this.attributes=attributes;
  }
 }
 private static final class Range {
  final BigDecimal min,max;
  Range(BigDecimal min,BigDecimal max){this.min=min;this.max=max;}
  boolean includes(BigDecimal value){return ApprovedAttributeRange.includes(value,min,max);}
 }
 final String sortBy,sortDirection;
 private final String keyword,club,league,origin,preferredFoot;
 private final java.time.LocalDate birthMin,birthMax,joinMin,joinMax;
 private final Set<String> positions,availabilities;
 private final Set<String> contractStatuses;
 private final Range ageRange,valueRange,salaryRange,contractDaysRange,gameYearRange,releaseRange;
 // Trainable simulated attributes may reach 100; other attributes remain source-valid 0..99.
 private static final int ATTRIBUTE_CEILING=99;
 private static int ceiling(String code){
  for(TrainingRules.Direction direction:TrainingRules.Direction.values())if(TrainingRules.codes(direction).contains(code))return 100;
  return ATTRIBUTE_CEILING;
 }
 private final Map<String,ApprovedAttributeRange> ranges=new LinkedHashMap<String,ApprovedAttributeRange>();

 MarketFilters(ApiRequest request){
  keyword=alias(request,"q","keyword");club=trim(request.parameter("clubId"));
  league=trim(request.parameter("leagueId"));origin=trim(request.parameter("originType"));
  if(origin!=null&&!Arrays.asList("REAL","GAME").contains(origin))throw invalid("来源类型无效");
  positions=choices(alias(request,"positions","position"),"位置");
  availabilities=choices(trim(request.parameter("availability")),"可交易状态");
  for(String value:availabilities)if(!Arrays.asList("AVAILABLE","FREE_AGENT","PENDING_REVIEW","NEGOTIATION_LOCKED","LOANED_IN","LOANED_OUT").contains(value))throw invalid("可交易状态无效");
  contractStatuses=choices(trim(request.parameter("contractStatus")),"合同状态");
  for(String value:contractStatuses)if(!Arrays.asList("UNKNOWN","CONTRACTED","EXPIRING","FREE_AGENT").contains(value))throw invalid("合同状态无效");
  preferredFoot=trim(request.parameter("preferredFoot"));if(preferredFoot!=null&&!Arrays.asList("LEFT","RIGHT","UNKNOWN").contains(preferredFoot))throw invalid("惯用脚须为LEFT、RIGHT或UNKNOWN");
  birthMin=date(request,"birthDateMin");birthMax=date(request,"birthDateMax");joinMin=date(request,"gameJoinDateMin");joinMax=date(request,"gameJoinDateMax");
  if(birthMin!=null&&birthMax!=null&&birthMin.isAfter(birthMax)||joinMin!=null&&joinMax!=null&&joinMin.isAfter(joinMax))throw invalid("日期下限不能晚于上限");
  ageRange=profileRange(request,"age",new BigDecimal("120"));
  valueRange=profileRange(request,"simulatedValue",new BigDecimal("9999999999999999.99"));
  salaryRange=profileRange(request,"salary",new BigDecimal("9999999999999999.99"));
  contractDaysRange=daysRange(request);gameYearRange=profileRange(request,"gameContractEndYear",new BigDecimal("2200"));releaseRange=profileRange(request,"releaseClause",new BigDecimal("9999999999999999.99"));
  range("overallrating",alias(request,"overallMin","minOverall"),alias(request,"overallMax","maxOverall"));
  range("potential",alias(request,"potentialMin","minPotential"),alias(request,"potentialMax","maxPotential"));
  String code=alias(request,"attributeCode","attribute"),min=trim(request.parameter("minValue")),max=trim(request.parameter("maxValue"));
  if(code==null&&(min!=null||max!=null))throw invalid("属性范围需指定attributeCode");
  if(code!=null){ApprovedAttributeRange.requireApproved(code);range(code,min,max);if(min==null&&max==null)ranges.put(code,ApprovedAttributeRange.of(code,null,null,ATTRIBUTE_CEILING,false));}
  String encoded=trim(request.parameter("ranges"));
  if(encoded!=null)for(ApprovedAttributeRange range:ApprovedAttributeRange.parse(encoded,100,false))addRange(ApprovedAttributeRange.of(range.code,range.min,range.max,ceiling(range.code),false));
  String sort=alias(request,"sortBy","sort");sortBy=sort==null?"name":("ovr".equals(sort)?"overallrating":sort);
  if(!Arrays.asList("name","club","age","simulatedValue","salary","contractDaysRemaining","gameContractEndYear","releaseClauseAmount","birthDate","gameJoinDate","preferredFoot").contains(sortBy))ApprovedAttributeRange.requireApproved(sortBy);
  String direction=alias(request,"sortDirection","order");sortDirection=direction==null?"asc":direction;
  if(!"asc".equals(sortDirection)&&!"desc".equals(sortDirection))throw invalid("排序方向须为asc或desc");
  for(String unsupported:Arrays.asList("marketValueMin","marketValueMax"))
   if(trim(request.parameter(unsupported))!=null)throw new DomainException("FILTER_UNAVAILABLE",unsupported+"暂无可信来源，不能用于筛选");
 }
 private static java.time.LocalDate date(ApiRequest r,String k){String v=trim(r.parameter(k));if(v==null)return null;try{if(!v.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();return java.time.LocalDate.parse(v);}catch(RuntimeException e){throw invalid(k+"须为有效ISO日期YYYY-MM-DD");}}
 private static boolean between(java.time.LocalDate d,java.time.LocalDate min,java.time.LocalDate max){return min==null&&max==null||d!=null&&(min==null||!d.isBefore(min))&&(max==null||!d.isAfter(max));}
 private static Range daysRange(ApiRequest request){String a=trim(request.parameter("contractDaysMin")),b=trim(request.parameter("contractDaysMax"));if(a==null&&b==null)return null;try{BigDecimal min=a==null?null:new BigDecimal(a),max=b==null?null:new BigDecimal(b);for(BigDecimal v:Arrays.asList(min,max))if(v!=null&&(v.stripTrailingZeros().scale()>0||v.abs().compareTo(new BigDecimal("36525"))>0))throw new NumberFormatException();if(min!=null&&max!=null&&min.compareTo(max)>0)throw new NumberFormatException();return new Range(min,max);}catch(NumberFormatException e){throw invalid("合同剩余天数须为整数区间");}}
 private static Range profileRange(ApiRequest request,String name,BigDecimal ceiling){
  String a=trim(request.parameter(name+"Min")),b=trim(request.parameter(name+"Max"));
  if(a==null&&b==null)return null;
  try{BigDecimal min=a==null?null:new BigDecimal(a),max=b==null?null:new BigDecimal(b);
   if(min!=null&&(min.signum()<0||min.compareTo(ceiling)>0||min.scale()>2)
     ||max!=null&&(max.signum()<0||max.compareTo(ceiling)>0||max.scale()>2)
     ||min!=null&&max!=null&&min.compareTo(max)>0)throw new NumberFormatException();
   if("age".equals(name)&&(min!=null&&min.stripTrailingZeros().scale()>0||max!=null&&max.stripTrailingZeros().scale()>0))throw new NumberFormatException();
   return new Range(min,max);
  }catch(NumberFormatException failure){throw invalid(name+"范围无效");}
 }
 private static String trim(String value){return value==null||value.trim().isEmpty()?null:value.trim();}
 private static String alias(ApiRequest request,String primary,String legacy){
  String a=trim(request.parameter(primary)),b=trim(request.parameter(legacy));
  if(a!=null&&b!=null&&!a.equals(b))throw invalid("筛选别名冲突");return a==null?b:a;
 }
 private static Set<String> choices(String encoded,String name){
  Set<String> out=new LinkedHashSet<String>();if(encoded==null)return out;
  for(String raw:encoded.split(",",-1)){String value=raw.trim();if(value.isEmpty()||value.length()>100)throw invalid(name+"选项无效");out.add(value);}
  if(out.size()>25)throw invalid(name+"选项过多");return out;
 }
 private void range(String code,String lower,String upper){
  addRange(ApprovedAttributeRange.of(code,ApprovedAttributeRange.decimal(lower),ApprovedAttributeRange.decimal(upper),ceiling(code),false));
 }
 private void addRange(ApprovedAttributeRange range){
  if(!range.hasBounds())return;
  ApprovedAttributeRange previous=ranges.get(range.code);
  ranges.put(range.code,previous==null?range:previous.intersect(range));
 }
 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
 boolean needsAttributes(){return !ranges.isEmpty()||GameFieldDictionary.approved().containsKey(sortBy);}
 Set<String> codes(){return ranges.keySet();}
 String keyword(){return keyword;}
 boolean matches(Candidate item,boolean sourceClubAliasMatches){
  return matchesWithoutContractDays(item,sourceClubAliasMatches)&&matchesContractDays(item);
 }
 boolean matchesContractDays(Candidate item){return contractDaysRange==null||contractDaysRange.includes(item.contractDaysRemaining==null?null:BigDecimal.valueOf(item.contractDaysRemaining));}
 boolean matchesWithoutContractDays(Candidate item,boolean sourceClubAliasMatches){
  if(club!=null&&!club.equals(item.clubId))return false;
  if(league!=null&&!league.equals(item.leagueId))return false;
  if(origin!=null&&!origin.equals(item.originType))return false;
  if(!positions.isEmpty()){
   if(item.position==null||item.position.trim().isEmpty()){if(!positions.contains("UNKNOWN"))return false;}
   else {boolean found=false;for(String raw:item.position.split("[,/;|]"))if(positions.contains(raw.trim()))found=true;if(!found)return false;}
  }
  if(!availabilities.isEmpty()&&!availabilities.contains(item.availability))return false;
  if(!contractStatuses.isEmpty()&&!contractStatuses.contains(item.contractStatus))return false;
  if(preferredFoot!=null&&!preferredFoot.equals(item.preferredFoot==null?"UNKNOWN":item.preferredFoot))return false;
  if(!between(item.birthDate,birthMin,birthMax)||!between(item.gameJoinDate,joinMin,joinMax))return false;
  if(ageRange!=null&&!ageRange.includes(item.age==null?null:BigDecimal.valueOf(item.age)))return false;
  if(valueRange!=null&&!valueRange.includes(item.simulatedValue))return false;
  if(salaryRange!=null&&!salaryRange.includes(item.annualSalary))return false;
  if(gameYearRange!=null&&!gameYearRange.includes(item.gameContractEndYear==null?null:BigDecimal.valueOf(item.gameContractEndYear)))return false;
  if(releaseRange!=null&&!releaseRange.includes(item.releaseClauseAmount))return false;
  if(keyword!=null){
   String term=PlayerSearchAliases.normalize(keyword);
   if(term.isEmpty())return false;
   boolean found=PlayerSearchAliases.normalize(item.name).contains(term)
    ||PlayerSearchAliases.normalize(item.id).equals(term)
    ||PlayerSearchAliases.normalize(item.subjectRef).equals(term)
    ||PlayerSearchAliases.normalize(item.clubName).contains(term)
    ||sourceClubAliasMatches
    ||("REAL".equals(item.originType)&&PlayerSearchAliases.matches(item.subjectRef,keyword));
   if(!found)return false;
  }
  for(Map.Entry<String,ApprovedAttributeRange> range:ranges.entrySet())if(!range.getValue().includes(item.attributes.get(range.getKey())))return false;
  return true;
 }
 Comparator<Candidate> comparator(){return new Comparator<Candidate>(){
  public int compare(Candidate left,Candidate right){
   int result;
   if(Arrays.asList("birthDate","gameJoinDate","preferredFoot").contains(sortBy)){
    String a="birthDate".equals(sortBy)?left.birthDate==null?null:left.birthDate.toString():"gameJoinDate".equals(sortBy)?left.gameJoinDate==null?null:left.gameJoinDate.toString():left.preferredFoot;
    String b="birthDate".equals(sortBy)?right.birthDate==null?null:right.birthDate.toString():"gameJoinDate".equals(sortBy)?right.gameJoinDate==null?null:right.gameJoinDate.toString():right.preferredFoot;
    if(a==null||b==null)return missing(a,b,left.id,right.id);result=a.compareTo(b);
   }else if("name".equals(sortBy)||"club".equals(sortBy)){
    String a="name".equals(sortBy)?left.name:left.clubName,b="name".equals(sortBy)?right.name:right.clubName;
    if(a==null||b==null)return missing(a,b,left.id,right.id);
    result=PlayerSearchAliases.normalize(a).compareTo(PlayerSearchAliases.normalize(b));
   }else{
    BigDecimal a=numeric(left,sortBy),b=numeric(right,sortBy);
    if(a==null||b==null)return missing(a,b,left.id,right.id);
    result=a.compareTo(b);
   }
   return result==0?left.id.compareTo(right.id):"desc".equals(sortDirection)?-result:result;
  }
 };}
 private static BigDecimal numeric(Candidate item,String code){return "contractDaysRemaining".equals(code)?item.contractDaysRemaining==null?null:BigDecimal.valueOf(item.contractDaysRemaining):"gameContractEndYear".equals(code)?item.gameContractEndYear==null?null:BigDecimal.valueOf(item.gameContractEndYear):"releaseClauseAmount".equals(code)?item.releaseClauseAmount:"age".equals(code)?item.age==null?null:BigDecimal.valueOf(item.age):"simulatedValue".equals(code)?item.simulatedValue:"salary".equals(code)?item.annualSalary:item.attributes.get(code);}
 private static int missing(Object a,Object b,String left,String right){return a==null?(b==null?left.compareTo(right):1):-1;}
}
