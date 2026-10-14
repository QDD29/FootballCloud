package cloud.football.service.catalog;

import cloud.football.domain.DomainException;
import cloud.football.ingestion.catalog.CatalogSupplementAdapter;
import cloud.football.ingestion.common.CsvTable;
import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogMembership;
import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.persistence.catalog.CatalogSource;
import cloud.football.service.support.Json;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;

@Stateless
public class CatalogImportService {
    @EJB private CatalogRepository catalog;
    private static final class Row {
        final CsvTable.Row row;final String file;
        Row(CsvTable.Row row,String file){this.row=row;this.file=file;}
        String get(String field){return row.get(field);}
        String required(String field){String value=row.get(field);if(value==null||value.trim().isEmpty())throw invalid("Missing "+field+" at "+file+":"+row.number);return value;}
    }
    public Map<String,Integer> importDirectory(Path root,String publicationId,String packageHash) {
        if(publicationId==null||publicationId.trim().isEmpty()||packageHash==null||!packageHash.matches("[0-9a-fA-F]{64}"))
            throw new DomainException("INVALID_INPUT","publicationId and package hash required");
        if(catalog.count(publicationId)>0)throw new DomainException("VERSION_CONFLICT","Catalog publication already imported");
        try {
            Map<String,List<Row>> rows=new LinkedHashMap<String,List<Row>>();
            Map<String,CsvTable.RowConsumer> consumers=new LinkedHashMap<String,CsvTable.RowConsumer>();
            for(String file:new String[]{"competitions.csv","seasons.csv","teams.csv","players.csv","memberships.csv","sources.csv"}) {
                List<Row> data=new ArrayList<Row>();rows.put(file,data);
                consumers.put(file,r->data.add(new Row(r,file)));
            }
            new CatalogSupplementAdapter().read(root,consumers);
            Map<String,String> seasonCompetition=new HashMap<String,String>();
            Set<String> sourceIds=new HashSet<String>();
            for(Row r:rows.get("sources.csv")) {
                String sourceId=r.required("sourceId");
                if(!sourceIds.add(sourceId))throw invalid("Duplicate source ID " + sourceId);
                CatalogSource s=new CatalogSource();s.id=id(publicationId,"SOURCE",sourceId);s.publicationId=publicationId;
                s.sourceId=sourceId;s.rawJson=Json.stringify(r.row.values);s.packageHash=packageHash;s.sourcePath=r.file;s.logicalRow=r.row.number;
                s.parserVersion=CatalogSupplementAdapter.PARSER_VERSION;
                catalog.add(s);
            }
            Set<String> competitionIds=new HashSet<String>();
            for(Row r:rows.get("competitions.csv")) {
                String external=r.required("sourceCompetitionId");if(!competitionIds.add(external))throw invalid("Duplicate competition");
                CatalogEntry e=entry(publicationId,"COMPETITION",external,r.required("name"),null,r,packageHash);
                e.region=r.get("region");e.type=competitionType(r.required("type"));e.coverage="PARTIAL";catalog.add(e);
            }
            for(Row r:rows.get("seasons.csv")) {
                String external=r.required("sourceSeasonId"),competition=r.required("competitionRef");
                if(!competitionIds.contains(competition)||seasonCompetition.putIfAbsent(external,competition)!=null)throw invalid("Invalid season reference");
                CatalogEntry e=entry(publicationId,"SEASON",external,r.required("label"),publicId("COMPETITION",competition),r,packageHash);
                e.startDate=emptyNull(r.get("startDate"));e.endDate=emptyNull(r.get("endDate"));e.coverage="PARTIAL";catalog.add(e);
            }
            Map<String,String> teamSeason=new HashMap<String,String>();
            Set<String> playerIds=new HashSet<String>();
            Set<String> teamIds=new HashSet<String>();
            for(Row r:rows.get("teams.csv"))if(!teamIds.add(r.required("sourceTeamId")))throw invalid("Duplicate team");
            for(Row r:rows.get("players.csv"))if(!playerIds.add(r.required("sourcePlayerId")))throw invalid("Duplicate player");
            Set<String> membershipKeys=new HashSet<String>();
            for(Row r:rows.get("memberships.csv")) {
                String player=r.required("playerRef"),team=r.required("teamRef"),season=r.required("seasonRef");
                if(!playerIds.contains(player)||!teamIds.contains(team)||!seasonCompetition.containsKey(season))throw invalid("Unresolved membership reference");
                String prior=teamSeason.putIfAbsent(team,season);if(prior!=null&&!prior.equals(season))throw invalid("Team associated with multiple seasons");
                String key=player+"|"+team+"|"+season+"|"+r.required("associationType");
                if(!membershipKeys.add(key))throw invalid("Duplicate membership");
                if(!sourceIds.contains(r.required("evidenceRef")))throw invalid("Unknown membership evidence");
                CatalogMembership m=new CatalogMembership();m.id=id(publicationId,"MEMBERSHIP",key);m.publicationId=publicationId;
                m.playerId=publicId("PLAYER",player);m.teamId=publicId("TEAM",team);m.seasonId=publicId("SEASON",season);
                m.associationType=r.required("associationType");m.observedAt=emptyNull(r.get("observedAt"));
                m.validFrom=emptyNull(r.get("validFrom"));m.validTo=emptyNull(r.get("validTo"));m.evidenceRef=r.get("evidenceRef");
                m.packageHash=packageHash;m.sourcePath=r.file;m.logicalRow=r.row.number;m.parserVersion=CatalogSupplementAdapter.PARSER_VERSION;
                catalog.add(m);
            }
            for(Row r:rows.get("teams.csv")) {
                String source=r.required("sourceTeamId"),season=teamSeason.get(source);
                if(season==null)throw invalid("Team has no season association " + source);
                if(!sourceIds.contains(r.required("sourceRef")))throw invalid("Unknown team source");
                CatalogEntry e=entry(publicationId,"TEAM",source,r.required("name"),publicId("SEASON",season),r,packageHash);
                e.aliases=emptyNull(r.get("aliases"));e.evidenceRef=r.get("sourceRef");e.coverage="PARTIAL";catalog.add(e);
            }
            for(Row r:rows.get("players.csv")) {
                if(!sourceIds.contains(r.required("sourceRef")))throw invalid("Unknown player source");
                CatalogEntry e=entry(publicationId,"PLAYER",r.required("sourcePlayerId"),r.required("name"),null,r,packageHash);
                e.position=emptyNull(r.get("position"));e.nationality=emptyNull(r.get("nationality"));
                e.evidenceRef=r.get("sourceRef");e.coverage="PARTIAL";catalog.add(e);
            }
            Map<String,Integer> counts=new LinkedHashMap<String,Integer>();
            for(Map.Entry<String,List<Row>> item:rows.entrySet())counts.put(item.getKey(),item.getValue().size());
            return counts;
        }catch(IOException e){throw invalid(e.getMessage());}
    }
    private static CatalogEntry entry(String pub,String kind,String source,String name,String parent,Row row,String hash) {
        CatalogEntry e=new CatalogEntry();e.id=id(pub,kind,source);e.publicationId=pub;e.publicId=publicId(kind,source);
        e.kind=kind;e.name=name;e.parentId=parent;e.sourceId=source;e.packageHash=hash;e.sourcePath=row.file;
        e.logicalRow=row.row.number;e.parserVersion=CatalogSupplementAdapter.PARSER_VERSION;return e;
    }
    private static String publicId(String kind,String source){return "CATALOG:"+kind+":"+source;}
    private static String id(String pub,String kind,String source){return pub+"|"+publicId(kind,source);}
    private static String emptyNull(String value){return value==null||value.trim().isEmpty()?null:value;}
    private static String competitionType(String sourceType) {
        if("DOMESTIC_LEAGUE".equals(sourceType)||"LEAGUE".equals(sourceType))return "LEAGUE";
        if("CUP".equals(sourceType)||"HYBRID".equals(sourceType))return sourceType;
        throw invalid("Unknown competition type " + sourceType);
    }
    private static DomainException invalid(String message){return new DomainException("DATASET_INVALID",message);}
}
