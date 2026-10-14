package cloud.football.persistence.real;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

@Entity @Table(name="real_player_match", indexes={@Index(name="ix_real_player_match_pub_match",columnList="publicationId,matchId"),@Index(name="ix_real_player_match_pub_player",columnList="publicationId,playerId")})
public class RealPlayerMatch {
    @Id @Column(length=180) public String id;
    @Column(nullable=false,length=90) public String publicationId;
    @Column(nullable=false,length=90) public String matchId;
    @Column(nullable=false,length=90) public String playerId;
    @Column(nullable=false,length=90) public String sourceGroupingTeamId;
    @Column(length=90) public String matchTeamId;
    @Column(nullable=false,length=30) public String attributionQuality;
    @Column(length=60) public String fplElement;
    public Integer minutes;
    public Integer starts;
    public Integer goals;
    public Integer fplAssists;
    public Integer ownGoals;
    public Integer yellowCards;
    public Integer redCards;
    public Integer saves;
    public Integer fplCleanSheets;
    @Lob public String rawJson;
    @Column(nullable=false,length=64) public String packageHash;
    @Column(nullable=false,length=300) public String sourcePath;
    public long logicalRow;
    @Column(nullable=false,length=50) public String parserVersion;
    @Column(nullable=false,length=50) public String definitionVersion;
    public RealPlayerMatch() { }
}
