package cloud.football.service.simulation;
import cloud.football.persistence.simulation.*;import cloud.football.service.support.Json;import java.time.Instant;import java.util.*;
public final class SimulationViews {
 private SimulationViews(){}
 public static String time(long millis){return Instant.ofEpochMilli(millis).toString();}
 public static Map<String,Object> scenario(Scenario s){if(s.currentTimeMillis==null)cloud.football.service.support.SystemTime.capture(s);Map<String,Object> view=Json.map("id",s.id,"name",s.name,"workspaceId",s.workspaceId,"ownerId",s.ownerId,"catalogPublicationId",s.catalogPublicationId,"gameSnapshotId",s.gameSnapshotId,"identityMappingVersion",s.identityMappingVersion,"ruleVersion",s.ruleVersion,"simulationClock",time(cloud.football.service.support.SystemTime.now(s)),"version",s.version,"context","SIMULATION","initializationNote","依据固定现实赛季或游戏快照建立模拟初始归属，不代表该日现实合同");view.putAll(cloud.football.service.support.SystemTime.facts(s));return view;}
 public static Map<String,Object> offer(TransferOffer o,boolean from,boolean to){
  List<String> actions=new ArrayList<String>();
  if("DRAFT".equals(o.status)){if(from||to)actions.addAll(Arrays.asList("edit","negotiate","delete"));if(to)actions.add("submit");}
  if("SUBMITTED".equals(o.status)){if(from)actions.addAll(Arrays.asList("accept","reject"));if(to)actions.add("withdraw");if(from||to)actions.add("negotiate");}
  if("COUNTERED".equals(o.status)){if(from||to)actions.addAll(Arrays.asList("edit","negotiate","withdraw"));}
  if("ACCEPTED".equals(o.status)){if(from||to)actions.addAll(Arrays.asList("edit","contract","cancel"));}
  if("READY_TO_SETTLE".equals(o.status)){if(from||to)actions.addAll(Arrays.asList("edit","contract","settle","cancel"));}
  if(Arrays.asList("DRAFT","SUBMITTED","COUNTERED").contains(o.status)&&(from||to))actions.add("cancel");
  return Json.map("id",o.id,"scenarioId",o.scenarioId,"playerId",o.playerId,"fromClub",o.fromClub,"toClub",o.toClub,
   "type",o.type,"status",o.status,"fee",o.fee==null?null:o.fee.toPlainString(),"currency","GBP",
   "feeBasis","LOAN".equals(o.type)?"全租借期模拟租借费":"固定模拟转会费","expiresAt",time(o.expiresAt),
   "loanEndAt",o.loanEndAt==null?null:time(o.loanEndAt),"version",o.version,"allowedActions",actions,"context","SIMULATION");
 }
}
