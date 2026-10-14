package cloud.football.persistence.catalog;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerSearchAliasesTest {
    @Test public void publicNamesResolveToRealSourceIdentity() {
        assertTrue(PlayerSearchAliases.matchingIds("Casemiro").contains("REAL:PL:PLAYER:61256"));
        assertTrue(PlayerSearchAliases.matchingIds("Morato").contains("REAL:PL:PLAYER:485047"));
        assertTrue(PlayerSearchAliases.matchingIds("Beto").contains("REAL:PL:PLAYER:486385"));
        assertTrue(PlayerSearchAliases.matchingIds("Savinho").contains("REAL:PL:PLAYER:510281"));
    }
    @Test public void accentsPunctuationAndCaseDoNotHidePlayers() {
        assertEquals(PlayerSearchAliases.matchingIds("Savio Moreira"),PlayerSearchAliases.matchingIds("SÁVIO-MOREIRA"));
        assertFalse(PlayerSearchAliases.matchingIds("Sávio Moreira").isEmpty());
    }
    @Test public void emptyAndUnknownQueriesDoNotExpandIdentityScope() {
        assertTrue(PlayerSearchAliases.matchingIds(null).isEmpty());
        assertTrue(PlayerSearchAliases.matchingIds("---").isEmpty());
        assertTrue(PlayerSearchAliases.matchingIds("nonexistentplayerxyz").isEmpty());
        for(String id:PlayerSearchAliases.matchingIds("a"))assertTrue(id.startsWith("REAL:PL:PLAYER:"));
    }
}
