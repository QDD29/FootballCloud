package cloud.football.service.agent;

import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Calendar intervals preserve year precision; they never manufacture a contract end date. */
final class AgentContractExpiry {
 private AgentContractExpiry(){}
 static ObjectNode classify(JsonNode query,JsonNode rows,long now,ZoneId zone){
  LocalDate today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
  LocalDate min=query.has("contractDaysMin")?today.plusDays(query.path("contractDaysMin").asLong()):LocalDate.MIN;
  LocalDate max=query.has("contractDaysMax")?today.plusDays(query.path("contractDaysMax").asLong()):LocalDate.MAX;
  ObjectNode out=Json.MAPPER.createObjectNode();ArrayNode exact=out.putArray("exactPlayers"),years=out.putArray("yearPlayers"),possible=out.putArray("possiblePlayers");int unknown=0,excluded=0;
  for(JsonNode original:rows){ObjectNode p=original.deepCopy();
   if(p.hasNonNull("contractEndAt")){
    LocalDate end;try{end=Instant.parse(p.path("contractEndAt").asText()).atZone(zone).toLocalDate();}catch(RuntimeException invalid){unknown++;continue;}
    p.put("contractDaysRemaining",ChronoUnit.DAYS.between(today,end));
    if(!end.isBefore(min)&&!end.isAfter(max)){p.put("expiryMatchKind","EXACT_DATE");exact.add(p);}else excluded++;continue;
   }
   // A new simulation agreement overrides the old snapshot even if its event is incomplete.
   if("SIMULATED_SIGNED_CONTRACT".equals(p.path("contractSource").asText())||p.hasNonNull("contractYears")){unknown++;continue;}
   JsonNode year=p.path("gameContractEndYear");if(!year.isIntegralNumber()||year.asInt()<1900||year.asInt()>2200){unknown++;continue;}
   LocalDate first=LocalDate.of(year.asInt(),1,1),last=LocalDate.of(year.asInt(),12,31);
   if(last.isBefore(min)||first.isAfter(max)){excluded++;continue;}
   p.put("expiryMatchKind",!first.isBefore(min)&&!last.isAfter(max)?"YEAR_WITHIN_RANGE":"YEAR_OVERLAPS_RANGE");p.put("expiryPrecision","YEAR");p.putObject("expiryDateRange").put("earliest",first.toString()).put("latest",last.toString());
   if("YEAR_WITHIN_RANGE".equals(p.path("expiryMatchKind").asText()))years.add(p);else possible.add(p);
  }
  Comparator<JsonNode> order=Comparator.comparingInt((JsonNode p)->p.path("gameContractEndYear").asInt(9999)).thenComparing(p->p.path("name").asText()).thenComparing(p->p.path("id").asText());if("contractDaysRemaining".equals(query.path("sortBy").asText("contractDaysRemaining"))){sort(years,order);sort(possible,order);}
  out.put("total",exact.size()+years.size()).put("exactTotal",exact.size()).put("yearTotal",years.size()).put("possibleTotal",possible.size()).put("unknownTotal",unknown).put("excludedTotal",excluded).put("checkedTotal",rows.size());
  int limit=query.path("resultLimit").asInt();
  if(limit>0){
   sort(exact,Comparator.comparingLong((JsonNode p)->p.path("contractDaysRemaining").asLong()).thenComparing(p->p.path("id").asText()));
   while(exact.size()>limit)exact.remove(exact.size()-1);
   List<JsonNode> estimates=new ArrayList<>();years.forEach(estimates::add);possible.forEach(estimates::add);
   estimates.sort(order);years.removeAll();possible.removeAll();
   for(JsonNode player:estimates.subList(0,Math.min(estimates.size(),limit-exact.size()))){
    ("YEAR_WITHIN_RANGE".equals(player.path("expiryMatchKind").asText())?years:possible).add(player);
   }
  }
  ArrayNode matched=out.putArray("players");matched.addAll(exact);matched.addAll(years);
  out.put("currentDate",today.toString()).put("currentTime",Instant.ofEpochMilli(now).toString()).put("timeZone",zone.getId()).put("timeSource","SYSTEM");return out;
 }
 static void sort(ArrayNode rows,Comparator<JsonNode> order){List<JsonNode> copy=new ArrayList<>();rows.forEach(copy::add);copy.sort(order);rows.removeAll();copy.forEach(rows::add);}
 static String summary(JsonNode result,JsonNode query){
  int limit=query.path("resultLimit").asInt();
  if(limit>0){
   StringBuilder ranked=new StringBuilder("截至 ").append(result.path("currentDate").asText()).append("，仅列出最多 ").append(limit).append(" 名球员。");
   for(String group:new String[]{"exactPlayers","yearPlayers","possiblePlayers"}){
    if("exactPlayers".equals(group))sample(ranked,"按精确日期",result.path(group),true,limit);
    else sample(ranked,"按FC年份"+("possiblePlayers".equals(group)?"（当前年份的具体日期待确认）":""),result.path(group),false,limit);
   }
   if(result.path("exactPlayers").size()+result.path("yearPlayers").size()+result.path("possiblePlayers").size()==0)ranked.append("没有符合条件且可核对到期日期或年份的球员。");
   else if(result.path("exactPlayers").size()<limit&&(result.path("yearPlayers").size()>0||result.path("possiblePlayers").size()>0))ranked.append("\nFC 年份缺少月日，同年球员无法按具体到期日排序。");
   return ranked.toString();
  }
  StringBuilder text=new StringBuilder("按电脑系统日期 ").append(result.path("currentDate").asText()).append("（").append(result.path("timeZone").asText()).append("）查询");JsonNode w=query.path("calendarWindow");if(query.has("contractDaysMin")&&query.has("contractDaysMax")){LocalDate today=LocalDate.parse(result.path("currentDate").asText());text.append("，范围 ").append(today.plusDays(query.path("contractDaysMin").asLong())).append(" 至 ").append(today.plusDays(query.path("contractDaysMax").asLong()));}text.append("。\n");
  text.append("已核对 ").append(result.path("checkedTotal").asInt()).append(" 人：精确日期符合 ").append(result.path("exactTotal").asInt()).append(" 人，FC到期年份可确定在范围内 ").append(result.path("yearTotal").asInt()).append(" 人。");
  sample(text,"精确日期",result.path("exactPlayers"),true);sample(text,"按FC年份",result.path("yearPlayers"),false);
  if(result.path("possibleTotal").asInt()>0){text.append("\n另有 ").append(result.path("possibleTotal").asInt()).append(" 人的到期年份与范围边界重叠，可能符合，缺少月日，未算入确定人数。");sample(text,"边界待确认",result.path("possiblePlayers"),false);}
  if(result.path("unknownTotal").asInt()>0)text.append("\n另有 ").append(result.path("unknownTotal").asInt()).append(" 人资料不足，暂无法判断。");
  if(result.path("yearTotal").asInt()>0||result.path("possibleTotal").asInt()>0)text.append("\n年份来自FC快照；没有补造具体日期，已签新合同优先。完整名单可展开查看。");return text.toString();
 }
 static void sample(StringBuilder text,String label,JsonNode rows,boolean exact){sample(text,label,rows,exact,5);}
 private static void sample(StringBuilder text,String label,JsonNode rows,boolean exact,int shown){if(rows.size()==0)return;text.append('\n').append(label).append("：");for(int i=0;i<Math.min(shown,rows.size());i++){JsonNode p=rows.get(i);if(i>0)text.append("、");text.append(p.path("name").asText()).append("（").append(exact?p.path("contractEndAt").asText().substring(0,10):p.path("gameContractEndYear").asText()+"年").append("）");}if(rows.size()>shown)text.append("等").append(rows.size()).append("人");text.append("。");}
 static ObjectNode card(JsonNode result){ObjectNode out=Json.MAPPER.createObjectNode();for(String field:new String[]{"currentDate","currentTime","timeZone","timeSource","total","exactTotal","yearTotal","possibleTotal","unknownTotal"})out.set(field,result.path(field));for(String group:new String[]{"exactPlayers","yearPlayers","possiblePlayers"}){ArrayNode list=out.putArray(group);for(JsonNode row:result.path(group)){ObjectNode item=list.addObject();for(String field:new String[]{"id","name","clubName","position","age","playerProfile","contractEndAt","contractDaysRemaining","gameContractEndYear","expiryMatchKind","expiryDateRange"})if(row.has(field))item.set(field,row.get(field));}}return out;}
}
