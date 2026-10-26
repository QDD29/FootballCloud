package cloud.football.service.agent;

import cloud.football.contracts.ApiRequest;
import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.*;
import java.util.*;

/** Approved FC projections and typed ranges. Display selection never becomes a numeric filter. */
public final class AgentScoutingMetrics {
 private AgentScoutingMetrics(){}
 static final List<String> BASE=Arrays.asList("overallrating","potential");
 static final List<String> SQUAD=Arrays.asList("acceleration","sprintspeed","shortpassing","longpassing","vision","defensiveawareness","interceptions","standingtackle","stamina","finishing","gkreflexes","gkpositioning");
 static DomainException invalid(String text){return new DomainException("INVALID_INPUT",text);}
 static String label(String code){GameFieldDictionary.Definition d=GameFieldDictionary.approved().get(code);if(d==null)throw invalid("未审批的FC指标："+code);return "overallrating".equals(code)?"FC总评":"potential".equals(code)?"FC潜力":"Goalkeeping".equals(d.group)?"门将"+d.label:d.label;}
 static String group(String code){return GameFieldDictionary.approved().get(code).group;}
 static List<String> codes(JsonNode node){
  if(!node.isArray()||node.size()>GameFieldDictionary.approved().size())throw invalid("metrics须为项目已审批FC指标数组");List<String> out=new ArrayList<String>();
  for(JsonNode value:node){if(!value.isTextual())throw invalid("FC指标代码须为文本");String code=value.asText();ApprovedAttributeRange.requireApproved(code);if(out.contains(code))throw invalid("FC指标不能重复");out.add(code);}return out;
 }
 static void typedRanges(ApiRequest request,JsonNode args){
  if(!args.has("attributeRanges"))return;
  if(request.query.containsKey("ranges")||request.query.containsKey("attributeCode")||request.query.containsKey("minValue")||request.query.containsKey("maxValue"))throw invalid("attributeRanges不能与旧格式能力筛选混用");
  JsonNode ranges=args.get("attributeRanges");if(!ranges.isArray())throw invalid("attributeRanges须为数组");Set<String> seen=new HashSet<String>();
  for(JsonNode r:ranges){if(!r.isObject())throw invalid("能力范围须为对象");Iterator<String> fields=r.fieldNames();while(fields.hasNext())if(!Arrays.asList("code","min","max").contains(fields.next()))throw invalid("能力范围包含未开放字段");if(!r.hasNonNull("min")&&!r.hasNonNull("max"))throw invalid("筛选范围须给出至少一个边界；仅展示指标请使用metrics");String code=r.path("code").asText();if(!seen.add(code))throw invalid("能力范围代码不能重复");}
  ApprovedAttributeRange.parse(ranges.toString(),99,false);if(ranges.size()>0)request.query.put("ranges",ranges.toString());
 }
 static final class Selection {
  final LinkedHashSet<String> projection=new LinkedHashSet<String>(BASE),focus=new LinkedHashSet<String>();
  boolean baseOnly(){return projection.size()==2;}
 }
 static Selection select(ApiRequest r,JsonNode args){
  Selection selected=new Selection();if(args.has("metrics"))selected.focus.addAll(codes(args.get("metrics")));
  String code=r.parameter("attributeCode");if(code!=null){ApprovedAttributeRange.requireApproved(code);selected.focus.add(code);}
  String ranges=r.parameter("ranges");if(ranges!=null)for(ApprovedAttributeRange range:ApprovedAttributeRange.parse(ranges,99,false))selected.focus.add(range.code);
  String sort=r.parameter("sortBy");if(GameFieldDictionary.approved().containsKey(sort))selected.focus.add(sort);
  boolean onlyBase=BASE.containsAll(selected.focus);if(selected.focus.isEmpty()||!args.has("metrics")&&onlyBase){selected.focus.clear();selected.focus.addAll(BASE);}
  selected.projection.addAll(selected.focus);return selected;
 }
 static Selection squad(ApiRequest r,JsonNode args){Selection selected=select(r,args);if(!args.has("metrics")||args.path("metrics").size()==0){selected.focus.clear();selected.focus.addAll(SQUAD);}selected.projection.addAll(SQUAD);selected.projection.addAll(selected.focus);return selected;}
 static void describe(ObjectNode report,Selection selection){
  report.set("metricCodes",Json.MAPPER.valueToTree(selection.projection));report.set("focusMetricCodes",Json.MAPPER.valueToTree(selection.focus));ArrayNode defs=report.putArray("metricDefinitions");ObjectNode missing=report.putObject("metricMissingCounts");
  ObjectNode statistics=report.putObject("metricStatistics");
  for(String code:selection.projection){defs.addObject().put("code",code).put("label",label(code)).put("group",group(code)).put("focused",selection.focus.contains(code)).put("min",0).put("max",99);int count=0,known=0;BigDecimal sum=BigDecimal.ZERO,min=null,max=null;for(JsonNode player:report.path("players")){JsonNode n=player.path("gameAttributes").path(code);if(!n.isNumber()){count++;continue;}BigDecimal value=n.decimalValue();known++;sum=sum.add(value);min=min==null?value:min.min(value);max=max==null?value:max.max(value);}missing.put(code,count);ObjectNode stats=statistics.putObject(code);stats.put("knownCount",known).put("missingCount",count);if(known==0){stats.putNull("min").putNull("max").putNull("mean");}else stats.put("min",min).put("max",max).put("mean",sum.divide(BigDecimal.valueOf(known),2,RoundingMode.HALF_UP));}
  boolean hasSnapshot=report.path("meta").hasNonNull("attributeSnapshotId");report.put("metricDictionary",GameFieldDictionary.VERSION).put("metricDataAvailable",hasSnapshot).put("metricNote",(hasSnapshot?"FC细项来自当前存档固定的项目快照；":"当前读取结果没有FC快照标识，不能假定已知FC数值；")+"选择展示指标不筛除未知值，明确设置范围时未知值不匹配；不合成速度、传球或防守总分。");
 }
 public static ObjectNode catalog(){ObjectNode out=Json.MAPPER.createObjectNode();out.put("dictionaryVersion",GameFieldDictionary.VERSION).put("min",0).put("max",99).put("notice","只有以下已审批数值字段可筛选或比较；没有速度、传球、防守的合成总分。门将能力字段不表示球员位置。");ArrayNode items=out.putArray("items");for(String code:GameFieldDictionary.approved().keySet())items.addObject().put("code",code).put("label",label(code)).put("group",group(code));return out;}
 public static String clarify(String metricGroup){
  List<String> codes=new ArrayList<String>();if("SPEED".equals(metricGroup))codes.addAll(Arrays.asList("acceleration","sprintspeed"));else for(GameFieldDictionary.Definition d:GameFieldDictionary.approved().values())if(metricGroup.equals(d.group))codes.add(d.code);
  if(codes.isEmpty())throw invalid("请选择项目支持的能力分组");List<String> labels=new ArrayList<String>();for(String code:codes)labels.add(label(code));return "你希望重点看"+String.join("、",labels)+"中的哪几项？可以选择多项，也可以给出各自门槛；项目没有该分组的合成总分。";
 }
}
