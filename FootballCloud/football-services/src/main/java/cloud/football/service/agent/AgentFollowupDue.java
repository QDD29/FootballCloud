package cloud.football.service.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.*;

/** Dates are agreed project dates compared with the save clock, never the machine clock. */
final class AgentFollowupDue {
 private AgentFollowupDue(){}
 static final List<String> FILTERS=Arrays.asList("ALL","DUE","UPCOMING","UNKNOWN","CLOSED","NOT_APPLICABLE");
 static Long instant(JsonNode n){
  if(n==null||n.isNull()||n.isMissingNode())return null;
  try{if(n.isIntegralNumber()&&n.canConvertToLong())return n.longValue();if(n.isTextual())return Instant.parse(n.asText()).toEpochMilli();}catch(RuntimeException ignored){}return null;
 }
 static Long date(JsonNode source){JsonNode item=source.path("item");String kind=source.path("kind").asText();Long value=instant("LOAN".equals(kind)?item.get("endsAt"):"OBLIGATION".equals(kind)?item.get("dueAt"):null),start=instant(item.get("startsAt"));return "LOAN".equals(kind)&&value!=null&&start!=null&&value<=start?null:value;}
 static String status(JsonNode source,JsonNode clock){
  String kind=source.path("kind").asText(),status=source.path("item").path("status").asText();if(!Arrays.asList("LOAN","OBLIGATION").contains(kind))return "NOT_APPLICABLE";
  if(Arrays.asList("RETURNED","BOUGHT_OUT","SETTLED","CANCELLED","RELEASED","EXPIRED").contains(status))return "CLOSED";
  if(!("LOAN".equals(kind)?"ACTIVE":"PENDING").equals(status))return "UNKNOWN";
  Long due=date(source),now=instant(clock),start=instant(source.path("item").get("startsAt"));if(due==null||now==null||"LOAN".equals(kind)&&start!=null&&due<=start)return "UNKNOWN";
  return due<=now?"DUE":"UPCOMING";
 }
 static String label(String status){return "DUE".equals(status)?"已到模拟到期时间":"UPCOMING".equals(status)?"尚未到期":"CLOSED".equals(status)?"已处理":"NOT_APPLICABLE".equals(status)?"不按日期到期":"到期时间待核对";}
 static boolean matches(JsonNode filters,JsonNode source,JsonNode clock){String f=filters.path("dueStatus").asText("ALL");return "ALL".equals(f)||f.equals(status(source,clock));}
 static void decorate(ObjectNode row,JsonNode clock){Long due=date(row.path("source"));String status=status(row.path("source"),clock);row.put("dueStatus",status).put("dueStatusLabel",label(status));if(due==null)row.putNull("dueAt");else row.put("dueAt",Instant.ofEpochMilli(due).toString());}
}
