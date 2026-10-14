package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_offer") public class TransferOffer {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,playerId,fromClub,toClub;
 @Column(nullable=false,length=20) public String type,status;
 @Column(precision=18,scale=2) public java.math.BigDecimal fee;
 @Column(length=3) public String currency="GBP";
 public long expiresAt; public Long loanEndAt;
 @Version public long version;
}
