package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_shortlist") public class ShortlistEntry {
 @Id @Column(length=180) public String id;
 @Column(nullable=false,length=80) public String scenarioId,actingClub,playerId;
 @Column(length=1000) public String note;
}
