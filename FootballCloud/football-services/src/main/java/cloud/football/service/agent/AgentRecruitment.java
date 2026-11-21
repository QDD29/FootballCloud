package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.util.regex.*;

/** Persisted identity handoff, separate from scouting filters and financial authorization. */
final class AgentRecruitment {
 private AgentRecruitment(){}
 static DomainException clarify(String text){return new DomainException("AGENT_CLARIFICATION_REQUIRED",text);}
 static JsonNode current(AgentRun run,List<AgentStep> steps){
  JsonNode selected=null;
  for(AgentStep step:steps)if("SUCCEEDED".equals(step.status)&&step.resultJson!=null){
   JsonNode result=AgentModelGateway.parse(step.resultJson);
   if(AgentScoutingContext.scoped(run,result))selected=null;
   if(Arrays.asList("recruitment_select","candidate_selected","purchase_right_selected","queue_selected").contains(step.toolName)&&"RECRUITMENT_SELECTION".equals(result.path("kind").asText())&&run.lineupId.equals(result.path("saveId").asText())&&run.scenarioId.equals(result.path("scenarioId").asText())&&run.clubId.equals(result.path("clubId").asText()))selected=result;
  }return selected;
 }
 static JsonNode source(AgentRun run,JsonNode args,List<AgentStep> steps){
  return source(run,args,steps,false);
 }
 static AgentScoutingContext.Selection reference(AgentRun run,List<AgentStep> steps,boolean userAction){AgentScoutingContext.Selection source=null;for(AgentScoutingContext.Selection row:AgentScoutingContext.reports(run,steps))if(userAction||row.report.path("latestUserSequence").asInt()<run.lastUserSequence)source=row;return source;}
 static JsonNode source(AgentRun run,JsonNode args,List<AgentStep> steps,boolean userAction){
  AgentScoutingContext.Selection source=reference(run,steps,userAction);
  if(source==null||!source.report.path("reportId").asText().equals(args.path("reportId").asText())||!Arrays.asList("candidates","comparison","squad_analysis").contains(source.report.path("reportType").asText()))throw clarify("选人报告已更新，请在最新候选、比较或本队名单中重新选定球员");
  for(AgentStep attempt:steps)if(attempt.sequenceNumber>source.step.sequenceNumber&&(userAction||attempt.sequenceNumber<run.lastUserSequence)&&"FAILED".equals(attempt.status)&&("scouting_reply".equals(attempt.toolName)||"trade_read".equals(attempt.toolName)&&AgentScoutingContext.kind(AgentModelGateway.parse(attempt.argumentsJson).path("resource").asText())))throw clarify("最近的选人查询未成功，请重新读取候选后选择");
  for(JsonNode p:source.report.path("players"))if(p.path("id").asText().equals(args.path("playerId").asText()))return p;
  throw clarify("只能选择这份报告中的球员，请明确姓名或序号");
 }
 static String latestText(AgentRun run,List<AgentMessage> messages){for(AgentMessage m:messages)if("user".equals(m.role)&&m.sequenceNumber==run.lastUserSequence)return m.text;return "";}
 /** An explicit purchase or loan-in of a full name may bind one verified current-turn candidate. */
 static JsonNode namedCurrent(AgentRun run,List<AgentMessage> messages,List<AgentStep> steps){
  String text=latestText(run,messages);if(!Pattern.compile("买入|买下|签下|购买|租入|租进|租来|租下").matcher(text).find()||Pattern.compile("只看|只查|先看|只分析|不要报价|不买|别买|不租|别租|第[一二三四五六七八九十0-9]|前[一二三四五六七八九十0-9]").matcher(text).find())return null;
  AgentScoutingContext.Selection latest=AgentScoutingContext.latest(run,steps,true);if(latest==null||latest.report.path("latestUserSequence").asLong()!=run.lastUserSequence||!"candidates".equals(latest.report.path("reportType").asText())||latest.report.path("players").size()!=1||latest.report.path("meta").path("total").asInt()!=1)return null;
  JsonNode player=latest.report.path("players").get(0);String name=player.path("name").asText();if(name.length()<2||!text.toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT)))return null;
  try{return player.path("id").asText().equals(choice(latest.report,text))?player:null;}catch(DomainException ambiguous){return null;}
 }
 static JsonNode requested(AgentRun run,List<AgentMessage> messages,List<AgentStep> steps){AgentScoutingContext.Selection report=reference(run,steps,false);if(report==null)return null;try{return Json.MAPPER.valueToTree(Json.map("playerId",choice(report.report,latestText(run,messages)),"sourceReportId",report.report.path("reportId").asText(),"notice","用户指代解析，仅用于绑定对象，不授予预算或允许成交"));}catch(DomainException ambiguous){return null;}}
 static String choice(JsonNode report,String text){
  if(text==null||Pattern.compile("还是|或者|二选一").matcher(text).find())throw clarify("请明确要交易哪一名球员；比较或否定表达不算选定");
  Set<String> ids=new LinkedHashSet<String>();for(String clause:text.split("[，,。；;！!？?\\n]")){
   if(!Pattern.compile("选|买|卖|签|租|换|改为|改成|谈判|洽谈|报价|交易").matcher(clause).find()||Pattern.compile("取消|撤销|撤回|终止|旧报价|旧对象|原对象|不是|不选|不买|不租|不换|不卖|别买|别选|不要(?:这|第|买|卖|租|换)|先别(?:报价|交易|谈判)|(?:只|仅)(?:比较|分析|看)").matcher(clause).find())continue;
   for(JsonNode p:report.path("players")){String name=p.path("name").asText();if(!name.isEmpty()&&clause.toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT)))ids.add(p.path("id").asText());}
   Matcher ordinals=Pattern.compile("第\\s*([0-9]{1,3}|[一二三四五六七八九十]{1,3})(?:\\s*[名位人个])?").matcher(clause);while(ordinals.find()){int ordinal=ordinal(ordinals.group(1));if(ordinal<1||ordinal>report.path("players").size())throw clarify("这份名单没有该序号，请明确球员姓名");ids.add(report.path("players").get(ordinal-1).path("id").asText());}
  }
  if(ids.size()!=1)throw clarify("尚不能唯一确定交易球员，请明确姓名或这份名单中的一个序号");return ids.iterator().next();
 }
 static int ordinal(String text){if(text.matches("[0-9]+"))return Integer.parseInt(text);String digits="一二三四五六七八九";int tens=text.indexOf('十');if(tens<0)return text.length()==1?digits.indexOf(text)+1:0;if(text.length()>3)return 0;int high=tens==0?1:digits.indexOf(text.substring(0,tens))+1,low=tens==text.length()-1?0:digits.indexOf(text.substring(tens+1))+1;return high*10+low;}
 static JsonNode select(AgentRun run,JsonNode args,List<AgentMessage> messages,List<AgentStep> steps,boolean userAction){
  boolean named=!userAction&&namedCurrent(run,messages,steps)!=null;AgentScoutingContext.Selection chosen=named?AgentScoutingContext.latest(run,steps,true):reference(run,steps,userAction);
  if(!userAction&&!args.has("reportId")){if(chosen==null)throw clarify("请先读取并展示候选，再明确选定球员");ObjectNode bound=args.deepCopy();bound.put("reportId",chosen.report.path("reportId").asText());args=bound;}
  JsonNode player=source(run,args,steps,userAction||named);
  if(!userAction){String text=latestText(run,messages),quote=args.path("sourceQuote").asText();if(quote.trim().length()<2||!text.contains(quote))throw clarify("选定球员须引用本轮用户原话");if(!player.path("id").asText().equals(choice(chosen.report,text)))throw clarify("选择与用户本轮明确的球员不一致");}
  ObjectNode result=Json.MAPPER.createObjectNode();result.put("kind","RECRUITMENT_SELECTION").put("saveId",run.lineupId).put("scenarioId",run.scenarioId).put("clubId",run.clubId).put("playerId",player.path("id").asText()).put("playerName",player.path("name").asText()).put("sourceReportId",args.path("reportId").asText()).put("selectedAtUserSequence",run.lastUserSequence).put("selectedAt",System.currentTimeMillis()).put("financialAuthorization",false).put("notice","只锁定交易对象，不把估值筛选或账户余额作为预算授权；补齐条件后再自动谈判，成交前仍须最终确认。");return result;
 }
 static String eligible(AgentRun run,JsonNode player){JsonNode registration=player.path("registration");if(registration.isMissingNode()||registration.isNull()||registration.hasNonNull("activeLoanId")||registration.hasNonNull("reservedOfferId"))throw clarify("球员处于租借或被交易占用，请重新读取名单后选择");boolean owns=run.clubId.equals(registration.path("owningClub").asText()),plays=run.clubId.equals(registration.path("playingClub").asText());if(owns!=plays)throw clarify("球员归属与效力球队不一致，不能按普通转入或转出推进");return owns?"OUTGOING":"INCOMING";}
 static void mandate(AgentRun run,JsonNode mandate,List<AgentStep> steps){
  JsonNode bound=current(run,steps);String operation=mandate.path("operation").asText();if(AgentPurchaseRight.bound(bound)&&mandate.path("unresolved").size()==0&&!"BUY".equals(operation))throw clarify("购买权衔接只绑定该球员的买入；变更对象或方向请重新选择，不可沿用原权利");if(!Arrays.asList("BUY","LOAN_IN","SWAP","SELL","LOAN_OUT").contains(operation)||mandate.path("unresolved").size()>0)return;
  JsonNode selected=current(run,steps);if(selected==null){if(AgentScoutingContext.latest(run,steps,false)!=null)throw clarify("先从最新候选或比较报告明确选定球员，再登记交易授权");return;}
  if("OUTGOING".equals(selected.path("direction").asText())){JsonNode outgoing=mandate.path("allowedOutgoingPlayerIds");if(!Arrays.asList("SELL","LOAN_OUT").contains(operation)||mandate.path("allowSelection").asBoolean()||outgoing.size()!=1||!selected.path("playerId").asText().equals(outgoing.path(0).asText()))throw clarify("转出授权只能包含本轮已选定的本队球员，不能串用旧对象");return;}
  if(!Arrays.asList("BUY","LOAN_IN","SWAP").contains(operation))throw clarify("外队球员不能作为本队转出对象");
  JsonNode ids=mandate.path("allowedPlayerIds");if(mandate.path("allowSelection").asBoolean()||!ids.isArray()||ids.size()!=1||!selected.path("playerId").asText().equals(ids.get(0).asText()))throw clarify("交易必须绑定已选定球员，不能由模型换人或扩大为自主选人");
  boolean establishedLegacy=false;if(run.requirementsJson!=null&&run.requirementsSequence==run.lastUserSequence){JsonNode previous=AgentModelGateway.parse(run.requirementsJson);establishedLegacy="SWAP".equals(previous.path("operation").asText())&&previous.path("unresolved").size()==0&&!previous.has("outgoingContracts");}
  if("SWAP".equals(operation)&&!establishedLegacy&&(!mandate.path("outgoingContracts").isArray()||mandate.path("outgoingContracts").size()!=mandate.path("allowedOutgoingPlayerIds").size()))throw clarify("交换须记录每名送出球员在接收球队的新合同，不能用旧合同替代明确条件");
  for(String field:new String[]{"contractYears","signingFee","agentFee","squadRole"})if(!mandate.hasNonNull(field))throw clarify("选人衔接交易还需明确并记录合同年限、定位、签字费和经纪费，不能默认免费");
 }
 static void guard(AgentRun run,List<AgentStep> steps){if(current(run,steps)!=null||AgentScoutingContext.latest(run,steps,false)!=null)mandate(run,AgentMandate.ready(run),steps);}
 static JsonNode view(AgentRun run,List<AgentStep> steps){JsonNode selected=current(run,steps);if(selected==null)return null;ObjectNode view=selected.deepCopy();boolean current=run.requirementsJson!=null&&run.requirementsSequence==run.lastUserSequence;JsonNode requirements=current?AgentModelGateway.parse(run.requirementsJson):Json.MAPPER.createObjectNode();String phase="COMPLETED".equals(run.status)?"COMPLETED":"WAITING_CONFIRMATION".equals(run.status)?"FINAL_CONFIRMATION":current&&requirements.path("unresolved").isArray()&&requirements.path("unresolved").size()==0?"NEGOTIATING":"NEEDS_TERMS";view.put("phase",phase).put("conditionsCurrent",current);view.set("unresolved",requirements.path("unresolved"));return view;}
}
