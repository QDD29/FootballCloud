package cloud.football.service.agent;

import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;

/** Preview of the existing loan-return transaction. No payment or new negotiation is authorized here. */
final class AgentLoanReturn {
 private AgentLoanReturn(){}
 static ObjectNode effect(JsonNode source,String club){
  ObjectNode out=Json.MAPPER.createObjectNode();JsonNode loan=source.path("item"),reg=source.path("registration"),contract=source.path("contract"),clause=source.path("clause");String blocked=null;
  if(loan.path("id").asText().isEmpty()||loan.path("playerId").asText().isEmpty()||source.path("transfer").path("id").asText().isEmpty()||!loan.path("playerId").asText().equals(source.path("transfer").path("playerId").asText()))blocked="缺少可核对的租借、原交易或球员关联";
  else if(!"ACTIVE".equals(loan.path("status").asText()))blocked="租借已结束，不能重复归还";
  else if(!club.equals(loan.path("ownerClub").asText())&&!club.equals(loan.path("borrowerClub").asText()))blocked="当前球队不是租借参与方";
  else if("MANDATORY".equals(loan.path("buyoutType").asText()))blocked="强制买断租借须先结算买断，不能通过归还绕过";
  else if(!Arrays.asList("","NONE","OPTIONAL").contains(loan.path("buyoutType").asText("")))blocked="买断类型待核对，不能准备归还";
  else if(!loan.path("id").asText().equals(reg.path("activeLoanId").asText())||!loan.path("ownerClub").asText().equals(reg.path("owningClub").asText())||!loan.path("borrowerClub").asText().equals(reg.path("playingClub").asText()))blocked="租借注册、归属或效力球队已变化";
  else if(!"ACTIVE".equals(contract.path("status").asText())||!loan.path("borrowerClub").asText().equals(contract.path("clubId").asText()))blocked="现有租借合同缺失或已变化，请先核对";
  else if("OPTIONAL".equals(loan.path("buyoutType").asText())&&"BUYOUT".equals(clause.path("type").asText())&&!"ACTIVE".equals(clause.path("status").asText()))blocked="可选买断条款状态不允许归还";
  JsonNode parent=null;
  if(blocked==null&&loan.hasNonNull("parentContractJson"))try{
   parent=Json.MAPPER.readTree(loan.path("parentContractJson").asText());
   if(parent==null||!parent.isObject()||!loan.path("scenarioId").asText().equals(parent.path("scenarioId").asText())||!loan.path("playerId").asText().equals(parent.path("playerId").asText())||!loan.path("ownerClub").asText().equals(parent.path("clubId").asText())||AgentFollowupFacts.money(parent.get("annualSalary"))==null)blocked="出借前合同快照不一致，请先核对";
  }catch(Exception bad){blocked="出借前合同快照无法读取，请先核对";}
  out.put("eligible",blocked==null);if(blocked!=null)return out.put("reason",blocked);
  out.put("paymentGBP","0").put("refundGBP","0").put("playingClubAfter",loan.path("ownerClub").asText()).put("owningClubAfter",loan.path("ownerClub").asText());out.put("actingRole",club.equals(loan.path("borrowerClub").asText())?"BORROWER":"OWNER");
  out.put("restoreMode",parent==null?"END_LOAN_CONTRACT":"RESTORE_PARENT_CONTRACT");if(parent!=null)out.set("parentContract",parent);out.set("buyoutClause",clause);
  out.put("optionalBuyoutLapses","OPTIONAL".equals(loan.path("buyoutType").asText())&&"BUYOUT".equals(clause.path("type").asText()));
  out.put("summary","归还不付款、不退还已付租借费；效力球队恢复为出借方，"+(parent==null?"现有租借合同结束，不自动新建合同":"恢复项目保存的出借前合同")+"；既有付款义务仍保留。"+(out.path("optionalBuyoutLapses").asBoolean()?"本笔可选买断权将失效。":""));return out;
 }
 static void appendAction(ObjectNode row,String club){
  if(!"LOAN".equals(row.path("kind").asText()))return;ObjectNode effect=effect(row.path("source"),club);
  if(effect.path("eligible").asBoolean()){ObjectNode action=row.withArray("nextActions").addObject();action.put("action","return").put("operation","RETURN").put("targetId",row.path("id").asText()).put("playerId",row.path("playerId").asText()).put("paymentGBP","0");action.set("returnEffect",effect);row.put("nextStep",row.path("nextActions").size()>1?"可选择归还或买断，各自须最终确认，只执行所选动作":"可准备归还租借，最终确认后执行；不会自动退款或免除既有义务");}
  else{row.put("returnBlockedReason",effect.path("reason").asText());row.put("nextStep",row.path("nextActions").size()==0?effect.path("reason").asText()+"；买断入口："+row.path("nextStep").asText():row.path("nextStep").asText()+"；归还入口："+effect.path("reason").asText());}
 }
}
