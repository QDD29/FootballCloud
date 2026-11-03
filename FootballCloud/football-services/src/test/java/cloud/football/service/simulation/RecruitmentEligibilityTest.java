package cloud.football.service.simulation;
import cloud.football.persistence.simulation.Registration;
import org.junit.Test;
import static org.junit.Assert.*;
public class RecruitmentEligibilityTest {
 @Test public void excludeOwnedAndBorrowedPlayersEvenIfTheirPlayingClubDiffers(){Registration r=new Registration();r.owningClub="mine";r.playingClub="other";assertFalse(ScenarioServiceBean.recruitmentEligible(r,"mine","AVAILABLE"));r.owningClub="other";r.playingClub="mine";assertFalse(ScenarioServiceBean.recruitmentEligible(r,"mine","AVAILABLE"));}
 @Test public void onlyUnreservedAvailableOrExplicitFreeAgentsCanBeCandidates(){Registration r=new Registration();r.owningClub=r.playingClub="other";assertTrue(ScenarioServiceBean.recruitmentEligible(r,"mine","AVAILABLE"));r.reservedOfferId="offer";assertFalse(ScenarioServiceBean.recruitmentEligible(r,"mine","AVAILABLE"));r.reservedOfferId=null;r.activeLoanId="loan";assertFalse(ScenarioServiceBean.recruitmentEligible(r,"mine","AVAILABLE"));r.activeLoanId=null;r.owningClub=r.playingClub=null;assertFalse(ScenarioServiceBean.recruitmentEligible(r,"mine","PENDING_REVIEW"));assertTrue(ScenarioServiceBean.recruitmentEligible(r,"mine","FREE_AGENT"));}
}
