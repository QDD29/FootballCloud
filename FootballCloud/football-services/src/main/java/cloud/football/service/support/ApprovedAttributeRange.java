package cloud.football.service.support;

import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.GameFieldDictionary;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Shared FC attribute validation and inclusive matching; missing values never match. */
public final class ApprovedAttributeRange {
 public final String code;
 public final BigDecimal min,max;
 private ApprovedAttributeRange(String code,BigDecimal min,BigDecimal max){this.code=code;this.min=min;this.max=max;}
 public static void requireApproved(String code){
  if(!GameFieldDictionary.approved().containsKey(code))throw new DomainException("ATTRIBUTE_UNINTERPRETED","未知或尚未解释属性: "+code);
 }
 public static BigDecimal decimal(String text){
  if(text==null||text.trim().isEmpty())return null;
  try{return new BigDecimal(text);}catch(NumberFormatException error){throw invalid("数值筛选无效");}
 }
 public static ApprovedAttributeRange of(String code,BigDecimal min,BigDecimal max,int ceiling,boolean requireBounds){
  requireApproved(code);
  if(requireBounds&&(min==null||max==null))throw invalid("属性范围必须给出上下界");
  BigDecimal limit=BigDecimal.valueOf(ceiling);
  if(min!=null&&(min.signum()<0||min.compareTo(limit)>0)||max!=null&&(max.signum()<0||max.compareTo(limit)>0))throw invalid("FC属性范围须在0至"+ceiling+"之间");
  if(min!=null&&max!=null&&min.compareTo(max)>0)throw invalid("属性范围上下界倒置");
  return new ApprovedAttributeRange(code,min,max);
 }
 public static List<ApprovedAttributeRange> parse(String encoded,int ceiling,boolean requireBounds){
  JsonNode parsed;
  try{parsed=Json.MAPPER.readTree(encoded);}catch(Exception error){throw invalid("属性范围须为有效JSON数组");}
  if(parsed==null||!parsed.isArray()||parsed.size()>GameFieldDictionary.approved().size())throw invalid("属性范围须为数组且不能超过已审定属性数量");
  List<ApprovedAttributeRange> ranges=new ArrayList<ApprovedAttributeRange>();
  for(JsonNode item:parsed){
   if(!item.isObject()||!item.path("code").isTextual())throw invalid("属性范围缺少code");
   JsonNode lower=item.get("min"),upper=item.get("max");
   if(lower!=null&&!lower.isNull()&&!lower.isNumber()||upper!=null&&!upper.isNull()&&!upper.isNumber())throw invalid("属性范围须为数值");
   ranges.add(of(item.path("code").asText(),lower==null||lower.isNull()?null:lower.decimalValue(),upper==null||upper.isNull()?null:upper.decimalValue(),ceiling,requireBounds));
  }
  return ranges;
 }
 public boolean hasBounds(){return min!=null||max!=null;}
 public boolean includes(BigDecimal value){return includes(value,min,max);}
 public static boolean includes(BigDecimal value,BigDecimal min,BigDecimal max){
  return value!=null&&(min==null||value.compareTo(min)>=0)&&(max==null||value.compareTo(max)<=0);
 }
 public ApprovedAttributeRange intersect(ApprovedAttributeRange other){
  if(!code.equals(other.code))throw new IllegalArgumentException("Cannot intersect different attributes");
  BigDecimal lower=min==null?other.min:other.min==null?min:min.max(other.min);
  BigDecimal upper=max==null?other.max:other.max==null?max:max.min(other.max);
  if(lower!=null&&upper!=null&&lower.compareTo(upper)>0)throw invalid("同一属性的筛选范围互不重叠");
  return new ApprovedAttributeRange(code,lower,upper);
 }
 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
}
