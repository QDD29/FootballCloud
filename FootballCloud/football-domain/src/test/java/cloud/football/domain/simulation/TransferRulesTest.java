package cloud.football.domain.simulation;
import org.junit.Test;import static org.junit.Assert.*;import java.math.BigDecimal;
public class TransferRulesTest {
 @Test public void explicitFreeFee(){assertEquals(new BigDecimal("0.00"),TransferRules.fee("0"));}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesNegative(){TransferRules.fee("-1");}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesFractionalPence(){TransferRules.fee("1.001");}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesReserved(){TransferRules.ownership("a","a",null,"other","offer");}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesLoanResale(){TransferRules.ownership("a","a","loan",null,"offer");}
 @Test(expected=cloud.football.domain.DomainException.class)public void draftCannotComplete(){TransferRules.state("DRAFT","ACCEPTED");}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesRewind(){TransferRules.clock(100,99);}
 @Test(expected=cloud.football.domain.DomainException.class)public void rejectsUnknownOwnership(){TransferRules.ownership("a",null,null,null,"offer");}
}
