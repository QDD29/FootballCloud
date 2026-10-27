package cloud.football.service.agent;
import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;

/** Only this run's server-created offers can be cleaned up after a change of target. */
final class AgentOfferContinuity {
 private AgentOfferContinuity(){}
 static final class Created {String id,player;JsonNode mandate;int sequence;Created(String id,String player,JsonNode mandate,int sequence){this.id=id;this.player=player;this.mandate=mandate;this.sequence=sequence;}}
 static List<Created> created(List<AgentStep> steps){List<Created> out=new ArrayList<Created>();JsonNode mandate=null;Set<String> seen=new HashSet<String>();for(AgentStep step:steps)if("SUCCEEDED".equals(step.status)){
  if("set_requirements".equals(step.toolName)){JsonNode candidate=AgentModelGateway.parse(step.argumentsJson);if(candidate.path("unresolved").isArray()&&candidate.path("unresolved").size()==0)mandate=candidate;}
  if("delegate_trade".equals(step.toolName)||"queue_advanced".equals(step.toolName)){JsonNode entry=AgentTransferQueue.pending(AgentModelGateway.parse(step.resultJson));if(entry!=null&&entry.path("proposal").path("requirements").isObject())mandate=entry.path("proposal").path("requirements");}
  if("prepare_trade".equals(step.toolName)&&"create".equals(AgentModelGateway.parse(step.argumentsJson).path("operation").asText())&&step.resultJson!=null){JsonNode value=AgentModelGateway.parse(step.resultJson);if(value.path("offer").isObject())value=value.get("offer");String id=value.path("id").asText(),player=value.path("playerId").asText();if(!id.isEmpty()&&!player.isEmpty()&&seen.add(id))out.add(new Created(id,player,mandate,step.sequenceNumber));}
 }return out;}
 static JsonNode cancellation(AgentRun run,JsonNode args,List<AgentStep> steps){if(!Arrays.asList("cancel","withdraw").contains(args.path("operation").asText()))return null;JsonNode selected=AgentRecruitment.current(run,steps);if(selected==null)return null;JsonNode current=AgentMandate.ready(run);for(Created old:created(steps))if(old.id.equals(args.path("offerId").asText())&&old.mandate!=null&&(!old.player.equals(selected.path("playerId").asText())||!old.mandate.path("operation").equals(current.path("operation"))))return old.mandate;return null;}
 static JsonNode references(List<AgentStep> steps){List<String> ids=new ArrayList<String>();for(Created old:created(steps))ids.add(old.id);return Json.MAPPER.valueToTree(ids);}
 static boolean active(String status){return Arrays.asList("DRAFT","SUBMITTED","COUNTERED","ACCEPTED","READY_TO_SETTLE").contains(status);}
 static void retry(AgentRun run,JsonNode args,Created old,List<AgentMessage> messages){if(!old.player.equals(args.path("terms").path("playerId").asText()))return;JsonNode now=AgentMandate.ready(run);if(old.mandate!=null&&!old.mandate.path("operation").equals(now.path("operation")))return;String text=AgentRecruitment.latestText(run,messages);if(run.lastUserSequence>old.sequence)for(String clause:text.split("[，,。；;\\n]"))if(!java.util.regex.Pattern.compile("不要|不能|禁止|不许|不允许|别").matcher(clause).find()&&java.util.regex.Pattern.compile("新报价|新建报价|重新报价|重建报价|另建报价|重新发起.*报价").matcher(clause).find())return;throw AgentRecruitment.clarify("同一对象的上一报价已结束；未经新一轮用户明确授权，不能自动重建报价或重置谈判轮次");}
}
