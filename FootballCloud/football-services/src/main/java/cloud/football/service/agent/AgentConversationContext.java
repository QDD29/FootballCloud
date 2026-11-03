package cloud.football.service.agent;
import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;

/** Compact model context only; persisted audit and server-side authorization remain intact. */
final class AgentConversationContext {
 private AgentConversationContext(){}
 static ObjectNode wire(AgentRun run,AgentMessage message,List<AgentStep> steps){
  ObjectNode wire=AgentScoutingContext.historyWire(run,message,steps);wire.remove("contractSearch");wire.remove("playerCards");if(wire.path("clarificationRejected").asBoolean()){wire.remove("clarificationRejected");wire.remove("rejectedText");}if(!"tool".equals(message.role)||!wire.hasNonNull("content"))return wire;
  AgentStep own=null;for(AgentStep step:steps)if(step.sequenceNumber==message.sequenceNumber)own=step;
  boolean old=message.sequenceNumber<run.lastUserSequence||"trade_explain".equals(wire.path("name").asText())&&message.sequenceNumber<AgentTradeFacts.lastRevision(steps);
  if(!old&&own!=null&&"trade_read".equals(own.toolName))for(AgentStep newer:steps)if(newer.sequenceNumber>own.sequenceNumber&&"trade_read".equals(newer.toolName)&&"SUCCEEDED".equals(newer.status)&&AgentModelGateway.parse(own.argumentsJson).equals(AgentModelGateway.parse(newer.argumentsJson)))old=true;
  JsonNode value;try{value=Json.MAPPER.readTree(wire.path("content").asText());}catch(Exception alreadyCompacted){return wire;}if(value==null||!value.isContainerNode())return wire;
  if(!old){
   if(!value.isObject())return wire;
   ObjectNode current=value.deepCopy();
   if("trade_explain".equals(wire.path("name").asText())&&current.path("basis").path("followups").isObject()){
    current.remove("text");((ObjectNode)current.path("basis").path("followups")).remove("players");for(JsonNode item:current.path("basis").path("followups").path("items"))((ObjectNode)item).remove("source");current.put("modelViewNotice","完整原始实体和已展示说明保留在审计中；此处保留本轮核验状态、金额、合同条件和入口。省略不是数据不存在，也不是新增授权。");wire.put("content",current.toString());
   }else if(own!=null&&"trade_read".equals(own.toolName)&&"context".equals(AgentModelGateway.parse(own.argumentsJson).path("resource").asText())&&current.path("finance").isObject()){
    ((ObjectNode)current.path("finance")).remove("entries");current.put("ledgerNotice","此模型上下文省略重复完整流水，不能据此推断未付款；具体状态与关联流水请用trade_explain FOLLOWUPS或OFFER核验。");wire.put("content",current.toString());
   }
   return wire;
  }
  if("PROJECT_ANSWER".equals(value.path("kind").asText())){ObjectNode ref=Json.MAPPER.createObjectNode();ref.put("historical",true).put("requiresFreshRead",true).put("topic",value.path("topic").asText());if(value.has("fields"))ref.set("fields",value.get("fields"));if(value.has("simulationPlayerReferences"))ref.set("simulationPlayerReferences",value.get("simulationPlayerReferences"));if(value.has("identityMode"))ref.set("identityMode",value.get("identityMode"));if(value.has("metrics")){ArrayNode codes=ref.putArray("previousMetricCodes");for(JsonNode metric:value.path("metrics"))codes.add(metric.path("code").asText());}if(value.has("seasonId"))ref.set("seasonId",value.get("seasonId"));if(value.has("query"))ref.set("previousQuery",value.get("query"));ArrayNode refs=ref.putArray("previousPlayerReferences");for(JsonNode player:value.path("players"))refs.addObject().put("id",player.path("id").asText()).put("name",player.path("name").asText());wire.put("content",ref.toString());return wire;}
  if(value.has("previousPlayerReferences")||value.has("reportType"))return wire;
  if("RECRUITMENT_SELECTION".equals(value.path("kind").asText()))return wire;
  ObjectNode compact=Json.MAPPER.createObjectNode();compact.put("historical",true).put("requiresFreshRead",true).put("notice","旧工具结果仅保留对象标识，不是当前费用、条件、状态或可执行依据；按服务器最新需求重新读取，不能重复已完成操作。");
  JsonNode identity=value.path("offer").isObject()?value.path("offer"):value.path("data").isObject()?value.path("data"):value;
  for(String key:new String[]{"id","playerId","fromClub","toClub","saveId","scenarioId","clubId","reportId"})if(identity.hasNonNull(key))compact.set(key,identity.get(key));
  if(value.path("basis").path("followups").isObject()){ArrayNode refs=compact.putArray("historicalFollowupReferences");for(JsonNode item:value.path("basis").path("followups").path("items")){ObjectNode ref=refs.addObject();for(String field:new String[]{"kind","id","playerId","playerName"})if(item.has(field))ref.set(field,item.get(field));}}
  if(value.has("approvalId"))compact.set("historicalApprovalId",value.get("approvalId"));
  if(value.path("error").isObject())compact.set("historicalErrorCode",value.path("error").path("code"));
  wire.put("content",compact.toString());return wire;
 }
 static void permissions(ObjectNode state,AgentRun run,List<AgentMessage> messages){boolean allowed=true;try{AgentSafety.writable(run,messages);}catch(cloud.football.domain.DomainException restricted){allowed=false;}state.put("userWriteIntentAuthorized",allowed).put("writeIntentNotice","这是按当前用户消息重新计算的只读意图限制；历史错误不能代替当前状态。true仍须完整需求、权限、预算、归属等全部校验，且永远不允许绕过最终确认。");}
 static void authorization(ObjectNode state,AgentRun run){if(run.requirementsJson!=null){ObjectNode terms=Json.MAPPER.createObjectNode();terms.put("latestUserSequence",run.requirementsSequence).put("current",run.requirementsSequence==run.lastUserSequence).put("notice","当前用户修改尚未记录时，以这些先前明确条件为基础逐项更新，不得视为本轮已经执行或自行扩大授权。");terms.set("terms",AgentModelGateway.parse(run.requirementsJson));state.set("recordedRequirements",terms);}}
}
