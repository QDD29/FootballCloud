package cloud.football.service.agent;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.AgentRun;
import cloud.football.persistence.simulation.Scenario;
import cloud.football.service.simulation.*;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import javax.ejb.*;
import java.math.*;
import java.util.*;

/** Project-backed, read-only reports; never grants a mandate or creates an offer. */
@Stateless public class AgentScouting {
 @EJB private SimulationAccess access;
 @EJB private ScenarioServiceBean scenarios;
 @EJB private TransferServiceBean transfers;
 @EJB private TradeRosterServiceBean roster;
 static final Set<String> FILTERS=new HashSet<String>(Arrays.asList("scope","q","keyword","position","positions","leagueId","clubId","originType","contractStatus","birthDateMin","birthDateMax","gameJoinDateMin","gameJoinDateMax","preferredFoot","ageMin","ageMax","simulatedValueMin","simulatedValueMax","salaryMin","salaryMax","contractDaysMin","contractDaysMax","gameContractEndYearMin","gameContractEndYearMax","releaseClauseMin","releaseClauseMax","overallMin","overallMax","potentialMin","potentialMax","attributeCode","minValue","maxValue","ranges","sortBy","sortDirection","page","pageSize"));
 private static DomainException invalid(String text){return new DomainException("INVALID_INPUT",text);}
 static ApiRequest request(AgentRun run,String route){ApiRequest r=new ApiRequest();r.method="GET";r.path="/scenarios/"+run.scenarioId+"/"+route;r.requestId="scout-"+UUID.randomUUID();r.query.put("actingClub",run.clubId);return r;}
 static JsonNode response(ApiResponse r){return AgentModelGateway.parse(r.json);}
 static void filters(ApiRequest r,JsonNode query){
  if(query.isMissingNode()||query.isNull())return;if(!query.isObject())throw invalid("筛选条件须为对象");
  Iterator<String> keys=query.fieldNames();while(keys.hasNext()){String k=keys.next();JsonNode value=query.get(k);if(!FILTERS.contains(k)||!value.isValueNode()||value.isNull()||value.asText().length()>1500)throw invalid("不支持的球探筛选条件："+k);String text=value.asText();if("scope".equals(k)){if(!Arrays.asList("ALL_PLAYERS","TRADABLE").contains(text))throw invalid("名单范围须为ALL_PLAYERS或TRADABLE");continue;}if("sortBy".equals(k)){if("overall".equalsIgnoreCase(text)||"overallrating".equalsIgnoreCase(text)||"ovr".equalsIgnoreCase(text))text="overallrating";if(!Arrays.asList("name","club","age","simulatedValue","salary","contractDaysRemaining","gameContractEndYear","releaseClauseAmount","birthDate","gameJoinDate","preferredFoot").contains(text)&&!cloud.football.ingestion.game.GameFieldDictionary.approved().containsKey(text))throw invalid("未知排序字段；总评排序用overallrating，总评门槛用overallMin/overallMax。请保留用户原有筛选条件，不得换成其他指标。");}r.query.put(k,text);}
 }
 static List<String> playerIds(JsonNode args){
  JsonNode ids=args.path("playerIds");if(!ids.isArray()||ids.size()<2||ids.size()>6)throw invalid("球员对比须提供2至6名当前存档球员");
  List<String> result=new ArrayList<String>();for(JsonNode id:ids){String value=id.asText();if(!id.isTextual()||!value.matches("[A-Za-z0-9_:.|-]{1,120}")||result.contains(value))throw invalid("对比球员ID重复或格式无效");result.add(value);}return result;
 }
 static void noFilters(JsonNode args){JsonNode q=args.path("query");if(!q.isMissingNode()&&!q.isNull()&&(!q.isObject()||q.size()>0))throw invalid("此报告不接受额外筛选");}
 static void derived(ObjectNode report){
  for(JsonNode player:report.path("players")){JsonNode a=player.path("gameAttributes").path("overallrating"),b=player.path("gameAttributes").path("potential");if(a.isNumber()&&b.isNumber())((ObjectNode)player).put("ratingGap",b.decimalValue().subtract(a.decimalValue()));else ((ObjectNode)player).putNull("ratingGap");}
  ObjectNode meta=report.with("meta");int total=meta.path("total").asInt(),size=meta.path("pageSize").asInt(1),page=meta.path("page").asInt(1);long end=Math.min(total,((long)page-1)*size+report.path("players").size());
  meta.put("shown",report.path("players").size()).put("remainingAfterPage",Math.max(0,total-end)).put("totalPages",size>0?(total+(long)size-1)/size:0);
  if("candidates".equals(report.path("reportType").asText()))meta.put("tieBreak","PLAYER_ID_ASC").put("orderingNote","同一排序指标相同时，仅用稳定标识保持翻页顺序，不代表能力、估值或推荐优劣；序号不是综合推荐排名。");
  report.put("ratingGapNote","ratingGap仅为项目潜力减总评的算术差，不代表预测成长幅度、成长速度或年龄。");
 }
 public JsonNode read(AgentRun run,Actor actor,JsonNode args){
  Scenario s=access.scenario(run.scenarioId,actor,false);access.manager(s,run.clubId,actor);
  if(args.has("id"))throw invalid("球探报告不使用id字段；指定球员比较请用playerIds");
  String kind=Requests.text(args,"resource");ApiRequest r=request(run,"market");ObjectNode report=Json.MAPPER.createObjectNode();
  if(!"candidates".equals(kind)&&args.has("attributeRanges"))throw invalid("能力范围只用于候选筛选；比较和阵容分析请使用metrics选择展示指标");
  AgentScoutingMetrics.Selection metrics;
  report.put("reportId","scout-"+UUID.randomUUID()).put("reportType",kind).put("saveId",run.lineupId).put("scenarioId",s.id).put("clubId",run.clubId).put("latestUserSequence",run.lastUserSequence).put("generatedAt",System.currentTimeMillis()).put("source","PROJECT_DATA").put("readOnly",true);
  report.put("note","模拟估值不是卖方要价或成交价；筛选不是交易授权，实际费用和工资仍需谈判。未知字段不补值，项目资料优先。");
  if("candidates".equals(kind)){
   if(args.has("playerIds"))throw invalid("候选查询使用query；指定球员请用comparison");filters(r,args.path("query"));
   if(!r.query.containsKey("sortBy")){r.query.put("sortBy","simulatedValue");r.query.put("sortDirection","asc");}
   if(!r.query.containsKey("pageSize"))r.query.put("pageSize","5");if(Requests.size(r)>6)throw invalid("候选比较每页最多6名球员");
   AgentScoutingMetrics.typedRanges(r,args);metrics=AgentScoutingMetrics.select(r,args);
   boolean allPlayers="ALL_PLAYERS".equals(args.path("query").path("scope").asText());JsonNode result=response(scenarios.scoutingMarket(r,actor,run.clubId,metrics.projection,!allPlayers));report.set("players",result.path("data"));report.set("meta",result.path("meta"));report.set("criteria",Json.MAPPER.valueToTree(r.query));((ObjectNode)report.path("criteria")).put("scope",allPlayers?"ALL_PLAYERS":"TRADABLE");report.put("scope",allPlayers?"当前存档全部球员，包含本队、租借中和已占用者；是否可交易须另行核对。":"当前存档中非我方且未被租借或交易占用的可交易球员；总数为筛选后的数量，展示仅限当前页。");
  }else if("squad_analysis".equals(kind)){
   noFilters(args);if(args.has("playerIds"))throw invalid("阵容分析固定读取当前球队，不接受更换球队或筛选");
   r.query.put("clubId",run.clubId);r.query.put("pageSize","100");r.query.put("sortBy","name");metrics=AgentScoutingMetrics.squad(r,args);JsonNode result=response(scenarios.scoutingMarket(r,actor,run.clubId,metrics.projection,false));
   report.set("players",result.path("data"));report.set("meta",result.path("meta"));report.set("summary",summary(result.path("data"),result.path("meta").path("total").asInt()));
   report.set("finance",response(transfers.handle(request(run,"finance"),actor)).path("data"));report.set("lineup",response(roster.handle(request(run,"context"),actor)).path("data"));
   report.put("scope","当前球队名单，最多读取100人；阵型用于核对位置覆盖，能力差异仅在本队同位置已知数据间比较。兼任位置不代表能同时占用多个名额。");
  }else if("comparison".equals(kind)){
   noFilters(args);List<String> ids=playerIds(args);metrics=AgentScoutingMetrics.select(r,args);
   // Validate every identifier before reading any comparison rows.
   for(String id:ids)access.player(s,id);ArrayNode players=report.putArray("players");
   for(String id:ids){ApiRequest one=request(run,"market");one.query.put("q",id);JsonNode rows=response(metrics.baseOnly()?scenarios.handle(one,actor):scenarios.scoutingMarket(one,actor,run.clubId,metrics.projection,false)).path("data");JsonNode found=null;for(JsonNode row:rows)if(id.equals(row.path("id").asText()))found=row;if(found==null)throw new DomainException("NOT_FOUND","当前存档中找不到对比球员");players.add(found);}
   report.set("meta",Json.MAPPER.valueToTree(Json.map("total",ids.size(),"page",1,"pageSize",ids.size(),"sortBy","requestedOrder","sortDirection","asc","attributeSnapshotId",s.gameSnapshotId,"attributeDictionary",cloud.football.ingestion.game.GameFieldDictionary.VERSION)));report.put("scope","仅比较用户或本对话选定的球员，顺序与playerIds一致；不代表全市场排名。");
  }else throw invalid("未知球探报告");
  derived(report);report.set("missingCounts",missing(report.path("players")));AgentScoutingMetrics.describe(report,metrics);if("squad_analysis".equals(kind))report.set("squadAssessment",AgentSquadAssessment.assess(report));report.set("verifiedExplanation",AgentScoutingFacts.explain(report));return report;
 }
 static ObjectNode missing(JsonNode rows){ObjectNode result=Json.MAPPER.createObjectNode();for(String field:new String[]{"position","age","annualSalary","overallrating","potential"}){int count=0;for(JsonNode p:rows){JsonNode v=("overallrating".equals(field)||"potential".equals(field))?p.path("gameAttributes").path(field):p.path(field);if(v.isNull()||v.isMissingNode()||v.isTextual()&&v.asText().trim().isEmpty())count++;}result.put(field,count);}return result;}
 static ObjectNode summary(JsonNode rows,int total){
  ObjectNode result=Json.MAPPER.createObjectNode();result.put("totalPlayers",total).put("observedPlayers",rows.size()).put("complete",rows.size()==total);result.set("missingCounts",missing(rows));
  BigDecimal sum=BigDecimal.ZERO;int known=0;ObjectNode positions=result.putObject("knownPositions"),contracts=result.putObject("contractCounts");
  for(JsonNode p:rows){String status=p.path("contractStatus").asText("UNKNOWN");contracts.put(status,contracts.path(status).asInt()+1);JsonNode rating=p.path("gameAttributes").path("overallrating");if(rating.isNumber()){sum=sum.add(rating.decimalValue());known++;}if(p.hasNonNull("position"))for(String position:p.path("position").asText().split("[,/;|]")){position=position.trim();if(!position.isEmpty())positions.put(position,positions.path(position).asInt()+1);}}
  result.put("knownOverallCount",known);if(known==0)result.putNull("meanKnownOverall");else result.put("meanKnownOverall",sum.divide(BigDecimal.valueOf(known),2,RoundingMode.HALF_UP));
  result.put("positionNote","仅统计项目已有位置，多位置球员可能计入多组；未知位置不按姓名、阵型或模型记忆推断。");return result;
 }
}
