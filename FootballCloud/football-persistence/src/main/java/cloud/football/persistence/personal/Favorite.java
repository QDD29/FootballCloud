package cloud.football.persistence.personal;
import javax.persistence.*;
@Entity @Table(name="usr_favorite",uniqueConstraints=@UniqueConstraint(columnNames={"ownerId","type","subjectId"})) public class Favorite {
 @Id @Column(length=80) public String id;
 @Column(length=80,nullable=false) public String ownerId;
 @Column(length=20,nullable=false) public String type;
 @Column(length=160,nullable=false) public String subjectId;
 @Column(length=120,nullable=false) public String dataVersion;
 public long createdAt;
}
