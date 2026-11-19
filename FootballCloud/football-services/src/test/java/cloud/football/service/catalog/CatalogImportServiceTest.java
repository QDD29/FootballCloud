package cloud.football.service.catalog;

import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogMembership;
import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.persistence.catalog.CatalogSource;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Assume;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogImportServiceTest {
    @Test public void validatesAndImportsTheSuppliedLimitedCatalog() throws Exception {
        Path packageRoot=Paths.get(System.getProperty("catalogDataRoot","data/catalog-supplement-v1"));
        if(!Files.isRegularFile(packageRoot.resolve("manifest.json")))
            packageRoot=Paths.get("FootballCloud","data","catalog-supplement-v1");
        if(!Files.isRegularFile(packageRoot.resolve("manifest.json")))
            packageRoot=Paths.get("..","data","catalog-supplement-v1");
        Assume.assumeTrue("NOT_RUN: catalog package absent",Files.isRegularFile(packageRoot.resolve("manifest.json")));
        MemoryCatalog repository=new MemoryCatalog();CatalogImportService importer=new CatalogImportService();
        Field field=CatalogImportService.class.getDeclaredField("catalog");field.setAccessible(true);field.set(importer,repository);
        Map<String,Integer> counts=importer.importDirectory(packageRoot,"catalog-test",
            "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
        assertEquals(Integer.valueOf(2),counts.get("competitions.csv"));
        assertEquals(Integer.valueOf(20),counts.get("memberships.csv"));
        assertEquals(28,repository.entries.size());
        assertEquals(20,repository.memberships.size());
        assertEquals(6,repository.sources.size());
        for(CatalogEntry e:repository.entries)if("COMPETITION".equals(e.kind))assertEquals("LEAGUE",e.type);
    }
    private static final class MemoryCatalog extends CatalogRepository {
        final List<CatalogEntry> entries=new ArrayList<CatalogEntry>();
        final List<CatalogMembership> memberships=new ArrayList<CatalogMembership>();
        final List<CatalogSource> sources=new ArrayList<CatalogSource>();
        @Override public long count(String publicationId){return 0;}
        @Override public void add(CatalogEntry e){entries.add(e);}
        @Override public void add(CatalogMembership m){memberships.add(m);}
        @Override public void add(CatalogSource s){sources.add(s);}
    }
}
