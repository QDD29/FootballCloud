package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_transfer") public class Transfer {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,unique=true,length=80) public String offerId;
 @Column(nullable=false,length=80) public String scenarioId,playerId,fromClub,toClub;
 @Column(length=120) public String fromLeague,toLeague;
 @Column(nullable=false,length=20) public String type;
 @Column(precision=18,scale=2) public java.math.BigDecimal fee;
 @Column(length=3) public String currency="GBP";
 public long completedAt,recordedAt;
}
