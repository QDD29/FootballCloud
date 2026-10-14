package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_club_manager") public class ClubManager {
 @Id @Column(length=180) public String id;
 @Column(nullable=false,length=80) public String scenarioId,clubId,userId;
 public boolean active=true; @Version public long version;
}
