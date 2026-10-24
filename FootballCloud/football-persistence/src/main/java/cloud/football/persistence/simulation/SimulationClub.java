package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_club") public class SimulationClub {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(nullable=false,length=160) public String sourceTeamId,name;
 @Column(length=120) public String leagueId,seasonId;
 @Column(length=30) public String personality;
}
