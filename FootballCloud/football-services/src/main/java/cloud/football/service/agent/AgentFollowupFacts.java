package cloud.football.service.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import cloud.football.service.support.Json;
import java.math.BigDecimal;
import java.util.*;

/** Facts and possible routes are not authorization. Every final action uses the existing confirmation path. */
final class AgentFollowupFacts {
 static final String VERSION="FOLLOWUP_FACTS_V4";
 private AgentFollowupFacts(){}
 static boolean requested(String text){return text.matches("(?s).*(分期|买断|条款|义务|待办|奖金|购买权|归还|租借|到期).*")&&text.matches("(?s).*(解释|说明|状态|哪些|没付|未付|付过|进度|查看|看看|是否|能否).*");}
 static String unconditional(String text){return text.replaceAll("(?:如果|若)?(?:已经|已)(?:结算|支付|买断|归还)(?:了)?(?:则|就)(?:不要|别|不)(?:再|继续)?(?:支付|结算|买断|归还)","");}
 static String withoutNegatives(String text){return unconditional(text).replaceAll("(?:别|不要|暂不|不)(?:开始|继续|自动|再)?(?:支付|买断|结算|归还|申请)","");}
 static boolean requestsExecution(String text){return java.util.regex.Pattern.compile("(?:准备|开始|继续|自动|直接)(?:(?:按|采用|依照)[^。；;！？!?不别查看读释]{0,24})?(?:支付|买断|结算|归还|申请)|^(?:请|帮我)?(?:支付|买断|结算|归还|申请)").matcher(withoutNegatives(text)).find();}
 static boolean negativeOnly(String text){return !withoutNegatives(text).equals(text)&&!requestsExecution(text);}
 static boolean forbidden(String operation,String text){String verb="BUYOUT".equals(operation)?"买断":"RETURN".equals(operation)?"归还":is(operation,"PAY_INSTALLMENT","PAY_CLAUSE")?"支付|结算":"EXERCISE_CLAUSE".equals(operation)?"申请":null;return verb!=null&&java.util.regex.Pattern.compile("(?:别|不要|暂不|不)(?:开始|继续|自动|再)?(?:"+verb+")").matcher(unconditional(text)).find();}
 static boolean onlyQuery(String text){return requested(text)&&!requestsExecution(text);}
 static boolean collection(String text){String relevant=text.replaceAll("(?:不看|不(?:要|用|是)|无需)(?:全部|所有)","");return java.util.regex.Pattern.compile("全部|所有|各笔|各期|第\\s*[0-9一二三四五六七八九]+\\s*期.{0,120}第?\\s*[0-9一二三四五六七八九]+\\s*期").matcher(relevant).find();}
 static boolean statusRequested(String text){return requested(text)&&java.util.regex.Pattern.compile("状态|没付|未付|已付|已支付|已结算|待付|待办|义务|后续|到期").matcher(text).find();}
 static ObjectNode continuation(cloud.football.persistence.agent.AgentRun run,List<cloud.football.persistence.agent.AgentStep> steps){
  Map<String,Set<Integer>> seen=new HashMap<String,Set<Integer>>();Map<String,Integer> totals=new HashMap<String,Integer>();String last=null;ObjectNode lastFilters=null;
  for(cloud.football.persistence.agent.AgentStep step:steps)if(step.sequenceNumber>run.lastUserSequence&&"trade_explain".equals(step.toolName)&&"SUCCEEDED".equals(step.status)){
   JsonNode report=AgentModelGateway.parse(step.resultJson).path("basis").path("followups"),args=AgentModelGateway.parse(step.argumentsJson);if(!report.isObject()||args.has("targetId"))continue;lastFilters=AgentFollowupCards.filters(args);last=Json.canonical(lastFilters);if(!seen.containsKey(last))seen.put(last,new HashSet<Integer>());seen.get(last).add(report.path("page").asInt());totals.put(last,report.path("total").asInt());
  }
  if(last!=null)for(int page=1;page<=Math.max(1,(totals.get(last)+19)/20);page++)if(!seen.get(last).contains(page)){ObjectNode next=lastFilters.deepCopy();next.put("mode","FOLLOWUPS").put("page",page).put("notice","清单还有未覆盖页，必须按此参数继续；不能用通用资金说明结束");return next;}return null;
 }
 static ObjectNode continuationAfter(cloud.football.persistence.agent.AgentRun run,List<cloud.football.persistence.agent.AgentStep> steps,JsonNode args,JsonNode result){
  List<cloud.football.persistence.agent.AgentStep> proposed=new ArrayList<cloud.football.persistence.agent.AgentStep>(steps);cloud.football.persistence.agent.AgentStep next=new cloud.football.persistence.agent.AgentStep();next.toolName="trade_explain";next.status="SUCCEEDED";next.sequenceNumber=run.nextSequence;next.argumentsJson=args.toString();next.resultJson=result.toString();proposed.add(next);return continuation(run,proposed);
 }
 static String number(JsonNode value){BigDecimal n=money(value);return n==null?AgentTradeFacts.value(value):n.stripTrailingZeros().toPlainString();}

