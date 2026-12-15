package cloud.football.persistence.club;

import javax.persistence.*;

@Entity @Table(name="club_recommendation")
public class ClubRecommendation {
    @Id @Column(length=80) public String id;
    @Column(length=80,nullable=false) public String clubId, recommenderId;
    @Column(length=120,nullable=false) public String releaseId;
    @Column(length=90,nullable=false) public String playerId;
    @Column(length=240,nullable=false) public String playerName;
    @Column(length=12,nullable=false) public String sourceType;
    @Column(length=500,nullable=false) public String reason;
    @Column(length=16,nullable=false) public String status;
    public long createdAt;
    @Column(length=80) public String reviewerId;
    public Long reviewedAt;
}
