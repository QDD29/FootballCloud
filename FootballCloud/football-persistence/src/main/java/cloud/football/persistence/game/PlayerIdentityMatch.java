package cloud.football.persistence.game;
import javax.persistence.*;
@Entity @Table(name="player_identity_match",indexes={@Index(columnList="game_player_id,status"),@Index(columnList="real_player_id,status")})
public class PlayerIdentityMatch {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(name="game_player_id",length=80,nullable=false) public String gamePlayerId;
 @Column(name="real_player_id",length=80,nullable=false) public String realPlayerId;
 @Column(name="status",length=20,nullable=false) public String status;
 @Column(name="evidence",length=1000) public String evidence;
 @Column(name="reviewer_id",length=80) public String reviewerId;
 @Column(name="mapping_version",length=100,nullable=false) public String mappingVersion;
 @Column(name="reviewed_at",length=30) public String reviewedAt;
 @Version public long version;
}
