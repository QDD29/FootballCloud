package cloud.football.persistence.real;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.Table;

@Entity @Table(name="real_match", indexes={@Index(name="ix_real_match_pub_season",columnList="publicationId,seasonId"),@Index(name="ix_real_match_pub_team",columnList="publicationId,homeTeamId,awayTeamId")})
public class RealMatch {
    @Id @Column(length=180) public String id;
    @Column(nullable=false,length=90) public String publicationId;
    @Column(nullable=false,length=90) public String publicId;
    @Column(nullable=false,length=60) public String externalCode;
    @Column(nullable=false,length=90) public String seasonId;
    @Column(nullable=false,length=90) public String stageId;
    @Column(nullable=false,length=90) public String homeTeamId;
    @Column(nullable=false,length=90) public String awayTeamId;
    @Column(length=40) public String kickoffUtc;
    public Integer gameweek;
    public boolean finished;
    public Integer homeGoals;
    public Integer awayGoals;
    @Lob public String rawJson;
    @Column(nullable=false,length=64) public String packageHash;
    @Column(nullable=false,length=300) public String sourcePath;
    public long logicalRow;
    @Column(nullable=false,length=50) public String parserVersion;
    @Column(nullable=false,length=50) public String definitionVersion;
    public RealMatch() { }
}
