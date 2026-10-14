package cloud.football.persistence.game;
import javax.persistence.*;
@Entity @Table(name="game_team")
public class GameTeam {
 @Id @Column(name="game_team_id",length=80) public String gameTeamId;
 @Column(name="source_team_id",length=30,nullable=false,unique=true) public String sourceTeamId;
 @Column(name="display_name",length=240,nullable=false) public String name;
}
