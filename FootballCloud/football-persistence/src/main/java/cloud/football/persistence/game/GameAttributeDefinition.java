package cloud.football.persistence.game;
import javax.persistence.*;
@Entity @Table(name="game_attribute_definition",uniqueConstraints=@UniqueConstraint(columnNames={"dictionary_version","raw_code"}))
public class GameAttributeDefinition {
 @Id @Column(name="definition_id",length=150) public String definitionId;
 @Column(name="dictionary_version",length=40,nullable=false) public String dictionaryVersion;
 @Column(name="raw_code",length=100,nullable=false) public String rawCode;
 @Column(name="display_name",length=160,nullable=false) public String displayName;
 @Column(name="attribute_group",length=50) public String attributeGroup;
 @Column(name="value_type",length=30,nullable=false) public String valueType;
 @Column(name="unit",length=40) public String unit;
 @Column(name="applies_to",length=30,nullable=false) public String appliesTo;
 @Column(name="interpretation_status",length=20,nullable=false) public String interpretationStatus;
 @Column(name="interpretation_evidence",length=300) public String interpretationEvidence;
}
