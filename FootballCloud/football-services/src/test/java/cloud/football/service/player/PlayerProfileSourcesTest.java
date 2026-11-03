package cloud.football.service.player;
import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.provenance.*;
import cloud.football.service.provenance.PublicationServiceBean;
import java.util.*;
import java.lang.reflect.Field;
import org.junit.Test;
import static org.junit.Assert.*;
public class PlayerProfileSourcesTest {
 private PublicationServiceBean service()throws Exception{
  PublicationServiceBean bean=new PublicationServiceBean();Field f=PublicationServiceBean.class.getDeclaredField("repo");f.setAccessible(true);
  f.set(bean,new PublicationRepository(){
   ReleaseManifest manifest(String id){ReleaseManifest m=new ReleaseManifest();m.id=id;m.catalogPublicationId=id+"-cat";m.realPublicationId=id+"-real";m.gameSnapshotId=id+"-game";m.identityMappingVersion=id+"-map";return m;}
   @Override public ReleaseManifest release(String id){return Arrays.asList("old","new").contains(id)?manifest(id):null;}
   @Override public List<ReleaseManifest> releases(){return Arrays.asList(manifest("old"),manifest("new"));}
   @Override public ActiveRelease active(boolean lock){ActiveRelease a=new ActiveRelease();a.releaseId="new";return a;}
   @Override public List<ImportBatch> batches(){List<ImportBatch> out=new ArrayList<>();for(String id:Arrays.asList("old","new"))for(String type:Arrays.asList("real","cat","game")){ImportBatch b=new ImportBatch();b.status="PUBLISHED";b.type=type.equals("game")?"GAME":type.equals("cat")?"CATALOG":"REAL";b.dataVersion=id+"-"+type;out.add(b);}return out;}
  });return bean;
 }
 @Test public void fixedManifestDoesNotMixActiveVersions()throws Exception{ApiRequest r=PlayerProfileServiceBeanTest.req("/player-profiles");r.query.put("gameSnapshotId","old-game");service().inject(r,null);assertEquals("old-cat",r.parameter("catalogPublicationId"));assertEquals("old-map",r.parameter("mappingVersion"));}
 @Test public void explicitIncompatibleReleaseRejected()throws Exception{ApiRequest r=PlayerProfileServiceBeanTest.req("/player-profiles");r.query.put("releaseId","old");r.query.put("realPublicationId","new-real");try{service().inject(r,null);fail();}catch(DomainException expected){}}
}
