package cloud.football.service.simulation;

import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Validated, version-independent schema for signed simulated trade clauses. */
public final class TradeExtrasRules {
 private TradeExtrasRules() { }
 public static final class ClauseSpec {
  public final String type,conditionType,buyoutType;
  public final BigDecimal amount,percentage,threshold;
  public final String json;
  private ClauseSpec(String type,String conditionType,String buyoutType,BigDecimal amount,
      BigDecimal percentage,BigDecimal threshold,JsonNode source) {
   this.type=type;this.conditionType=conditionType;this.buyoutType=buyoutType;
   this.amount=amount;this.percentage=percentage;this.threshold=threshold;this.json=source.toString();
  }
 }

 public static List<ClauseSpec> clauses(String raw,String tradeType) {
  JsonNode rows;
  try { rows=Json.MAPPER.readTree(raw==null?"[]":raw); }
  catch(Exception exception) { throw invalid("附加条款 JSON 无效"); }
  if(rows==null||!rows.isArray()||rows.size()>3)throw invalid("附加条款必须为最多三项的数组");
  List<ClauseSpec> parsed=new ArrayList<ClauseSpec>();Set<String> distinct=new HashSet<String>();
  for(JsonNode row:rows) {
   if(!row.isObject())throw invalid("附加条款必须为对象");
   String type=requiredEnum(row,"type","SELL_ON","BUYBACK","FIRST_REFUSAL","BONUS","BUYOUT");
   Set<String> allowed=new HashSet<String>(Arrays.asList("type"));
   BigDecimal amount=null,percentage=null,threshold=null;String condition=null,buyout=null;
   if("SELL_ON".equals(type)) {
    allowed.add("percentage");percentage=decimal(row,"percentage",false);
    if(percentage.signum()<=0||percentage.compareTo(new BigDecimal("40"))>0)
     throw invalid("转售分成比例须大于 0 且不超过 40%");
   }else if("BUYBACK".equals(type)) {
    allowed.add("amount");amount=decimal(row,"amount",true);
   }else if("FIRST_REFUSAL".equals(type)) {
    // The right gives its holder priority to negotiate; it does not transfer ownership.
   }else if("BONUS".equals(type)) {
    allowed.addAll(Arrays.asList("amount","conditionType","threshold"));
    amount=decimal(row,"amount",true);
    condition=requiredEnum(row,"conditionType","APPEARANCES","GOALS","ASSISTS","HONOUR");
    threshold=decimal(row,"threshold",false);
    if(threshold.stripTrailingZeros().scale()>0||threshold.signum()<=0||threshold.compareTo(new BigDecimal("10000"))>0)
     throw invalid("奖金触发次数须为 1 至 10000 的整数");
   }else {
    if(!"LOAN".equals(tradeType))throw invalid("买断条款只能用于租借");
    allowed.addAll(Arrays.asList("amount","buyoutType"));
    amount=decimal(row,"amount",true);
    buyout=requiredEnum(row,"buyoutType","OPTIONAL","MANDATORY");
   }
   java.util.Iterator<String> fields=row.fieldNames();
   while(fields.hasNext())if(!allowed.contains(fields.next()))throw invalid("附加条款包含未支持字段");
   String key="BONUS".equals(type)?type+":"+condition:type;
   if(!distinct.add(key))throw invalid("同类附加条款重复");
   parsed.add(new ClauseSpec(type,condition,buyout,amount,percentage,threshold,row));
  }
  return parsed;
 }

 public static List<String> exchangeIds(String raw,String targetPlayer) {
  JsonNode rows;
  try { rows=Json.MAPPER.readTree(raw==null?"[]":raw); }
  catch(Exception exception) { throw invalid("交换球员 JSON 无效"); }
  if(rows==null||!rows.isArray()||rows.size()>2)throw invalid("交换球员至多两名");
  Set<String> unique=new HashSet<String>();List<String> ids=new ArrayList<String>();
  for(JsonNode row:rows) {
   if(!row.isTextual()||row.asText().trim().isEmpty())throw invalid("交换球员 ID 无效");
   String id=row.asText().trim();
   if(id.equals(targetPlayer)||!unique.add(id))throw invalid("交换球员与目标重复");
   ids.add(id);
  }
  return ids;
 }

 private static String requiredEnum(JsonNode object,String name,String... values) {
  JsonNode node=object.get(name);
  if(node==null||!node.isTextual())throw invalid(name+"缺失或无效");
  String value=node.asText();
  if(!Arrays.asList(values).contains(value))throw invalid(name+"不支持: "+value);
  return value;
 }
 private static BigDecimal decimal(JsonNode object,String name,boolean positiveMoney) {
  JsonNode node=object.get(name);
  if(node==null||!node.isTextual())throw invalid(name+"须为数值文本");
  BigDecimal value;
  try { value=new BigDecimal(node.asText()); }
  catch(NumberFormatException exception) { throw invalid(name+"数值无效"); }
  if(value.signum()<0||value.precision()>18||value.scale()>2)throw invalid(name+"精度或范围无效");
  if(positiveMoney&&(value.signum()==0||value.compareTo(new BigDecimal("9999999999999999.99"))>0))
   throw invalid(name+"须为正数 GBP 金额");
  return value.setScale(2);
 }
 private static DomainException invalid(String message) {return new DomainException("INVALID_INPUT",message);}
}
