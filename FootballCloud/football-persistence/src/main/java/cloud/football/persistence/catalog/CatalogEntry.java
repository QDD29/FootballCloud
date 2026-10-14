package cloud.football.persistence.catalog;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;

/** Versioned directory subject; kind is COMPETITION, SEASON, STAGE, TEAM or PLAYER. */
@Entity @Table(name="catalog_entry", indexes={@Index(name="ix_catalog_entry_pub_kind",columnList="publicationId,kind"),@Index(name="ix_catalog_entry_parent",columnList="publicationId,parentId")})
public class CatalogEntry {
    @Id @Column(length=180) public String id;
    @Column(nullable=false,length=90) public String publicationId;
    @Column(nullable=false,length=90) public String publicId;
    @Column(nullable=false,length=20) public String kind;
    @Column(nullable=false,length=200) public String name;
    @Column(length=180) public String parentId;
    @Column(length=90) public String sourceId;
    @Column(length=100) public String region;
    @Column(length=60) public String type;
    @Column(length=100) public String aliases;
    @Column(length=100) public String position;
    @Column(length=100) public String nationality;
    @Column(length=30) public String coverage;
    public Boolean standingsApplicable;
    @Column(length=40) public String startDate;
    @Column(length=40) public String endDate;
    @Column(nullable=false,length=64) public String packageHash;
    @Column(nullable=false,length=300) public String sourcePath;
    public long logicalRow;
    @Column(length=300) public String evidenceRef;
    @Column(nullable=false,length=50) public String parserVersion;
    public CatalogEntry() { }
}
