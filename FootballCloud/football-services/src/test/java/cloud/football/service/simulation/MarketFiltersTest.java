package cloud.football.service.simulation;

import cloud.football.contracts.ApiRequest;
import cloud.football.domain.DomainException;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarketFiltersTest {
 @Test public void trainableAttributesAcceptOneHundredButOverallRemainsNinetyNine(){
  MarketFilters.Candidate trained=player("t","T","Club","ST",99,100,80);
  MarketFilters.Candidate baseline=player("b","B","Club","ST",99,99,80);
  assertTrue(new MarketFilters(query("attributeCode","shortpassing","minValue","100")).matches(trained,false));
  assertFalse(new MarketFilters(query("ranges","[{\"code\":\"shortpassing\",\"min\":100}]")).matches(baseline,false));
  assertTrue(new MarketFilters(query("ranges","[{\"code\":\"shortpassing\",\"min\":100}]")).matches(trained,false));
  for(ApiRequest request:Arrays.asList(query("overallMin","100"),query("ranges","[{\"code\":\"overallrating\",\"max\":100}]"))){
   try{new MarketFilters(request);fail("overall 100 accepted");}catch(DomainException expected){assertEquals("INVALID_INPUT",expected.code);}
  }
 }
 @Test public void biographyFiltersUseDecodedDatesAndUnknownIsNotEitherFoot(){MarketFilters.Candidate p=player("p","P","Club","ST",80,80,80);MarketFilters f=new MarketFilters(query("preferredFoot","LEFT","birthDateMin","2000-07-21","birthDateMax","2000-07-21","gameJoinDateMin","2022-07-01"));assertFalse(f.matches(p,false));p.preferredFoot="LEFT";p.birthDate=java.time.LocalDate.of(2000,7,21);p.gameJoinDate=java.time.LocalDate.of(2022,7,1);assertTrue(f.matches(p,false));p.preferredFoot="RIGHT";assertFalse(f.matches(p,false));p.preferredFoot=null;assertTrue(new MarketFilters(query("preferredFoot","UNKNOWN")).matches(p,false));}
 @Test public void dateSortKeepsUnknownLastAndValidatesIsoStrictly(){MarketFilters.Candidate a=player("a","A","Club","ST",80,80,80),b=player("b","B","Club","ST",80,80,80);a.birthDate=java.time.LocalDate.of(2000,1,1);for(String direction:Arrays.asList("asc","desc"))assertTrue(new MarketFilters(query("sortBy","birthDate","sortDirection",direction)).comparator().compare(a,b)<0);for(String bad:Arrays.asList("2000-2-1","2000-02-30")){try{new MarketFilters(query("birthDateMin",bad));fail();}catch(DomainException expected){}}}
 @Test public void contractDaysFilterIsExactInclusiveAndNeverMatchesUnknownOrYearOnly(){MarketFilters.Candidate p=player("p","P","Club","ST",80,80,80);p.gameContractEndYear=2027;MarketFilters exact=new MarketFilters(query("contractDaysMin","150","contractDaysMax","150"));assertFalse(exact.matches(p,false));p.contractDaysRemaining=150L;assertTrue(exact.matches(p,false));p.contractDaysRemaining=149L;assertFalse(exact.matches(p,false));assertTrue(new MarketFilters(query("contractDaysMin","0","contractDaysMax","150")).matches(p,false));p.contractDaysRemaining=-1L;assertFalse(new MarketFilters(query("contractDaysMin","0","contractDaysMax","150")).matches(p,false));}
 @Test public void releaseClauseAndYearFiltersUseKnownSourceValues(){MarketFilters.Candidate p=player("p","P","Club","ST",80,80,80);MarketFilters f=new MarketFilters(query("gameContractEndYearMin","2027","gameContractEndYearMax","2027","releaseClauseMax","1000"));assertFalse(f.matches(p,false));p.gameContractEndYear=2027;p.releaseClauseAmount=new BigDecimal("1000");assertTrue(f.matches(p,false));p.releaseClauseAmount=new BigDecimal("1001");assertFalse(f.matches(p,false));}
 @Test public void invalidFractionalAndReversedContractDaysFail(){for(ApiRequest r:Arrays.asList(query("contractDaysMin","150.5"),query("contractDaysMin","151","contractDaysMax","150"))){try{new MarketFilters(r);fail();}catch(DomainException expected){assertEquals("INVALID_INPUT",expected.code);}}}
 private static ApiRequest query(String... pairs){
  ApiRequest request=new ApiRequest();request.method="GET";request.path="/scenarios/test/market";
  for(int index=0;index<pairs.length;index+=2)request.query.put(pairs[index],pairs[index+1]);
  return request;
 }
 private static MarketFilters.Candidate player(String id,String name,String club,String position,Integer overall,Integer passing,Integer stamina){
  Map<String,BigDecimal> attributes=new HashMap<String,BigDecimal>();
  if(overall!=null)attributes.put("overallrating",BigDecimal.valueOf(overall));
  if(passing!=null)attributes.put("shortpassing",BigDecimal.valueOf(passing));
  if(stamina!=null)attributes.put("stamina",BigDecimal.valueOf(stamina));
  return new MarketFilters.Candidate(id,"REAL:PL:PLAYER:"+id,name,"club-1",club,"league-1","REAL",position,"AVAILABLE",attributes);
 }
 @Test public void multipleAttributesAreAndedAndPositionsAreOred(){
  MarketFilters filter=new MarketFilters(query("positions","CM,CAM","ranges",
   "[{\"code\":\"shortpassing\",\"min\":75,\"max\":90},{\"code\":\"stamina\",\"min\":70,\"max\":90}]"));
  assertTrue(filter.matches(player("1","A","Chelsea","CAM",80,75,70),false));
  assertTrue(filter.matches(player("2","B","Chelsea","CM",80,90,90),false));
  assertFalse(filter.matches(player("3","C","Chelsea","ST",80,80,80),false));
  assertFalse(filter.matches(player("4","D","Chelsea","CM",80,74,80),false));
  assertFalse(filter.matches(player("5","E","Chelsea","CAM",80,80,null),false));
 }
 @Test public void oneBoundAndLegacyRangeAreInclusiveAndUnknownDoesNotBecomeZero(){
  MarketFilters filter=new MarketFilters(query("attributeCode","shortpassing","minValue","75",
   "ranges","[{\"code\":\"stamina\",\"max\":80}]"));
  assertTrue(filter.matches(player("1","A","Chelsea","CM",80,75,80),false));
  assertFalse(filter.matches(player("2","B","Chelsea","CM",80,null,80),false));
  assertFalse(filter.matches(player("3","C","Chelsea","CM",80,75,81),false));
 }
 @Test public void nameClubAndIdentitySearchUseSourceBackedNames(){
  MarketFilters byClub=new MarketFilters(query("q","Chelsea"));
  assertTrue(byClub.matches(player("1","Núñez","Chelsea","ST",80,80,80),false));
  MarketFilters byName=new MarketFilters(query("keyword","nunez"));
  assertTrue(byName.matches(player("1","Núñez","Chelsea","ST",80,80,80),false));
  MarketFilters byId=new MarketFilters(query("q","REAL:PL:PLAYER:1"));
  assertTrue(byId.matches(player("1","Núñez","Chelsea","ST",80,80,80),false));
 }
 @Test public void stableNumericSortKeepsMissingLastInBothDirections(){
  List<MarketFilters.Candidate> entries=new ArrayList<MarketFilters.Candidate>(Arrays.asList(
   player("3","C","Chelsea","CM",90,80,80),player("2","B","Chelsea","CM",90,80,80),
   player("1","A","Chelsea","CM",null,80,80)));
  Collections.sort(entries,new MarketFilters(query("sortBy","overallrating","sortDirection","desc")).comparator());
  assertEquals("2",entries.get(0).id);assertEquals("3",entries.get(1).id);assertEquals("1",entries.get(2).id);
  Collections.sort(entries,new MarketFilters(query("sortBy","overallrating","sortDirection","asc")).comparator());
  assertEquals("2",entries.get(0).id);assertEquals("3",entries.get(1).id);assertEquals("1",entries.get(2).id);
 }
 @Test public void invalidAndUnsupportedFiltersFailExplicitly(){
  for(ApiRequest request:Arrays.asList(
   query("ranges","[{\"code\":\"unknown\",\"min\":1}]"),
   query("ranges","[{\"code\":\"stamina\",\"min\":90,\"max\":80}]"),
   query("sortBy","preferredfoot"),query("birthDateMin","2000-02-30"))){
   try{new MarketFilters(request);fail("accepted invalid market filter");}
   catch(DomainException expected){assertTrue(Arrays.asList("INVALID_INPUT","ATTRIBUTE_UNINTERPRETED","FILTER_UNAVAILABLE").contains(expected.code));}
  }
 }
 @Test public void explicitSimulationProfileFiltersNeverMatchUnknownValues(){
  MarketFilters filter=new MarketFilters(query("ageMin","18","ageMax","25","contractStatus","CONTRACTED,EXPIRING","simulatedValueMax","5000000"));
  MarketFilters.Candidate known=player("1","A","Chelsea","CM",80,80,80);
  known.age=22;known.contractStatus="CONTRACTED";known.simulatedValue=new BigDecimal("3000000");
  assertTrue(filter.matches(known,false));
  assertFalse(filter.matches(player("2","B","Chelsea","CM",80,80,80),false));
  known.age=26;assertFalse(filter.matches(known,false));
 }
}
