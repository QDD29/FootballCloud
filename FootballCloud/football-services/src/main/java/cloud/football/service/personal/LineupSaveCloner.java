package cloud.football.service.personal;

import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.persistence.simulation.*;
import cloud.football.persistence.agent.BuyNegotiation;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import javax.persistence.Id;
import javax.persistence.Version;
import java.lang.reflect.*;
import java.util.*;

/** Explicit snapshot coverage; additions to simulation persistence must extend this list and its test. */
public final class LineupSaveCloner {
 public static final List<Class<?>> SNAPSHOT_TYPES=Collections.unmodifiableList(Arrays.<Class<?>>asList(
  SimulationClub.class,SimulationPlayer.class,Registration.class,MembershipHistory.class,
  TransferOffer.class,Transfer.class,LoanAgreement.class,TransferEvent.class,ShortlistEntry.class,
  CommandReceipt.class,FinanceAccount.class,FinanceEntry.class,TradeObligation.class,
  OfferTerms.class,SimulationPlayerProfile.class,OfferAsset.class,OfferRevision.class,
  PlayerContract.class,TradeClause.class,BuyNegotiation.class,TrainingSession.class,TrainingBonus.class,InjuryRecord.class));
 // Scenario is copied by the service. Permissions and selected context are recreated for the owner only.
 public static final List<Class<?>> SPECIAL_TYPES=Collections.unmodifiableList(Arrays.<Class<?>>asList(
  Scenario.class,ClubManager.class,TradeContext.class));
 private static final Set<String> EXTERNAL=new HashSet<String>(Arrays.asList(
  "ownerId","userId","actorId","createdBy","subjectRef","identityKey","sourceTeamId","evidenceRef",
  "catalogPublicationId","gameSnapshotId","identityMappingVersion","requestId","idempotencyKey",
  "requestHash","name","displayName","reason","note","initializationEvidence","source"));
 private LineupSaveCloner() {}
 public static Field idField(Class<?> type) { for(Field f:type.getFields())if(f.isAnnotationPresent(Id.class))return f;throw new IllegalStateException("No @Id: "+type); }
 public static String entityId(Object entity) {try{return (String)idField(entity.getClass()).get(entity);}catch(IllegalAccessException e){throw new IllegalStateException(e);} }
 /** Allocate all keys first, including keys shared by registration, terms, contracts, and finance. */
 public static Map<String,String> allocate(Collection<?> entities,String oldScenario,String newScenario,String oldPlan,String newPlan) {
  Map<String,String> ids=new LinkedHashMap<String,String>();ids.put(oldScenario,newScenario);ids.put(oldPlan,newPlan);
  for(Object e:entities)if(!(e instanceof CommandReceipt)) {
   String old=entityId(e);if(!ids.containsKey(old))ids.put(old,"copy-"+UUID.randomUUID());
  }
  // Buyout transfers have a synthetic unique offerId, without a TransferOffer row.
  for(Object e:entities)if(e instanceof LoanAgreement){String old=entityId(e);ids.put("buyout-"+old,"buyout-"+reference(old,ids));}
  for(Object e:entities)if(e instanceof CommandReceipt)ids.put(entityId(e),Passwords.digest("COPY|"+newScenario+"|"+entityId(e)));
  for(Object e:entities)if(e instanceof ShortlistEntry) {ShortlistEntry shortlist=(ShortlistEntry)e;ids.put(shortlist.id,reference(shortlist.actingClub,ids)+"|"+reference(shortlist.playerId,ids));}
  for(Object e:entities)if(e instanceof TrainingBonus) {TrainingBonus bonus=(TrainingBonus)e;if(bonus.playerId!=null&&bonus.attributeCode!=null)ids.put(bonus.id,TrainingBonus.key(newScenario,reference(bonus.playerId,ids),bonus.attributeCode));}
  return ids;
 }
 public static String reference(String value,Map<String,String> ids) {return value==null?null:ids.containsKey(value)?ids.get(value):value;}
 public static JsonNode remapJson(JsonNode node,Map<String,String> ids) {
  if(node.isTextual()) {
   String value=node.asText();String mapped=reference(value,ids);
   // Historical receipt responses occasionally contain another JSON document as a string.
   if(mapped.equals(value)&&(value.startsWith("{")||value.startsWith("["))) {
    try{return new TextNode(remapJson(Json.MAPPER.readTree(value),ids).toString());}catch(Exception ignored){return node.deepCopy();}
   }
   return new TextNode(mapped);
  }
  if(node.isArray()) {ArrayNode out=Json.MAPPER.createArrayNode();for(JsonNode child:node)out.add(remapJson(child,ids));return out;}
  if(node.isObject()) {ObjectNode out=Json.MAPPER.createObjectNode();Iterator<Map.Entry<String,JsonNode>> fields=node.fields();while(fields.hasNext()){Map.Entry<String,JsonNode> field=fields.next();out.set(reference(field.getKey(),ids),EXTERNAL.contains(field.getKey())?field.getValue().deepCopy():remapJson(field.getValue(),ids));}return out;}
  return node.deepCopy();
 }
 public static String json(String value,Map<String,String> ids) {
  if(value==null||value.trim().isEmpty())return value;
  try{return remapJson(Json.MAPPER.readTree(value),ids).toString();}
  catch(Exception e){throw new DomainException("DATASET_INVALID","存档包含无法复制的JSON，未创建新存档");}
 }

