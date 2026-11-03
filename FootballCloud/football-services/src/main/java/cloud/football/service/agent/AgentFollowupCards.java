package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;

/** Read-only task cards and explicit form authorization share the conversational facts and final approval. */
final class AgentFollowupCards {
 private AgentFollowupCards(){}
 static String label(String action){return "pay_obligation".equals(action)?"支付分期":"settle_clause".equals(action)?"结算条款":"buyout".equals(action)?"租借买断":"return".equals(action)?"归还租借":"申请购买权";}
 static final List<String> STATUSES=Arrays.asList("ALL","PENDING","TRIGGERED_PENDING_SETTLEMENT","ACTIVE","SETTLED","RETURNED","BOUGHT_OUT","LAPSED","EXPIRED","CANCELLED","RELEASED","EXERCISE_REQUESTED","EXERCISED");
 static ObjectNode filters(JsonNode args){
  String kind=args.path("targetKind").asText("ALL"),status=args.path("status").asText("ALL"),due=args.path("dueStatus").asText("ALL");
  if(!Arrays.asList("ALL","OBLIGATION","CLAUSE","LOAN").contains(kind)||!STATUSES.contains(status)||!AgentFollowupDue.FILTERS.contains(due))throw new DomainException("INVALID_INPUT","不支持的后续事项类型或状态");
  ObjectNode result=Json.MAPPER.createObjectNode().put("targetKind",kind).put("status",status).put("dueStatus",due);
  if(args.has("playerId"))result.put("playerId",AgentTradeTools.id(args,"playerId"));return result;
 }
 static boolean matches(JsonNode filters,JsonNode item,String playerId){String status=filters.path("status").asText();return (!filters.has("playerId")||filters.path("playerId").asText().equals(playerId))&&("ALL".equals(status)||status.equals(item.path("status").asText())||"PENDING".equals(status)&&"TRIGGERED_PENDING_SETTLEMENT".equals(item.path("status").asText()));}
 static String fingerprint(JsonNode basis,JsonNode row){return Passwords.digest(Json.canonical(Json.MAPPER.valueToTree(Json.map("saveId",basis.path("saveId"),"scenarioId",basis.path("scenarioId"),"clubId",basis.path("clubId"),"kind",row.path("kind"),"id",row.path("id"),"source",row.path("source"),"finance",basis.path("finance"),"systemDate",cloud.football.service.support.SystemTime.dateKey(basis.path("simulationClock").asText(),basis.path("timeZone").asText()),"dueStatus",row.path("dueStatus"),"nextActions",row.path("nextActions")))));}
 static ObjectNode view(JsonNode report,boolean detail){
  JsonNode basis=report.path("basis");ObjectNode result=basis.path("followups").deepCopy();result.put("saveId",basis.path("saveId").asText());result.set("finance",basis.path("finance"));result.set("readAt",basis.path("readAt"));result.set("simulationClock",basis.path("simulationClock"));result.set("timeZone",basis.path("timeZone"));result.set("currentDate",basis.path("currentDate"));result.set("timeSource",basis.path("timeSource"));
  for(JsonNode item:result.path("items")){ObjectNode row=(ObjectNode)item;row.put("fingerprint",fingerprint(basis,row));row.remove("source");}
  if(detail)result.set("explanation",report.path("text"));return result;
 }
 static JsonNode action(JsonNode report,JsonNode body){
  JsonNode rows=report.path("basis").path("followups").path("items");
  if(rows.size()!=1)throw new DomainException("NOT_FOUND","找不到该后续事项");JsonNode row=rows.get(0);
  if(!fingerprint(report.path("basis"),row).equals(body.path("fingerprint").asText()))throw new DomainException("VERSION_CONFLICT","事项、合同或资金已变化，请刷新详情后重新核对；尚未执行");
  for(JsonNode action:row.path("nextActions"))if(action.path("action").asText().equals(body.path("action").asText())){if("RETURN".equals(action.path("operation").asText())&&AgentMandate.money(body,"maxCashCommitment").signum()!=0)throw AgentMandate.denied("归还租借不付款，现金预算须为0；不能改成买断或其他付款");if(AgentMandate.money(action,"paymentGBP").compareTo(AgentMandate.money(body,"maxCashCommitment"))>0)throw AgentMandate.denied("本次付款超过填写的现金预算上限，请调整预算或选择其他事项；尚未执行");return action;}
  throw new DomainException("TRANSFER_STATE_CONFLICT","此事项当前没有该操作入口，请刷新详情；尚未执行");
 }
 static ObjectNode mandate(JsonNode action,JsonNode body,long sequence,String source){
  ObjectNode m=Json.MAPPER.createObjectNode();m.put("summary","按已核对的后续事项和预算准备最终确认").put("operation",action.path("operation").asText()).put("latestUserSequence",sequence);
  m.putArray("sourceQuotes").add(source);m.put("maxCashCommitment",AgentMandate.money(body,"maxCashCommitment").toPlainString());java.math.BigDecimal salary=AgentFollowupFacts.money(action.get("retainedAnnualSalary"));if("BUYOUT".equals(action.path("operation").asText())&&salary==null)throw AgentMandate.denied("缺少可核对的原合同年薪");m.put("maxAnnualSalary",salary==null?"0":salary.stripTrailingZeros().toPlainString());m.put("maxContractYears",action.path("retainedContractYears").asInt(1));m.put("minIncome","0");
  m.put("allowSelection",false).put("allowInstallments",false).put("allowClauses",false);m.putArray("allowedPlayerIds").add(action.path("playerId").asText());m.putArray("allowedOutgoingPlayerIds");m.putArray("protectedPlayerIds");m.putArray("unresolved");return m;
 }
}
