package cloud.football.service.agent;

import cloud.football.service.simulation.SimulationAccess;
import cloud.football.service.simulation.TradeMath;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;

/** Read-only preflight of the locked, server-built snapshot. Settlement still revalidates in JTA. */
final class AgentSettlementCheck {
 private AgentSettlementCheck() { }
 private static BigDecimal amount(JsonNode n,String field){return n.hasNonNull(field)?TradeMath.amount(n.path(field).asText()):TradeMath.ZERO;}
 private static ObjectNode blocked(String code,String message){return (ObjectNode)Json.MAPPER.valueToTree(Json.map("code",code,"message",message));}
 static ObjectNode check(JsonNode snapshot){
  JsonNode offer=snapshot.path("target"),terms=offer.path("terms"),reg=snapshot.path("registration");
  String id=offer.path("id").asText(),from=offer.path("fromClub").asText(),to=offer.path("toClub").asText();
  if(reg.isMissingNode()||reg.isNull()||!id.equals(reg.path("reservedOfferId").asText())||reg.hasNonNull("activeLoanId")
      ||(!SimulationAccess.FREE_AGENT.equals(from)&&!from.equals(reg.path("owningClub").asText())))
   return blocked("PLAYER_RESERVED","球员归属或交易占用已变化，请先核对其他交易。");
  for(JsonNode asset:snapshot.path("exchangeRegistrations"))
   if(asset.isNull()||!to.equals(asset.path("owningClub").asText())||asset.hasNonNull("activeLoanId")||asset.hasNonNull("reservedOfferId"))
    return blocked("PLAYER_RESERVED","交换球员已被其他交易占用或归属已变化，请调整交换方案。");
  TradeMath.Plan plan=TradeMath.plan(amount(offer,"fee"),terms);BigDecimal fixed=TradeMath.ZERO;
  for(JsonNode clause:terms.path("clauses"))if("BUYOUT".equals(clause.path("type").asText())&&"MANDATORY".equals(clause.path("buyoutType").asText()))fixed=fixed.add(amount(clause,"amount"));
  String payer=terms.path("cashPayerClub").asText(to);
  BigDecimal signing=amount(terms,"signingFee").add(amount(terms,"agentFee"));
  ObjectNode problem=budget(snapshot,payer,plan.upfront.add(payer.equals(to)?signing:TradeMath.ZERO),plan.future.add(payer.equals(to)?fixed:TradeMath.ZERO));
  return problem!=null?problem:payer.equals(to)?null:budget(snapshot,to,signing,fixed);
 }
 private static ObjectNode budget(JsonNode snapshot,String club,BigDecimal immediate,BigDecimal future){
  boolean own=club.equals(snapshot.path("clubId").asText());JsonNode account=snapshot.path(own?"finance":"counterpartyFinance");
  if(own&&(account.isNull()||account.isMissingNode()))return blocked("BUDGET_UNINITIALIZED","当前球队尚未设置预算，请先检查存档。");
  // Match the trade service's deterministic account initialization for an AI counterparty.
  BigDecimal cash=account.isNull()||account.isMissingNode()?TradeMath.DEFAULT_BUDGET:amount(account,"cashBalance");
  BigDecimal available=cash.subtract(amount(account,"reservedObligations")),required=immediate.add(future);
  if(available.compareTo(required)>=0)return null;
  ObjectNode result=blocked("INSUFFICIENT_BUDGET",(own?"当前球队":"交易对方")+"可用预算 "+available.toPlainString()+" GBP，本笔即时支出与未来固定义务共 "+required.toPlainString()+" GBP，缺口 "+required.subtract(available).toPlainString()+" GBP。请调整条件或先处理其他交易。");
  result.put("clubId",club).put("availableBudget",available.toPlainString()).put("immediateCost",immediate.toPlainString()).put("futureCommitment",future.toPlainString()).put("shortfall",required.subtract(available).toPlainString());return result;
 }
}
