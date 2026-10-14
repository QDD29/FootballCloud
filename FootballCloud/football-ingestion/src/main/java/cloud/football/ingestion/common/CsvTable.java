package cloud.football.ingestion.common;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Small streaming RFC-4180 reader. The row number is a logical CSV row, not a physical line. */
public final class CsvTable {
    public interface RowConsumer { void accept(Row row); }
    public static final class Row {
        public final long number;
        public final Map<String,String> values;
        Row(long number, Map<String,String> values) {
            this.number = number;
            this.values = Collections.unmodifiableMap(values);
        }
        public String get(String name) { return values.get(name); }
        public String required(String name) {
            String value = get(name);
            if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException("CSV row " + number + " missing " + name);
            return value;
        }
    }

    private CsvTable() { }
    public static long read(Path path, RowConsumer consumer) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return read(reader, consumer);
        }
    }
    public static long read(Reader input, RowConsumer consumer) throws IOException {
        BufferedReader reader = input instanceof BufferedReader ? (BufferedReader) input : new BufferedReader(input);
        List<String> header = record(reader);
        if (header == null) throw new IOException("Empty CSV");
        if (!header.isEmpty() && header.get(0).startsWith("\uFEFF"))
            header.set(0, header.get(0).substring(1));
        Set<String> unique = new HashSet<String>(header);
        if (unique.size() != header.size() || unique.contains("")) throw new IOException("Duplicate/empty CSV header");
        long number = 1;
        for (List<String> values; (values = record(reader)) != null;) {
            number++;
            if (values.size() != header.size()) throw new IOException("CSV logical row " + number + " has " + values.size() + " fields; expected " + header.size());
            Map<String,String> mapped = new LinkedHashMap<String,String>();
            for (int i = 0; i < header.size(); i++) mapped.put(header.get(i), values.get(i));
            consumer.accept(new Row(number, mapped));
        }
        return number - 1;
    }
    private static List<String> record(BufferedReader reader) throws IOException {
        List<String> fields = new ArrayList<String>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false, begun = false;
        while (true) {
            reader.mark(1);
            int next = reader.read();
            if (next < 0) {
                if (quoted) throw new IOException("Unclosed CSV quote");
                if (!begun && fields.isEmpty() && value.length() == 0) return null;
                fields.add(value.toString());
                return fields;
            }
            char c = (char) next;
            begun = true;
            if (quoted) {
                if (c == '"') {
                    reader.mark(1);
                    int following = reader.read();
                    if (following == '"') value.append('"');
                    else { quoted = false; if (following >= 0) reader.reset(); }
                } else value.append(c);
            } else if (c == '"' && value.length() == 0) quoted = true;
            else if (c == ',') { fields.add(value.toString()); value.setLength(0); }
            else if (c == '\n') { fields.add(value.toString()); return fields; }
            else if (c == '\r') {
                reader.mark(1); if (reader.read() != '\n') reader.reset();
                fields.add(value.toString()); return fields;
            } else if (c == '"') throw new IOException("Unexpected quote in CSV field");
            else value.append(c);
        }
    }
}
