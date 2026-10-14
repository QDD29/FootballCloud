package cloud.football.persistence.game;
import javax.persistence.*;
@Entity @Table(name="game_snapshot")
public class GameSnapshot {
 @Id @Column(name="snapshot_id",length=120) public String snapshotId;
 @Column(name="package_hash",length=64,nullable=false) public String packageHash;
 @Column(name="product",length=20,nullable=false) public String product;
 @Column(name="game_date",length=10,nullable=false) public String gameDate;
 @Column(name="export_batch",length=40,nullable=false) public String exportBatch;
 @Column(name="game_build",length=80) public String gameBuild;
 @Column(name="dictionary_version",length=40,nullable=false) public String dictionaryVersion;
 @Column(name="imported_at",length=30,nullable=false) public String importedAt;
 @Column(name="player_count",nullable=false) public int playerCount;
 @Column(name="team_count",nullable=false) public int teamCount;
 @Column(name="status",length=20,nullable=false) public String status;
}
