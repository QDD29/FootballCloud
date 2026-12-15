package cloud.football.service.simulation;

import cloud.football.persistence.simulation.*;
import cloud.football.service.game.GameServiceBean;
import cloud.football.service.support.Json;
import javax.ejb.*;
import java.util.*;

/** Presentation links use confirmed identities; names and portrait maps never establish identity. */
@Stateless public class SimulationPlayerLinks {
 @EJB private GameServiceBean game;
 public Map<String,String> confirmed(Scenario s){return s.identityMappingVersion==null?Collections.<String,String>emptyMap():game.confirmedRealPlayerLinks(s.identityMappingVersion);}
 // A recommendation can cross catalogs only through this save's confirmed mapping.
 public static boolean matchesTarget(SimulationPlayer player,String source,String id,Map<String,String> confirmed){
  if(source.equals(player.originType))return id.equals(player.subjectRef);
  if("REAL".equals(source)&&"GAME".equals(player.originType))return id.equals(confirmed.get(player.subjectRef));
  return "GAME".equals(source)&&"REAL".equals(player.originType)&&player.subjectRef.equals(confirmed.get(id));
 }
 public static Object profile(Scenario s,SimulationPlayer p,Map<String,String> confirmed){
  String real="REAL".equals(p.originType)?p.subjectRef:confirmed.get(p.subjectRef);
  return Json.map("portraitId",p.subjectRef,"realPlayerId",real,"realPublicationId",s.catalogPublicationId,"gamePlayerId","GAME".equals(p.originType)?p.subjectRef:null,"gameSnapshotId",s.gameSnapshotId,"identitySource",real==null?"GAME_ONLY":"REAL".equals(p.originType)?"REAL_SOURCE":"CONFIRMED_MAPPING");
 }
}