 static List<Object> copySnapshot(List<Object> source, Map<String, String> ids, String newScenario) {
  List<Object> snapshot = new ArrayList<>();
  for (Object entity : source) {
   snapshot.add(copy(entity, ids, newScenario));
  }
  return snapshot;
 }

 public static Object copy(Object source,Map<String,String> ids,String newScenario) {
  try {
   Object target=source.getClass().newInstance();
   for(Field field:source.getClass().getFields()) {
    if(Modifier.isStatic(field.getModifiers()))continue;
    Object value=field.get(source);
    if(field.isAnnotationPresent(Version.class)){field.set(target,0L);continue;}
    field.set(target, copyValue(field.getName(), value, ids));
   }
   prepareCopiedState(target, newScenario);
   return target;
  }catch(ReflectiveOperationException e){throw new IllegalStateException("Cannot copy "+source.getClass().getName(),e);}
 }

 private static Object copyValue(String field, Object value, Map<String, String> ids) {
  if (!(value instanceof String) || EXTERNAL.contains(field)) {
   return value;
  }
  String text = (String) value;
  if (field.endsWith("Json") || field.equals("eventPayload")) {
   return json(text, ids);
  }
  if (field.equals("commandType")) {
   for (Map.Entry<String, String> id : ids.entrySet()) {
    if (text.endsWith(":" + id.getKey())) {
     return text.substring(0, text.length() - id.getKey().length()) + id.getValue();
    }
   }
   return text;
  }
  return reference(text, ids);
 }

 private static void prepareCopiedState(Object target, String newScenario) {
  if (target instanceof TrainingSession) {
   TrainingSession session = (TrainingSession) target;
   if (session.activeKey != null) {
    session.activeKey = session.scenarioId + "|" + session.playerId;
   }
  }
  if (target instanceof CommandReceipt) {
   // 保留历史回执，但使用归档摘要防止在新存档重放旧命令。
   CommandReceipt receipt = (CommandReceipt) target;
   receipt.requestHash = archivedHash(newScenario, receipt.requestHash);
  }
  if (target instanceof BuyNegotiation) {
   BuyNegotiation negotiation = (BuyNegotiation) target;
   negotiation.sourceRunId = null;
   negotiation.leaseId = null;
   negotiation.leaseUntil = 0;
   negotiation.approvalId = null;
   negotiation.approvalHash = null;
   negotiation.approvalUntil = 0;
   negotiation.settingsFingerprint = null;
   negotiation.control = "PAUSED";
   negotiation.requestHash = archivedHash(newScenario, negotiation.requestHash);
  }
 }

 private static String archivedHash(String scenario, String hash) {
  return Passwords.digest("ARCHIVED_COPY|" + scenario + "|" + hash);
 }
}
