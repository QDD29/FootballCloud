package cloud.football.service.agent;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.persistence.agent.AgentRun;
import cloud.football.persistence.simulation.Scenario;
import cloud.football.service.simulation.*;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import javax.ejb.*;
import java.math.BigDecimal;
import java.util.*;

/** Small, current, scoped answers. A question never creates a scouting report or a trade mandate. */
@Stateless public class AgentProjectAnswers {
 @EJB private SimulationAccess access;
 @EJB private ScenarioServiceBean scenarios;
 @EJB private TransferServiceBean transfers;
 static final Set<String> PLAYER_FIELDS=new LinkedHashSet<String>(Arrays.asList("club","position","age","annualSalary","simulatedValuation","contractStatus","availability"));
 static final Set<String> FINANCE_FIELDS=new LinkedHashSet<String>(Arrays.asList("availableBudget","cashBalance","reservedObligations","annualSalaryCommitment"));
 static DomainException invalid(String text){return new DomainException("AGENT_TOOL_ARGUMENTS",text);}
 static List<String> fields(JsonNode args){JsonNode fields=args.path("fields");if(!fields.isArray()||fields.size()<1||fields.size()>8)throw invalid("fields请选择1至8项需要回答的项目字段");List<String> out=new ArrayList<String>();for(JsonNode field:fields){if(!field.isTextual()||out.contains(field.asText()))throw invalid("fields必须是互不重复的字段名");out.add(field.asText());}return out;}
 static List<String> ids(JsonNode args){JsonNode ids=args.path("playerIds");if(!ids.isArray()||ids.size()<1||ids.size()>6)throw invalid("请提供1至6名当前存档球员ID；指代不明确时先问具体对象");List<String> out=new ArrayList<String>();for(JsonNode id:ids){if(!id.isTextual()||!id.asText().matches("[A-Za-z0-9_:.|-]{1,120}")||out.contains(id.asText()))throw invalid("球员ID格式无效或重复");out.add(id.asText());}return out;}
 public JsonNode answer(AgentRun run,Actor actor,JsonNode args){
  AgentSafety.fields(args,"topic","playerIds","fields","clarification");Scenario scenario=access.scenario(run.scenarioId,actor,false);access.manager(scenario,run.clubId,actor);
  String topic=Requests.text(args,"topic");ObjectNode result=Json.MAPPER.createObjectNode();result.put("kind","PROJECT_ANSWER").put("topic",topic).put("saveId",run.lineupId).put("scenarioId",run.scenarioId).put("clubId",run.clubId).put("latestUserSequence",run.lastUserSequence).put("readAt",System.currentTimeMillis());
  if("CLARIFY".equals(topic)){if(args.has("fields")||args.has("playerIds"))throw invalid("澄清对象不接受球员或字段");String reason=Requests.text(args,"clarification");if(!Arrays.asList("PLAYER_REFERENCE","SCOPE").contains(reason))throw invalid("澄清类型须为PLAYER_REFERENCE或SCOPE");result.put("text","PLAYER_REFERENCE".equals(reason)?"你指的是哪位球员？可以告诉我姓名，或指出刚才名单中的序号。":"你想看自己球队里的球员，还是整个模拟市场？");return result;}
  if(args.has("clarification"))throw invalid("只有CLARIFY使用clarification字段");
  if("HELP".equals(topic)){if(args.has("playerIds")||args.has("fields"))throw invalid("HELP不接受球员或字段");result.put("text","我可以查看你的球队和球员资料、分析短板、比较人选，也能按你明确的预算和条件推进买入、卖出、租借或交换。你可以随时追问或改条件；最终成交前会请你确认。");return result;}
  List<String> fields=fields(args);result.set("fields",Json.MAPPER.valueToTree(fields));
  if("DEFINITION".equals(topic)){if(args.has("playerIds"))throw invalid("解释字段含义不需要球员ID");List<String> lines=new ArrayList<String>();for(String field:fields)lines.add(definition(field));result.put("text",String.join("\n",lines));return result;}
  if("FINANCE".equals(topic)){if(args.has("playerIds")||!FINANCE_FIELDS.containsAll(fields))throw invalid("FINANCE只接受资金字段，不接受球员ID");JsonNode finance=AgentScouting.response(transfers.handle(AgentScouting.request(run,"finance"),actor)).path("data");ObjectNode values=result.putObject("finance");List<String> lines=new ArrayList<String>();for(String field:fields){values.set(field,value(finance.path(field)));lines.add(label(field)+"："+display(finance,field)+"。");}result.put("text",String.join("\n",lines));return result;}
  if(!Arrays.asList("PLAYERS","COMPARE").contains(topic))throw invalid("topic须为PLAYERS、COMPARE、FINANCE、DEFINITION或HELP");
  for(String field:fields)if(!PLAYER_FIELDS.contains(field)&&!GameFieldDictionary.approved().containsKey(field))throw invalid("未开放的球员字段；FC分组没有合成总分，请选择实际细项");
  List<String> ids=ids(args);if("COMPARE".equals(topic)&&ids.size()<2)throw invalid("COMPARE至少需要两名球员");for(String id:ids)access.player(scenario,id);
  ArrayNode rows=result.putArray("players");Set<String> projection=new LinkedHashSet<String>();for(String field:fields)if(GameFieldDictionary.approved().containsKey(field))projection.add(field);
  for(String id:ids){ApiRequest request=AgentScouting.request(run,"market");request.query.put("q",id);JsonNode found=null;for(JsonNode row:AgentScouting.response(scenarios.scoutingMarket(request,actor,run.clubId,projection,false)).path("data"))if(id.equals(row.path("id").asText()))found=row;if(found==null)throw new DomainException("NOT_FOUND","当前存档中找不到该球员");ObjectNode row=rows.addObject();for(String key:new String[]{"id","name","playingClub","owningClub","clubName","activeLoanId"})row.set(key,found.has(key)?found.get(key):com.fasterxml.jackson.databind.node.NullNode.instance);ObjectNode values=row.putObject("values");for(String field:fields)if(!"club".equals(field))values.set(field,value(GameFieldDictionary.approved().containsKey(field)?found.path("gameAttributes").path(field):found.path(field)));}
  result.put("text",render(run.clubId,topic,fields,rows));return result;
 }
 static JsonNode value(JsonNode value){return value==null||value.isMissingNode()?NullNode.instance:value;}
 static String label(String field){if(GameFieldDictionary.approved().containsKey(field))return AgentScoutingMetrics.label(field);switch(field){case "club":return "球队归属";case "position":return "位置";case "age":return "年龄";case "annualSalary":return "项目年薪";case "simulatedValuation":return "模拟估值";case "contractStatus":return "合同状态";case "availability":return "交易状态";case "availableBudget":return "可用预算";case "cashBalance":return "账户余额";case "reservedObligations":return "已预留义务";case "annualSalaryCommitment":return "年度工资承诺";default:throw invalid("未知字段");}}
 static String display(JsonNode values,String field){JsonNode value=values.path(field);if(value.isMissingNode()||value.isNull()||value.asText().trim().isEmpty())return "暂无资料";if(FINANCE_FIELDS.contains(field)||Arrays.asList("annualSalary","simulatedValuation").contains(field))return AgentTradeFacts.amount(value);if(value.isNumber())return AgentScoutingFacts.number(value.decimalValue());String text=value.asText();Map<String,String> states=new HashMap<String,String>();states.put("AVAILABLE","可交易");states.put("FREE_AGENT","自由球员");states.put("NEGOTIATION_LOCKED","被其他报价占用");states.put("LOANED_OUT","租借中");states.put("PENDING_REVIEW","待核对");states.put("UNKNOWN","暂无资料");states.put("CONTRACTED","已签约");return states.containsKey(text)?states.get(text):text;}
 static String membership(String club,JsonNode row){String name=row.path("name").asText(),playing=row.path("playingClub").asText(""),owner=row.path("owningClub").asText("");if(club.equals(playing))return name+"目前在你的球队"+(row.hasNonNull("activeLoanId")&&!club.equals(owner)?"效力（租入）":"")+"。";if(club.equals(owner))return name+"属于你的球队，目前"+(row.hasNonNull("activeLoanId")?"租借到":"在")+row.path("clubName").asText("其他球队")+"效力。";if(playing.isEmpty())return name+"目前不在你的球队，现效力球队暂无资料。";return name+"目前不在你的球队，效力于"+row.path("clubName").asText("其他球队")+"。";}
 static String render(String club,String topic,List<String> fields,JsonNode rows){
  if(fields.equals(Collections.singletonList("club"))){boolean all=true,loans=false;List<String> names=new ArrayList<String>();for(JsonNode row:rows){all&=club.equals(row.path("playingClub").asText());loans|=row.hasNonNull("activeLoanId");names.add(row.path("name").asText());}if(all&&!loans)return String.join("、",names)+"目前"+(rows.size()>1?"都":"")+"在你的球队。";}
  List<String> lines=new ArrayList<String>();
  if("COMPARE".equals(topic)){JsonNode left=rows.get(0);for(int i=1;i<rows.size();i++){JsonNode right=rows.get(i);for(String field:fields){JsonNode a=left.path("values").path(field),b=right.path("values").path(field);String pair=left.path("name").asText()+" / "+right.path("name").asText();if(a.isNumber()&&b.isNumber()){BigDecimal av=a.decimalValue(),bv=b.decimalValue();int relation=av.compareTo(bv);lines.add(label(field)+"："+display(left.path("values"),field)+" / "+display(right.path("values"),field)+"（"+pair+"）；"+(relation==0?"两人相同":(relation>0?left:right).path("name").asText()+"高"+AgentScoutingFacts.number(av.subtract(bv).abs()))+"。");}else if("club".equals(field)){lines.add(membership(club,left));lines.add(membership(club,right));}else lines.add(label(field)+"："+display(left.path("values"),field)+" / "+display(right.path("values"),field)+"（"+pair+"）。");}}}
  else for(JsonNode row:rows){List<String> parts=new ArrayList<String>();for(String field:fields)if("club".equals(field))lines.add(membership(club,row));else parts.add(label(field)+" "+display(row.path("values"),field));if(!parts.isEmpty())lines.add(row.path("name").asText()+"："+String.join("；",parts)+"。");}
  return String.join("\n",new LinkedHashSet<String>(lines));
 }
 static String definition(String field){if("overallrating".equals(field))return "FC总评是当前游戏快照的综合能力评分，可作为比较当前实力的起点；具体位置仍要结合相关能力。";if("potential".equals(field))return "FC潜力是游戏快照中的潜力值，不代表实际年龄，也不保证一定成长到该数值。";if("simulatedValuation".equals(field))return "模拟估值是项目规则计算的参考值，实际成交费用需要谈判。";if("availableBudget".equals(field))return "可用预算是当前存档中扣除已预留义务后可支配的金额；交易支出仍以你授权的上限为准。";if(GameFieldDictionary.approved().containsKey(field))return label(field)+"是当前FC快照中的独立能力指标，数值越高表示该项能力评分越高；未知值不按0计算。";throw invalid("暂未提供该字段的定义");}
 static ObjectNode canonical(JsonNode result){ObjectNode wire=Json.MAPPER.createObjectNode();wire.put("role","assistant").put("content",result.path("text").asText());ObjectNode basis=wire.putObject("questionBasis");basis.put("latestUserSequence",result.path("latestUserSequence").asInt()).put("topic",result.path("topic").asText());if(result.has("fields"))basis.set("fields",result.get("fields"));return wire;}
}
