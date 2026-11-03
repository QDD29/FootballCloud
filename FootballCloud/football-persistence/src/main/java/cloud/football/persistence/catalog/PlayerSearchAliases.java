package cloud.football.persistence.catalog;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Search-only names keyed by stable PL identity; never creates business identity links. */
public final class PlayerSearchAliases {
    private static final Map<String,String> NAMES=load();
    private PlayerSearchAliases() { }
    public static String normalize(String value) {
        if(value==null)return "";
        return Normalizer.normalize(value,Normalizer.Form.NFKD).replaceAll("\\p{M}","")
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
    }
    public static List<String> matchingIds(String keyword) {
        List<String> ids=new ArrayList<>();
        String term=normalize(keyword);
        if(term.isEmpty())return ids;
        for(Map.Entry<String,String> row:NAMES.entrySet()) {
            for(String name:row.getValue().split("\\|")) {
                if(normalize(name).contains(term)){ids.add(row.getKey());break;}
            }
        }
        return ids;
    }
    public static boolean matches(String playerId,String keyword) {
        String term=normalize(keyword),names=NAMES.get(playerId);
        if(term.isEmpty()||names==null)return false;
        for(String name:names.split("\\|"))if(normalize(name).contains(term))return true;
        return false;
    }
    private static Map<String,String> load() {
        Map<String,String> result=new LinkedHashMap<>();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                PlayerSearchAliases.class.getResourceAsStream("/catalog/player-search-names.tsv"),StandardCharsets.UTF_8))) {
            String line;
            while((line=reader.readLine())!=null) {
                if(line.startsWith("#")||line.trim().isEmpty())continue;
                String[] fields=line.split("\\t",2);
                if(fields.length!=2||!fields[0].startsWith("REAL:PL:PLAYER:"))throw new IllegalStateException("Invalid player search identity");
                result.put(fields[0],fields[1]);
            }
        } catch(Exception ex) {throw new IllegalStateException("Cannot load verified player search names",ex);}
        return result;
    }
}
