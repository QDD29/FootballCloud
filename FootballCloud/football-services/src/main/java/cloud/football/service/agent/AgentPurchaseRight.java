package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.AgentRun;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.BigDecimal;
import java.util.*;

/** A requested purchasing right binds identity and project terms, never a purchase budget. */
final class AgentPurchaseRight {
 private AgentPurchaseRight(){}
 static void sort(ArrayNode rows){List<JsonNode> ordered=new ArrayList<JsonNode>();for(JsonNode row:rows)ordered.add(row);Collections.sort(ordered,(a,b)->a.path("id").asText().compareTo(b.path("id").asText()));rows.removeAll();for(JsonNode row:ordered)rows.add(row);}
 static boolean bound(JsonNode selection){return selection!=null&&"PURCHASE_RIGHT".equals(selection.path("sourceKind").asText());}
 static boolean ownsOffer(List<cloud.football.persistence.agent.AgentStep> steps,String id){for(AgentOfferContinuity.Created row:AgentOfferContinuity.created(steps))if(row.id.equals(id))return true;return false;}
 static ObjectNode state(JsonNode source,String club,String allowedOffer){
  ObjectNode out=Json.MAPPER.createObjectNode();JsonNode right=source.path("item"),reg=source.path("registration"),transfer=source.path("transfer");String reason=null;
  if(!Arrays.asList("BUYBACK","FIRST_REFUSAL").contains(right.path("type").asText())||!"EXERCISE_REQUESTED".equals(right.path("status").asText()))reason="购买权尚未申请或已经处理，请先核对当前事项";
  else if(!club.equals(right.path("beneficiaryClub").asText()))reason="当前球队不是该购买权的受益方";
  else if(transfer.path("id").asText().isEmpty()||transfer.path("playerId").asText().isEmpty())reason="缺少可核对的原交易或球员";
  else if(!right.path("debtorClub").asText().equals(reg.path("owningClub").asText())||!reg.path("owningClub").asText().equals(reg.path("playingClub").asText())||club.equals(reg.path("owningClub").asText())||reg.hasNonNull("activeLoanId"))reason="球员归属、效力球队或租借状态已变化";
  else if(reg.hasNonNull("reservedOfferId")&&!reg.path("reservedOfferId").asText().equals(allowedOffer))reason="球员已被其他报价占用，请回到原谈判核对，不能另建重复报价";
  BigDecimal fixed=null;ArrayNode rights=Json.MAPPER.createArrayNode();rights.add(right);for(JsonNode other:source.path("relatedPurchaseRights"))if(!right.path("id").asText().equals(other.path("id").asText()))rights.add(other);
  sort(rights);for(JsonNode r:rights)if("BUYBACK".equals(r.path("type").asText())&&"EXERCISE_REQUESTED".equals(r.path("status").asText())&&club.equals(r.path("beneficiaryClub").asText())&&reg.path("owningClub").asText().equals(r.path("debtorClub").asText())){BigDecimal amount=AgentFollowupFacts.money(r.get("amount"));if(amount==null||amount.signum()<=0||fixed!=null&&fixed.compareTo(amount)!=0)reason="已申请回购权的固定费用缺失或冲突，请先核对";else fixed=amount;}
  out.put("available",reason==null).put("financialAuthorization",false);out.set("right",right);out.set("relatedRights",rights);out.set("registration",reg);out.put("playerId",transfer.path("playerId").asText());
  if(reason!=null)out.put("reason",reason);if(fixed!=null)out.put("fixedFeeGBP",fixed.stripTrailingZeros().toPlainString());
  out.put("notice","权利申请没有付款或改变归属。继续只绑定买入对象，须重新明确购买总预算、完整年薪、合同年限、定位、签字费、经纪费、分期及附加条款，成交前再次确认。"+(fixed==null?("BUYBACK".equals(right.path("type").asText())?"本笔回购的约定金额须按实际条款核对，申请后再准备购买；约定金额不是购买总预算。":"优先购买权不代表固定成交价，按项目规则另行谈判。") :"本球员适用已申请回购权的固定转会费，不含其他费用，也不是总预算。"));return out;
 }
 static void decorate(ObjectNode row,String club){if("CLAUSE".equals(row.path("kind").asText())&&Arrays.asList("BUYBACK","FIRST_REFUSAL").contains(row.path("type").asText()))row.set("purchaseContinuation",state(row.path("source"),club,null));}
 static ObjectNode selection(JsonNode report,JsonNode body){
  JsonNode rows=report.path("basis").path("followups").path("items");if(rows.size()!=1)throw new DomainException("NOT_FOUND","找不到该购买权");JsonNode row=rows.get(0),continuation=row.path("purchaseContinuation");
  if(!AgentFollowupCards.fingerprint(report.path("basis"),row).equals(body.path("fingerprint").asText()))throw new DomainException("VERSION_CONFLICT","权利、球员或存档状态已变化，请刷新详情后重试");
  if(!continuation.path("available").asBoolean())throw new DomainException("TRANSFER_STATE_CONFLICT",continuation.path("reason").asText("当前事项不能开始买入谈判"));
  ObjectNode result=Json.MAPPER.createObjectNode().put("kind","RECRUITMENT_SELECTION").put("sourceKind","PURCHASE_RIGHT").put("direction","INCOMING").put("playerId",row.path("playerId").asText()).put("playerName",row.path("playerName").asText()).put("financialAuthorization",false);
  for(String k:new String[]{"saveId","scenarioId","clubId"})result.set(k,report.path("basis").path(k));ObjectNode origin=result.putObject("sourceRight");for(String k:new String[]{"id","type","version"})origin.set(k,continuation.path("right").path(k));if(continuation.has("fixedFeeGBP"))origin.set("fixedFeeGBP",continuation.get("fixedFeeGBP"));result.put("notice",continuation.path("notice").asText());return result;
 }
 static ObjectNode validate(JsonNode selection,ObjectNode current){
  JsonNode origin=selection.path("sourceRight"),right=current.path("right");String reason=current.path("reason").asText();
  if(current.path("available").asBoolean()&&(!origin.path("id").equals(right.path("id"))||!origin.path("type").equals(right.path("type"))||origin.path("version").asLong(-1)!=right.path("version").asLong(-2)||!origin.path("fixedFeeGBP").equals(current.path("fixedFeeGBP"))||!selection.path("playerId").equals(current.path("playerId"))))reason="购买权资料或固定费用已变化，请从当前事项重新核对后开始谈判";
  if(!reason.isEmpty())current.put("available",false).put("reason",reason);return current;
 }
 static void authorization(AgentRun run,JsonNode mandate,JsonNode selection,List<cloud.football.persistence.agent.AgentMessage> history){
  if(!bound(selection)||mandate.path("unresolved").size()>0)return;
  for(String field:new String[]{"maxCashCommitment","maxAnnualSalary"}){
   BigDecimal bound=null;String previous="";
   for(cloud.football.persistence.agent.AgentMessage message:history){
    if("assistant".equals(message.role)){previous=message.text==null?"":message.text;continue;}
    if(!"user".equals(message.role)||message.sequenceNumber<=selection.path("selectedAtUserSequence").asLong()||message.text==null)continue;
    String text=message.text,value=AgentTradeClarification.value(field,text);
    if(value==null)value=AgentTradeClarification.value(field,"maxCashCommitment".equals(field)?text.replace("预算","总现金预算"):text.replace("年薪","年薪上限").replace("工资","工资上限"));
    if(value==null&&text.matches("\\s*[0-9]+(?:\\.[0-9]{1,2})?\\s*(?:万|亿|千|[kKmM])?\\s*(?:英镑|GBP)?[。！!]?\\s*")){
     boolean cash=previous.matches("(?s).*(预算|现金支出|现金上限).*"),salary=previous.matches("(?s).*(年薪|工资上限).*" );
     if("maxCashCommitment".equals(field)&&cash&&!salary||"maxAnnualSalary".equals(field)&&salary&&!cash)value=AgentTradeClarification.value(field,("maxCashCommitment".equals(field)?"总现金预算":"完整年薪上限")+text);
    }
    if(value!=null)bound=new BigDecimal(value);
   }
   if(bound==null)throw AgentMandate.denied(("maxCashCommitment".equals(field)?"购买总现金预算":"完整年薪上限")+"尚未从本次购买任务的新用户消息中明确；不得沿用零元申请、旧报价或账户余额");
   if(AgentMandate.money(mandate,field).compareTo(bound)>0)throw AgentMandate.denied("购买授权超过本任务用户明确的"+("maxCashCommitment".equals(field)?"总现金预算":"年薪上限"));
  }
 }
}
