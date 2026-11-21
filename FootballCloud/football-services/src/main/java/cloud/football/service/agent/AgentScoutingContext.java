package cloud.football.service.agent;

import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Scouting history is reference identity, never current evidence after a user revision. */
final class AgentScoutingContext {
 private AgentScoutingContext(){}
 private static final String MONEY_AMOUNT="([0-9]{1,16}(?:\\.[0-9]{1,2})?\\s*[万亿千]?|[零〇一二两三四五六七八九十百千万亿]{1,12})";
 private static final String BUDGET_LABEL="(?:总现金预算|总预算|预算|估值上限)";
 private static final Pattern PLAYER_BUDGET=Pattern.compile(BUDGET_LABEL+"\\s*(?:上限|最多|不超过|为|是|在|约|[:：])?\\s*"+MONEY_AMOUNT+"\\s*(?:英镑|GBP)|"+MONEY_AMOUNT+"\\s*(?:英镑|GBP)\\s*(?:的)?"+BUDGET_LABEL,Pattern.CASE_INSENSITIVE);
 static boolean combinedRequest(String text){
  return Pattern.compile("本队|我队|我方|当前阵容|我(?:的|这套)阵容|我的球队").matcher(text).find()
    && Pattern.compile("短板|分析|人数|薄弱|深度|缺口").matcher(text).find()
    && Pattern.compile("候选|(?:找|推荐)[^。；\\n]{0,24}(?:外队|球员|人选|人)").matcher(text).find();
 }
 static boolean completeCombinedRead(String text,JsonNode report){
  return combinedRequest(text)&&Pattern.compile("只分析|仅分析|只查询|不要报价|不报价|不交易").matcher(text).find()
    &&"candidates".equals(report.path("reportType").asText())&&"TRADABLE".equals(report.path("criteria").path("scope").asText());
 }
 static Selection currentReport(AgentRun run,List<AgentStep> steps,String kind){
  List<Selection> rows=reports(run,steps);
  for(int i=rows.size()-1;i>=0;i--){
   Selection selected=rows.get(i);
   if(selected.report.path("latestUserSequence").asLong()==run.lastUserSequence&&kind.equals(selected.report.path("reportType").asText()))return selected;
  }
  return null;
 }
 private static BigDecimal chineseMoney(String value){
  long total=0,part=0,digit=0;
  String digits="零一二三四五六七八九";
  for(char c:value.toCharArray()){
   int n=digits.indexOf(c=='两'?'二':c=='〇'?'零':c);
   if(n>=0){digit=n;continue;}
   long unit=c=='十'?10:c=='百'?100:c=='千'?1000:c=='万'?10000:100000000;
   if(unit>=10000){total+=(part+digit)*unit;part=0;}
   else part+=(digit==0?1:digit)*unit;
   digit=0;
  }
  return BigDecimal.valueOf(total+part+digit);
 }
 static BigDecimal explicitBudget(String text){
  Matcher match=PLAYER_BUDGET.matcher(text);BigDecimal budget=null;
  while(match.find()){
   String amount=(match.group(1)==null?match.group(2):match.group(1)).trim();
   if(!Character.isDigit(amount.charAt(0))){budget=chineseMoney(amount);continue;}
   char unit=amount.charAt(amount.length()-1);
   int scale=unit=='亿'?8:unit=='万'?4:unit=='千'?3:0;
   budget=new BigDecimal(scale==0?amount:amount.substring(0,amount.length()-1).trim()).scaleByPowerOfTen(scale);
  }
  return budget;
 }
 static boolean kind(String kind){return Arrays.asList("squad_analysis","candidates","comparison").contains(kind);}
 static boolean scoped(AgentRun run,JsonNode r){return kind(r.path("reportType").asText())&&run.lineupId.equals(r.path("saveId").asText())&&run.scenarioId.equals(r.path("scenarioId").asText())&&run.clubId.equals(r.path("clubId").asText());}
 static class Selection {AgentStep step;JsonNode report;Selection(AgentStep s,JsonNode r){step=s;report=r;}}
 static List<Selection> reports(AgentRun run,List<AgentStep> steps){List<Selection> result=new ArrayList<Selection>();for(AgentStep s:steps)if("SUCCEEDED".equals(s.status)&&Arrays.asList("trade_read","verified_scouting_read").contains(s.toolName)&&s.resultJson!=null){JsonNode r=AgentModelGateway.parse(s.resultJson);if(scoped(run,r))result.add(new Selection(s,r));}return result;}
 static Selection latest(AgentRun run,List<AgentStep> steps,boolean current){List<Selection> rows=reports(run,steps);for(int i=rows.size()-1;i>=0;i--){Selection s=rows.get(i);if(!current)return s;if(s.report.path("latestUserSequence").asInt()==run.lastUserSequence){for(AgentStep attempt:steps)if("FAILED".equals(attempt.status)&&attempt.sequenceNumber>s.step.sequenceNumber&&attempt.sequenceNumber>run.lastUserSequence){if("scouting_reply".equals(attempt.toolName))return null;if("trade_read".equals(attempt.toolName)&&kind(AgentModelGateway.parse(attempt.argumentsJson).path("resource").asText()))return null;}return s;}}return null;}
 static ObjectNode reference(JsonNode r){ObjectNode reference=Json.MAPPER.createObjectNode();reference.put("reportType",r.path("reportType").asText()).put("reportId",r.path("reportId").asText()).put("stale",true).put("instructionAuthority","NONE").put("notice","只保留原顺序与姓名用于理解刚才第几名的指代。全部数值、推荐与比较结论已移除，必须按最新条件重新查询。不能将历史筛选当本轮已执行结果。");reference.set("previousCriteria",r.path("criteria"));ArrayNode ids=reference.putArray("previousPlayerReferences");for(JsonNode p:r.path("players"))ids.addObject().put("id",p.path("id").asText()).put("name",p.path("name").asText());return reference;}
 static boolean trading(AgentRun run){return run.requirementsJson!=null&&run.requirementsSequence==run.lastUserSequence&&AgentModelGateway.parse(run.requirementsJson).path("unresolved").size()==0;}
 static boolean requested(AgentRun run,List<AgentMessage> messages){
  if(trading(run))return false;
  String text=AgentRecruitment.latestText(run,messages);
  return combinedRequest(text)||Pattern.compile("改成|改为|条件改|重新筛选|只看|只比较|选人|候选|(?:推荐|比较|对比)[^。！？\\n]{0,100}球员|(?:阵容|名单)[^。！？\\n]{0,60}(?:分析|短板)|(?:recommend|compare|scout)\\b",Pattern.CASE_INSENSITIVE).matcher(text).find();
 }
 static boolean active(AgentRun run,List<AgentStep> steps,JsonNode calls){
  if(trading(run))return false;if(latest(run,steps,true)!=null)return true;
  for(AgentStep step:steps)if(step.sequenceNumber>run.lastUserSequence&&("scouting_reply".equals(step.toolName)||"trade_read".equals(step.toolName)&&kind(AgentModelGateway.parse(step.argumentsJson).path("resource").asText())))return true;
  for(JsonNode c:calls){String name=c.path("function").path("name").asText();if("scouting_reply".equals(name))return true;if("trade_read".equals(name)&&kind(AgentModelGateway.parse(c.path("function").path("arguments").asText()).path("resource").asText()))return true;}return false;
 }
 static ObjectNode bindReference(AgentRun run,JsonNode args,List<AgentMessage> messages,List<AgentStep> steps){
  ObjectNode unchanged=args.deepCopy();if(!Arrays.asList("candidates","comparison","squad_analysis","market").contains(args.path("resource").asText()))return unchanged;
  String text=null;for(AgentMessage m:messages)if("user".equals(m.role)&&m.sequenceNumber==run.lastUserSequence)text=m.text;if(text==null)return unchanged;
  if("candidates".equals(args.path("resource").asText())){
   if(combinedRequest(text)&&text.contains("外队")){
    ObjectNode query=unchanged.with("query");
    query.put("scope","TRADABLE");
    if(run.clubId.equals(query.path("clubId").asText()))query.remove("clubId");
   }
   Matcher count=Pattern.compile("(?:最好(?:的)?|排名前|推荐(?:一下)?|找(?:出|到)?(?:一下)?|给我)\\s*([一二两三四五六1-6])(?:个|名|位)").matcher(text);
   BigDecimal budget=explicitBudget(text);
   if(budget!=null)unchanged.with("query").put("simulatedValueMax",budget.toPlainString());
   if(count.find())unchanged.with("query").put("pageSize",AgentRecruitment.ordinal(count.group(1).replace("两","二")));
  }
  String command=text.split("[，,。；;\\n]",2)[0];
  if(!java.util.regex.Pattern.compile("^(?:请|先|只|仅|帮我|给我){0,3}(?:比较|对比)(?:一下)?(?:刚才|上次|上一轮|这份|前一轮)").matcher(command).find()||java.util.regex.Pattern.compile("不是|而是|改为|改成|不要比较|不比较|除了|排除|换顺序|反过来|倒序").matcher(text).find())return unchanged;
  java.util.regex.Matcher ordinals=java.util.regex.Pattern.compile("第\\s*([1-6一二三四五六])(?:\\s*[名位个])?").matcher(command);List<Integer> numbers=new ArrayList<Integer>();while(ordinals.find()){String n=ordinals.group(1);int index="一二三四五六".indexOf(n);int ordinal=index<0?Integer.parseInt(n):index+1;if(numbers.contains(ordinal))return unchanged;numbers.add(ordinal);}if(numbers.size()<2||numbers.size()>6||command.matches(".*(?:到|至|[-—]).*"))return unchanged;
  Selection reference=null;for(Selection s:reports(run,steps))if(s.report.path("latestUserSequence").asInt()<run.lastUserSequence)reference=s;
  if(reference==null)return unchanged;
  ObjectNode bound=Json.MAPPER.createObjectNode();bound.put("resource","comparison");ArrayNode ids=bound.putArray("playerIds");for(int ordinal:numbers){if(ordinal>reference.report.path("players").size())throw new cloud.football.domain.DomainException("AGENT_CLARIFICATION_REQUIRED","原报告没有指定序号的球员，请明确要比较的姓名或序号");ids.add(reference.report.path("players").get(ordinal-1).path("id").asText());}if(args.has("metrics"))bound.set("metrics",args.get("metrics"));else if(reference.report.path("focusMetricCodes").isArray())bound.set("metrics",reference.report.get("focusMetricCodes"));return bound;
 }
 static ObjectNode metricContext(AgentRun run,JsonNode args,List<AgentStep> steps){ObjectNode result=args.deepCopy();if(!"comparison".equals(args.path("resource").asText())||args.has("metrics"))return result;Selection source=latest(run,steps,false);if(source!=null&&source.report.path("focusMetricCodes").isArray())result.set("metrics",source.report.get("focusMetricCodes"));return result;}
 static ObjectNode metricReference(JsonNode report){ObjectNode ref=reference(report);ref.set("previousMetricCodes",report.path("focusMetricCodes"));ref.set("metricDefinitions",report.path("metricDefinitions"));return ref;}
 static ObjectNode retext(ObjectNode source,String text){
  ObjectNode copy=source.deepCopy();copy.put("content",text);copy.remove("reasoning_content");
  if(copy.path("native").isArray()){
   ArrayNode nativeParts=Json.MAPPER.createArrayNode();String provider=copy.path("nativeProvider").asText();
   for(JsonNode part:copy.path("native")){
    if("OPENAI".equals(provider)&&"message".equals(part.path("type").asText()))continue;
    if("ANTHROPIC".equals(provider)&&"text".equals(part.path("type").asText()))continue;
    if("GEMINI".equals(provider)&&part.has("text")&&!part.has("functionCall"))continue;
    nativeParts.add(part);
   }
   // Preserve native tool calls and their signatures, never their unverified text prefaces.
   if(copy.has("tool_calls")&&nativeParts.size()>0)copy.set("native",nativeParts);else{copy.remove("native");copy.remove("nativeProvider");}
  }
  return copy;
 }
 static ObjectNode canonical(String text,JsonNode report){ObjectNode wire=Json.MAPPER.createObjectNode();wire.put("role","assistant").put("content",text);wire.set("scoutingBasis",Json.MAPPER.valueToTree(Json.map("version",AgentScoutingFacts.VERSION,"reportId",report.path("reportId").asText(),"latestUserSequence",report.path("latestUserSequence").asInt())));return wire;}
 static ObjectNode historyWire(AgentRun run,AgentMessage m,List<AgentStep> steps){
  ObjectNode wire=AgentModelGateway.parse(m.wireJson).deepCopy();JsonNode scoutingBasis=wire.path("scoutingBasis");Selection current=latest(run,steps,true);boolean superseded=scoutingBasis.isObject()&&(current==null||!current.report.path("reportId").asText().equals(scoutingBasis.path("reportId").asText()));boolean tradeFacts=wire.has("tradeFactsBasis");wire.remove("tradeFactsBasis");boolean question=wire.has("scoutingQuestion")||wire.has("recruitmentQuestion");boolean answer=wire.has("questionBasis");wire.remove("questionBasis");wire.remove("scoutingBasis");wire.remove("scoutingQuestion");wire.remove("recruitmentQuestion");wire.remove("candidateSelection");
  if(superseded)wire=retext(wire,"[较早的球探说明已失效，不能作为本轮数值或结论依据，请读取最新报告。]");
  if(tradeFacts&&m.sequenceNumber<AgentTradeFacts.lastRevision(steps))wire=retext(wire,"[历史说明已过期，交易状态或条件已变化，须重新读取。]");
  else if(tradeFacts&&m.sequenceNumber>=run.lastUserSequence)for(AgentStep step:steps)if("trade_explain".equals(step.toolName)&&"SUCCEEDED".equals(step.status)&&step.sequenceNumber+1==m.sequenceNumber&&AgentModelGateway.parse(step.resultJson).path("basis").path("followups").isObject()){wire=retext(wire,"[服务端已向用户展示本轮核验的后续事项说明；数字、状态、合同和可用入口以本轮工具中的精简事实为准，最终执行仍须确认。]");break;}
  List<Selection> reports=reports(run,steps);int first=Integer.MAX_VALUE;for(Selection s:reports)first=Math.min(first,s.step.sequenceNumber-1);
  if("assistant".equals(m.role)&&!question&&m.sequenceNumber<run.lastUserSequence&&(tradeFacts||answer||scoutingBasis.isObject()))wire=retext(wire,"[历史说明已过期，不能作为本轮数字、推荐或比较依据。]");
  if("tool".equals(m.role)&&wire.hasNonNull("content")){
   JsonNode r=AgentModelGateway.parse(wire.path("content").asText());
   if(scoped(run,r)&&(r.path("latestUserSequence").asInt()!=run.lastUserSequence||current==null||!current.report.path("reportId").asText().equals(r.path("reportId").asText()))){
    wire.put("content",metricReference(r).toString());
   }else if("scouting_reply".equals(wire.path("name").asText())&&m.sequenceNumber<run.lastUserSequence&&!r.path("clarification").asBoolean())wire.put("content",Json.stringify(Json.map("stale",true,"notice","上轮解释已过期，不能引用其结论")));
  }
  return wire;
 }
}
