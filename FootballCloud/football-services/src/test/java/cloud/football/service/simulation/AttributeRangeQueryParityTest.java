package cloud.football.service.simulation;

import cloud.football.contracts.ApiRequest;
import cloud.football.domain.DomainException;
import cloud.football.service.game.GameQueryProbe;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

/** Both real query entry points consume the same data and shared approved-attribute rules. */
public class AttributeRangeQueryParityTest {
 private static ApiRequest query(String... pairs){
  ApiRequest request=new ApiRequest();
  for(int i=0;i<pairs.length;i+=2)request.query.put(pairs[i],pairs[i+1]);
  return request;
 }
 private static Map<String,BigDecimal> attributes(Integer overall,Integer stamina){
  Map<String,BigDecimal> data=new HashMap<String,BigDecimal>();
  if(overall!=null)data.put("overallrating",BigDecimal.valueOf(overall));
  if(stamina!=null)data.put("stamina",BigDecimal.valueOf(stamina));
  return data;
 }
 private static boolean market(ApiRequest request,Map<String,BigDecimal> data){
  return new MarketFilters(request).matches(new MarketFilters.Candidate("same-id","GAME:same-id","Same player","same-club","Same club","league","GAME","UNKNOWN","AVAILABLE",data),false);
 }
 private static void parity(ApiRequest request,Integer overall,Integer stamina,boolean expected){
  Map<String,BigDecimal> data=attributes(overall,stamina);
  assertEquals("game",expected,GameQueryProbe.matches(request,data));
  assertEquals("market",expected,market(request,data));
 }
 private static void rejected(ApiRequest request,boolean game,String code){
  try{if(game)GameQueryProbe.matches(request,attributes(80,80));else market(request,attributes(80,80));fail("Accepted invalid range");}
  catch(DomainException expected){assertEquals(code,expected.code);}
 }
 @Test public void sameBoundedConditionsIncludeEndpointsAndRejectMissing(){
  ApiRequest request=query("ranges","[{\"code\":\"overallrating\",\"min\":75,\"max\":90},{\"code\":\"stamina\",\"min\":70,\"max\":99}]");
  parity(request,75,70,true);parity(request,90,99,true);parity(request,74,80,false);
  parity(request,80,69,false);parity(request,null,80,false);parity(request,80,null,false);
 }
 @Test public void singleLegacyBoundsAndEmptyQueryAreConsistent(){
  parity(query("attributeCode","stamina","minValue","0"),80,0,true);
  parity(query("attributeCode","stamina","minValue","0"),80,null,false);
  parity(query("attributeCode","stamina","maxValue","80"),80,80,true);
  parity(query("attributeCode","stamina","maxValue","80"),80,81,false);
  parity(query(),null,null,true);
  parity(query("ranges","[]"),null,null,true);
 }
 @Test public void duplicateRangesUseIntersectionInBothQueries(){
  ApiRequest request=query("ranges","[{\"code\":\"stamina\",\"min\":50,\"max\":90},{\"code\":\"stamina\",\"min\":70,\"max\":99}]");
  parity(request,80,70,true);parity(request,80,90,true);parity(request,80,69,false);parity(request,80,91,false);
 }
 @Test public void bothRejectMalformedInvertedAndUnapprovedConditions(){
  for(boolean game:new boolean[]{true,false}){
   rejected(query("ranges","not-json"),game,"INVALID_INPUT");
   rejected(query("ranges","{}"),game,"INVALID_INPUT");
   rejected(query("ranges","[{\"code\":\"stamina\",\"min\":90,\"max\":80}]"),game,"INVALID_INPUT");
   rejected(query("ranges","[{\"code\":\"stamina\",\"min\":\"80\",\"max\":90}]"),game,"INVALID_INPUT");
   rejected(query("ranges","[{\"code\":\"preferredfoot\",\"min\":0,\"max\":99}]"),game,"ATTRIBUTE_UNINTERPRETED");
   rejected(query("sortBy","preferredfoot"),game,"ATTRIBUTE_UNINTERPRETED");
   rejected(query("attributeCode","stamina","minValue","-1"),game,"INVALID_INPUT");
  }
 }
 @Test public void legacyCeilingAndJsonBoundsContractsRemainExplicitlyDifferent(){
  ApiRequest hundred=query("attributeCode","stamina","maxValue","100");
  assertTrue(GameQueryProbe.matches(hundred,attributes(80,99)));
  assertTrue(market(hundred,attributes(80,99)));
  rejected(query("attributeCode","overallrating","maxValue","100"),false,"INVALID_INPUT");
  ApiRequest single=query("ranges","[{\"code\":\"stamina\",\"min\":80}]");
  assertTrue(market(single,attributes(80,80)));
  rejected(single,true,"INVALID_INPUT");
  ApiRequest disjoint=query("ranges","[{\"code\":\"stamina\",\"min\":10,\"max\":20},{\"code\":\"stamina\",\"min\":30,\"max\":40}]");
  assertFalse(GameQueryProbe.matches(disjoint,attributes(80,15)));
  rejected(disjoint,false,"INVALID_INPUT");
 }
}
