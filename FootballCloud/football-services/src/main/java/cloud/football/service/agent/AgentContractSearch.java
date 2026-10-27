package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.regex.*;

/** Contract day filters are business facts, not model arithmetic or status-label guesses. */
final class AgentContractSearch {
 private AgentContractSearch(){}
 static boolean requested(String text){return text!=null&&Pattern.compile("合同|合约").matcher(text).find()&&text.contains("到期")&&text.contains("天")&&Pattern.compile("搜索|搜|筛|找|列|所有|哪些|名单").matcher(text).find();}
 static ObjectNode query(JsonNode args,String text){
  AgentSafety.fields(args,"query");JsonNode input=args.path("query");if(!input.isMissingNode()&&!input.isObject())throw invalid("合同查询query须为对象");ObjectNode q=input.isObject()?input.deepCopy():Json.MAPPER.createObjectNode();
  Matcher days=Pattern.compile("([0-9]{1,5})\\s*天(内|以内|之内)?").matcher(text);if(days.find()){int value=Integer.parseInt(days.group(1));boolean within=days.group(2)!=null;int low=within?0:value;for(String key:new String[]{"contractDaysMin","contractDaysMax"}){int required="contractDaysMin".equals(key)?low:value;if(q.has(key)&&q.path(key).asInt(Integer.MIN_VALUE)!=required)throw invalid("必须保留用户的合同天数条件："+key+"="+required);q.put(key,required);}}
  if(!q.has("contractDaysMin")&&!q.has("contractDaysMax"))throw invalid("按天搜索须明确contractDaysMin/contractDaysMax，不能用EXPIRING状态代替实际日期");
  if(Pattern.compile("所有|全部").matcher(text).find()&&!text.contains("可交易")&&q.has("scope")&&!"ALL_PLAYERS".equals(q.path("scope").asText()))throw invalid("用户要求所有球员，scope须为ALL_PLAYERS，不能排除本队或被占用者");
  if("EXPIRING".equals(q.path("contractStatus").asText())&&!text.contains("状态"))throw invalid("天数筛选不要额外叠加EXPIRING状态标签；请省略contractStatus，保留实际日期范围");
  if(text.contains("中锋")&&!Pattern.compile("边锋|后腰|中场|后卫|门将|或者|或是").matcher(text).find()){if(q.has("position")&&!"ST".equals(q.path("position").asText())||q.has("positions")&&!"ST".equals(q.path("positions").asText()))throw invalid("必须保留用户的中锋ST条件");q.put("position","ST");}
  if(!q.has("scope"))q.put("scope","ALL_PLAYERS");if(!q.has("sortBy"))q.put("sortBy","contractDaysRemaining");if(!q.has("sortDirection"))q.put("sortDirection","asc");return q;
 }
 static DomainException invalid(String text){return new DomainException("AGENT_TOOL_ARGUMENTS",text);}
 static String render(JsonNode query,JsonNode coverage,JsonNode rows,int total,boolean complete){String min=query.path("contractDaysMin").asText(),max=query.path("contractDaysMax").asText();String interval=min.equals(max)?"恰好剩余"+max+"天":min.isEmpty()?"至多剩余"+max+"天":max.isEmpty()?"至少剩余"+min+"天":min+"至"+max+"天";StringBuilder text=new StringBuilder();text.append("已核对当前存档").append(coverage.path("totalBeforeDaysFilter").asInt()).append("人，找到").append(total).append("名合同").append(interval).append("到期的球员。");for(JsonNode row:rows)text.append('\n').append(row.path("name").asText()).append("：剩余").append(row.path("contractDaysRemaining").asLong()).append("天，到期日 ").append(row.path("contractEndAt").asText().substring(0,10)).append("。");if(!complete)text.append("\n当前仅展示前").append(rows.size()).append("人，结果尚未完整。");int unknown=coverage.path("unknownDates").asInt();if(unknown>0)text.append("\n另有").append(unknown).append("人缺少可按天计算的日期，未纳入匹配；其中").append(coverage.path("gameYearOnly").asInt()).append("人仅有FC快照到期年份，不能判断具体还剩多少天。");text.append("\n按当前存档模拟日期计算。");return text.toString();}
}
