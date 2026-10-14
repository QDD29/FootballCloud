package cloud.football.persistence.game;
import javax.persistence.*;
@Entity @Table(name="game_roster_snapshot",uniqueConstraints=@UniqueConstraint(columnNames={"snapshot_id","game_player_id"}))
public class GameRosterSnapshot {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(name="snapshot_id",length=120,nullable=false) public String snapshotId;
 @Column(name="game_player_id",length=80,nullable=false) public String gamePlayerId;
 @Column(name="game_team_id",length=80,nullable=false) public String gameTeamId;
 @Column(name="game_date",length=10,nullable=false) public String gameDate;
 @Lob @Column(name="raw_json",nullable=false) public String rawJson;
 @Column(name="source_path",length=500,nullable=false) public String sourcePath;
 @Column(name="source_row_number",nullable=false) public int sourceRowNumber;
}
