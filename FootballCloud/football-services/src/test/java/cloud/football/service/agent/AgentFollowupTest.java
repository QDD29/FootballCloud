package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.persistence.simulation.TradeClause;
import cloud.football.persistence.simulation.TradeObligation;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentFollowupTest {
 @Test public void installmentConfirmationRequiresUnpaidInstallment() {
  TradeObligation o=new TradeObligation();o.type="INSTALLMENT";o.status="PENDING";
  AgentTradeTools.payableInstallment(o);
  o.status="SETTLED";rejectInstallment(o);
  o.status="PENDING";o.type="BONUS";rejectInstallment(o);
 }
 @Test public void clauseConfirmationRequiresTriggeredPaymentAndCorrectDebtor() {
  TradeClause c=new TradeClause();c.type="BONUS";c.debtorClub="buyer";c.status="ACTIVE";
  rejectClause(c,"buyer");c.status="TRIGGERED_PENDING_SETTLEMENT";
  AgentTradeTools.payableClause(c,"buyer");rejectClause(c,"seller");
  c.type="SELL_ON";AgentTradeTools.payableClause(c,"buyer");
  c.status="SETTLED";rejectClause(c,"buyer");
  c.status="TRIGGERED_PENDING_SETTLEMENT";c.type="BUYBACK";rejectClause(c,"buyer");
 }
 private void rejectInstallment(TradeObligation o){try{AgentTradeTools.payableInstallment(o);fail("must reject non-payable obligation");}catch(DomainException e){assertEquals("TRANSFER_STATE_CONFLICT",e.code);}}
 private void rejectClause(TradeClause c,String club){try{AgentTradeTools.payableClause(c,club);fail("must reject non-payable clause");}catch(DomainException e){assertEquals("TRANSFER_STATE_CONFLICT",e.code);}}
}
