package cloud.football.persistence.real;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

@Entity @Table(name="real_player_season", indexes=@Index(name="ix_real_player_season_pub_player",columnList="publicationId,playerId"))
public class RealPlayerSeason {
    @Id @Column(length=180) public String id;
    @Column(nullable=false,length=90) public String publicationId;
    @Column(nullable=false,length=90) public String playerId;
    @Column(nullable=false,length=90) public String sourceGroupingTeamId;
    @Column(nullable=false,length=90) public String seasonId;
    public Integer plGoals;
    public Integer plGoalAssists;
    public Integer appearances;
    public Integer timePlayed;
    @Lob public String rawJson;
    @Column(nullable=false,length=64) public String packageHash;
    @Column(nullable=false,length=300) public String sourcePath;
    public long logicalRow;
    @Column(nullable=false,length=50) public String parserVersion;
    @Column(nullable=false,length=50) public String definitionVersion;
    public RealPlayerSeason() { }
}
