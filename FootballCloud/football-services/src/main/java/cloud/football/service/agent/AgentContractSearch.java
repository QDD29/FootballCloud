package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.regex.*;
import java.util.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import cloud.football.persistence.agent.AgentStep;

/** Contract day filters are business facts, not model arithmetic or status-label guesses. */
final class AgentContractSearch {
 private AgentContractSearch(){}
 private static final Pattern EARLIEST=Pattern.compile("最早(?:合同)?到期|合同.{0,12}到期最早|到期最早");
 private static final Pattern COUNT=Pattern.compile("(?<![0-9一二两三四五六七八九十百零])([0-9]{1,3}|[一二两三四五六七八九十]{1,3}|一百)\\s*(?:个|名|位|人)");
 static boolean requested(String text){return text!=null&&Pattern.compile("合同|合约").matcher(text).find()&&text.contains("到期")&&(Pattern.compile("天|年|个月").matcher(text).find()||EARLIEST.matcher(text).find())&&Pattern.compile("搜索|搜|筛|找|列|所有|哪些|名单").matcher(text).find();}
 private static int earliestLimit(String text){
  if(!EARLIEST.matcher(text).find())return 0;
  Matcher count=COUNT.matcher(text);
  return count.find()?Math.max(0,Math.min(100,number(count.group(1)))):0;
 }
 static ObjectNode query(JsonNode args,String text){return query(args,text,false);}
 private static ObjectNode query(JsonNode args,String text,boolean calendarBound){
  AgentSafety.fields(args,"query");JsonNode input=args.path("query");if(!input.isMissingNode()&&!input.isObject())throw invalid("合同查询query须为对象");ObjectNode q=input.isObject()?input.deepCopy():Json.MAPPER.createObjectNode();
  q.remove("resultLimit");
  int limit=earliestLimit(text);
  if(limit>0){
   if(!calendarBound&&!Pattern.compile("[0-9]+\\s*天").matcher(text).find()){
    q.put("contractDaysMin",0);
    q.remove("contractDaysMax");
   }
   q.put("resultLimit",limit).put("sortBy","contractDaysRemaining").put("sortDirection","asc");
   if(Pattern.compile("外队|其他球队|可交易").matcher(text).find())q.put("scope","TRADABLE");
  }
  Matcher days=Pattern.compile("([0-9]{1,5})\\s*天(内|以内|之内)?").matcher(text);if(days.find()){int value=Integer.parseInt(days.group(1));boolean within=days.group(2)!=null;int low=within?0:value;for(String key:new String[]{"contractDaysMin","contractDaysMax"}){int required="contractDaysMin".equals(key)?low:value;if(q.has(key)&&q.path(key).asInt(Integer.MIN_VALUE)!=required)throw invalid("必须保留用户的合同天数条件："+key+"="+required);q.put(key,required);}}
  if(!q.has("contractDaysMin")&&!q.has("contractDaysMax"))throw invalid("按天搜索须明确contractDaysMin/contractDaysMax，不能用EXPIRING状态代替实际日期");
  if(Pattern.compile("所有|全部").matcher(text).find()&&!text.contains("可交易")&&q.has("scope")&&!"ALL_PLAYERS".equals(q.path("scope").asText()))throw invalid("用户要求所有球员，scope须为ALL_PLAYERS，不能排除本队或被占用者");
  if("EXPIRING".equals(q.path("contractStatus").asText())&&!text.contains("状态"))throw invalid("天数筛选不要额外叠加EXPIRING状态标签；请省略contractStatus，保留实际日期范围");
  if(text.contains("中锋")&&!Pattern.compile("边锋|后腰|中场|后卫|门将|或者|或是").matcher(text).find()){if(q.has("position")&&!"ST".equals(q.path("position").asText())||q.has("positions")&&!"ST".equals(q.path("positions").asText()))throw invalid("必须保留用户的中锋ST条件");q.put("position","ST");}
  Long low=null,high=null;for(String key:new String[]{"contractDaysMin","contractDaysMax"})if(q.has(key)){String value=q.path(key).asText();if(!value.matches("-?[0-9]{1,5}")||Math.abs(Long.parseLong(value))>36525)throw invalid("合同剩余天数须为有效整数区间");if("contractDaysMin".equals(key))low=Long.parseLong(value);else high=Long.parseLong(value);}if(low!=null&&high!=null&&low>high)throw invalid("合同日期下限不能晚于上限");
  if(!q.has("scope"))q.put("scope","ALL_PLAYERS");if(!q.has("sortBy"))q.put("sortBy","contractDaysRemaining");if(!q.has("sortDirection"))q.put("sortDirection","asc");return q;
 }
 static ObjectNode query(JsonNode args,String text,long clock,List<AgentStep> steps,long userSequence){return query(args,text,clock,steps,userSequence,ZoneOffset.UTC);}
 static ObjectNode query(JsonNode args,String text,long clock,List<AgentStep> steps,long userSequence,ZoneId zone){
  ObjectNode previous=null;for(int i=steps.size()-1;i>=0;i--){AgentStep step=steps.get(i);if(step.sequenceNumber>=userSequence||!"SUCCEEDED".equals(step.status)||!"search_contracts".equals(step.toolName))continue;JsonNode result=AgentModelGateway.parse(step.resultJson);if(result.path("query").isObject()){previous=result.path("query").deepCopy();if(!previous.has("scope"))previous.put("scope",AgentModelGateway.parse(step.argumentsJson).path("query").path("scope").asText("ALL_PLAYERS"));}break;}
  AgentSafety.fields(args,"query");ObjectNode effective=args.deepCopy();JsonNode input=args.path("query");if(!input.isMissingNode()&&!input.isObject())throw invalid("合同查询query须为对象");ObjectNode q=input.isObject()?input.deepCopy():Json.MAPPER.createObjectNode();
  Matcher calendar=Pattern.compile("([0-9]{1,5}|[零一二两三四五六七八九十百]{1,5})\\s*(年|个月)").matcher(text);
  boolean shortFollowup=text.trim().matches("(?:那|改成|改为|换成|看)?[0-9一二两三四五六七八九十]+(?:年|个月|天)(?:内|以内|呢|的|到期|？|\\?)*");
  if(shortFollowup&&previous!=null){ObjectNode merged=previous.deepCopy();merged.remove(Arrays.asList("calendarWindow","contractWindowYears","contractWindowMonths"));Iterator<String> names=q.fieldNames();while(names.hasNext()){String key=names.next();if(!Arrays.asList("contractDaysMin","contractDaysMax","contractWindowYears","contractWindowMonths").contains(key)&&(!previous.has(key)||!previous.get(key).equals(q.get(key))))throw invalid("短追问须保留上一轮"+key+"条件；不能自行改范围或位置");}merged.setAll(q);q=merged;}
  if(calendar.find()){
   int amount=number(calendar.group(1));boolean years="年".equals(calendar.group(2));if(amount<1||amount>100)throw invalid("日历范围须为1至100年/月");
   LocalDate start=Instant.ofEpochMilli(clock).atZone(zone).toLocalDate(),end=years?start.plusYears(amount):start.plusMonths(amount);long days=ChronoUnit.DAYS.between(start,end);
   boolean within=Pattern.compile("内|以内|之内").matcher(text).find()||shortFollowup&&previous!=null&&previous.path("contractDaysMin").asInt(-1)==0;
   q.put("contractDaysMin",within?0:days).put("contractDaysMax",days);q.putObject("calendarWindow").put("unit",years?"YEAR":"MONTH").put("amount",amount).put("startDate",start.toString()).put("endDate",end.toString()).put("days",days);
  }else if(q.has("contractWindowYears")||q.has("contractWindowMonths"))throw invalid("日历年月必须来自本轮用户原话，不能自行改换日期条件");
  q.remove(Arrays.asList("contractWindowYears","contractWindowMonths"));JsonNode window=q.remove("calendarWindow");effective.set("query",q);ObjectNode result=query(effective,text,window!=null);if(window!=null)result.set("calendarWindow",window);return result;
 }
 static int number(String raw){String digits="一二三四五六七八九";if(raw.matches("[0-9]+"))return Integer.parseInt(raw);if("两".equals(raw))return 2;if("一百".equals(raw))return 100;if(raw.matches("[一二三四五六七八九]?十[一二三四五六七八九]?")){int at=raw.indexOf("十"),tens=at==0?1:digits.indexOf(raw.substring(0,at))+1,units=at==raw.length()-1?0:digits.indexOf(raw.substring(at+1))+1;return tens*10+units;}if(raw.length()==1&&digits.contains(raw))return digits.indexOf(raw)+1;throw invalid("无法核对日历年/月数量，请使用明确的整数");}
 static DomainException invalid(String text){return new DomainException("AGENT_TOOL_ARGUMENTS",text);}
}
