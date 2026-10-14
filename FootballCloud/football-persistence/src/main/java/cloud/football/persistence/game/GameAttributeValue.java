package cloud.football.persistence.game;
import java.math.BigDecimal;
import javax.persistence.*;
@Entity @Table(name="game_attribute_value",uniqueConstraints=@UniqueConstraint(columnNames={"snapshot_id","game_player_id","definition_id"}),indexes={@Index(columnList="snapshot_id,definition_id,numeric_value")})
public class GameAttributeValue {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(name="snapshot_id",length=120,nullable=false) public String snapshotId;
 @Column(name="game_player_id",length=80,nullable=false) public String gamePlayerId;
 @Column(name="definition_id",length=150,nullable=false) public String definitionId;
 @Column(name="raw_value",length=2000) public String rawValue;
 @Column(name="numeric_value",precision=16,scale=4) public BigDecimal numericValue;
 @Column(name="quality",length=30,nullable=false) public String quality;
 @Column(name="source_path",length=500,nullable=false) public String sourcePath;
 @Column(name="source_row_number",nullable=false) public int sourceRowNumber;
 @Column(name="rule_version",length=40,nullable=false) public String ruleVersion;
}
