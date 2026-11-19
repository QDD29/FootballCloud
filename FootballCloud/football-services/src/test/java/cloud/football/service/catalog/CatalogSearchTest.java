package cloud.football.service.catalog;

import cloud.football.persistence.catalog.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogSearchTest {
    @Test public void officialCurrentRosterIsSearchableButSourceGroupingIsNot(){CatalogMembership member=new CatalogMembership();member.associationType="SEASON_ROSTER";assertTrue(CatalogSearch.actualMembership(member));member.associationType="SOURCE_GROUPING";assertFalse(CatalogSearch.actualMembership(member));}
    @Test public void englishAccentAndChineseTeamAliasesAreSearchOnly() {
        CatalogEntry player=new CatalogEntry();player.kind="PLAYER";player.name="Raya Martín";player.publicId="REAL:PL:PLAYER:154561";
        assertTrue(CatalogSearch.nameMatches(player,"raya martin"));
        CatalogEntry team=new CatalogEntry();team.kind="TEAM";team.name="Man City";team.publicId="TEAM:1";
        assertTrue(CatalogSearch.nameMatches(team,"曼城"));assertTrue(CatalogSearch.nameMatches(team,"Manchester City"));
        assertFalse(CatalogSearch.nameMatches(team,"%"));
    }
    @Test public void onlySourceBackedSeasonMembershipsMatchAndTransfersRetainBothTeams() {
        CatalogMembership old=new CatalogMembership();old.playerId="P";old.teamId="OLD";old.seasonId="S";old.associationType="MATCH_APPEARANCE";
        CatalogMembership current=new CatalogMembership();current.playerId="P";current.teamId="NEW";current.seasonId="S";current.associationType="SEASON_ASSOCIATION";
        CatalogMembership grouping=new CatalogMembership();grouping.playerId="P";grouping.teamId="WRONG";grouping.seasonId="S";grouping.associationType="SOURCE_GROUPING";
        Set<String> teams=CatalogSearch.teamIdsByPlayer(Arrays.asList(old,current,grouping),"S").get("P");
        assertEquals(new LinkedHashSet<>(Arrays.asList("OLD","NEW")),teams);
        assertTrue(CatalogSearch.teamIdsByPlayer(Arrays.asList(old,current,grouping),"OTHER").isEmpty());
    }
}
