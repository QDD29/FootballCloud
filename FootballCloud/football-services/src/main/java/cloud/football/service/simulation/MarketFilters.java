package cloud.football.service.simulation;

import cloud.football.contracts.ApiRequest;
import cloud.football.domain.DomainException;
import java.math.BigDecimal;
import java.util.*;

/** Explicit optional FC ranges. Missing values never satisfy a numeric range. */
final class MarketFilters {
 private final Map<String,BigDecimal[]> ranges=new LinkedHashMap<String,BigDecimal[]>();
 MarketFilters(ApiRequest r){
  String position=r.parameter("position");
  if(position!=null&&!position.equals("UNKNOWN"))throw new DomainException("ATTRIBUTE_UNINTERPRETED","场景未固定已确认位置字典，仅可选UNKNOWN");
  range("overallrating",first(r,"overallMin","minOverall"),first(r,"overallMax","maxOverall"));
  range("potential",first(r,"potentialMin","minPotential"),first(r,"potentialMax","maxPotential"));
  String code=first(r,"attributeCode","attribute"),min=r.parameter("minValue"),max=r.parameter("maxValue");
  if(code==null&&(min!=null||max!=null))throw new DomainException("INVALID_INPUT","属性范围需指定attributeCode");
  if(code!=null){if(!cloud.football.ingestion.game.GameFieldDictionary.approved().containsKey(code))throw new DomainException("ATTRIBUTE_UNINTERPRETED","未知或尚未解释属性: "+code);range(code,min,max);if(!ranges.containsKey(code))ranges.put(code,new BigDecimal[]{null,null});}
 }
 private String first(ApiRequest r,String a,String b){String x=r.parameter(a),y=r.parameter(b);if(x!=null&&y!=null&&!x.equals(y))throw new DomainException("INVALID_INPUT","筛选别名冲突");return x==null?y:x;}
 private BigDecimal number(String v){if(v==null)return null;try{BigDecimal n=new BigDecimal(v);if(n.signum()<0||n.compareTo(new BigDecimal("99"))>0)throw new NumberFormatException();return n;}catch(NumberFormatException e){throw new DomainException("INVALID_INPUT","FC属性范围须为0至99");}}
 private void range(String code,String lo,String hi){if(lo==null&&hi==null)return;BigDecimal min=number(lo),max=number(hi);if(min!=null&&max!=null&&min.compareTo(max)>0)throw new DomainException("INVALID_INPUT","最小值不能大于最大值");ranges.put(code,new BigDecimal[]{min,max});}
 boolean hasAttributes(){return !ranges.isEmpty();}
 Set<String> codes(){return ranges.keySet();}
 boolean accepts(String code,BigDecimal value){BigDecimal[] r=ranges.get(code);return value!=null&&(r[0]==null||value.compareTo(r[0])>=0)&&(r[1]==null||value.compareTo(r[1])<=0);}
}
