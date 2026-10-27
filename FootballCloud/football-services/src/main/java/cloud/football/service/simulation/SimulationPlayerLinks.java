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
 public static Object profile(Scenario s,SimulationPlayer p,Map<String,String> confirmed){
  String real="REAL".equals(p.originType)?p.subjectRef:confirmed.get(p.subjectRef);
  return Json.map("portraitId",p.subjectRef,"realPlayerId",real,"realPublicationId",s.catalogPublicationId,"gamePlayerId","GAME".equals(p.originType)?p.subjectRef:null,"gameSnapshotId",s.gameSnapshotId,"identitySource",real==null?"GAME_ONLY":"REAL".equals(p.originType)?"REAL_SOURCE":"CONFIRMED_MAPPING");
 }
}
