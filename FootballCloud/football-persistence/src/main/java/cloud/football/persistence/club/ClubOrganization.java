package cloud.football.persistence.club;

import javax.persistence.*;

@Entity @Table(name="club_organization")
public class ClubOrganization {
    // The membership key is separate from every personal workspace.
    @Id @Column(length=80) public String id;
    @Column(length=80,nullable=false) public String name;
    public long createdAt;
}
