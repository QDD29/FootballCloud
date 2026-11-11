package cloud.football.service.analytics;

import cloud.football.persistence.catalog.*;
import cloud.football.persistence.real.*;
import cloud.football.persistence.game.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AnalyticsLoaderTest {
    @Test public void realAndPlMetricsUseTheirOwnMinutesAndKeepSourceClubGroupingOut() {
        List<AnalyticsPlayer> players=RealAnalyticsLoader.load(new Catalog(),new Real(),"PUB","PUB","REAL:PL:SEASON:2025-26");
        AnalyticsPlayer player=players.get(0);assertEquals(Arrays.asList("OLD","NEW"),player.teamIds);assertEquals("GKP",player.position);
        assertEquals(0,new BigDecimal("1").compareTo(player.metrics.get("goals").value(true)));
        assertEquals(0,new BigDecimal("2").compareTo(player.metrics.get("plGoalAssists").value(true)));
        assertEquals(new BigDecimal("45"),player.metrics.get("plGoalAssists").pairedMinutes);
        assertEquals(new BigDecimal("180"),player.minutes);assertEquals("FPL_R2",player.minutesSource);
        assertNull(player.metrics.get("expectedAssists").total);
    }
    @Test public void gameOnlyReadsApprovedInRangePresentValuesAndDoesNotGuessPosition() {
        AnalyticsPlayer player=GameAnalyticsLoader.load(new Game(),"snapshot").get(0);
        assertEquals("UNKNOWN",player.position);assertNull(player.minutes);assertEquals(Arrays.asList("GAME:FC26:TEAM:1"),player.teamIds);
        assertEquals(new BigDecimal("81"),player.metrics.get("acceleration").total);
        assertFalse(player.metrics.containsKey("secret_rating"));assertFalse(player.metrics.containsKey("finishing"));assertFalse(player.metrics.containsKey("potential"));
        assertTrue(player.id.startsWith("GAME:FC26:PLAYER:"));
    }
    @Test public void separatePublishedRealAndCatalogVersionsResolveByNamespacedReferences() {
        List<AnalyticsPlayer> players=RealAnalyticsLoader.load(new Catalog(),new Real(),"REAL_RELEASE","CATALOG_RELEASE","REAL:PL:SEASON:2025-26");
        assertEquals(1,players.size());assertEquals(new BigDecimal("1"),players.get(0).metrics.get("plGoalAssists").total);
        assertEquals(Arrays.asList("OLD","NEW"),players.get(0).teamIds);
    }
    private static final class Catalog extends CatalogRepository {
        @Override public CatalogEntry entry(String pub,String id,String kind){if(!"SEASON".equals(kind)||!"REAL:PL:SEASON:2025-26".equals(id))return null;CatalogEntry e=new CatalogEntry();e.publicId=id;return e;}
        @Override public List<CatalogEntry> entries(String p,String kind,String parent,String q,int offset,int size) {
            List<CatalogEntry> result=new ArrayList<>();
            for(String id:"TEAM".equals(kind)?Arrays.asList("OLD","NEW","GROUP"):Arrays.asList("REAL:PL:PLAYER:1")) {
                CatalogEntry entry=new CatalogEntry();entry.publicId=id;entry.name=id;entry.position="Goalkeeper";result.add(entry);
            }return result;
        }
        @Override public List<CatalogMembership> allMemberships(String p) {
            List<CatalogMembership> result=new ArrayList<>();String[] teams={"OLD","NEW","GROUP"},types={"MATCH_APPEARANCE","SEASON_ASSOCIATION","SOURCE_GROUPING"};
            for(int i=0;i<teams.length;i++){CatalogMembership m=new CatalogMembership();m.playerId="REAL:PL:PLAYER:1";m.teamId=teams[i];m.associationType=types[i];m.seasonId="REAL:PL:SEASON:2025-26";result.add(m);}return result;
        }
    }
    private static final class Real extends RealRepository {
        @Override public List<RealPlayerMatch> allPlayerMatches(String pub) {
            RealPlayerMatch a=new RealPlayerMatch();a.playerId="REAL:PL:PLAYER:1";a.minutes=90;a.goals=1;a.rawJson="{}";
            RealPlayerMatch b=new RealPlayerMatch();b.playerId=a.playerId;b.minutes=90;b.goals=null;b.rawJson="{}";return Arrays.asList(a,b);
        }
        @Override public List<RealPlayerSeason> allPlayerSeasons(String pub,String season) {
            RealPlayerSeason row=new RealPlayerSeason();row.playerId="REAL:PL:PLAYER:1";row.timePlayed=45;row.plGoalAssists=1;row.rawJson="{}";return Arrays.asList(row);
        }
    }
    private static final class Game extends GameRepository {
        @Override public List<GameTeamSnapshot> teamSnapshots(String snapshot){GameTeamSnapshot t=new GameTeamSnapshot();t.gameTeamId="GAME:FC26:TEAM:1";t.rawJson="{\"teamname\":\"Club\"}";return Arrays.asList(t);}
        @Override public List<GameRosterSnapshot> rosterSnapshots(String snapshot){GameRosterSnapshot r=new GameRosterSnapshot();r.gamePlayerId="GAME:FC26:PLAYER:1";r.gameTeamId="GAME:FC26:TEAM:1";return Arrays.asList(r);}
        @Override public List<GamePlayerSnapshot> playerSnapshots(String snapshot){GamePlayerSnapshot p=new GamePlayerSnapshot();p.gamePlayerId="GAME:FC26:PLAYER:1";p.rawJson="{\"player_name\":\"Example\",\"preferredposition1\":\"14\"}";return Arrays.asList(p);}
        @Override public List<GameAttributeValue> numericValues(String snapshot){return Arrays.asList(attribute("acceleration","81","PRESENT"),attribute("finishing","101","PRESENT"),attribute("potential","90","UNINTERPRETED"),attribute("secret_rating","99","PRESENT"));}
        private GameAttributeValue attribute(String code,String number,String quality){GameAttributeValue v=new GameAttributeValue();v.gamePlayerId="GAME:FC26:PLAYER:1";v.definitionId="FC26-DIRECT-1:"+code;v.numericValue=new BigDecimal(number);v.quality=quality;return v;}
    }
}
