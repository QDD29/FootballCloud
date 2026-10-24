package cloud.football.persistence.simulation;

import javax.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="sim_trade_clause") public class TradeClause {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,transferId;
 @Column(nullable=false,length=30) public String type,status;
 @Column(length=80) public String beneficiaryClub,debtorClub,triggerEventId;
 @Column(length=80) public String triggeredByTransferId;
 @Column(precision=18,scale=2) public BigDecimal amount,percentage,threshold;
 @Column(length=80) public String conditionType;
 @Lob public String termsJson;
 public long createdAt;
 public Long settledAt;
 @Version public long version;
}
