package cloud.football.ingestion.game;
import java.time.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class GameBioDictionaryTest {
 Map<String,String> raw(String birth,String join,String foot){Map<String,String> r=new HashMap<>();r.put("birthdate",birth);r.put("playerjointeamdate",join);r.put("preferredfoot",foot);return r;}
 GameBioDictionary.Profile decode(String birth,String join,String foot){return GameBioDictionary.decode("FC26",GameFieldDictionary.VERSION,raw(birth,join,foot));}
 @Test public void verifiedExportDatesAndOffsetFootMatchKnownSample(){GameBioDictionary.Profile p=decode("152587","160602","2");assertEquals(LocalDate.of(2000,7,21),p.birthDate);assertEquals(LocalDate.of(2022,7,1),p.joinDate);assertEquals("LEFT",p.preferredFoot);assertEquals("RIGHT",decode("149286","158960","1").preferredFoot);assertEquals(LocalDate.of(1991,7,8),decode("149286","158960","1").birthDate);}
 @Test public void packedZeroAndUnverifiedProductsNeverBecomeRightFootOrBirthdays(){for(String foot:Arrays.asList("0","3","",null))assertNull(decode("0","-1",foot).preferredFoot);for(String date:Arrays.asList("0","-1","1.5","1048576","",null)){assertNull(decode(date,date,"1").birthDate);assertNull(decode(date,date,"1").joinDate);}assertNull(GameBioDictionary.decode("FC25",GameFieldDictionary.VERSION,raw("152587","160602","2")).birthDate);assertNull(GameBioDictionary.decode("FC26","future",raw("152587","160602","2")).preferredFoot);}
 @Test public void ageUsesBirthdayAndUtcSimulationDateRatherThanHostClock(){GameBioDictionary.Profile p=decode("152587","160602","2");assertEquals(Integer.valueOf(25),p.ageAt(Instant.parse("2026-07-20T23:59:59Z").toEpochMilli()));assertEquals(Integer.valueOf(26),p.ageAt(Instant.parse("2026-07-21T00:00:00Z").toEpochMilli()));assertNull(p.ageAt(Instant.parse("1999-01-01T00:00:00Z").toEpochMilli()));assertNull(decode("152587","149286","1").joinDate);}
}
