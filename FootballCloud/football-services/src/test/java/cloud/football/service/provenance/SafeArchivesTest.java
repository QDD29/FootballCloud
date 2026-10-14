package cloud.football.service.provenance;
import cloud.football.domain.DomainException;
import java.nio.file.*;import java.util.zip.*;import org.junit.*;import org.junit.rules.TemporaryFolder;import static org.junit.Assert.*;
public class SafeArchivesTest {
 @Rule public TemporaryFolder folder=new TemporaryFolder();
 private Path archive(String name)throws Exception{Path zip=folder.newFile().toPath();try(ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(zip))){out.putNextEntry(new ZipEntry(name));out.write("data".getBytes("UTF-8"));out.closeEntry();}return zip;}
 @Test public void extractsIntoControlledDirectory()throws Exception{Path dest=folder.newFolder().toPath();SafeArchives.extract(archive("a/data.csv"),dest);assertEquals("data",new String(Files.readAllBytes(dest.resolve("a/data.csv")),"UTF-8"));}
 @Test public void rejectsParentTraversal()throws Exception{Path dest=folder.newFolder().toPath();try{SafeArchives.extract(archive("../escape.csv"),dest);fail("Traversal accepted");}catch(DomainException e){assertEquals("DATASET_INVALID",e.code);}assertFalse(Files.exists(dest.getParent().resolve("escape.csv")));}
 @Test public void rejectsWindowsDriveAndBackslashTraversal()throws Exception{for(String name:new String[]{"C:/escape.csv","..\\escape.csv","/escape.csv"}){Path dest=folder.newFolder().toPath();try{SafeArchives.extract(archive(name),dest);fail(name);}catch(DomainException e){assertEquals("DATASET_INVALID",e.code);}}}
 @Test public void neverOverwritesExistingFile()throws Exception{Path dest=folder.newFolder().toPath();Files.write(dest.resolve("data.csv"),"original".getBytes("UTF-8"));try{SafeArchives.extract(archive("data.csv"),dest);fail("Overwrite accepted");}catch(DomainException e){assertEquals("DATASET_INVALID",e.code);}assertEquals("original",new String(Files.readAllBytes(dest.resolve("data.csv")),"UTF-8"));}
 @Test public void rejectsExcessiveEntryCount()throws Exception{Path zip=folder.newFile().toPath();try(ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(zip))){for(int i=0;i<5001;i++){out.putNextEntry(new ZipEntry("row-"+i));out.closeEntry();}}try{SafeArchives.extract(zip,folder.newFolder().toPath());fail("Excessive archive accepted");}catch(DomainException e){assertEquals("DATASET_INVALID",e.code);}}
}
