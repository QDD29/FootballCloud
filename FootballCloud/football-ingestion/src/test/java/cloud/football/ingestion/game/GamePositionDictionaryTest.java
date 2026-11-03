package cloud.football.ingestion.game;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class GamePositionDictionaryTest {
 static Map<String,String> raw(String... values){Map<String,String> out=new LinkedHashMap<String,String>();for(int i=0;i<values.length;i++)out.put("preferredposition"+(i+1),values[i]);return out;}
 static GamePositionDictionary.Profile decode(String... values){return GamePositionDictionary.decode("FC26",GameFieldDictionary.VERSION,raw(values));}
 @Test public void allVerifiedCodesAndGoalkeeperZeroAreDecoded(){String[] codes={"0","3","5","7","10","12","14","16","18","23","25","27"},expected={"GK","RB","CB","LB","CDM","RM","CM","LM","CAM","RW","ST","LW"};for(int i=0;i<codes.length;i++){assertEquals(expected[i],decode(codes[i]).primary);assertTrue(decode(codes[i]).complete);}}
 @Test public void secondaryPositionsRetainOrderAndDoNotDuplicatePrimary(){GamePositionDictionary.Profile p=decode("3","7","12","3","-1","7","14");assertEquals("RB",p.primary);assertEquals(Arrays.asList("LB","RM","CM"),p.secondary);assertEquals("RB/LB/RM/CM",p.display());}
 @Test public void unverifiedAndMalformedCodesAreNotGuessed(){for(String code:new String[]{"1","28","99","3.0","RB","true"}){GamePositionDictionary.Profile p=decode(code,"7");assertNull(p.primary);assertEquals("LB",p.display());assertFalse(p.complete);assertEquals(code,p.unresolved.get("preferredposition1"));}}
 @Test public void absentPositionsStayUnknownAndOtherProductsNeverReuseMapping(){assertNull(decode("-1","",null).display());assertFalse(decode("-1").complete);assertFalse(GamePositionDictionary.decode("FC25",GameFieldDictionary.VERSION,raw("3")).supported);assertNull(GamePositionDictionary.decode("FC26","future",raw("3")).display());}
}
