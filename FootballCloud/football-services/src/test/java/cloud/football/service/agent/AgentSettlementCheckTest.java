package cloud.football.service.agent;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentSettlementCheckTest {
 private ObjectNode snapshot(){return (ObjectNode)AgentModelGateway.parse("{\"clubId\":\"buyer\",\"finance\":{\"cashBalance\":100,\"reservedObligations\":20},\"counterpartyFinance\":null,\"registration\":{\"owningClub\":\"seller\",\"reservedOfferId\":\"offer\"},\"exchangeRegistrations\":[],\"target\":{\"id\":\"offer\",\"fromClub\":\"seller\",\"toClub\":\"buyer\",\"fee\":\"70.00\",\"terms\":{\"upfrontAmount\":\"10.00\",\"installments\":[{\"amount\":\"60.00\"}],\"signingFee\":\"6.00\",\"agentFee\":\"4.00\",\"clauses\":[]}}}");}
 @Test public void exactAvailableBudgetIncludesInstallmentsAndFees(){assertNull(AgentSettlementCheck.check(snapshot()));}
 @Test public void onePennyShortIncludesExistingReservations(){ObjectNode s=snapshot();((ObjectNode)s.path("finance")).put("cashBalance","99.99");ObjectNode result=AgentSettlementCheck.check(s);assertEquals("INSUFFICIENT_BUDGET",result.path("code").asText());assertEquals("0.01",result.path("shortfall").asText());assertEquals("60.00",result.path("futureCommitment").asText());}
 @Test public void mandatoryBuyoutReservesButConditionalBonusDoesNot(){ObjectNode s=snapshot();((ObjectNode)s.path("target").path("terms")).putArray("clauses").addObject().put("type","BONUS").put("amount","1000.00");assertNull(AgentSettlementCheck.check(s));((ObjectNode)s.path("target").path("terms")).putArray("clauses").addObject().put("type","BUYOUT").put("buyoutType","MANDATORY").put("amount","1.00");assertEquals("1.00",AgentSettlementCheck.check(s).path("shortfall").asText());}
 @Test public void missingOwnBudgetDoesNotReceiveAiDefault(){ObjectNode s=snapshot();s.putNull("finance");assertEquals("BUDGET_UNINITIALIZED",AgentSettlementCheck.check(s).path("code").asText());}
 @Test public void reverseCashStillChecksBuyersSigningFees(){ObjectNode s=snapshot();((ObjectNode)s.path("target").path("terms")).put("cashPayerClub","seller");((ObjectNode)s.path("finance")).put("cashBalance",29);assertEquals("1.00",AgentSettlementCheck.check(s).path("shortfall").asText());}
 @Test public void actualCounterpartyBudgetIsChecked(){ObjectNode s=snapshot();s.put("clubId","seller");s.set("counterpartyFinance",s.path("finance").deepCopy());((ObjectNode)s.path("counterpartyFinance")).put("cashBalance",99);assertEquals("buyer",AgentSettlementCheck.check(s).path("clubId").asText());}
 @Test public void anotherOffersReservationOrLoanCannotBeReused(){for(String field:new String[]{"reservedOfferId","activeLoanId","owningClub"}){ObjectNode s=snapshot();((ObjectNode)s.path("registration")).put(field,"other");assertEquals("PLAYER_RESERVED",AgentSettlementCheck.check(s).path("code").asText());}}
 @Test public void sharedExchangeAssetCannotBeConfirmedAfterItMovesOrIsReserved(){for(String field:new String[]{"reservedOfferId","activeLoanId","owningClub"}){ObjectNode s=snapshot();ObjectNode reg=s.putArray("exchangeRegistrations").addObject().put("owningClub","buyer");reg.put(field,"other");assertEquals("PLAYER_RESERVED",AgentSettlementCheck.check(s).path("code").asText());}}
 @Test public void serverConfirmedFreeAgentHasNoOwner(){ObjectNode s=snapshot();((ObjectNode)s.path("target")).put("fromClub","SIMULATION:FREE_AGENT");((ObjectNode)s.path("registration")).putNull("owningClub");assertNull(AgentSettlementCheck.check(s));}
}
