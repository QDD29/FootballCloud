package cloud.football.persistence.catalog;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Table;

@Entity @Table(name="catalog_source")
public class CatalogSource {
    @Id @Column(length=180) public String id;
    @Column(nullable=false,length=90) public String publicationId;
    @Column(nullable=false,length=90) public String sourceId;
    @Lob public String rawJson;
    @Column(nullable=false,length=64) public String packageHash;
    @Column(nullable=false,length=300) public String sourcePath;
    public long logicalRow;
    @Column(nullable=false,length=50) public String parserVersion;
    public CatalogSource() { }
}
