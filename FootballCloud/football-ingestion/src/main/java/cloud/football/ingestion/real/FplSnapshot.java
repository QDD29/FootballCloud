// 用途：校验 FPL 球队、球员、赛程和逐场记录。
package cloud.football.ingestion.real;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.time.*;
import java.util.*;

/** FPL fields retain their source names and meaning. Codes, not season-local element IDs, identify subjects. */
public final class FplSnapshot {
 public static final ObjectMapper JSON=new ObjectMapper();
 private FplSnapshot(){}
 public static ObjectNode assemble(JsonNode bootstrap,JsonNode fixtures,Map<Integer,JsonNode> histories){
  require(bootstrap.path("teams").isArray()&&bootstrap.path("elements").isArray()&&fixtures.isArray(),"来源结构变化");
  require(bootstrap.path("teams").size()==20&&bootstrap.path("elements").size()>0&&fixtures.size()>0,"来源数据不完整");
  String first=bootstrap.path("events").path(0).path("deadline_time").asText();
  require(first.length()>=10,"缺少赛季时间");int year=LocalDate.parse(first.substring(0,10)).getYear();
  ObjectNode out=JSON.createObjectNode();out.put("season",year+"-"+String.format("%02d",(year+1)%100));
  out.set("teams",bootstrap.path("teams").deepCopy());out.set("players",bootstrap.path("elements").deepCopy());out.set("matches",fixtures.deepCopy());
  ObjectNode all=out.putObject("histories");for(JsonNode player:bootstrap.path("elements")){
   int id=player.path("id").asInt();JsonNode h=histories.get(id);require(h!=null&&h.path("history").isArray(),"缺少球员逐场数据："+id);all.set(String.valueOf(id),h.path("history").deepCopy());
  }
  validate(out);return out;
 }
 public static void validate(JsonNode data){
  require(data.path("season").asText().matches("20\\d{2}-\\d{2}"),"赛季无效");
  Set<Integer> teams=new HashSet<Integer>(),codes=new HashSet<Integer>(),players=new HashSet<Integer>();
  for(JsonNode t:data.path("teams")){require(t.path("id").asInt()>0&&t.path("code").asInt()>0&&teams.add(t.path("id").asInt())&&codes.add(t.path("code").asInt()),"球队编号重复或缺失");}
  Map<Integer,JsonNode> fixtures=new HashMap<Integer,JsonNode>();Set<Integer> matchCodes=new HashSet<Integer>();
  for(JsonNode f:data.path("matches")){
   int h=f.path("team_h").asInt(),a=f.path("team_a").asInt();require(teams.contains(h)&&teams.contains(a)&&h!=a,"比赛球队引用无效");
   require(f.path("id").asInt()>0&&f.path("code").asInt()>0&&fixtures.put(f.path("id").asInt(),f)==null&&matchCodes.add(f.path("code").asInt()),"比赛编号重复或缺失");
   if(f.path("finished").asBoolean())require(nonnegative(f.get("team_h_score"))&&nonnegative(f.get("team_a_score")),"完赛比分缺失");
   if(f.hasNonNull("kickoff_time"))Instant.parse(f.get("kickoff_time").asText());
  }
  Set<Integer> elements=new HashSet<Integer>();
  for(JsonNode p:data.path("players")){
   int id=p.path("id").asInt();require(id>0&&elements.add(id)&&p.path("code").asInt()>0&&players.add(p.path("code").asInt())&&teams.contains(p.path("team").asInt()),"球员编号或球队无效");
   require(!p.path("web_name").asText().trim().isEmpty(),"球员姓名为空");Set<Integer> seen=new HashSet<Integer>();
   JsonNode history=data.path("histories").get(String.valueOf(id));require(history!=null&&history.isArray(),"缺少逐场记录");
   for(JsonNode row:history){JsonNode f=fixtures.get(row.path("fixture").asInt());require(f!=null&&seen.add(row.path("fixture").asInt()),"逐场比赛引用无效或重复");
    int opponent=row.path("opponent_team").asInt();require(opponent==f.path(row.path("was_home").asBoolean()?"team_a":"team_h").asInt(),"逐场对手不一致");
    for(String field:new String[]{"minutes","goals_scored","assists","own_goals","yellow_cards","red_cards","saves","clean_sheets","starts"})if(row.hasNonNull(field))require(nonnegative(row.get(field)),"逐场统计无效："+field);
   }
  }
  require(teams.size()==20&&!fixtures.isEmpty()&&!players.isEmpty(),"数据集不完整");
 }
 private static boolean nonnegative(JsonNode n){return n!=null&&n.isIntegralNumber()&&n.canConvertToInt()&&n.intValue()>=0;}
 private static void require(boolean condition,String message){if(!condition)throw new IllegalArgumentException(message);}
}
