package cloud.football.persistence.simulation;

import javax.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="sim_obligation") public class TradeObligation {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,clubId;
 @Column(length=80) public String offerId,transferId,clauseId;
 @Column(nullable=false,length=30) public String type,status;
 @Column(nullable=false,precision=18,scale=2) public BigDecimal amount;
 public int sequenceNumber;
 public Long dueAt,settledAt;
 public long createdAt;
 @Version public long version;
}
