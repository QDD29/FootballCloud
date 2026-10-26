package cloud.football.service.agent;

import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.*;
import java.util.*;

/** Deterministic squad advice. Every comparison carries its scope and player/metric evidence. */
final class AgentSquadAssessment {
 private AgentSquadAssessment(){}
 static final Map<String,String> LABELS=new LinkedHashMap<String,String>();
 static {
  String[] codes={"GK","RB","CB","LB","CDM","CM","RM","LM","CAM","RW","LW","ST"};
  String[] labels={"门将","右后卫","中后卫","左后卫","后腰","中前卫","右前卫","左前卫","前腰","右边锋","左边锋","中锋"};
  for(int i=0;i<codes.length;i++)LABELS.put(codes[i],labels[i]);
 }
 static String normalized(String code){
  if(Arrays.asList("RCB","LCB").contains(code))return "CB";
  if(Arrays.asList("DM","RDM","LDM").contains(code))return "CDM";
  if(Arrays.asList("RCM","LCM").contains(code))return "CM";
  if(Arrays.asList("AM","RAM","LAM").contains(code))return "CAM";
  if(Arrays.asList("RS","LS").contains(code))return "ST";
  return LABELS.containsKey(code)?code:null;
 }
 static Set<String> positions(JsonNode p){
  Set<String> out=new LinkedHashSet<String>();
  if(p.hasNonNull("position"))for(String raw:p.path("position").asText().split("[,/;|]")){String code=normalized(raw.trim());if(code!=null)out.add(code);}
  return out;
 }
 static Map<String,Integer> requirements(String formation){
  Map<String,Integer> out=new LinkedHashMap<String,Integer>();
  if(!Arrays.asList("4-2-3-1","4-1-4-1","4-1-3-2").contains(formation))return out;
  out.put("GK",1);out.put("RB",1);out.put("CB",2);out.put("LB",1);out.put("CDM","4-2-3-1".equals(formation)?2:1);out.put("RM",1);out.put("LM",1);
  if("4-2-3-1".equals(formation))out.put("CAM",1);else out.put("CM","4-1-4-1".equals(formation)?2:1);
  out.put("ST","4-1-3-2".equals(formation)?2:1);return out;
 }
 // Maximum bipartite matching: a multi-position player can cover only one slot at a time.
 static boolean assign(int slot,List<String> slots,List<Set<String>> players,int[] assigned,boolean[] seen){
  for(int p=0;p<players.size();p++)if(!seen[p]&&players.get(p).contains(slots.get(slot))){seen[p]=true;if(assigned[p]<0||assign(assigned[p],slots,players,assigned,seen)){assigned[p]=slot;return true;}}
  return false;
 }
 static String number(BigDecimal n){return AgentScoutingFacts.number(n);}
 static String names(JsonNode rows,JsonNode ids){List<String> names=new ArrayList<String>();for(JsonNode id:ids)for(JsonNode p:rows)if(id.asText().equals(p.path("id").asText()))names.add(p.path("name").asText());return String.join("、",names);}
 static ObjectNode stats(List<JsonNode> players,String code){
  ObjectNode out=Json.MAPPER.createObjectNode();BigDecimal min=null,max=null,sum=BigDecimal.ZERO;int known=0;ArrayNode low=out.putArray("minPlayerIds"),high=out.putArray("maxPlayerIds");
  for(JsonNode p:players){BigDecimal v=AgentScoutingFacts.value(p,code);if(v==null)continue;known++;sum=sum.add(v);if(min==null||v.compareTo(min)<0){min=v;low.removeAll();}if(max==null||v.compareTo(max)>0){max=v;high.removeAll();}if(v.compareTo(min)==0)low.add(p.path("id").asText());if(v.compareTo(max)==0)high.add(p.path("id").asText());}
  out.put("knownCount",known).put("missingCount",players.size()-known);
  if(known==0)out.putNull("min").putNull("max").putNull("mean");else out.put("min",min).put("max",max).put("mean",sum.divide(BigDecimal.valueOf(known),2,RoundingMode.HALF_UP));return out;
 }
 static List<String> relevant(String position,JsonNode focus){
  List<String> out=new ArrayList<String>();for(JsonNode c:focus){String code=c.asText();boolean gk=code.startsWith("gk");if("GK".equals(position)?gk:!gk)out.add(code);}return out;
 }
 static boolean roleRelevant(String position,String code){
  if("longpassing".equals(code))return Arrays.asList("CB","CDM","CM").contains(position);
  if("shortpassing".equals(code))return Arrays.asList("RB","LB","CB","CDM","CM","CAM","RM","LM","RW","LW").contains(position);
  if("vision".equals(code))return Arrays.asList("CDM","CM","CAM","RM","LM","RW","LW").contains(position);
  if("crossing".equals(code))return Arrays.asList("RB","LB","RM","LM","RW","LW").contains(position);
  if("DEFENDING".equals(group(code)))return Arrays.asList("RB","CB","LB","CDM","CM").contains(position);
  if("finishing".equals(code))return Arrays.asList("ST","CAM","RW","LW").contains(position);
  return true;
 }
 static ObjectNode advice(ArrayNode rows,String type,String text){ObjectNode r=rows.addObject();return r.put("kind",type).put("text",text);}
 static String group(String code){if(Arrays.asList("acceleration","sprintspeed").contains(code))return "SPEED";if(Arrays.asList("shortpassing","longpassing","vision","crossing","curve","freekickaccuracy").contains(code))return "PASSING";if(Arrays.asList("defensiveawareness","interceptions","standingtackle","slidingtackle").contains(code))return "DEFENDING";return code.startsWith("gk")?"GOALKEEPING":"OTHER";}
 static ObjectNode assess(JsonNode report){
  ObjectNode out=Json.MAPPER.createObjectNode();out.put("version","SQUAD_ASSESSMENT_V1").put("reportId",report.path("reportId").asText()).put("latestUserSequence",report.path("latestUserSequence").asInt());
  JsonNode rows=report.path("players"),focus=report.path("focusMetricCodes");String formation=report.path("lineup").path("formation").asText("");Map<String,Integer> required=requirements(formation);
  List<Set<String>> playerPositions=new ArrayList<Set<String>>();int unknown=0,incomplete=0;for(JsonNode p:rows){Set<String> positions=positions(p);playerPositions.add(positions);if(positions.isEmpty())unknown++;if(positions.isEmpty()||p.has("positionComplete")&&!p.path("positionComplete").asBoolean())incomplete++;}
  boolean complete=report.path("summary").path("complete").asBoolean()&&incomplete==0;
  out.put("formation",formation).put("formationSupported",!required.isEmpty()).put("unknownPositionPlayers",unknown).put("incompletePositionPlayers",incomplete).put("coverageComplete",complete);
  out.put("basis","位置人数包含主位置和兼任位置；同时覆盖采用每人一个名额。能力仅比较本队同位置已知值，差距不是联赛排名或综合评分；建议不会自动改变筛选条件、预算或首发。");
  ArrayNode groups=out.putArray("positionGroups"),recommendations=out.putArray("recommendations");List<String> slots=new ArrayList<String>();for(Map.Entry<String,Integer> e:required.entrySet())for(int n=0;n<e.getValue();n++)slots.add(e.getKey());
  int[] assigned=new int[rows.size()];Arrays.fill(assigned,-1);int matched=0;for(int i=0;i<slots.size();i++)if(assign(i,slots,playerPositions,assigned,new boolean[rows.size()]))matched++;
  out.put("requiredSlots",slots.size()).put("coveredSlots",matched);
  if(!slots.isEmpty()){
   out.put("coverageText","按当前 "+formation+" 阵型，已知位置可同时覆盖 "+matched+"/"+slots.size()+" 个首发名额"+(complete?"。":"；位置资料或名单不完整，其余名额暂不能确认。"));
   if(matched<slots.size())advice(recommendations,"COVERAGE",(complete?"优先补足位置覆盖：":"优先核对位置覆盖：")+"当前阵型按已知位置只能同时安排 "+matched+" 人，尚有 "+(slots.size()-matched)+" 个名额"+(complete?"无法覆盖。":"待核实；不能直接认定无人可用。"));
  }else out.put("coverageText","尚未取得支持的当前阵型，先按已有位置比较能力，暂不判断首发位置缺口。");
  Map<String,ObjectNode> best=new LinkedHashMap<String,ObjectNode>();List<String> thin=new ArrayList<String>();
  for(String position:LABELS.keySet()){
   List<JsonNode> eligible=new ArrayList<JsonNode>();int primary=0;for(int i=0;i<rows.size();i++)if(playerPositions.get(i).contains(position)){JsonNode p=rows.get(i);eligible.add(p);if(position.equals(normalized(p.path("primaryPosition").asText())))primary++;}
   int need=required.containsKey(position)?required.get(position):0;
   if(eligible.isEmpty()&&need==0)continue;
   ObjectNode g=groups.addObject().put("position",position).put("label",LABELS.get(position)).put("eligibleCount",eligible.size()).put("primaryCount",primary).put("requiredCount",need);
   ArrayNode ids=g.putArray("playerIds");for(JsonNode p:eligible)ids.add(p.path("id").asText());
   if(need>0&&eligible.size()<need)advice(recommendations,"POSITION_GAP",LABELS.get(position)+"（"+position+"）：阵型需要 "+need+" 人，已知可踢 "+eligible.size()+" 人，建议"+(complete?"优先补充该位置。":"先核对未知位置球员，再决定补强。")).put("position",position).put("requiredCount",need).put("eligibleCount",eligible.size());
   else if(need>0&&eligible.size()==need){g.put("depthNote","已知可踢人数刚好满足首发需求，没有额外的已知位置替补。");thin.add(LABELS.get(position)+" "+eligible.size()+" 人／需 "+need+" 人");}
   ObjectNode metrics=g.putObject("metrics");
   for(String code:relevant(position,focus)){
    ObjectNode stat=stats(eligible,code);metrics.set(code,stat);if(stat.path("knownCount").asInt()<2)continue;
    BigDecimal gap=stat.path("max").decimalValue().subtract(stat.path("min").decimalValue());if(gap.signum()==0)continue;
    // Defense advice applies to defenders/holding midfielders; avoid recommending forwards for tackling.
    String category=group(code);if(!roleRelevant(position,code))continue;
    ObjectNode previous=best.get(category);if(previous!=null&&previous.path("difference").decimalValue().compareTo(gap)>=0)continue;
    ObjectNode rec=Json.MAPPER.createObjectNode();rec.put("kind",category).put("position",position).put("metric",code).put("difference",gap).put("eligibleCount",eligible.size());rec.set("evidence",stat);
    String label=AgentScoutingMetrics.label(code);
    rec.put("text",LABELS.get(position)+"的"+label+"差异："+names(rows,stat.path("minPlayerIds"))+" "+number(stat.path("min").decimalValue())+"，"+names(rows,stat.path("maxPlayerIds"))+" "+number(stat.path("max").decimalValue())+"，相差 "+number(gap)+"。若重点提升"+label+"，可优先比较后者；引援时关注 "+position+" 的"+label+"（本队该位置已知均值 "+number(stat.path("mean").decimalValue())+"）。");best.put(category,rec);
   }
  }
  if(!thin.isEmpty())advice(recommendations,"DEPTH","替补厚度优先关注："+String.join("、",thin)+"。已知可踢人数刚好满足首发，建议补充轮换选择"+(complete?"。":"；仍须核对未完整读取的位置资料。"));
  for(String category:Arrays.asList("SPEED","PASSING","DEFENDING","GOALKEEPING","OTHER"))if(best.containsKey(category))recommendations.add(best.get(category));
  // If positions are absent, retain useful numeric evidence without inventing positional suitability.
  if(unknown==rows.size()&&rows.size()>0){List<JsonNode> all=new ArrayList<JsonNode>();for(JsonNode p:rows)all.add(p);int shown=0;for(String code:relevant("UNKNOWN",focus)){ObjectNode stat=stats(all,code);if(stat.path("knownCount").asInt()==0)continue;ObjectNode rec=advice(recommendations,"UNASSIGNED_METRIC","位置待核实；本次名单中 "+names(rows,stat.path("maxPlayerIds"))+" 的"+AgentScoutingMetrics.label(code)+"为 "+number(stat.path("max").decimalValue())+"（已知最高），可先围绕这项能力比较，暂不判断位置适配。");rec.put("metric",code).set("evidence",stat);if(++shown==3)break;}}
  if(recommendations.size()==0)advice(recommendations,"LIMITED_EVIDENCE","当前已知资料未形成可比较的同位置能力差距；可指定关注指标或查看球员数据后再决定补强。");
  return out;
 }
}
