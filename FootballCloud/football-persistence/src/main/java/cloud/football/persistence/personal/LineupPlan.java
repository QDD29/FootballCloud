package cloud.football.persistence.personal;
import javax.persistence.*;
@Entity @Table(name="usr_lineup") public class LineupPlan {
 @Id @Column(length=80) public String id;
 @Column(length=80,nullable=false) public String ownerId,workspaceId;
 @Column(length=150,nullable=false) public String name;
 @Column(length=12,nullable=false) public String contextType;
 @Column(length=120,nullable=false) public String contextId;
 @Column(length=80) public String actingClub;
 @Column(length=15,nullable=false) public String formation;
 @Lob @Column(columnDefinition="LONGTEXT") public String slotsJson;
 @Column(length=1000) public String note;
 @Version public long version;
}
