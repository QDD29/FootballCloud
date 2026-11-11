package cloud.football.service.agent;

import cloud.football.contracts.Actor;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.*;
import cloud.football.persistence.simulation.*;
import cloud.football.persistence.game.*;
import cloud.football.persistence.provenance.*;
import cloud.football.ingestion.real.RealIds;
import cloud.football.service.analytics.*;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.simulation.SimulationAccess;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import javax.ejb.*;
import java.math.*;
import java.util.*;

/** Published REAL season facts; never joins people by name, nor uses real statistics as FC ratings. */
@Stateless public class AgentRealStatistics {
 @EJB private SimulationAccess access;
 @EJB private PublicationRepository publications;
 @EJB private PublicationServiceBean publicationService;
 @EJB private AnalyticsServiceBean analytics;
 @EJB private GameRepository game;
 @EJB private cloud.football.persistence.catalog.CatalogRepository catalog;
 static boolean requested(String text){return text!=null&&java.util.regex.Pattern.compile("现实|赛季|FPL|PL口径|助攻|进球|出场分钟").matcher(text).find();}
 static DomainException invalid(String message){return new DomainException("AGENT_TOOL_ARGUMENTS",message);}
 static String explicitSeason(String text){if(text==null)return null;java.util.regex.Matcher m=java.util.regex.Pattern.compile("(20[0-9]{2})[/-](?:20)?([0-9]{2})").matcher(text);Set<String> found=new HashSet<>();while(m.find())found.add("REAL:PL:SEASON:"+m.group(1)+"-"+m.group(2));return found.size()==1?found.iterator().next():null;}
 public JsonNode read(AgentRun run,Actor actor,JsonNode args){return read(run,actor,args,null);}
 public JsonNode read(AgentRun run,Actor actor,JsonNode args,String latestText){return read(run,actor,args,latestText,Collections.emptyList());}
 public JsonNode read(AgentRun run,Actor actor,JsonNode args,String latestText,List<AgentStep> steps){
  AgentSafety.fields(args,"mode","seasonId","metrics","valueMode","query","realPlayerIds","simulationPlayerIds");
  Scenario s=access.scenario(run.scenarioId,actor,false);access.manager(s,run.clubId,actor);
  String mode=Requests.text(args,"mode");if(!Arrays.asList("METRICS","QUERY","COMPARE").contains(mode))throw invalid("现实统计模式须为METRICS/QUERY/COMPARE");
  ObjectNode out=Json.MAPPER.createObjectNode();out.put("kind","PROJECT_ANSWER").put("topic","REAL_STATISTICS").put("mode",mode).put("domain","REAL").put("saveId",run.lineupId).put("scenarioId",run.scenarioId).put("latestUserSequence",run.lastUserSequence);
  String publication=publication(s,publications.releases());publicationService.checkPublished(publication,"REAL");publicationService.checkPublished(s.catalogPublicationId,"REAL","CATALOG");out.put("realPublicationId",publication).put("catalogPublicationId",s.catalogPublicationId);
  List<String> available=new ArrayList<>();for(cloud.football.persistence.catalog.CatalogEntry entry:catalog.entries(s.catalogPublicationId,"SEASON",null,null,0,100))available.add(entry.publicId);ArrayNode availableNode=out.putArray("availableSeasons");for(String id:available)availableNode.add(id);String seasonLabels=String.join("、",available).replace("REAL:PL:SEASON:","").replace('-','/');out.put("seasonLabel",seasonLabels);
  if("METRICS".equals(mode)){if(args.size()!=1)throw invalid("METRICS仅接受mode");ArrayNode metrics=out.putArray("metrics");for(AnalyticsMetric m:AnalyticsMetric.metrics("REAL"))metrics.add(Json.MAPPER.valueToTree(m.view()));out.put("note","现实资料的可用赛季以当前固定发布为准，不随电脑系统时间生成资料。进球goals为FPL_R2，plGoals为PL_R4；助攻分plGoalAssists/FPL fplAssists，不能混用。FWD只代表前锋，无法精确判断FC中锋。SIMULATION到REAL仅使用CONFIRMED身份映射。");return out;}
  String explicit=explicitSeason(latestText),season=explicit==null?args.path("seasonId").asText(""):explicit;if(!available.contains(season)){out.put("text","当前现实资料仅提供 "+seasonLabels+" 赛季，不能当作当前存档模拟赛季。请指定已收录的赛季。");out.put("unavailableSeason",season);return out;}
  List<String> codes=metrics(args);boolean per90="per90".equals(args.path("valueMode").asText("total"));if(!Arrays.asList("total","per90").contains(args.path("valueMode").asText("total")))throw invalid("valueMode须为total/per90");
  List<String> ids=ids(args,"realPlayerIds",6),simulationIds=ids(args,"simulationPlayerIds",6);if(!ids.isEmpty()&&!simulationIds.isEmpty())throw invalid("realPlayerIds和simulationPlayerIds不能混用");
  boolean local=localReference(latestText);JsonNode previous=previousIdentity(run,steps);if(!independent(latestText)&&previous!=null&&java.util.regex.Pattern.compile("他|他们|这两|这几|这名|这些|前两|第[一二三]|刚才").matcher(latestText==null?"":latestText).find())local=true;
  if(local&&simulationIds.isEmpty()){
   String scoped=uniqueScopedReference(run,steps);if(scoped==null&&previous!=null&&previous.path("simulationPlayerReferences").size()==1)scoped=previous.path("simulationPlayerReferences").get(0).path("id").asText(null);
   if(scoped==null)throw invalid("用户问的是当前存档球员与现实资料的关联。先trade_read(candidates/market,query.scope=ALL_PLAYERS)取得该存档的确切球员ID，再用simulationPlayerIds；不能改用realPlayerIds或query.q的同名现实查询替代。单人用QUERY，比较多人用COMPARE。");
   ids.clear();simulationIds.add(scoped);
  }
  out.put("identityMode",simulationIds.isEmpty()?"INDEPENDENT_REAL":"SIMULATION_CONFIRMED_ONLY");ArrayNode simulationReferences=out.putArray("simulationPlayerReferences");
  if(!simulationIds.isEmpty()){for(String id:simulationIds){SimulationPlayer p=access.player(s,id);simulationReferences.addObject().put("id",id).put("name",p.displayName);if("REAL".equals(p.originType)){ids.add(p.subjectRef);continue;}Set<String> matches=new HashSet<>();for(PlayerIdentityMatch m:game.confirmedForVersion(s.identityMappingVersion))if(p.subjectRef.equals(m.gamePlayerId))matches.add(m.realPlayerId);if(matches.size()!=1){out.put("text",p.displayName+" 尚无唯一已确认的现实身份映射，不能把同名现实球员的赛季统计挂到此人。可以独立查询现实资料，结果不用于自动选定交易对象。");out.put("identityUnresolved",true);return out;}ids.add(matches.iterator().next());}}
  if("COMPARE".equals(mode)&&ids.size()<2)throw invalid("COMPARE需要2至6名明确的REAL球员或可确认身份的当前存档球员");for(String id:ids)if(!id.matches("REAL:PL:PLAYER:[0-9]+"))throw invalid("现实统计只接受REAL:PL:PLAYER命名空间，不能把FC或模拟ID当现实ID");
  JsonNode data=Json.MAPPER.valueToTree(analytics.realFacts(publication,s.catalogPublicationId,season,codes,per90));ObjectNode query=args.path("query").isObject()?args.path("query").deepCopy():Json.MAPPER.createObjectNode();if(args.has("query")&&!args.path("query").isObject())throw invalid("query须为对象");
  if("COMPARE".equals(mode)&&query.size()!=0)throw invalid("比较保留指定所有球员和未知字段，不使用查询过滤条件");
  ObjectNode projected=project(data,query,ids,mode);out.setAll(projected);out.set("metrics",data.path("metrics"));out.put("seasonId",season).put("valueMode",per90?"per90":"total");out.set("query",query);out.put("text",render(out));return out;
 }
 static boolean independent(String text){return text!=null&&java.util.regex.Pattern.compile("独立查询|独立查|另查现实|只查现实库|与存档无关|不关联|不用关联|不需要映射").matcher(text).find();}
 static boolean localReference(String text){return text!=null&&!independent(text)&&java.util.regex.Pattern.compile("当前存档|这个存档|我的球队|本队|我队|模拟球员|模拟存档").matcher(text).find();}
 static JsonNode previousIdentity(AgentRun run,List<AgentStep> steps){
  for(int i=steps.size()-1;i>=0;i--){AgentStep step=steps.get(i);if(step.sequenceNumber>=run.lastUserSequence||!"SUCCEEDED".equals(step.status))continue;JsonNode result=AgentModelGateway.parse(step.resultJson);
   if("query_real_statistics".equals(step.toolName)&&result.has("identityMode"))return "SIMULATION_CONFIRMED_ONLY".equals(result.path("identityMode").asText())?result:null;
   boolean scoped=Objects.equals(run.scenarioId,result.path("scenarioId").asText())&&Objects.equals(run.lineupId,result.path("saveId").asText());
   boolean project="answer_question".equals(step.toolName)&&Arrays.asList("PLAYERS","COMPARE").contains(result.path("topic").asText())||"search_contracts".equals(step.toolName)||"trade_read".equals(step.toolName)&&Arrays.asList("candidates","comparison","squad_analysis").contains(result.path("reportType").asText());
   if(scoped&&project&&result.path("players").size()>0){ObjectNode reference=Json.MAPPER.createObjectNode();ArrayNode refs=reference.putArray("simulationPlayerReferences");for(JsonNode player:result.path("players"))refs.addObject().put("id",player.path("id").asText()).put("name",player.path("name").asText());return reference;}
  }return null;
 }
 static String uniqueScopedReference(AgentRun run,List<AgentStep> steps){for(int i=steps.size()-1;i>=0;i--){AgentStep step=steps.get(i);if(step.sequenceNumber<=run.lastUserSequence)break;if(!"SUCCEEDED".equals(step.status)||!"trade_read".equals(step.toolName))continue;JsonNode report=AgentModelGateway.parse(step.resultJson);if(!Objects.equals(run.scenarioId,report.path("scenarioId").asText())||!Objects.equals(run.lineupId,report.path("saveId").asText())||report.path("latestUserSequence").asLong()!=run.lastUserSequence)continue;if("candidates".equals(report.path("reportType").asText())&&report.path("meta").path("total").asInt()==1&&report.path("players").size()==1)return report.path("players").get(0).path("id").asText(null);return null;}return null;}
 static String publication(Scenario s,List<ReleaseManifest> releases){Set<String> found=new HashSet<>();for(ReleaseManifest r:releases)if(Objects.equals(s.catalogPublicationId,r.catalogPublicationId)&&Objects.equals(s.gameSnapshotId,r.gameSnapshotId)&&Objects.equals(s.identityMappingVersion,r.identityMappingVersion)&&r.realPublicationId!=null)found.add(r.realPublicationId);if(found.size()!=1)throw invalid("当前存档的固定版本未绑定唯一现实发布包，不能静默改用最新活动版本");return found.iterator().next();}
 static List<String> metrics(JsonNode args){List<String> codes=ids(args,"metrics",8);if(codes.isEmpty())throw invalid("请选择1至8个现实指标，可先METRICS读取字典");for(String code:codes)AnalyticsMetric.require("REAL",code);return codes;}
 static List<String> ids(JsonNode args,String field,int max){List<String> list=new ArrayList<>();if(!args.has(field))return list;JsonNode a=args.path(field);if(!a.isArray()||a.size()<1||a.size()>max)throw invalid(field+"数量无效");for(JsonNode n:a){if(!n.isTextual()||n.asText().isEmpty()||n.asText().length()>120||list.contains(n.asText()))throw invalid(field+"须为不重复文本数组");list.add(n.asText());}return list;}
 static ObjectNode project(JsonNode data,JsonNode q,List<String> ids,String mode){
  AgentSafety.fields(q,"q","position","teamId","sortBy","sortDirection","page","pageSize","minMinutes","minMinutesSource","ranges");Set<String> codes=new HashSet<>();Map<String,String> sources=new HashMap<>();for(JsonNode metric:data.path("metrics")){codes.add(metric.path("code").asText());sources.put(metric.path("code").asText(),metric.path("source").asText());}
  String sort=q.path("sortBy").asText(data.path("metrics").get(0).path("code").asText()),direction=q.path("sortDirection").asText("desc");if(!codes.contains(sort)||!Arrays.asList("asc","desc").contains(direction))throw invalid("排序字段须为本次选择的现实指标");
  String position=q.path("position").asText("");if(!position.isEmpty()&&!Arrays.asList("GKP","DEF","MID","FWD","UNKNOWN").contains(position))throw invalid("现实位置仅支持GKP/DEF/MID/FWD，不能用ST冒充精细位置");String team=q.path("teamId").asText("");if(!team.isEmpty()&&!team.startsWith("REAL:PL:TEAM:"))throw invalid("球队须为REAL:PL:TEAM命名空间");
  int page=integer(q,"page",1,1,10000),size=integer(q,"pageSize",6,1,100),minMinutes=integer(q,"minMinutes",0,0,20000);String minutesSource=q.path("minMinutesSource").asText("EACH_METRIC_SOURCE");if(!Arrays.asList("FPL","PL","EACH_METRIC_SOURCE").contains(minutesSource))throw invalid("分钟阈值来源须为FPL、PL或EACH_METRIC_SOURCE");JsonNode ranges=q.path("ranges");if(!ranges.isMissingNode()&&!ranges.isArray()||ranges.size()>8)throw invalid("ranges须为最多8项数组");for(JsonNode range:ranges){AgentSafety.fields(range,"code","min","max");if(!codes.contains(range.path("code").asText())||!range.has("min")&&!range.has("max"))throw invalid("统计范围须指定所选指标及数值边界");BigDecimal min=decimal(range,"min"),max=decimal(range,"max");if(min!=null&&max!=null&&min.compareTo(max)>0)throw invalid("范围下限高于上限");}
  List<JsonNode> selected=new ArrayList<>();Set<String> found=new HashSet<>();String term=cloud.football.persistence.catalog.PlayerSearchAliases.normalize(q.path("q").asText(""));
  for(JsonNode p:data.path("players")){if(!ids.isEmpty()&&!ids.contains(p.path("id").asText()))continue;found.add(p.path("id").asText());if(!position.isEmpty()&&!position.equals(p.path("position").asText()))continue;if(!term.isEmpty()&&!cloud.football.persistence.catalog.PlayerSearchAliases.normalize(p.path("name").asText()).contains(term)&&!cloud.football.persistence.catalog.PlayerSearchAliases.matches(p.path("id").asText(),q.path("q").asText())&&!p.path("id").asText().equals(q.path("q").asText()))continue;
   if(!team.isEmpty()){boolean member=false;for(JsonNode t:p.path("teamIds"))member|=team.equals(t.asText());if(!member)continue;}
   boolean accept=true;if(minMinutes>0)for(String code:codes){JsonNode minutes=p.path("sourceMinutes").path("PL".equals(minutesSource)||"EACH_METRIC_SOURCE".equals(minutesSource)&&"PL_R4".equals(sources.get(code))?"plMinutes":"minutes");if(!minutes.isNumber()||minutes.decimalValue().compareTo(BigDecimal.valueOf(minMinutes))<0)accept=false;}
   for(JsonNode range:ranges){JsonNode v=p.path("values").path(range.path("code").asText());BigDecimal min=decimal(range,"min"),max=decimal(range,"max");if(!v.isNumber()||min!=null&&v.decimalValue().compareTo(min)<0||max!=null&&v.decimalValue().compareTo(max)>0)accept=false;}if(accept)selected.add(p);
  }
  if(!found.containsAll(ids))throw invalid("指定现实球员不在该固定发布包中");
  if("COMPARE".equals(mode))selected.sort(Comparator.comparingInt(p->ids.indexOf(p.path("id").asText())));else selected.sort((a,b)->{JsonNode av=a.path("values").path(sort),bv=b.path("values").path(sort);if(!av.isNumber()||!bv.isNumber())return !av.isNumber()?(!bv.isNumber()?a.path("id").asText().compareTo(b.path("id").asText()):1):-1;int c=av.decimalValue().compareTo(bv.decimalValue());return c==0?a.path("id").asText().compareTo(b.path("id").asText()):"desc".equals(direction)?-c:c;});
  ObjectNode out=Json.MAPPER.createObjectNode();out.put("total",selected.size()).put("page",page).put("pageSize",size).put("tradeSelectionAvailable",false);ArrayNode rows=out.putArray("players");long start="COMPARE".equals(mode)?0:((long)page-1)*size;long end="COMPARE".equals(mode)?selected.size():Math.min(selected.size(),start+size);for(long i=start;i<end;i++)rows.add(selected.get((int)i));return out;
 }
 static int integer(JsonNode q,String key,int fallback,int min,int max){if(!q.has(key))return fallback;JsonNode v=q.get(key);if(!v.isIntegralNumber()||!v.canConvertToInt()||v.intValue()<min||v.intValue()>max)throw invalid(key+"须为范围内整数");return v.intValue();}
 static BigDecimal decimal(JsonNode q,String key){if(!q.has(key))return null;if(!q.get(key).isNumber()||q.get(key).decimalValue().signum()<0)throw invalid(key+"须为非负数值，未知不补0");return q.get(key).decimalValue();}
 static String sourceLabel(String source){return "FPL_R2".equals(source)?"FPL":"PL_R4".equals(source)?"PL":source;}
 static String render(JsonNode out){List<String> lines=new ArrayList<>();lines.add("现实 2025/26 赛季资料（"+("per90".equals(out.path("valueMode").asText())?"每90分钟，同来源分钟分母":"赛季累计")+"），符合条件 "+out.path("total").asInt()+" 人；本页 "+out.path("players").size()+" 人。");for(JsonNode p:out.path("players")){List<String> fields=new ArrayList<>();for(JsonNode m:out.path("metrics")){String code=m.path("code").asText();JsonNode v=p.path("values").path(code);String quality=p.path("coverage").path(code).path("quality").asText();fields.add(m.path("label").asText()+"["+sourceLabel(m.path("source").asText())+"] "+(v.isNumber()?AgentScoutingFacts.number(v.decimalValue()):"暂无资料")+("PARTIAL".equals(quality)?"（部分记录）":""));}lines.add(p.path("name").asText()+"："+String.join("；",fields)+"。");}
  if("COMPARE".equals(out.path("mode").asText())&&out.path("players").size()>1){JsonNode a=out.path("players").get(0);for(int i=1;i<out.path("players").size();i++){JsonNode b=out.path("players").get(i);for(JsonNode m:out.path("metrics")){String code=m.path("code").asText();JsonNode av=a.path("values").path(code),bv=b.path("values").path(code);if(av.isNumber()&&bv.isNumber()){BigDecimal diff=av.decimalValue().subtract(bv.decimalValue());lines.add(m.path("label").asText()+"["+sourceLabel(m.path("source").asText())+"]："+(diff.signum()==0?"两人相同":(diff.signum()>0?a:b).path("name").asText()+"多 "+AgentScoutingFacts.number(diff.abs()))+"。");}}}}
  if("FWD".equals(out.path("query").path("position").asText()))lines.add("现实位置仅区分前锋，不能据此细分中锋或边锋。");return String.join("\n",lines);
 }
}
