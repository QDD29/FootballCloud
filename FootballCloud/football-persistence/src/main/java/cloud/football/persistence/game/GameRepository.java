package cloud.football.persistence.game;

import cloud.football.persistence.provenance.ActiveRelease;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
public class GameRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public GameSnapshot snapshot(String id){return em.find(GameSnapshot.class,id);}
 public GamePlayer player(String id){return em.find(GamePlayer.class,id);}
 public GamePlayer lockPlayer(String id){return em.find(GamePlayer.class,id,javax.persistence.LockModeType.PESSIMISTIC_WRITE);}
 public GameTeam team(String id){return em.find(GameTeam.class,id);}
 public PlayerIdentityMatch identity(long id){return em.find(PlayerIdentityMatch.class,id);}
 public void save(Object entity){em.persist(entity);}
 public void flush(){em.flush();}
 public List<GameSnapshot> snapshots(){return em.createQuery("select s from GameSnapshot s where s.status='READY' and exists (select b.id from ImportBatch b where b.dataVersion=s.snapshotId and b.type='GAME' and b.status='PUBLISHED') order by s.importedAt desc",GameSnapshot.class).getResultList();}
 public List<GameAttributeDefinition> definitions(String version){return em.createQuery("select d from GameAttributeDefinition d where d.dictionaryVersion=:v order by d.attributeGroup,d.rawCode",GameAttributeDefinition.class).setParameter("v",version).getResultList();}
 public GameAttributeDefinition definition(String id){return em.find(GameAttributeDefinition.class,id);}
 public GamePlayerSnapshot playerSnapshot(String snapshotId,String playerId){
  List<GamePlayerSnapshot> rows=em.createQuery("select p from GamePlayerSnapshot p where p.snapshotId=:s and p.gamePlayerId=:p",GamePlayerSnapshot.class).setParameter("s",snapshotId).setParameter("p",playerId).setMaxResults(1).getResultList();return rows.isEmpty()?null:rows.get(0);
 }
 public List<GamePlayerSnapshot> playerSnapshots(String snapshotId){return em.createQuery("select p from GamePlayerSnapshot p where p.snapshotId=:s order by p.gamePlayerId",GamePlayerSnapshot.class).setParameter("s",snapshotId).getResultList();}
 public List<GameTeamSnapshot> teamSnapshots(String snapshotId){return em.createQuery("select t from GameTeamSnapshot t where t.snapshotId=:s order by t.gameTeamId",GameTeamSnapshot.class).setParameter("s",snapshotId).getResultList();}
 public List<GameRosterSnapshot> rosterSnapshots(String snapshotId){return em.createQuery("select r from GameRosterSnapshot r where r.snapshotId=:s order by r.gamePlayerId",GameRosterSnapshot.class).setParameter("s",snapshotId).getResultList();}
 public GameRosterSnapshot roster(String snapshotId,String playerId){
  List<GameRosterSnapshot> rows=em.createQuery("select r from GameRosterSnapshot r where r.snapshotId=:s and r.gamePlayerId=:p",GameRosterSnapshot.class).setParameter("s",snapshotId).setParameter("p",playerId).setMaxResults(1).getResultList();return rows.isEmpty()?null:rows.get(0);
 }
 public List<GameAttributeValue> values(String snapshotId,String playerId){return em.createQuery("select v from GameAttributeValue v where v.snapshotId=:s and v.gamePlayerId=:p order by v.definitionId",GameAttributeValue.class).setParameter("s",snapshotId).setParameter("p",playerId).getResultList();}
 public List<GameAttributeValue> numericValues(String snapshotId){return em.createQuery("select v from GameAttributeValue v where v.snapshotId=:s and v.numericValue is not null",GameAttributeValue.class).setParameter("s",snapshotId).getResultList();}
 public GameAttributeValue value(String snapshotId,String playerId,String definitionId){
  List<GameAttributeValue> rows=em.createQuery("select v from GameAttributeValue v where v.snapshotId=:s and v.gamePlayerId=:p and v.definitionId=:d",GameAttributeValue.class).setParameter("s",snapshotId).setParameter("p",playerId).setParameter("d",definitionId).setMaxResults(1).getResultList();return rows.isEmpty()?null:rows.get(0);
 }
 public List<PlayerIdentityMatch> matches(String playerId){return em.createQuery("select m from PlayerIdentityMatch m where m.gamePlayerId=:p order by m.id",PlayerIdentityMatch.class).setParameter("p",playerId).getResultList();}
 public List<PlayerIdentityMatch> matchesForVersion(String mappingVersion){return em.createQuery("select m from PlayerIdentityMatch m where m.mappingVersion=:v and (m.status='CONFIRMED' or m.status='CANDIDATE') order by m.id",PlayerIdentityMatch.class).setParameter("v",mappingVersion).getResultList();}
 public List<PlayerIdentityMatch> confirmedByReal(String realId,String mappingVersion){return em.createQuery("select m from PlayerIdentityMatch m where m.realPlayerId=:r and m.mappingVersion=:v and m.status='CONFIRMED'",PlayerIdentityMatch.class).setParameter("r",realId).setParameter("v",mappingVersion).getResultList();}
 public List<PlayerIdentityMatch> confirmedForVersion(String mappingVersion){return em.createQuery("select m from PlayerIdentityMatch m where m.mappingVersion=:v and m.status='CONFIRMED'",PlayerIdentityMatch.class).setParameter("v",mappingVersion).getResultList();}
 public void lockMappingRegistry(){if(em.find(ActiveRelease.class,"active",javax.persistence.LockModeType.PESSIMISTIC_WRITE)==null)throw new IllegalStateException("active release lock row missing");}
 public boolean mappingVersionFrozen(String mappingVersion){
  boolean released=!em.createQuery("select r.id from ReleaseManifest r where r.identityMappingVersion=:v",String.class).setParameter("v",mappingVersion).setMaxResults(1).getResultList().isEmpty();
  if(released)return true;
  return !em.createQuery("select s.id from Scenario s where s.identityMappingVersion=:v",String.class).setParameter("v",mappingVersion).setMaxResults(1).getResultList().isEmpty();
 }
 public List<PlayerIdentityMatch> identityMatches(String status){return identityMatches(status,null);}
 public List<PlayerIdentityMatch> identityMatches(String status,String mappingVersion){
  if(mappingVersion==null){
   if("ALL".equals(status))return em.createQuery("select m from PlayerIdentityMatch m order by m.id desc",PlayerIdentityMatch.class).setMaxResults(100).getResultList();
   return em.createQuery("select m from PlayerIdentityMatch m where m.status=:status order by m.id desc",PlayerIdentityMatch.class).setParameter("status",status).setMaxResults(100).getResultList();
  }
  if("ALL".equals(status))return em.createQuery("select m from PlayerIdentityMatch m where m.mappingVersion=:version order by m.id desc",PlayerIdentityMatch.class).setParameter("version",mappingVersion).setMaxResults(100).getResultList();
  return em.createQuery("select m from PlayerIdentityMatch m where m.status=:status and m.mappingVersion=:version order by m.id desc",PlayerIdentityMatch.class).setParameter("status",status).setParameter("version",mappingVersion).setMaxResults(100).getResultList();
 }
}
