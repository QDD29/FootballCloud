package cloud.football.service.catalog;

import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogMembership;
import cloud.football.persistence.catalog.CatalogRepository;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogServiceBeanTest {
    @Test public void conflictingSourceTeamObservationsDoNotInitializeOwnership() throws Exception {
        CatalogEntry player=new CatalogEntry();player.kind="PLAYER";player.publicId="REAL:PL:PLAYER:P1";player.name="Test Player";
        CatalogMembership r2=new CatalogMembership();r2.teamId="REAL:PL:TEAM:30";r2.associationType="SOURCE_GROUPING";r2.evidenceRef="r2#2";
        CatalogMembership r4=new CatalogMembership();r4.teamId="REAL:PL:TEAM:20";r4.associationType="SEASON_ASSOCIATION";r4.evidenceRef="r4#2";
        CatalogServiceBean service=new CatalogServiceBean();
        Field field=CatalogServiceBean.class.getDeclaredField("catalog");field.setAccessible(true);
        field.set(service,new MemoryCatalog(player,r2,r4));
        List<Map<String,Object>> result=service.simulationPlayers("catalog-v1");
        assertEquals(1,result.size());
        assertNull(result.get(0).get("teamId"));
        assertEquals("PENDING_REVIEW",result.get(0).get("associationType"));
    }
    private static final class MemoryCatalog extends CatalogRepository {
        final CatalogEntry player;final List<CatalogMembership> memberships;
        MemoryCatalog(CatalogEntry player,CatalogMembership...memberships){this.player=player;this.memberships=Arrays.asList(memberships);}
        @Override public List<CatalogEntry> entries(String publication,String kind,String parent,String keyword,int offset,int limit) {
            return new ArrayList<CatalogEntry>(Arrays.asList(player));
        }
        @Override public List<CatalogMembership> membershipsByPlayer(String publication,String playerId){return memberships;}
    }
}