 static boolean is(String value,String... values){return Arrays.asList(values).contains(value);}
 static BigDecimal money(JsonNode n){try{return n==null||n.isNull()||n.isMissingNode()?null:new BigDecimal(n.asText());}catch(NumberFormatException bad){return null;}}
 static String label(String kind,String type,String status){
  if("LOAN".equals(kind))return "ACTIVE".equals(status)?"租借进行中":"RETURNED".equals(status)?"已归还":"BOUGHT_OUT".equals(status)?"已买断":"未知租借状态";
  if("PENDING".equals(status)||"TRIGGERED_PENDING_SETTLEMENT".equals(status))return "待支付";
  if("SETTLED".equals(status))return "已结算";
  if(is(status,"LAPSED","EXPIRED","CANCELLED","RELEASED"))return "已失效";
  if("EXERCISE_REQUESTED".equals(status))return "已申请，仍须后续交易";
  if("EXERCISED".equals(status))return "购买权已实现";
  if("ACTIVE".equals(status))return is(type,"BONUS","SELL_ON")?"尚未触发":"BUYOUT".equals(type)?"买断条款尚未行使":"权利有效，尚未申请";
  return "未知状态";
 }
 static String budget(JsonNode finance,BigDecimal amount,boolean reserved){
  BigDecimal cash=money(finance.get("cashBalance")),held=money(finance.get("reservedObligations")),available=money(finance.get("availableBudget"));
  if(!finance.path("initialized").asBoolean()||cash==null||held==null||available==null||amount==null)return "缺少可核对的金额或资金账户";
  return (reserved?cash.compareTo(amount)>=0&&held.compareTo(amount)>=0:available.compareTo(amount)>=0)?null:reserved?"现金余额或预留义务不足":"可用预算不足，不能占用其他义务的预留资金";
 }
 static ObjectNode row(JsonNode source,String club,JsonNode finance){
  JsonNode item=source.path("item"),transfer=source.path("transfer"),loan=source.path("loan"),clause=source.path("clause"),reg=source.path("registration"),contract=source.path("contract");
  String kind=source.path("kind").asText(),type=item.path("type").asText("LOAN"),status=item.path("status").asText();
  ObjectNode row=Json.MAPPER.createObjectNode();row.put("kind",kind).put("id",item.path("id").asText()).put("type",type).put("status",status).put("statusLabel",label(kind,type,status)).put("playerId",transfer.path("playerId").asText()).put("playerName",source.path("player").path("displayName").asText("未知球员"));row.set("source",source);ArrayNode actions=row.putArray("nextActions");
  BigDecimal amount=money(item.get("amount"));String blocked=null,action=null,operation=null,target=item.path("id").asText();
  if("OBLIGATION".equals(kind)){
   row.set("amount",item.path("amount"));row.set("sequenceNumber",item.path("sequenceNumber"));
   if(!"PENDING".equals(status))blocked="该义务不是待支付状态，不能重复支付";
   else if(!club.equals(item.path("clubId").asText()))blocked="当前球队不是付款方";
   else if(!"INSTALLMENT".equals(type))blocked="该义务须走对应条款或租借买断入口，不能当作普通分期支付";
   else{action="pay_obligation";operation="PAY_INSTALLMENT";blocked=budget(finance,amount,true);}
  }else if("CLAUSE".equals(kind)){
   row.set("amount",item.path("amount"));row.set("percentage",item.path("percentage"));row.set("threshold",item.path("threshold"));row.set("conditionType",item.path("conditionType"));
   if("BUYOUT".equals(type))blocked="买断须使用关联租借的买断入口，不能用条款付款或购买权申请代替";
   else if(is(type,"BONUS","SELL_ON")){
    if(!"TRIGGERED_PENDING_SETTLEMENT".equals(status))blocked="该条款未处于已触发待支付状态";
    else if(!club.equals(item.path("debtorClub").asText()))blocked="当前球队是收款方，不能代替对方付款";
    else{JsonNode pending=null;for(JsonNode o:source.path("obligations"))if("PENDING".equals(o.path("status").asText())&&club.equals(o.path("clubId").asText())){if(pending!=null){blocked="关联待付义务不唯一，请先核对";break;}pending=o;}
     if(blocked==null){if(pending==null||money(pending.get("amount"))==null||amount==null||amount.compareTo(money(pending.get("amount")))!=0)blocked="缺少与条款金额一致的待付义务";else{action="settle_clause";operation="PAY_CLAUSE";blocked=budget(finance,amount,true);}}
    }
   }else if(is(type,"BUYBACK","FIRST_REFUSAL")){
    amount=BigDecimal.ZERO;
    if(!"ACTIVE".equals(status))blocked="购买权已申请或处理，不能重复申请";
    else if(!club.equals(item.path("beneficiaryClub").asText()))blocked="当前球队不是购买权受益方";
    else if(!item.path("debtorClub").asText().equals(reg.path("owningClub").asText())||reg.hasNonNull("activeLoanId"))blocked="球员归属或租借状态不符合申请条件";
    else{action="exercise_clause";operation="EXERCISE_CLAUSE";}
   }else blocked="此条款类型没有可核对的后续入口";
  }else if("LOAN".equals(kind)){
   amount=money(item.get("buyoutAmount"));row.set("amount",item.path("buyoutAmount"));row.set("buyoutType",item.path("buyoutType"));row.set("endsAt",item.path("endsAt"));row.set("annualSalary",contract.path("annualSalary"));row.set("contractYears",contract.path("years"));
   if(!"ACTIVE".equals(status))blocked="租借已归还或买断，不能重复买断";
   else if(!club.equals(item.path("borrowerClub").asText()))blocked="当前球队不是借入方，不能执行买断付款";
   else if(!is(item.path("buyoutType").asText(),"OPTIONAL","MANDATORY")||amount==null||amount.signum()<=0)blocked="没有已约定的有效买断条款";
   else if(!item.path("id").asText().equals(reg.path("activeLoanId").asText())||!item.path("ownerClub").asText().equals(reg.path("owningClub").asText()))blocked="租借注册或归属已变化";
   else if(!club.equals(contract.path("clubId").asText())||!"ACTIVE".equals(contract.path("status").asText())||money(contract.get("annualSalary"))==null||!contract.hasNonNull("years"))blocked="缺少已同意的有效个人合同";
   else if(!"BUYOUT".equals(clause.path("type").asText())||!club.equals(clause.path("debtorClub").asText()))blocked="关联买断条款缺失或付款方不一致";
   else{
    boolean mandatory="MANDATORY".equals(item.path("buyoutType").asText());String required=mandatory?"TRIGGERED_PENDING_SETTLEMENT":"ACTIVE";
    if(!required.equals(clause.path("status").asText()))blocked="关联买断条款状态不允许执行";
    else if(mandatory){int matches=0;for(JsonNode o:source.path("obligations"))if("PENDING".equals(o.path("status").asText())&&club.equals(o.path("clubId").asText())&&money(o.get("amount"))!=null&&amount.compareTo(money(o.get("amount")))==0)matches++;if(matches!=1)blocked="强制买断缺少唯一且金额相符的待付义务";}
    if(blocked==null){action="buyout";operation="BUYOUT";blocked=budget(finance,amount,mandatory);}
   }
  }else blocked="未知后续记录类型";
  if(transfer.path("id").asText().isEmpty()||transfer.path("playerId").asText().isEmpty())blocked="缺少可核对的原交易或球员关联";
  if(blocked==null&&action!=null){ObjectNode next=actions.addObject();next.put("action",action).put("operation",operation).put("targetId",target).put("paymentGBP",amount.toPlainString()).put("playerId",transfer.path("playerId").asText());if("buyout".equals(action)){next.put("retainedAnnualSalary",number(contract.get("annualSalary")));next.set("retainedContractYears",contract.path("years"));}}
  row.put("nextStep",blocked==null?"可以按该入口准备最终确认；这不是付款授权或已经执行":blocked);AgentLoanReturn.appendAction(row,club);AgentPurchaseRight.decorate(row,club);return row;
 }
 static void append(StringBuilder text,JsonNode fresh){
  JsonNode filters=fresh.path("followups").path("filters");if(filters.isObject()){String player="全部球员";if(filters.has("playerId")){player=filters.path("playerId").asText();for(JsonNode p:fresh.path("followups").path("players"))if(player.equals(p.path("id").asText())){player=p.path("name").asText();break;}}text.append("本次筛选：类型 ").append(filters.path("targetKind").asText()).append("；状态 ").append(filters.path("status").asText()).append("；到期 ").append(filters.path("dueStatus").asText("ALL")).append("；球员 ").append(player).append("。清单数量按筛选统计，未付合计仍为当前球队全部义务。\n");}
  text.append("到期判断仅依据当前存档模拟时间 ").append(AgentTradeFacts.value(fresh.get("simulationClock"))).append("；到期不会自动归还、买断或付款，未约定日期不会按已到期处理。\n");
  JsonNode report=fresh.path("followups");text.append("后续事项：本页 ").append(report.path("items").size()).append(" 项，共 ").append(report.path("total").asInt()).append(" 项；第 ").append(report.path("page").asInt()).append(" 页。状态按本次读取，不按现实时间推断触发、到期或付款。\n");
  text.append("当前我方未付义务合计 ").append(AgentTradeFacts.amount(report.get("pendingAmountGBP"))).append("（").append(report.path("pendingObligations").asInt()).append(" 笔唯一义务）。关联租借、条款和义务可能指向同一付款，不能重复相加。\n");
  for(JsonNode row:report.path("items")){
   JsonNode item=row.path("source").path("item");String kind=row.path("kind").asText();text.append("【").append("OBLIGATION".equals(kind)?"付款义务":"CLAUSE".equals(kind)?"附加条款":"租借记录").append("】").append(row.path("playerName").asText()).append(" · ").append(row.path("type").asText());if("INSTALLMENT".equals(row.path("type").asText()))text.append(" 第 ").append(AgentTradeFacts.value(row.get("sequenceNumber"))).append(" 期");text.append("：").append(row.path("statusLabel").asText()).append("（").append(row.path("status").asText()).append("），记录金额 ").append(AgentTradeFacts.amount(row.get("amount"))).append("。\n");
   if(row.has("purchaseContinuation")){JsonNode c=row.path("purchaseContinuation");text.append(c.path("available").asBoolean()?"可继续买入谈判。":"买入衔接："+c.path("reason").asText()+"。").append(c.path("notice").asText()).append("\n");if(c.has("fixedFeeGBP"))text.append("已申请回购权固定转会费 ").append(AgentTradeFacts.amount(c.get("fixedFeeGBP"))).append("；购买总预算及合同须另行明确。\n");}
   if(row.has("dueStatus"))text.append("到期状态：").append(row.path("dueStatusLabel").asText()).append("；约定日期 ").append(AgentTradeFacts.value(row.get("dueAt"))).append("。\n");
   for(JsonNode next:row.path("nextActions"))if("return".equals(next.path("action").asText())){JsonNode effect=next.path("returnEffect"),parent=effect.path("parentContract");text.append(effect.path("summary").asText()).append("\n");if(parent.isObject())text.append("归还后恢复出借前合同：完整年薪 ").append(AgentTradeFacts.amount(parent.get("annualSalary"))).append("，期限 ").append(AgentTradeFacts.value(parent.get("years"))).append(" 年，状态 ").append(AgentTradeFacts.value(parent.get("status"))).append("。\n");}
   if("CLAUSE".equals(kind)){if(item.hasNonNull("percentage"))text.append("约定比例 ").append(number(item.get("percentage"))).append("%；");if(item.hasNonNull("conditionType"))text.append("事件 ").append(item.path("conditionType").asText()).append("，阈值 ").append(number(item.get("threshold"))).append("；");text.append("我方为").append(fresh.path("clubId").asText().equals(item.path("debtorClub").asText())?"付款/义务方":"受益方").append("。\n");}
   if("LOAN".equals(kind))text.append("买断类型 ").append(AgentTradeFacts.value(row.get("buyoutType"))).append("；本次读取的合同记录：完整年薪 ").append(AgentTradeFacts.amount(row.get("annualSalary"))).append("，").append(AgentTradeFacts.value(row.get("contractYears"))).append(" 年，状态 ").append(AgentTradeFacts.value(row.path("source").path("contract").get("status"))).append("；这是当前记录，不代表历史租借工资。买断保留已同意的当前合同，归还按出借前快照处理。\n");
   JsonNode ledger=row.path("source").path("ledger");BigDecimal paid=BigDecimal.ZERO,received=BigDecimal.ZERO;for(JsonNode e:ledger){BigDecimal a=money(e.get("amount"));if(a!=null){if(a.signum()<0)paid=paid.subtract(a);else received=received.add(a);}}
   if(ledger.size()>0)text.append("按义务ID直接关联我方流水 ").append(ledger.size()).append(" 条：支出 ").append(AgentTradeFacts.amount(new DecimalNode(paid))).append("、收入 ").append(AgentTradeFacts.amount(new DecimalNode(received))).append("。\n");
   else if(is(row.path("status").asText(),"SETTLED","BOUGHT_OUT","EXERCISED"))text.append("未找到按义务ID直接关联的我方流水；不能据此认定付款为0，也不能按流水顺序猜测是哪一期。\n");
   else text.append("没有按义务ID直接关联的我方付款流水；是否已触发或待支付以本次记录状态为准，不能按流水顺序猜测期数。\n");
   text.append("下一步：").append(row.path("nextStep").asText()).append("。\n");
  }
  text.append("只读说明不会触发事件、创建报价或付款；执行仍须明确目标、预算和条件，再使用原有最终确认卡。购买权申请本身不会付款或改变归属。\n");
 }
}
