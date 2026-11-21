package cloud.football.service.agent;

import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.util.regex.*;

/** A question is a read-only decision, never an authorization or confirmation. */
final class AgentTradeClarification {
 private AgentTradeClarification(){}
 static final Map<String,String> FIELDS=new LinkedHashMap<String,String>();
 static {
  String[][] fields={{"operation","交易方向"},{"maxCashCommitment","我方总现金支出上限"},{"maxAnnualSalary","我方完整年薪上限"},{"minIncome","最低收入"},{"contractYears","新合同年限"},{"signingFee","签字费"},{"agentFee","经纪费"},{"squadRole","新合同定位"},{"allowInstallments","是否分期"},{"allowClauses","是否附加条款"},{"allowedOutgoingPlayerIds","允许送出的球员"},{"outgoingContracts","送出球员在接收球队的新合同"},{"counterpartyClubId","接收球队"},{"loanEndAt","租借截止时间"},{"borrowerSalarySharePercent","租入方承担工资比例"}};
  for(String[] f:fields)FIELDS.put(f[0],f[1]);FIELDS.put("maxContractYears","合同期限上限");
 }
 static boolean known(JsonNode terms,String field){JsonNode value=terms.path(field);if(Arrays.asList("maxContractYears","contractYears").contains(field))return value.isIntegralNumber()&&value.canConvertToInt()&&value.asInt()>=1&&value.asInt()<=5;return !value.isMissingNode()&&!value.isNull()&&(!value.isTextual()||!value.asText().trim().isEmpty()&&!"UNSPECIFIED".equals(value.asText()))&&(!value.isArray()||value.size()>0);}
 static JsonNode current(AgentRun run){if(run.requirementsJson==null||run.requirementsSequence!=run.lastUserSequence)throw AgentMandate.denied("提问前先set_requirements记录本轮已明确条件；未明确字段留空并在unresolved中列出字段名，不得猜0");return AgentModelGateway.parse(run.requirementsJson);}
 static boolean gate(AgentRun run,List<AgentMessage> messages){
  try{AgentSafety.writable(run,messages);}catch(cloud.football.domain.DomainException readonly){return false;}
  return !informationOnly(AgentRecruitment.latestText(run,messages));
 }
 static boolean informationOnly(String text){return AgentContractSearch.requested(text)&&!Pattern.compile("买入|签下|买下|购买|卖出|租入|租出|开始谈判|继续谈判|确认成交").matcher(text).find()||AgentDialogue.informationQuestion(text)||AgentFollowupFacts.onlyQuery(text)||Pattern.compile("为什么|解释|说明|怎么算|费用构成|资金明细|查看|先别|暂停|停止|取消交易").matcher(text).find()&&!AgentFollowupFacts.requestsExecution(text)&&!Pattern.compile("(?:开始|继续|自动)(?:买入|交换|租借|出售|卖出|租入|租出)?(?:谈判|报价|交易|推进)|直接(?:推进|谈判|报价)").matcher(text).find();}
 static boolean needsNamedBuyer(AgentRun run,List<AgentMessage> messages){
  String text=AgentRecruitment.latestText(run,messages);
  return Pattern.compile("出售|卖出|转出|卖掉|租出").matcher(text).find()
    && !Pattern.compile("卖给|出售给|转给|转出给|租给|租出给|买方(?:是|为)|接收球队(?:是|为)").matcher(text).find()
    && Pattern.compile("(?:替我|帮我|由你|你来|自行|自动).{0,24}(?:找|挑|选|确定).{0,12}(?:买方|买家|接收球队|接收方)|(?:买方|买家|接收球队|接收方).{0,10}(?:由你|你来|交给你)(?:选|决定|确定)").matcher(text).find()
    && gate(run,messages);
 }
 static ObjectNode state(AgentRun run){return (ObjectNode)Json.MAPPER.valueToTree(Json.map("currentTermsRecorded",run.requirementsJson!=null&&run.requirementsSequence==run.lastUserSequence,"policy","交易阶段提问前必须set_requirements登记已知条件，再clarify_trade。缺失字段才问；已知0/false不是缺失。旧合同与用户指定新合同不同不构成冲突。条件完整必须工具推进至最终确认，不能再次索要开始授权。冲突须同一最新用户消息的两个不同明确值，或当前真实失败步骤。"));}
 static ObjectNode state(AgentRun run,List<AgentStep> steps){ObjectNode state=state(run);ArrayNode missing=state.putArray("missingFields");if(run.requirementsJson!=null&&run.requirementsSequence==run.lastUserSequence){JsonNode terms=AgentModelGateway.parse(run.requirementsJson);for(JsonNode field:terms.path("unresolved"))if(FIELDS.containsKey(field.asText())&&applicable(field.asText(),terms)&&!known(terms,field.asText()))missing.add(field);}state.set("allowedQuestionFields",Json.MAPPER.valueToTree(FIELDS.keySet()));for(int i=steps.size()-1;i>=0;i--){AgentStep step=steps.get(i);if(step.sequenceNumber<=run.lastUserSequence)break;if(!"prepare_trade".equals(step.toolName))continue;if("SUCCEEDED".equals(step.status))break;if("FAILED".equals(step.status)){JsonNode error=AgentModelGateway.parse(step.resultJson).path("error");state.set("latestFailedTrade",Json.MAPPER.valueToTree(Json.map("blockedStepId",step.id,"code",error.path("code").asText(),"message",error.path("message").asText(),"instruction","若该错误确实阻塞交易，用clarify_trade引用这个blockedStepId；已知预算不属于missingFields，不得扩大授权。")));break;}}return state;}
 static ObjectNode missingQuestion(AgentRun run,List<AgentMessage> messages,List<AgentStep> steps){
  if(!gate(run,messages)||run.requirementsJson==null||run.requirementsSequence!=run.lastUserSequence||AgentRecruitment.current(run,steps)==null)return null;
  JsonNode terms=AgentModelGateway.parse(run.requirementsJson);if(!terms.path("unresolved").isArray()||terms.path("unresolved").size()==0)return null;ObjectNode args=Json.MAPPER.createObjectNode();ArrayNode missing=args.putArray("missingFields");args.putArray("conflicts");Set<String> delegated=AgentDelegation.delegatedFields(AgentRecruitment.latestText(run,messages));
  for(JsonNode field:terms.path("unresolved")){String key=field.asText();if(!FIELDS.containsKey(key)||!applicable(key,terms)||known(terms,key)||delegated.contains(key)||"maxContractYears".equals(key)&&delegated.contains("contractYears"))return null;missing.add(key);}
  try{return question(run,args,messages,steps);}catch(cloud.football.domain.DomainException invalid){return null;}
 }
 static boolean applicable(String field,JsonNode m){String op=m.path("operation").asText();if(Arrays.asList("outgoingContracts").contains(field))return "SWAP".equals(op);if("allowedOutgoingPlayerIds".equals(field))return Arrays.asList("SELL","LOAN_OUT","SWAP").contains(op);if("counterpartyClubId".equals(field))return Arrays.asList("SELL","LOAN_OUT").contains(op);if(Arrays.asList("loanEndAt","borrowerSalarySharePercent").contains(field))return op.startsWith("LOAN_");return true;}
 static String fieldLabel(String field){
  if("maxCashCommitment".equals(field))return "(?:总现金预算|现金预算|总预算|现金上限|支出上限)";
  if("maxAnnualSalary".equals(field))return "(?:完整年薪上限|年薪上限|工资上限)";
  if("minIncome".equals(field))return "(?:最低收入|底价)";
  if("contractYears".equals(field))return "(?:合同|签约)(?:年限|期限)|(?:合同|签约)[^0-9，,。；;]{0,8}[1-5]\\s*年|[1-5]\\s*年(?:的)?合同";
  if("maxContractYears".equals(field))return "(?:合同|签约)(?:期限|年限)上限|最长(?:合同|签约)(?:期限|年限)?";
  if("squadRole".equals(field))return "定位|角色|CORE|STARTER|ROTATION|BENCH|核心|主力|轮换|替补";
  return null;
 }
 static boolean revisedField(String field,String text){
  boolean topic=false;String label=fieldLabel(field);if(label==null)return false;
  for(String clause:text.split("(?<![0-9])[，,]|[，,](?![0-9])|[。；;\\n]")){
   if(Pattern.compile(label,Pattern.CASE_INSENSITIVE).matcher(clause).find())topic=true;
   else for(String other:new String[]{"maxCashCommitment","maxAnnualSalary","minIncome","contractYears","maxContractYears","squadRole"})if(!other.equals(field)&&Pattern.compile(fieldLabel(other),Pattern.CASE_INSENSITIVE).matcher(clause).find()){topic=false;break;}
   if(topic&&Pattern.compile("改为|改成|调整为|更正为|以.{0,20}为准").matcher(clause).find())return true;
  }
  return false;
 }
 static String value(String field,String quote){
  if("contractYears".equals(field)){for(String expression:new String[]{"(?:合同|签约)(?:年限|期限)?[^0-9]{0,8}([1-5])\\s*年","([1-5])\\s*年(?:的)?合同"}){Matcher match=Pattern.compile(expression).matcher(quote);if(match.find())return match.group(1);}return null;}
  if("maxContractYears".equals(field)){Matcher match=Pattern.compile("(?:"+fieldLabel(field)+")[^0-9]{0,8}([1-5])\\s*年").matcher(quote);return match.find()?match.group(1):null;}
  if("squadRole".equals(field)){Matcher role=Pattern.compile("(?<![A-Za-z_])(?:CORE|STARTER|ROTATION|BENCH)(?![A-Za-z_])|核心|主力|轮换|替补",Pattern.CASE_INSENSITIVE).matcher(quote);if(!role.find())return null;String text=role.group();return "核心".equals(text)?"CORE":"主力".equals(text)?"STARTER":"轮换".equals(text)?"ROTATION":"替补".equals(text)?"BENCH":text.toUpperCase(Locale.ROOT);}
  String label=fieldLabel(field);if(label==null)return null;
  String amount="([0-9]+(?:[,，][0-9]{3})*(?:\\.[0-9]{1,2})?)\\s*(万|千|亿|[kKmM])?(?![0-9.,，])";
  for(String expression:new String[]{label+"[^0-9，,。；;]{0,8}"+amount,amount+"\\s*(?:英镑|GBP)?\\s*(?:的)?\\s*"+label}){
   Matcher match=Pattern.compile(expression,Pattern.CASE_INSENSITIVE).matcher(quote);if(!match.find())continue;
   java.math.BigDecimal n=new java.math.BigDecimal(match.group(1).replace(",","").replace("，",""));String unit=match.group(2);
   if("万".equals(unit))n=n.multiply(new java.math.BigDecimal("10000"));else if("千".equals(unit)||"k".equalsIgnoreCase(unit))n=n.multiply(new java.math.BigDecimal("1000"));else if("亿".equals(unit))n=n.multiply(new java.math.BigDecimal("100000000"));else if("m".equalsIgnoreCase(unit))n=n.multiply(new java.math.BigDecimal("1000000"));
   return n.stripTrailingZeros().toPlainString();
  }
  return null;
 }
 static ObjectNode question(AgentRun run,JsonNode args,List<AgentMessage> messages,List<AgentStep> steps){
  JsonNode m=current(run);for(String field:new String[]{"missingFields","conflicts"})if(!args.path(field).isArray()||args.path(field).size()>16)throw AgentMandate.denied("澄清字段必须是最多16项的数组");ArrayNode missing=Json.MAPPER.createArrayNode(),conflicts=Json.MAPPER.createArrayNode();List<String> lines=new ArrayList<String>();Set<String> seen=new HashSet<String>();
  for(JsonNode f:args.path("missingFields")){
   String field=f.asText();Set<String> delegated=AgentDelegation.delegatedFields(AgentRecruitment.latestText(run,messages));if(delegated.contains(field)||"maxContractYears".equals(field)&&delegated.contains("contractYears"))throw AgentMandate.denied("用户已委托你拟定这些条件，请调用delegate_trade(sourceQuote=本轮委托原话)；保留明确限制，不要重复询问，成交前仍须确认");if(!FIELDS.containsKey(field)||!applicable(field,m)||!seen.add(field))throw AgentMandate.denied("澄清字段无效、重复或不适用于本次交易；有效字段为"+FIELDS.keySet());
   if(known(m,field))throw AgentMandate.denied(FIELDS.get(field)+"已经明确，不能重复询问；登记并按原条件推进");
   if(!AgentMandate.contains(m.path("unresolved"),field))throw AgentMandate.denied("缺失字段须先记录在unresolved中");
   missing.add(field);lines.add("请明确"+FIELDS.get(field)+"。");
  }
  String latest=AgentRecruitment.latestText(run,messages);
  for(JsonNode conflict:args.path("conflicts")){
   AgentSafety.fields(conflict,"field","sourceQuotes");String field=conflict.path("field").asText();JsonNode quotes=conflict.path("sourceQuotes");if(!FIELDS.containsKey(field)||!seen.add(field)||quotes.size()!=2)throw AgentMandate.denied("冲突须对应一个字段及本轮两条原文");
   if(revisedField(field,latest))throw AgentMandate.denied("本轮已明确修改条件，应采用最新值，不能把旧值当成冲突");
   String a=quotes.path(0).asText(),b=quotes.path(1).asText(),av=value(field,a),bv=value(field,b);
   if(a.length()<2||b.length()<2||!latest.contains(a)||!latest.contains(b)||av==null||bv==null||av.equals(bv)||a.contains(b)||b.contains(a))throw AgentMandate.denied("未核实到本轮用户对同一条件给出两个不同明确值；旧合同、历史消息、模型或网页不构成新条件冲突");
   conflicts.add(field);lines.add(FIELDS.get(field)+"在本轮出现不同明确值（"+av+"、"+bv+"），请明确最终采用哪一个。");
  }
  if(args.hasNonNull("blockedStepId")){
   AgentStep found=null;for(AgentStep step:steps)if(args.path("blockedStepId").asText().equals(step.id))found=step;
   if(found==null||found.sequenceNumber<=run.lastUserSequence||!"FAILED".equals(found.status)||!"prepare_trade".equals(found.toolName))throw AgentMandate.denied("只能引用本轮真实失败的交易步骤");
   JsonNode error=AgentModelGateway.parse(found.resultJson).path("error");if(!Arrays.asList("INSUFFICIENT_BUDGET","PLAYER_REJECTED","NEGOTIATION_LIMIT","PLAYER_RESERVED","BUDGET_UNINITIALIZED").contains(error.path("code").asText())&&!("AGENT_CLARIFICATION_REQUIRED".equals(error.path("code").asText())&&Pattern.compile("^当前方案超出用户授权的 (?:maxCashCommitment|maxAnnualSalary)|^收入低于用户底价").matcher(error.path("message").asText()).find()))throw AgentMandate.denied("此错误应先纠正工具参数，不能转成重复澄清");
   for(AgentStep step:steps)if(step.sequenceNumber>found.sequenceNumber&&"SUCCEEDED".equals(step.status)&&"prepare_trade".equals(step.toolName))throw AgentMandate.denied("失败后已有新的交易结果，请重新读取，不能引用旧错误");
   lines.add("当前交易规则未通过："+error.path("message").asText()+"。请明确是否调整条件；未获新授权前保持原条件。");
  }
  if(lines.isEmpty())throw AgentMandate.denied("没有核实到缺失条件或冲突，不能再问是否开始；请按已明确条件推进至最终确认");
  ObjectNode queue=AgentTransferQueue.current(run,steps);if(queue!=null&&queue.path("entries").size()>1&&missing.size()==1&&"maxCashCommitment".equals(missing.get(0).asText())&&conflicts.size()==0&&!args.hasNonNull("blockedStepId")){lines.clear();lines.add("这组球员的总现金支出上限是多少？也可以让我按当前项目数据拟定合理方案，逐笔谈判，成交前再由你确认。");}
  if(missing.size()>1&&conflicts.size()==0&&!args.hasNonNull("blockedStepId")){List<String> labels=new ArrayList<String>();for(JsonNode f:missing)labels.add(FIELDS.get(f.asText()));lines.clear();lines.add("还需确定"+String.join("、",labels)+"。你可以指定这些条件，也可以说“你来拟定合理方案”，我会按当前项目数据提出方案并继续谈判，成交前再由你确认。");}
  ObjectNode result=(ObjectNode)Json.MAPPER.valueToTree(Json.map("clarification",true,"latestUserSequence",run.lastUserSequence,"text",String.join("\n",lines),"changesAuthorization",false));result.set("missingFields",missing);result.set("conflictingFields",conflicts);return result;
 }
}
