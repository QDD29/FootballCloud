package cloud.football.persistence.simulation;

import javax.persistence.*;

@Entity @Table(name="sim_trade_context") public class TradeContext {
 @Id @Column(length=64) public String id;
 @Column(nullable=false,length=80) public String scenarioId,clubId,ownerId,lineupId;
 public long selectedAt;
 @Version public long version;
}
