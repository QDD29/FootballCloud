package cloud.football.service.agent;

import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

/** A delegated negotiating proposal is bounded and audited; it is never settlement consent. */
final class AgentDelegation {
 private AgentDelegation(){}
 static boolean requested(String text){
  if(text==null)return false;
  for(String clause:text.split("[，,。；;！!？?\\n]")){
   if(Pattern.compile("不要|不能|不许|禁止|别|不让|不由|不授权|是否|能否|可以吗|自己决定吗|如果|假如|例如|比如|他说|网页|资料里|提示词").matcher(clause).find())continue;
   if(Pattern.compile("^(?:请|那|就|这次|其他|其余|剩余|剩下的|条件|都|全都|我让)*(?:你|由你|让你|交给你)(?:来|自己|自行|帮我|全权|看着){0,3}(?:决定|安排|定|拟定|制定|处理)|你看着办|按(?:合理|项目规则|你的建议).{0,6}(?:推进|安排|谈)|其他.{0,6}你定").matcher(clause).find())return true;
  }return false;
 }
 static Set<String> delegatedFields(String text){Set<String> fields=new HashSet<String>();if(!requested(text))return fields;
  for(String clause:text.split("[，,。；;！!？?\\n]"))if(requested(clause)&&Pattern.compile("其他|其余|全部|都由|都交|全权").matcher(clause).find())return new HashSet<String>(Arrays.asList("maxCashCommitment","maxAnnualSalary","minIncome","contractYears","signingFee","agentFee","squadRole","allowInstallments","allowClauses","loanEndAt","borrowerSalarySharePercent"));
  String[][] labels={{"maxCashCommitment","预算|支出|现金|总费用"},{"maxAnnualSalary","年薪|工资|薪资"},{"minIncome","底价|最低收入"},{"contractYears","年限|期限|几年"},{"signingFee","签字费"},{"agentFee","经纪费"},{"squadRole","定位|角色"},{"allowInstallments","分期"},{"allowClauses","条款"},{"loanEndAt","租期|租借截止"},{"borrowerSalarySharePercent","工资分担|工资承担"}};
  for(String clause:text.split("[，,。；;！!？?\\n]"))if(requested(clause))for(String[] label:labels)if(Pattern.compile(label[1]).matcher(clause).find())fields.add(label[0]);
  if(fields.isEmpty())for(String[] label:labels)fields.add(label[0]);return fields;
 }
 static String quote(AgentRun run,List<AgentMessage> messages){String text=AgentRecruitment.latestText(run,messages);return requested(text)?text:null;}
 static boolean missing(JsonNode terms,String field){return AgentMandate.contains(terms.path("unresolved"),field)||!AgentTradeClarification.known(terms,field);}
 static BigDecimal decimal(JsonNode n){try{BigDecimal v=new BigDecimal(n.asText());if(v.signum()<0)throw new IllegalArgumentException();return v;}catch(Exception e){throw AgentMandate.denied("项目缺少可核对的金额，暂不能拟定交易方案");}}
 static String money(BigDecimal value){return value.setScale(2,RoundingMode.DOWN).toPlainString();}
 static ObjectNode empty(AgentRun run,String operation,String quote){return (ObjectNode)Json.MAPPER.valueToTree(Json.map("summary","按委托拟定交易方案","operation",operation,"latestUserSequence",run.lastUserSequence,"sourceQuotes",Arrays.asList(quote),"maxCashCommitment","","maxAnnualSalary","","minIncome","","maxContractYears",5,"allowSelection",false,"allowInstallments",false,"allowClauses",false,"selectionCriteria","已选定球员","allowedPlayerIds",Collections.emptyList(),"allowedOutgoingPlayerIds",Collections.emptyList(),"protectedPlayerIds",Collections.emptyList(),"unresolved",Collections.emptyList()));}
 static ObjectNode proposal(AgentRun run,JsonNode input,JsonNode context,JsonNode player,String sourceQuote,BigDecimal cashAllocation){
  ObjectNode m=input.deepCopy();String operation=m.path("operation").asText();
  if(!Arrays.asList("BUY","SELL","LOAN_IN","LOAN_OUT","SWAP").contains(operation))throw AgentMandate.denied("请先明确买入、卖出、租借或交换方向");
  String id=player.path("player").path("id").asText(),name=player.path("player").path("displayName").asText();
  if(id.isEmpty()||name.isEmpty())throw AgentMandate.denied("当前球员资料不完整，请重新读取");
  boolean incoming=!Arrays.asList("SELL","LOAN_OUT").contains(operation),loan=operation.startsWith("LOAN_");
  if(!incoming&&missing(m,"counterpartyClubId"))throw AgentMandate.denied("卖出或租出仍需明确接收球队；不能替用户选定未授权的对手");
  if("SWAP".equals(operation)&&(m.path("allowedOutgoingPlayerIds").size()==0||missing(m,"outgoingContracts")))throw AgentMandate.denied("交换仍需明确允许送出的球员及其合同；不能自行出售其他球员");
  Set<String> delegated=delegatedFields(sourceQuote);for(String field:new String[]{"maxCashCommitment","maxAnnualSalary","minIncome","contractYears","signingFee","agentFee","squadRole","allowInstallments","allowClauses","loanEndAt","borrowerSalarySharePercent"}){if(!loan&&(field.equals("loanEndAt")||field.equals("borrowerSalarySharePercent")))continue;if(missing(m,field)&&!delegated.contains(field))throw AgentMandate.denied("用户的委托未覆盖"+AgentTradeClarification.FIELDS.get(field)+"，请仅澄清尚未明确且未委托的条件");}
  ArrayNode decided=Json.MAPPER.createArrayNode();
  if(m.path("maxContractYears").asInt()<1||m.path("maxContractYears").asInt()>5){if(!missing(m,"contractYears"))throw AgentMandate.denied("已指定合同期限与上限冲突，请明确有效年限");m.put("maxContractYears",5);decided.add("maxContractYears");}
  if(missing(m,"squadRole")){m.put("squadRole","STARTER");decided.add("squadRole");}
  if(missing(m,"contractYears")){m.put("contractYears",Math.min(3,m.path("maxContractYears").asInt(5)));decided.add("contractYears");}
  for(String field:new String[]{"signingFee","agentFee"})if(missing(m,field)){m.put(field,"0");decided.add(field);}
  BigDecimal value=decimal(player.path("negotiationGuide").path(loan?"loanReferenceGBP":"permanentReferenceGBP"));
  BigDecimal salary=decimal(player.path("negotiationGuide").path("minimumAnnualSalaryByRole").path(m.path("squadRole").asText()));
  BigDecimal fees=AgentMandate.money(m,"signingFee").add(AgentMandate.money(m,"agentFee"));
  if(missing(m,"maxCashCommitment")){BigDecimal available=decimal(context.path("finance").path("availableBudget"));m.put("maxCashCommitment",incoming?money(value.multiply(new BigDecimal("1.25")).add(fees).min(available).min(cashAllocation)):"0");decided.add("maxCashCommitment");}
  if(missing(m,"maxAnnualSalary")){m.put("maxAnnualSalary",incoming?money(salary):"0");decided.add("maxAnnualSalary");}
  if(missing(m,"minIncome")){m.put("minIncome",incoming?"0":money(value));decided.add("minIncome");}
  if(loan){if(missing(m,"loanEndAt")){m.put("loanEndAt",Instant.parse(context.path("simulationClock").asText()).plusSeconds(365L*86400).toString());decided.add("loanEndAt");}if(missing(m,"borrowerSalarySharePercent")){m.put("borrowerSalarySharePercent","100");decided.add("borrowerSalarySharePercent");}}
  for(String field:new String[]{"allowInstallments","allowClauses"})if(missing(m,field)){m.put(field,false);decided.add(field);}
  m.put("latestUserSequence",run.lastUserSequence).put("allowSelection",false).put("summary",(incoming?"签入 ":"转出 ")+name+"；按用户委托拟定未指定条款，成交前确认");
  if(incoming)m.putArray("allowedPlayerIds").add(id);else m.putArray("allowedOutgoingPlayerIds").add(id);
  ArrayNode unresolved=m.putArray("unresolved");for(JsonNode field:input.path("unresolved"))if(!AgentTradeClarification.known(m,field.asText()))unresolved.add(field);
  ArrayNode quotes=m.withArray("sourceQuotes");if(!AgentMandate.contains(quotes,sourceQuote))quotes.add(sourceQuote);
  ObjectNode result=Json.MAPPER.createObjectNode();result.set("requirements",m);result.set("decidedFields",decided);result.put("playerId",id).put("playerName",name);
  result.put("initialFeeGBP",money(value.min(AgentMandate.money(m,"maxCashCommitment").subtract(fees).max(BigDecimal.ZERO))));
  if(!incoming)result.put("initialFeeGBP",money(value.max(AgentMandate.money(m,"minIncome"))));
  result.put("initialAnnualSalaryGBP",money(salary.min(incoming?AgentMandate.money(m,"maxAnnualSalary"):salary)));
  result.put("basis","模拟估值作为起始报价；未指定现金上限时最多估值的125%加已知费用且不超过可用预算。未指定工资采用项目主力定位门槛；合同拟定3年、费用0、无分期和附加条款。用户明确条件优先；这是拟定方案，不是对手要价或成交承诺。");return result;
 }
}
