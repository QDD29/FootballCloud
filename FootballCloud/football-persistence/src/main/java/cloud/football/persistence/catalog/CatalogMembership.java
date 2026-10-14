package cloud.football.persistence.catalog;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

@Entity @Table(name="catalog_membership", indexes={@Index(name="ix_catalog_member_pub_team",columnList="publicationId,teamId"),@Index(name="ix_catalog_member_pub_player",columnList="publicationId,playerId")})
public class CatalogMembership {
    @Id @Column(length=180) public String id;
    @Column(nullable=false,length=90) public String publicationId;
    @Column(nullable=false,length=90) public String playerId;
    @Column(nullable=false,length=90) public String teamId;
    @Column(nullable=false,length=90) public String seasonId;
    @Column(nullable=false,length=40) public String associationType;
    @Column(length=40) public String observedAt;
    @Column(length=40) public String validFrom;
    @Column(length=40) public String validTo;
    @Column(length=300) public String evidenceRef;
    @Column(nullable=false,length=64) public String packageHash;
    @Column(nullable=false,length=300) public String sourcePath;
    public long logicalRow;
    @Column(nullable=false,length=50) public String parserVersion;
    public CatalogMembership() { }
}
