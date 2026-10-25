package cloud.football.service.agent;

import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.regex.Pattern;

/** Read-only explanations. Amounts come from fresh business views, never model arithmetic. */
final class AgentTradeFacts {
 static final String VERSION="TRADE_FACTS_V1";
 private AgentTradeFacts(){}
 static int lastRevision(List<AgentStep> steps){int latest=0;for(AgentStep step:steps)if("SUCCEEDED".equals(step.status)&&(step.toolName.startsWith("confirmed_")||Arrays.asList("prepare_trade","set_requirements","recovered_manual_completion","recovered_concurrent_completion").contains(step.toolName)))latest=Math.max(latest,step.sequenceNumber);return latest;}
 static boolean requested(AgentRun run,List<AgentMessage> history){
  String text=AgentRecruitment.latestText(run,history);
  return AgentFollowupFacts.requested(text)||Pattern.compile("解释|说明|为什么|怎么算|费用构成|资金明细").matcher(text).find()
   &&Pattern.compile("合同|年限|费用|签字费|经纪费|预算|年薪|工资|现金|分期|买断|报价|付款|交易|资金|条款").matcher(text).find();
 }
 static boolean specific(AgentRun run,List<AgentMessage> history){return Pattern.compile("这笔|该笔|这份报价|刚完成|已完成|具体报价|该报价").matcher(AgentRecruitment.latestText(run,history)).find();}
 static boolean continueTrading(AgentRun run,List<AgentMessage> history){
  String text=AgentRecruitment.latestText(run,history);if(AgentTradeClarification.informationOnly(text))return false;
  try{AgentSafety.writable(run,history);}catch(cloud.football.domain.DomainException readOnly){return false;}
  return AgentFollowupFacts.requestsExecution(text)||Pattern.compile("(?:开始|继续|自动|直接)(?:买入|交换|租借|出售|卖出|租入|租出)?(?:谈判|报价|交易|推进)").matcher(text).find();
 }
 static String amount(JsonNode n){
  if(n==null||n.isNull()||n.isMissingNode()||n.asText().isEmpty())return "尚未约定";
  try{return new DecimalFormat("#,##0.00",DecimalFormatSymbols.getInstance(Locale.ROOT)).format(new BigDecimal(n.asText()))+" GBP";}
  catch(NumberFormatException invalid){return "未知";}
 }
 static String value(JsonNode n){return n==null||n.isNull()||n.isMissingNode()||n.asText().isEmpty()?"尚未约定":n.asText();}
 static String role(JsonNode n){String v=value(n);return "CORE".equals(v)?"核心":"STARTER".equals(v)?"主力":"ROTATION".equals(v)?"轮换":"BENCH".equals(v)?"替补":v;}
 static ObjectNode explain(JsonNode fresh){
  StringBuilder text=new StringBuilder("以下依据当前存档的模拟数据与项目交易规则，非现实合同或实时工资。\n");
  JsonNode f=fresh.path("finance");
  if(f.path("initialized").asBoolean())text.append("当前资金：现金余额 ").append(amount(f.get("cashBalance"))).append("；已预留义务 ").append(amount(f.get("reservedObligations"))).append("；可用预算 ").append(amount(f.get("availableBudget"))).append("；当前账本年度工资承诺 ").append(amount(f.get("annualSalaryCommitment"))).append("。\n");
  else text.append("当前资金尚未初始化，不能把缺失金额当成0或可支配预算。\n");
  JsonNode req=fresh.path("requirements");
  if(req.isObject()){
   if(fresh.path("requirementsCurrent").asBoolean())text.append("本轮已记录的我方总现金承诺上限 ").append(amount(req.get("maxCashCommitment"))).append("、完整年薪上限 ").append(amount(req.get("maxAnnualSalary"))).append("；上限不是实际出价或成交价。\n");
   else text.append("前轮条件仅保留为历史记录，尚未登记为本轮授权；本说明不采用旧预算作为本轮条件。\n");
  }
  JsonNode o=fresh.path("offer"),t=o.path("terms"),p=t.path("preview");String club=fresh.path("clubId").asText();
  if(o.isObject()){
   text.append("报价对象：").append(value(o.get("playerName"))).append("；状态 ").append(value(o.get("status"))).append("；").append(value(o.get("fromClubName"))).append(" → ").append(value(o.get("toClubName"))).append("。\n");
   text.append("以下为该报价的方案拆分，不表示本次已付款：固定费用 ").append(amount(o.get("fee"))).append("；首付 ").append(amount(t.get("upfrontAmount"))).append("；未来分期合计 ").append(amount(p.get("futureInstallments"))).append("。\n");
   String payer=t.path("cashPayerClub").asText(o.path("toClub").asText());
   text.append("我方是固定费用的").append(club.equals(payer)?"付款方":"收款方").append("；签字费 ").append(amount(t.get("signingFee"))).append("、经纪费 ").append(amount(t.get("agentFee"))).append("由转入俱乐部承担，").append(club.equals(o.path("toClub").asText())?"属于我方费用":"不属于我方支出").append("。\n");
   text.append("该球员在转入俱乐部的新合同：完整年薪 ").append(amount(t.get("annualSalary"))).append("；期限 ").append(value(t.get("contractYears"))).append(" 年；定位 ").append(role(t.get("squadRole"))).append("。\n");
   if("LOAN".equals(o.path("type").asText()))text.append("租借截止 ").append(value(o.get("loanEndAt"))).append("；借入方工资承担比例 ").append(value(t.get("borrowerSalarySharePercent"))).append("%；该借入合同年度工资承诺 ").append(amount(p.get("annualSalaryCommitment"))).append("。完整年薪、工资分担与租借费是不同口径。\n");
   else text.append("该转入合同年度工资承诺 ").append(amount(p.get("annualSalaryCommitment"))).append("；这是转入方的新合同金额，不能当作我方账本的净变化。\n");
   for(JsonNode a:t.path("exchangeAssets"))text.append("交换送出球员 ").append(value(a.get("playerName"))).append("：在接收方的新合同年薪 ").append(amount(a.get("annualSalary"))).append("，").append(value(a.get("contractYears"))).append(" 年，").append(role(a.get("squadRole"))).append("；不是复制其旧合同。\n");
   text.append("分期 ").append(t.path("installments").size()).append(" 笔；附加条款 ").append(t.path("clauses").size()).append(" 项。未触发奖金或转售分成不能算成已付款，强制买断按实际义务预留，支付仍需单独确认。\n");
   for(JsonNode item:t.path("installments"))text.append("方案第 ").append(value(item.get("sequenceNumber"))).append(" 期：").append(amount(item.get("amount"))).append("；仅按实际义务手动确认付款，不推定自动扣款日期。\n");
   for(JsonNode clause:t.path("clauses")){
    String kind=clause.path("type").asText();text.append("方案条款 ").append(kind).append("：");
    if("SELL_ON".equals(kind))text.append("转售分成 ").append(value(clause.get("percentage"))).append("%");
    else if("BONUS".equals(kind))text.append("事件 ").append(value(clause.get("conditionType"))).append("，阈值 ").append(value(clause.get("threshold"))).append("，金额 ").append(amount(clause.get("amount")));
    else if("BUYOUT".equals(kind))text.append("MANDATORY".equals(clause.path("buyoutType").asText())?"强制买断 ":"可选买断 ").append(amount(clause.get("amount")));
    else if("BUYBACK".equals(kind))text.append("回购申请金额 ").append(amount(clause.get("amount")));
    else if("FIRST_REFUSAL".equals(kind))text.append("优先购买申请，不直接付款或改归属");
    else text.append("未提供可核对的说明规则");
    text.append("；此处是约定内容，实际触发与支付须另查义务和流水。\n");
   }
   if(fresh.hasNonNull("transferId")){
    BigDecimal income=BigDecimal.ZERO,expenses=BigDecimal.ZERO;int count=0;
    for(JsonNode e:fresh.path("entries")){BigDecimal v=new BigDecimal(e.path("amount").asText());if(v.signum()>0)income=income.add(v);else expenses=expenses.subtract(v);count++;}
    text.append("该笔交易我方实际已入账：收入 ").append(amount(new DecimalNode(income))).append("；支出 ").append(amount(new DecimalNode(expenses))).append("；共 ").append(count).append(" 条现金流水。这与未付款的未来义务分别核对。\n");
   }else text.append("尚无该报价的成交记录，以上方案金额不作为已成交或已扣款的证据。\n");
  }
  if(fresh.has("followups"))AgentFollowupFacts.append(text,fresh);
  else text.append("项目要求先明确合同年限和费用，再取得俱乐部及球员同意；合同期限为1至5年。接受报价不会直接改归属，最终成交、分期付款、归还、买断和条款支付均须有效确认。模拟合同、付款和事件不会随现实时间自动执行；未知条件不会按0补齐。");
  ObjectNode result=Json.MAPPER.createObjectNode();result.put("version",VERSION).put("text",text.toString()).set("basis",fresh);return result;
 }
 static ObjectNode canonical(JsonNode report){ObjectNode wire=Json.MAPPER.createObjectNode();wire.put("role","assistant").put("content",report.path("text").asText());JsonNode b=report.path("basis");wire.set("tradeFactsBasis",Json.MAPPER.valueToTree(Json.map("version",VERSION,"latestUserSequence",b.path("latestUserSequence"),"saveId",b.path("saveId"),"offerId",b.path("offer").path("id"))));return wire;}
}
