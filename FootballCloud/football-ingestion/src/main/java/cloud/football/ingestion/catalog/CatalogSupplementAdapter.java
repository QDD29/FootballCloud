package cloud.football.ingestion.catalog;

import cloud.football.ingestion.common.CsvTable;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Validates the limited external catalog as source observations, not full league coverage. */
public final class CatalogSupplementAdapter {
    public static final String PARSER_VERSION = "catalog-supplement-v1";
    private static final String[] FILES = {"competitions.csv", "seasons.csv", "teams.csv", "players.csv", "memberships.csv", "sources.csv"};
    private final ObjectMapper mapper = new ObjectMapper();
    public JsonNode inspectSource(Path root) throws IOException {
        Path manifest = root.resolve("manifest.json");
        JsonNode data;
        try (Reader reader=Files.newBufferedReader(manifest)) { data=mapper.readTree(reader); }
        if (!"CatalogSupplementV1".equals(data.path("schemaVersion").asText())) throw new IOException("Unsupported catalog schema");
        for (String file : FILES) {
            Path path = root.resolve(file);
            if (!Files.isRegularFile(path)) throw new IOException("Missing catalog file " + file);
            String expected = data.path("files").path(file).path("sha256").asText();
            if (expected.isEmpty() || !expected.equalsIgnoreCase(sha256(path))) throw new IOException("Catalog hash mismatch " + file);
        }
        return data;
    }
    public Map<String,Long> read(Path root, Map<String,CsvTable.RowConsumer> consumers) throws IOException {
        JsonNode manifest = inspectSource(root);
        Map<String,Long> counts = new LinkedHashMap<String,Long>();
        for (String file : FILES) {
            CsvTable.RowConsumer consumer = consumers.get(file);
            if (consumer == null) throw new IOException("No consumer for " + file);
            long count = CsvTable.read(root.resolve(file), consumer);
            if (count != manifest.path("files").path(file).path("records").asLong(-1)) throw new IOException("Catalog count mismatch " + file);
            counts.put(file, count);
        }
        return counts;
    }
    private String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) != -1;) digest.update(buffer, 0, n);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format("%02x", b & 255));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
