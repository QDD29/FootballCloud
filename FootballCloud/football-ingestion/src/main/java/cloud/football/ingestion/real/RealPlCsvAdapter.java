package cloud.football.ingestion.real;

import cloud.football.ingestion.common.CsvTable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Locates the four independently scoped PL feeds; never mutates source files. */
public final class RealPlCsvAdapter {
    public static final String PARSER_VERSION = "real-pl-csv-v1";
    public static final String DEFINITION_VERSION = "real-pl-definitions-v1";
    public static final class Source {
        public final Path file;
        public final String relativePath;
        public Source(Path root, Path file) { this.file = file; this.relativePath = root.relativize(file).toString().replace('\\', '/'); }
        public long read(CsvTable.RowConsumer consumer) throws IOException { return CsvTable.read(file, consumer); }
    }
    public static final class PackageFiles {
        public final Source fixtures, playerGameweeks;
        public final List<Source> teamMatches, playerSeasons;
        PackageFiles(Source fixtures, Source playerGameweeks, List<Source> teamMatches, List<Source> playerSeasons) {
            this.fixtures = fixtures; this.playerGameweeks = playerGameweeks;
            this.teamMatches = Collections.unmodifiableList(teamMatches);
            this.playerSeasons = Collections.unmodifiableList(playerSeasons);
        }
    }
    public PackageFiles inspectSource(Path root) throws IOException {
        if (!Files.isDirectory(root)) throw new IOException("Real PL directory missing: " + root);
        List<Source> fixtures = new ArrayList<Source>(), gameweeks = new ArrayList<Source>();
        List<Source> teamMatches = new ArrayList<Source>(), playerSeasons = new ArrayList<Source>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().endsWith(".csv"))
                .forEach(p -> {
                    Source source = new Source(root, p);
                    String name = source.relativePath;
                    if (name.endsWith("/fixtures/2025-26_all_fixtures.csv")) fixtures.add(source);
                    else if (name.endsWith("/players/2025-26_all_players_gw.csv")) gameweeks.add(source);
                    else if (name.contains("/events_stats/") && name.endsWith("2025-26_events_stats.csv")) teamMatches.add(source);
                    else if (name.contains("/players_stats/") && name.endsWith("2025-26_players_stats.csv")) playerSeasons.add(source);
                });
        }
        if (fixtures.size() != 1 || gameweeks.size() != 1 || teamMatches.isEmpty() || playerSeasons.isEmpty())
            throw new IOException("Incomplete or ambiguous real PL package");
        Comparator<Source> byPath = Comparator.comparing(s -> s.relativePath);
        teamMatches.sort(byPath); playerSeasons.sort(byPath);
        return new PackageFiles(fixtures.get(0), gameweeks.get(0), teamMatches, playerSeasons);
    }
}
