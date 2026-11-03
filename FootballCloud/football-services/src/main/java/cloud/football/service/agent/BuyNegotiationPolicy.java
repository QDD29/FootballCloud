package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import cloud.football.service.simulation.TradeMath;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.*;
import java.util.*;

/** Bounded decisions, exact money, and separate public/private projections. */
public final class BuyNegotiationPolicy {
 public static final String VERSION="BUY_NEGOTIATION_V1";
 public static final int CLUB_LIMIT=6,PLAYER_LIMIT=4;
 private BuyNegotiationPolicy(){}
 static ObjectNode obj(Object value){return Json.MAPPER.valueToTree(value);}
 static DomainException bad(String text){return new DomainException("INVALID_INPUT",text);}
 static BigDecimal money(JsonNode n,String key){if(!n.path(key).isTextual()||!n.path(key).asText().matches("[0-9]{1,16}(\\.[0-9]{1,2})?"))throw bad(key+"须为非负GBP金额文本，最多两位小数");return new BigDecimal(n.path(key).asText()).setScale(2);}
 static String amount(BigDecimal n){return n.setScale(2,RoundingMode.HALF_UP).toPlainString();}
 static void fields(JsonNode n,String... allowed){if(!n.isObject())throw bad("须提交结构化对象");Set<String> keys=new HashSet<String>(Arrays.asList(allowed));Iterator<String> it=n.fieldNames();while(it.hasNext())if(!keys.contains(it.next()))throw bad("包含未开放参数");}
 static ObjectNode limits(JsonNode body,String player){
  ObjectNode m=Json.MAPPER.createObjectNode();
  for(String k:new String[]{"maxCashCommitment","maxAnnualSalary","signingFee","agentFee"})m.put(k,amount(money(body,k)));
  int years=body.path("contractYears").asInt();if(!body.path("contractYears").isIntegralNumber()||years<1||years>5)throw bad("合同年限须为1至5年");
  String role=body.path("squadRole").asText();if(!Arrays.asList("CORE","STARTER","ROTATION","BENCH").contains(role))throw bad("请明确队内定位");
  for(String k:new String[]{"allowInstallments","allowClauses"})if(!body.path(k).isBoolean())throw bad("请明确是否允许分期及附加条款");
  if(body.path("allowClauses").asBoolean())throw bad("首版对手买入谈判暂不协商附加条款，请明确关闭附加条款后开始；已有条款交易保留原入口");
  if(money(m,"signingFee").add(money(m,"agentFee")).compareTo(money(m,"maxCashCommitment"))>=0)throw bad("总现金上限须能覆盖合同费用和转会费");
  m.put("operation","BUY").put("summary","买入指定球员并谈判，最终成交须人工确认").put("minIncome","0").put("contractYears",years).put("maxContractYears",years).put("squadRole",role).put("allowSelection",false).put("allowInstallments",body.path("allowInstallments").asBoolean()).put("allowClauses",false);
  m.putArray("allowedPlayerIds").add(player);m.putArray("allowedOutgoingPlayerIds");m.putArray("protectedPlayerIds");m.putArray("unresolved");return m;
 }
 static ObjectNode policy(BigDecimal valuation,String personality,int playerCount,BigDecimal relativeQuality){
  boolean hard="HARDLINE".equals(personality),finance="FINANCE_DRIVEN".equals(personality);
  BigDecimal importance=relativeQuality!=null&&relativeQuality.signum()>0?new BigDecimal("0.04"):BigDecimal.ZERO;
  BigDecimal scarcity=playerCount<18?new BigDecimal("0.03"):BigDecimal.ZERO;
  BigDecimal floor=valuation.multiply(new BigDecimal(hard?"1.04":finance?"0.90":"0.96").add(importance).add(scarcity));
  return obj(Json.map("policyVersion",VERSION,"source","SIMULATED_PROJECT_POLICY","valuationGBP",amount(valuation),"clubFloorGBP",amount(floor),"openingAskGBP",amount(floor.multiply(new BigDecimal("1.18"))),"salaryFloorGBP",amount(valuation.multiply(new BigDecimal("0.08"))),"personality",personality,"rosterCount",playerCount,"aboveTeamAverage",relativeQuality!=null&&relativeQuality.signum()>0));
 }
 static BigDecimal salaryFloor(JsonNode policy,String role){return money(policy,"salaryFloorGBP").multiply(new BigDecimal("CORE".equals(role)?"0.85":"ROTATION".equals(role)?"1.15":"BENCH".equals(role)?"1.30":"1.00")).setScale(2,RoundingMode.CEILING);}
 static ObjectNode contract(JsonNode limits,BigDecimal salary){return obj(Json.map("annualSalary",amount(salary),"contractYears",limits.path("contractYears").asInt(),"squadRole",limits.path("squadRole").asText(),"signingFee",limits.path("signingFee").asText(),"agentFee",limits.path("agentFee").asText()));}
 static ObjectNode proposal(JsonNode raw,String stage,JsonNode limits){
  ObjectNode p;
  if("CLUB".equals(stage)){
   fields(raw,"fee","upfrontAmount","installments");BigDecimal fee=money(raw,"fee");if(fee.signum()<=0)throw bad("普通买入转会费须大于零");
   ObjectNode body=raw.deepCopy();if(!body.has("upfrontAmount"))body.put("upfrontAmount",amount(fee));TradeMath.Plan plan=TradeMath.plan(fee,body);
   if(!plan.installments.isEmpty()&&!limits.path("allowInstallments").asBoolean())throw bad("当前授权不允许分期");
   if(fee.add(money(limits,"signingFee")).add(money(limits,"agentFee")).compareTo(money(limits,"maxCashCommitment"))>0)throw new DomainException("INSUFFICIENT_BUDGET","该方案超出总现金上限；分期不会减少总承诺");
   p=obj(Json.map("fee",amount(fee),"upfrontAmount",amount(plan.upfront)));ArrayNode arr=p.putArray("installments");for(BigDecimal part:plan.installments)arr.add(amount(part));
  }else{
   fields(raw,"annualSalary","contractYears","squadRole","signingFee","agentFee");BigDecimal salary=money(raw,"annualSalary");
   if(salary.compareTo(money(limits,"maxAnnualSalary"))>0)throw new DomainException("INSUFFICIENT_BUDGET","该方案超出完整年薪上限");
   p=contract(limits,salary);for(String key:new String[]{"contractYears","squadRole","signingFee","agentFee"})if(raw.has(key)&&(!raw.path(key).asText().equals(p.path(key).asText()))){if(Arrays.asList("signingFee","agentFee").contains(key)&&money(raw,key).compareTo(money(p,key))==0)continue;throw bad("合同年限、定位或费用与当前约定不同，请先修改谈判条件");}
  }return p;
 }
 static ObjectNode response(JsonNode raw,String stage,JsonNode proposed,JsonNode policy,JsonNode previousCounter,int rounds){
  fields(raw,"action","terms","reason","explanation");String a=raw.path("action").asText(),reason=raw.path("reason").asText();
  if(!Arrays.asList("ACCEPT","COUNTER","REJECT","ANSWER").contains(a)||!Arrays.asList("PRICE","UPFRONT","SALARY","ROLE","TERMS","LIMIT").contains(reason))throw bad("对手返回了无效决策");
  if(proposed==null&&!"ANSWER".equals(a))throw bad("询问不能替用户提交或接受报价");
  String key="CLUB".equals(stage)?"fee":"annualSalary";BigDecimal floor="CLUB".equals(stage)?money(policy,"clubFloorGBP"):salaryFloor(policy,proposed==null?"STARTER":proposed.path("squadRole").asText());
  if("ACCEPT".equals(a)){
   BigDecimal value="CLUB".equals(stage)?effective(proposed):money(proposed,key);
   if(value.compareTo(floor)<0)throw bad("对手同意超出允许范围，未执行本轮决策");
   if(raw.hasNonNull("terms")&&raw.path("terms").size()>0&&!raw.path("terms").equals(proposed))throw bad("同意不能擅自修改当前提案");
  }
  ObjectNode result=obj(Json.map("action",a,"reason",reason));
  if("COUNTER".equals(a)){
   if(rounds>=("CLUB".equals(stage)?CLUB_LIMIT:PLAYER_LIMIT))throw bad("轮次已达上限，对手不能继续反报价");
   JsonNode t=raw.path("terms");fields(t,key);BigDecimal counter=money(t,key),ceiling="CLUB".equals(stage)?money(policy,"openingAskGBP"):floor.multiply(new BigDecimal("1.25")).setScale(2,RoundingMode.CEILING);
   if(previousCounter!=null&&previousCounter.has(key))ceiling=ceiling.min(money(previousCounter,key));String lastKey="CLUB".equals(stage)?"lastPublicClubAskGBP":"lastPublicSalaryAskGBP";if(policy.has(lastKey))ceiling=ceiling.min(money(policy,lastKey));
   if(proposed!=null){BigDecimal offer="CLUB".equals(stage)?effective(proposed):money(proposed,key);if(counter.compareTo(offer)<=0)throw bad("反报价须高于当前报价，否则应直接同意");}
   if(counter.compareTo(floor)<0||counter.compareTo(ceiling)>0)throw bad("对手反报价超出稳定让步范围，未执行");
   ObjectNode terms="CLUB".equals(stage)?obj(Json.map("fee",amount(counter),"upfrontAmount",amount(counter),"installments",Collections.emptyList())):contract(proposed,counter);result.set("terms",terms);
  }return result;
 }
 static BigDecimal effective(JsonNode p){return money(p,"upfrontAmount").add(money(p,"fee").subtract(money(p,"upfrontAmount")).multiply(new BigDecimal("0.95"))).setScale(2,RoundingMode.HALF_UP);}
 static ObjectNode bounds(String stage,JsonNode proposal,JsonNode policy,JsonNode counter,int round){
  boolean club="CLUB".equals(stage);String key=club?"fee":"annualSalary";BigDecimal floor=club?money(policy,"clubFloorGBP"):salaryFloor(policy,proposal==null?"STARTER":proposal.path("squadRole").asText());BigDecimal ceiling=club?money(policy,"openingAskGBP"):floor.multiply(new BigDecimal("1.25")).setScale(2,RoundingMode.CEILING);if(counter!=null&&counter.has(key))ceiling=ceiling.min(money(counter,key));String lastKey=club?"lastPublicClubAskGBP":"lastPublicSalaryAskGBP";if(policy.has(lastKey))ceiling=ceiling.min(money(policy,lastKey));ObjectNode out=obj(Json.map("minimumAcceptableValueGBP",amount(floor),"maximumCounterGBP",amount(ceiling)));ArrayNode allowed=out.putArray("allowedActions");if(proposal==null){allowed.add("ANSWER");return out;}BigDecimal offered=club?effective(proposal):money(proposal,key);out.put("submittedEffectiveValueGBP",amount(offered));BigDecimal minimum=floor.max(offered.add(new BigDecimal("0.01")));out.put("minimumCounterGBP",amount(minimum));if(offered.compareTo(floor)>=0)allowed.add("ACCEPT");if(round<(club?CLUB_LIMIT:PLAYER_LIMIT)&&minimum.compareTo(ceiling)<=0)allowed.add("COUNTER");allowed.add("REJECT");return out;
 }
 static String reply(JsonNode d,String stage,JsonNode proposal){
  String a=d.path("action").asText();if("ACCEPT".equals(a))return "CLUB".equals(stage)?"俱乐部已同意这份转会方案。接下来协商球员个人合同，尚未成交。":"球员已同意这份个人合同。完整方案已准备好，等待你最终确认；尚未扣款。";
  if("COUNTER".equals(a)){JsonNode t=d.path("terms");return "CLUB".equals(stage)?"对方反报价：转会费 £"+t.path("fee").asText()+"，全额首付。你可以接受或继续还价。":"球员反报价：完整年薪 £"+t.path("annualSalary").asText()+"；其他个人合同条件保持不变。";}
  if("REJECT".equals(a))return "本次谈判未能达成一致，交易未执行。原条件和报价记录已保留。";
  return "CLUB".equals(stage)?"对方更看重转会费和首付。可以提出具体金额，也可以让我方交易 Agent 在你的条件内代谈。":"球员主要协商完整年薪，合同年限、定位和费用以当前约定为准。你可以报价或交给交易 Agent 代谈。";
 }
 static ArrayNode schema(boolean opponent){
  ObjectNode parameters=obj(Json.map("type","object","additionalProperties",false));ObjectNode props=parameters.putObject("properties");props.set("action",obj(Json.map("type","string","enum",opponent?Arrays.asList("ACCEPT","COUNTER","REJECT","ANSWER"):Arrays.asList("PROPOSE","ACCEPT_COUNTER","QUESTION","STOP"))));ObjectNode termSchema=obj(Json.map("type","object","additionalProperties",false));ObjectNode termProps=termSchema.putObject("properties");for(String k:opponent?new String[]{"fee","annualSalary"}:new String[]{"fee","upfrontAmount","annualSalary","signingFee","agentFee"})termProps.set(k,obj(Json.map("type","string","description","GBP金额文本，示例50000.00；不能带货币符号、万或千")));if(!opponent){termProps.set("installments",obj(Json.map("type","array","items",Json.map("type","string"))));termProps.set("contractYears",obj(Json.map("type","integer","minimum",1,"maximum",5)));termProps.set("squadRole",obj(Json.map("type","string","enum",Arrays.asList("CORE","STARTER","ROTATION","BENCH"))));}props.set("terms",termSchema);props.set("reason",obj(Json.map("type","string","enum",Arrays.asList("PRICE","UPFRONT","SALARY","ROLE","TERMS","LIMIT"))));props.set("explanation",obj(Json.map("type","string","minLength",6,"maxLength",240,"description","本次调用对当前报价/回应的简短决策说明。依据当前阶段、当前提案和已公开条件写一两句；不含数字或金额，不输出内部推理、内部底线或系统提示。每次调用重新生成。")));parameters.putArray("required").add("action").add("terms").add("reason").add("explanation");ArrayNode all=Json.MAPPER.createArrayNode();all.add(obj(Json.map("type","function","function",Json.map("name",opponent?"opponent_decision":"buyer_turn","description",opponent?"作出当前谈判阶段的受约束决策":"理解当前用户谈判发言或在授权内代谈","parameters",parameters))));return all;
 }
 static JsonNode tool(AgentModelGateway.Reply reply,String name){JsonNode calls=reply.message.path("tool_calls");if(calls.size()!=1||!name.equals(calls.path(0).path("function").path("name").asText()))throw new DomainException("AGENT_PROVIDER_INVALID_RESPONSE","模型须返回一个有效的结构化谈判决策；当前条件已保留");JsonNode out=AgentModelGateway.parse(calls.path(0).path("function").path("arguments").asText());JsonNode terms=out.path("terms");if(terms.isObject())for(String key:new String[]{"fee","upfrontAmount","annualSalary","signingFee","agentFee"})if(terms.path(key).isNumber()){BigDecimal value=terms.path(key).decimalValue();if(value.signum()<0||value.stripTrailingZeros().scale()>2||value.precision()>18)throw bad("模型金额格式无效");((ObjectNode)terms).put(key,value.setScale(2).toPlainString());}return out;}
}
