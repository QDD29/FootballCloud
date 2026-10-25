package cloud.football.service.simulation;

import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import static org.junit.Assert.*;

/** Exhaustive ordered 0..3 clause combinations, plus documented field boundaries. */
@RunWith(Parameterized.class)
public class TradeClauseMatrixTest {
 private final String name,type,raw;private final boolean accepted;
 public TradeClauseMatrixTest(String name,String type,String raw,boolean accepted){this.name=name;this.type=type;this.raw=raw;this.accepted=accepted;}
 @Parameterized.Parameters(name="{0}") public static Collection<Object[]> cases(){
  List<Object[]> rows=new ArrayList<Object[]>();List<ObjectNode> variants=new ArrayList<ObjectNode>();
  variants.add(clause("SELL_ON").put("percentage","10"));variants.add(clause("BUYBACK").put("amount","5"));variants.add(clause("FIRST_REFUSAL"));
  for(String condition:Arrays.asList("APPEARANCES","GOALS","ASSISTS","HONOUR"))variants.add(clause("BONUS").put("amount","1").put("conditionType",condition).put("threshold","1"));
  for(String buyout:Arrays.asList("OPTIONAL","MANDATORY"))variants.add(clause("BUYOUT").put("amount","5").put("buyoutType",buyout));
  for(String trade:Arrays.asList("PERMANENT","LOAN")){
   combinations(rows,variants,trade,Json.MAPPER.createArrayNode(),0);
   for(ObjectNode v:variants){
    ArrayNode four=Json.MAPPER.createArrayNode().add(v).add(v).add(v).add(v);add(rows,"four-"+v.toString(),trade,four,false);
    ObjectNode unknown=v.deepCopy();unknown.put("unrecognized",true);single(rows,"unknown-field",trade,unknown,false);
    for(String key:Arrays.asList("type","amount","percentage","threshold","conditionType","buyoutType"))if(v.has(key)){
     ObjectNode missing=v.deepCopy();missing.remove(key);single(rows,"missing-"+key,trade,missing,false);
     ObjectNode nil=v.deepCopy();nil.putNull(key);single(rows,"null-"+key,trade,nil,false);
     ObjectNode number=v.deepCopy();number.put(key,1);single(rows,"non-text-"+key,trade,number,false);
    }
   }
  }
  for(String condition:Arrays.asList("APPEARANCES","GOALS","ASSISTS","HONOUR")){
   for(String threshold:Arrays.asList("1","1.00","10000","0","-1","1.01","10001","NaN","","1.001"))single(rows,"threshold-"+condition+"-"+threshold,"PERMANENT",clause("BONUS").put("conditionType",condition).put("threshold",threshold).put("amount","0.01"),Arrays.asList("1","1.00","10000").contains(threshold));
  }
  for(String percent:Arrays.asList("0.01","39.99","40","40.00","0","-0.01","40.01","0.001","NaN",""))single(rows,"percentage-"+percent,"PERMANENT",clause("SELL_ON").put("percentage",percent),Arrays.asList("0.01","39.99","40","40.00").contains(percent));
  for(String kind:Arrays.asList("BONUS","BUYBACK","BUYOUT"))for(String amount:Arrays.asList("0.01","12345.67","9999999999999999.99","0","-1","0.001","10000000000000000","NaN","")){
   ObjectNode n=clause(kind).put("amount",amount);if("BONUS".equals(kind))n.put("conditionType","GOALS").put("threshold","1");if("BUYOUT".equals(kind))n.put("buyoutType","OPTIONAL");
   single(rows,"money-"+kind+"-"+amount,"LOAN",n,Arrays.asList("0.01","12345.67","9999999999999999.99").contains(amount));
  }
  for(String raw:Arrays.asList("{}","null","[null]","[1]","[{}]","[","[{\"type\":\"UNKNOWN\"}]"))rows.add(new Object[]{"malformed-"+raw,"LOAN",raw,false});
  single(rows,"unknown-condition","PERMANENT",clause("BONUS").put("conditionType","WINS").put("threshold","1").put("amount","1"),false);
  single(rows,"unknown-buyout","LOAN",clause("BUYOUT").put("buyoutType","AUTO").put("amount","1"),false);
  return rows;
 }
 private static ObjectNode clause(String type){return Json.MAPPER.createObjectNode().put("type",type);}
 private static void single(List<Object[]> rows,String name,String type,ObjectNode n,boolean ok){add(rows,name,type,Json.MAPPER.createArrayNode().add(n),ok);}
 private static void add(List<Object[]> rows,String name,String type,ArrayNode n,boolean ok){rows.add(new Object[]{name+"-"+type+"-"+rows.size(),type,n.toString(),ok});}
 private static void combinations(List<Object[]> rows,List<ObjectNode> variants,String type,ArrayNode n,int length){
  Set<String> keys=new HashSet<String>();boolean ok=true;
  for(com.fasterxml.jackson.databind.JsonNode c:n){String k=c.path("type").asText();if("BUYOUT".equals(k)&&!"LOAN".equals(type))ok=false;if("BONUS".equals(k))k+=":"+c.path("conditionType").asText();if(!keys.add(k))ok=false;}
  add(rows,"combination-"+length,type,n,ok);if(length==3)return;
  for(ObjectNode c:variants){ArrayNode next=n.deepCopy();next.add(c);combinations(rows,variants,type,next,length+1);}
 }
 @Test public void validatesDocumentedCombination(){
  try{List<TradeExtrasRules.ClauseSpec> result=TradeExtrasRules.clauses(raw,type);assertTrue(name+" must be rejected: "+raw,accepted);assertEquals(Json.MAPPER.readTree(raw).size(),result.size());}
  catch(DomainException e){assertFalse(name+" rejected valid combination: "+e.getMessage(),accepted);assertEquals("INVALID_INPUT",e.code);}
  catch(java.io.IOException e){throw new AssertionError(e);}
 }
}
