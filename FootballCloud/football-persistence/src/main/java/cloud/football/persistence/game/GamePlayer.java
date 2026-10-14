package cloud.football.persistence.game;
import javax.persistence.*;
@Entity @Table(name="game_player")
public class GamePlayer {
 @Id @Column(name="game_player_id",length=80) public String gamePlayerId;
 @Column(name="source_player_id",length=30,nullable=false,unique=true) public String sourcePlayerId;
 @Column(name="display_name",length=240,nullable=false) public String name;
}
