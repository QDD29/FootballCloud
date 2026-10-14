package cloud.football.ingestion.real;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class RealPlCsvAdapterTest {
    @Rule public TemporaryFolder temporary=new TemporaryFolder();
    @Test public void discoversIndependentR1R2R3R4Feeds() throws Exception {
        Path root=temporary.getRoot().toPath();
        write(root,"fpl_scraper/fpl_stats/fixtures/2025-26_all_fixtures.csv");
        write(root,"fpl_scraper/fpl_stats/_merged/players/2025-26_all_players_gw.csv");
        write(root,"pl_stats/A_1/events_stats/2025-26_events_stats.csv");
        write(root,"pl_stats/A_1/players_stats/2025-26_players_stats.csv");
        RealPlCsvAdapter.PackageFiles files=new RealPlCsvAdapter().inspectSource(root);
        assertEquals(1,files.teamMatches.size());
        assertEquals(1,files.playerSeasons.size());
        assertTrue(files.fixtures.relativePath.endsWith("2025-26_all_fixtures.csv"));
        assertTrue(files.playerGameweeks.relativePath.endsWith("2025-26_all_players_gw.csv"));
    }
    private static void write(Path root,String relative) throws Exception {
        Path file=root.resolve(relative);Files.createDirectories(file.getParent());
        Files.write(file,"id\n".getBytes(StandardCharsets.UTF_8));
    }
}
