package cloud.football.service.real;

import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogMembership;
import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.persistence.real.RealMatch;
import cloud.football.persistence.real.RealPlayerMatch;
import cloud.football.persistence.real.RealPlayerSeason;
import cloud.football.persistence.real.RealRepository;
import cloud.football.persistence.real.RealTeamMatch;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Rule;
import org.junit.Test;
import org.junit.Assume;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class RealImportServiceTest {
    @Rule public TemporaryFolder temporary=new TemporaryFolder();
    private static final String HASH="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    @Test public void oneFixtureCreatesTwoTeamRowsAndKeepsAnomalousPlayerStat() throws Exception {
        Path root=temporary.getRoot().toPath();
        write(root,"fpl_scraper/fpl_stats/fixtures/2025-26_all_fixtures.csv",
            "code,event,finished,kickoff_time,team_h,team_a,team_h_score,team_a_score\n"+
            "M1,1,True,2025-08-15T19:00:00Z,1,2,2,1\n"+
            "M2,2,True,2025-08-22T19:00:00Z,1,3,0,0\n");
        write(root,"pl_stats/A_10/events_stats/2025-26_events_stats.csv",
            "matchId,team_id,team,venue\nM1,10,A,Home\nM2,10,A,Home\n");
        write(root,"pl_stats/B_20/events_stats/2025-26_events_stats.csv",
            "matchId,team_id,team,venue\nM1,20,B,Away\n");
        write(root,"pl_stats/C_30/events_stats/2025-26_events_stats.csv",
            "matchId,team_id,team,venue\nM2,30,C,Away\n");
        write(root,"fpl_scraper/fpl_stats/_merged/players/2025-26_all_players_gw.csv",
            "fixture_code,player_code,team_code,first_name,second_name,position,element,minutes,starts,goals_scored,assists,own_goals,yellow_cards,red_cards,saves,clean_sheets\n"+
            "M1,P1,30,Test,Player,3,99,90,1,1,0,0,0,0,0,0\n");
        write(root,"pl_stats/B_20/players_stats/2025-26_players_stats.csv",
            "playerId,playerName,team_id,season,position,goals,goalAssists,appearances,timePlayed\n"+
            "P1,Test Player,20,2025-26,Forward,1.0,,1.0,90.0\n");
        MemoryReal real=new MemoryReal();MemoryCatalog catalog=new MemoryCatalog();RealImportService importer=new RealImportService();
        inject(importer,"real",real);inject(importer,"catalog",catalog);
        Map<String,Integer> result=importer.importDirectory(root,"real-v1","catalog-v1",HASH);
        assertEquals(Integer.valueOf(2),result.get("matches"));
        assertEquals(Integer.valueOf(4),result.get("teamMatchStats"));
        assertEquals(Integer.valueOf(1),result.get("pendingAttribution"));
        assertEquals(2,real.matches.size());assertEquals(4,real.teamStats.size());
        RealPlayerMatch stat=real.playerStats.get(0);
        assertNull(stat.matchTeamId);assertEquals("REAL:PL:TEAM:30",stat.sourceGroupingTeamId);
        assertEquals("PENDING_REVIEW",stat.attributionQuality);assertEquals(Integer.valueOf(1),stat.goals);
        assertEquals(Integer.valueOf(1),real.seasonStats.get(0).plGoals);
        assertNull(real.seasonStats.get(0).plGoalAssists);
        assertEquals(2,catalog.memberships.size());
        assertEquals("SOURCE_GROUPING",catalog.memberships.get(0).associationType);
        assertEquals("REAL:PL:TEAM:30",catalog.memberships.get(0).teamId);
        assertEquals("SEASON_ASSOCIATION",catalog.memberships.get(1).associationType);
        assertEquals("REAL:PL:TEAM:20",catalog.memberships.get(1).teamId);
        assertTrue(catalog.memberships.get(1).sourcePath.contains("players_stats"));
    }
    @Test public void auditsSuppliedRealPackageWhenConfigured() throws Exception {
        String configured=System.getProperty("realPlDataRoot");
        Assume.assumeTrue(configured!=null&&!configured.trim().isEmpty());
        MemoryReal real=new MemoryReal();MemoryCatalog catalog=new MemoryCatalog();RealImportService importer=new RealImportService();
        inject(importer,"real",real);inject(importer,"catalog",catalog);
        Map<String,Integer> result=importer.importDirectory(java.nio.file.Paths.get(configured),"real-fixture","catalog-fixture",HASH);
        assertEquals(Integer.valueOf(380),result.get("matches"));
        assertEquals(Integer.valueOf(760),result.get("teamMatchStats"));
        assertEquals(Integer.valueOf(29747),result.get("playerMatchStats"));
        assertEquals(Integer.valueOf(665),result.get("playerSeasonStats"));
        assertEquals(Integer.valueOf(303),result.get("pendingAttribution"));
    }
    @Test public void reviewedPackageRestoresHistoricalSidesAndSeasonAppearances() throws Exception {
        String configured=System.getProperty("realPlDataRoot");
        Assume.assumeTrue(configured!=null&&!configured.trim().isEmpty());
        MemoryReal real=new MemoryReal();MemoryCatalog catalog=new MemoryCatalog();RealImportService importer=new RealImportService();
        inject(importer,"real",real);inject(importer,"catalog",catalog);
        Map<String,Integer> result=importer.importDirectory(java.nio.file.Paths.get(configured),"reviewed-real","reviewed-catalog","d911478e0a88b56ecddd2a7b6b595f47aafc4e8ed20e31a79e89507b303ff21e");
        assertEquals(Integer.valueOf(0),result.get("pendingAttribution"));
        int inapplicable=0;java.util.Set<String> appearances=new java.util.HashSet<>();
        for(RealPlayerMatch row:real.playerStats) {
            if("NOT_APPLICABLE".equals(row.attributionQuality)){inapplicable++;assertNull(row.matchTeamId);assertEquals(Integer.valueOf(0),row.minutes);}
            if(row.minutes!=null&&row.minutes>0)appearances.add(row.playerId+"|"+row.matchTeamId);
        }
        assertEquals(6,inapplicable);assertEquals(551,appearances.size());
        java.util.Set<String> associated=new java.util.HashSet<>();
        for(CatalogMembership member:catalog.memberships)if("MATCH_APPEARANCE".equals(member.associationType)) {
            assertNull(member.validFrom);assertNull(member.validTo);
            assertTrue(associated.add(member.playerId+"|"+member.teamId));
        }
        assertEquals(appearances,associated);
        assertTrue(associated.contains("REAL:PL:PLAYER:437730|REAL:PL:TEAM:91"));
        assertTrue(associated.contains("REAL:PL:PLAYER:437730|REAL:PL:TEAM:43"));
    }
    private static void inject(Object target,String name,Object value) throws Exception {
        Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);field.set(target,value);
    }
    private static void write(Path root,String relative,String value) throws Exception {
        Path file=root.resolve(relative);Files.createDirectories(file.getParent());Files.write(file,value.getBytes(StandardCharsets.UTF_8));
    }
    private static final class MemoryReal extends RealRepository {
        final List<RealMatch> matches=new ArrayList<RealMatch>();
        final List<RealTeamMatch> teamStats=new ArrayList<RealTeamMatch>();
        final List<RealPlayerMatch> playerStats=new ArrayList<RealPlayerMatch>();
        final List<RealPlayerSeason> seasonStats=new ArrayList<RealPlayerSeason>();
        @Override public long count(String publication){return 0;}
        @Override public void add(RealMatch m){matches.add(m);}
        @Override public void add(RealTeamMatch s){teamStats.add(s);}
        @Override public void add(RealPlayerMatch s){playerStats.add(s);}
        @Override public void add(RealPlayerSeason s){seasonStats.add(s);}
        @Override public void flushClear(){}
    }
    private static final class MemoryCatalog extends CatalogRepository {
        final List<CatalogMembership> memberships=new ArrayList<CatalogMembership>();
        @Override public long count(String publication){return 0;}
        @Override public void add(CatalogEntry e){}
        @Override public void add(CatalogMembership m){memberships.add(m);}
        @Override public void flushClear(){}
    }
}
