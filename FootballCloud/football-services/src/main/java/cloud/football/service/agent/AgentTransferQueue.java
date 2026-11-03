package cloud.football.service.agent;

import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.util.regex.*;

/** Persisted selected identities and per-player ceilings, never an implicit bulk settlement. */
final class AgentTransferQueue {
 private AgentTransferQueue(){}
 static ObjectNode current(AgentRun run,List<AgentStep> steps){ObjectNode result=null;for(AgentStep s:steps)if("SUCCEEDED".equals(s.status)&&Arrays.asList("transfer_queue","delegate_trade","queue_advanced").contains(s.toolName)){JsonNode n=AgentModelGateway.parse(s.resultJson);if(run.lineupId.equals(n.path("saveId").asText())&&run.scenarioId.equals(n.path("scenarioId").asText())&&run.clubId.equals(n.path("clubId").asText())&&"TRANSFER_QUEUE".equals(n.path("kind").asText()))result=n.deepCopy();}return result;}
 static ObjectNode selected(AgentRun run,List<AgentStep> steps,String text){
  if(!Pattern.compile("买|签下|签入").matcher(text).find()||Pattern.compile("不买|不要|别买|还是|或者|只看|只比较|先看|例如|比如|如果|假如|[?？]").matcher(text).find())return null;
  AgentScoutingContext.Selection reference=AgentRecruitment.reference(run,steps,false);if(reference==null)return null;JsonNode report=reference.report;
  LinkedHashSet<String> ids=new LinkedHashSet<String>();Matcher first=Pattern.compile("(?:买|签下|签入)(?:入|下)?(?:这|前面)?前?([一二两三四五六1-6])(?:个|名|人|位)").matcher(text);
  if(first.find()&&text.contains("前")){int count=AgentRecruitment.ordinal(first.group(1).replace("两","二"));if(count>report.path("players").size())return null;for(int i=0;i<count;i++)ids.add(report.path("players").get(i).path("id").asText());}
  for(JsonNode player:report.path("players"))if(text.toLowerCase(Locale.ROOT).contains(player.path("name").asText().toLowerCase(Locale.ROOT)))ids.add(player.path("id").asText());
  if(ids.size()<2||ids.size()>6)return null;ObjectNode q=Json.MAPPER.createObjectNode();q.put("kind","TRANSFER_QUEUE").put("saveId",run.lineupId).put("scenarioId",run.scenarioId).put("clubId",run.clubId).put("sourceReportId",report.path("reportId").asText()).put("selectedAtUserSequence",run.lastUserSequence).put("operation","BUY").put("plannedAtUserSequence",0);
  ArrayNode entries=q.putArray("entries");for(String id:ids)for(JsonNode player:report.path("players"))if(id.equals(player.path("id").asText()))entries.addObject().put("playerId",id).put("playerName",player.path("name").asText()).put("status","PENDING");return q;
 }
 static long startSequence(AgentRun run,List<AgentStep> steps){long start=run.lastUserSequence;for(AgentStep step:steps)if("queue_selected".equals(step.toolName)&&"SUCCEEDED".equals(step.status))start=Math.max(start,step.sequenceNumber);return start;}
 static java.math.BigDecimal consumed(JsonNode queue){java.math.BigDecimal total=java.math.BigDecimal.ZERO;for(JsonNode entry:queue.path("entries"))if("COMPLETED".equals(entry.path("status").asText())&&entry.hasNonNull("consumedAllocationGBP"))total=total.add(AgentDelegation.decimal(entry.path("consumedAllocationGBP")));return total;}
 static JsonNode pending(JsonNode queue){if(queue!=null)for(JsonNode e:queue.path("entries"))if("PENDING".equals(e.path("status").asText()))return e;return null;}
 static ObjectNode selection(AgentRun run,JsonNode queue,JsonNode entry){ObjectNode s=Json.MAPPER.createObjectNode();s.put("kind","RECRUITMENT_SELECTION").put("saveId",run.lineupId).put("scenarioId",run.scenarioId).put("clubId",run.clubId).put("playerId",entry.path("playerId").asText()).put("playerName",entry.path("playerName").asText()).put("direction","INCOMING").put("selectedAtUserSequence",run.lastUserSequence).put("financialAuthorization",false).put("sourceReportId",queue.path("sourceReportId").asText());return s;}
 static void guard(AgentRun run,List<AgentStep> steps){ObjectNode q=current(run,steps);if(q!=null&&q.path("entries").size()>1)guard(run,AgentMandate.ready(run),steps);}
 static void guard(AgentRun run,JsonNode mandate,List<AgentStep> steps){ObjectNode queue=current(run,steps);if(queue==null||queue.path("entries").size()<2)return;JsonNode entry=pending(queue);if(entry==null)return;
  if(queue.path("plannedAtUserSequence").asInt()!=run.lastUserSequence)throw AgentMandate.denied("多球员任务须先delegate_trade核对整组预算，不能把总预算逐人重复使用");
  JsonNode plan=entry.path("proposal").path("requirements");if(!plan.isObject())throw AgentMandate.denied("尚未记录这名球员的预算分配");
  for(String field:new String[]{"maxCashCommitment","maxAnnualSalary"})if(AgentMandate.money(mandate,field).compareTo(AgentMandate.money(plan,field))>0)throw AgentMandate.denied("单笔方案超过整组分配额度，请重新核对整组预算");
  if(!AgentMandate.contains(mandate.path("allowedPlayerIds"),entry.path("playerId").asText()))throw AgentMandate.denied("请先处理清单中的当前目标，不能混用其他球员的条件");
 }
}
