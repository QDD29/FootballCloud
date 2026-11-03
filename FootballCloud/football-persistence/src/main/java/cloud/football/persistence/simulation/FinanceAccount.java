package cloud.football.persistence.simulation;

import javax.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="sim_finance_account") public class FinanceAccount {
 @Id @Column(length=80) public String clubId;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(nullable=false,precision=18,scale=2) public BigDecimal cashBalance=BigDecimal.ZERO;
 @Column(nullable=false,precision=18,scale=2) public BigDecimal initialBalance=BigDecimal.ZERO;
 @Column(nullable=false,precision=18,scale=2) public BigDecimal reservedObligations=BigDecimal.ZERO;
 public long initializedAt;
 public Long firstSettlementAt;
 @Column(length=30) public String budgetOrigin="SIMULATED";
 @Version public long version;
}
