package cloud.football.persistence.simulation;

import javax.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="sim_finance_entry") public class FinanceEntry {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,clubId;
 @Column(length=80) public String offerId,transferId,actorId,obligationId;
 @Column(nullable=false,length=30) public String type;
 @Column(nullable=false,precision=18,scale=2) public BigDecimal amount,balanceAfter;
 @Column(precision=18,scale=2) public BigDecimal balanceBefore;
 @Column(length=80) public String idempotencyKey;
 @Column(length=1000) public String reason;
 public long recordedAt;
}
